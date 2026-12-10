package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.publish.generate_ncc_pc.BmfLcdpFeatures;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlPlan;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum;
import org.dom4j.Element;

import javax.lang.model.SourceVersion;
import java.time.LocalDateTime;
import java.util.*;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

/**
 * Builds an offline generation plan from the editor snapshot.
 */
public final class BmfLcdpPlan {
    public static final String HISTORY_FORMAT = "1";
    public static final int CODE_SEQUENCE_DIGITS = 8;

    /*
     * 官方 BIP2505 校验规则集中在此，弹框与 Plan 构造器共用，避免界面与生成链路出现两套标准。
     * 依据：manager/main/index.e86dcc60.js 的 form controls、mobile/main/index.0d5a91a2.js、
     * builder/plugin/{BillFeatures,DocFeatures,ControlScope,MobileEmbed,FetchBill,UserDef}PluginBuilder。
     */
    /** 官方 appcode / 应用编码：^\w+$，最长 50。 */
    public static final String APP_CODE_RULE = "字母、数字或下划线，最长 50 位（^\\w+$）";
    /** 官方 menucode / 菜单项编码：8-50 位、仅字母数字。 */
    public static final String MENU_CODE_RULE = "8-50 位字母或数字（^[A-Za-z0-9]+$）";
    /** 官方 pluBill.billtypecode：仅字母数字，最长 10。 */
    public static final String BILL_TYPE_RULE = "1-10 位字母或数字（^[A-Za-z0-9]+$）";
    /** 官方 pluControlScope.selectMode：固定 18 个枚举值。 */
    public static final String CONTROL_MODE_RULE = "从固定的 18 个管理模式中选择：111/211/221/222/311/321/322/331/332/333/411/441/444/555/655/665/666/777";
    /** 官方 pluFetch.srcTypeList：单据类型参照，逗号分隔。 */
    public static final String FETCH_SOURCES_RULE = "一个或多个来源单据类型编码，逗号分隔，仅字母数字，例如 SO01,PO01";
    /** 官方 pluMobile：应用分类参照 + appcode/appname 最长 40。 */
    public static final String MOBILE_RULE = "移动应用分类必选；移动应用编码/名称必填且各不超过 40 位";
    /** 官方 pluUserDef.defruleclassid：自定义项分类参照必选。 */
    public static final String USER_DEF_RULE = "从自定义项分类参照中选择，最长 20 位";

    public static final List<String> CONTROL_MODES = List.of("", "111", "211", "221", "222", "311", "321", "322",
            "331", "332", "333", "411", "441", "444", "555", "655", "665", "666", "777");

    public static boolean validAppCode(String value) {
        return value != null && value.matches("[A-Za-z0-9_]{1,50}");
    }

    public static boolean validMenuCode(String value) {
        return value != null && value.matches("[A-Za-z0-9]{8,50}");
    }

    public static boolean validBillType(String value) {
        return value != null && value.matches("[A-Za-z0-9]{1,10}");
    }

    public static boolean validControlMode(String value) {
        return value != null && CONTROL_MODES.contains(value);
    }

    public static boolean validFetchSources(String value) {
        return value != null && value.matches("[A-Za-z0-9]+(,[A-Za-z0-9]+)*");
    }

    public static boolean validMobileCode(String value) {
        return value != null && !value.isBlank() && value.length() <= 40;
    }

    public enum Kind {
        DESKTOP("代码定制(NCC&高级版)", "NCC&高级版-低代码工厂-代码生成器"),
        REFERENCE("参照生成器(NCC&高级版)", "NCC&高级版-低代码工厂-参照生成器"),
        MOBILE("移动代码定制(NCC&高级版)", "NCC&高级版-低代码工厂-移动代码生成器");

        private final String title;
        private final String desc;

        Kind(String title, String desc) {
            this.title = title;
            this.desc = desc;
        }

        @Override
        public String toString() {
            return title;
        }

        public String getTitle() {
            return title;
        }

        public String getDesc() {
            return desc;
        }
    }

    public enum Layout {
        GRID("单表"), MASTER_DETAIL("主从表"), TREE_GRID("树表"), TREE_CARD("树卡");

        private final String title;

        Layout(String title) {
            this.title = title;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    public enum FunctionType {
        BUSINESS("业务类应用"), MANAGEMENT("管理类应用"), SYSTEM("系统类应用"), COMBINED("管理及业务类应用");

        private final String label;

        FunctionType(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * 官方代码定制中原本灰色的 6 个特性。字段与官方 builder 入参保持一致：
     * 拉单来源单据类型（pluFetch.srcTypeList）、管控范围管理模式（pluControlScope.selectMode）、
     * 内嵌移动应用的分类/编码/名称（mobile）。
     */
    public static final class Features {
        static final Features DEFAULT = new Features(false, false, false, false, false, false, "", "", "", "", "");
        public final boolean fetchBill;
        public final boolean outExchange;
        public final boolean controlScope;
        public final boolean sharedWorkflow;
        public final boolean mobileEmbed;
        public final boolean fiPlatform;
        public final String fetchSources;
        public final String controlMode;
        public final String mobileClass;
        public final String mobileCode;
        public final String mobileName;

        Features(boolean fetchBill, boolean outExchange, boolean controlScope, boolean sharedWorkflow,
                 boolean mobileEmbed, boolean fiPlatform, String fetchSources, String controlMode,
                 String mobileClass, String mobileCode, String mobileName) {
            // 官方 pluFetch.srcTypeList 为单据类型参照（必填），不是自由文本。
            if (fetchBill && !validFetchSources(fetchSources)) {
                throw new IllegalArgumentException("拉单" + FETCH_SOURCES_RULE);
            }
            // 官方 pluControlScope.selectMode 是下拉枚举，不能用 [1-7]{3} 放行 123 这类非法值。
            if (controlScope && !validControlMode(controlMode)) {
                throw new IllegalArgumentException("管控范围" + CONTROL_MODE_RULE);
            }
            // 官方 pluMobile：分类为参照必选，appcode / appname 必填且最长 40。
            if (mobileEmbed && ((mobileClass == null || mobileClass.isBlank())
                    || !validMobileCode(mobileCode) || !validMobileCode(mobileName))) {
                throw new IllegalArgumentException("内嵌移动应用" + MOBILE_RULE);
            }
            this.fetchBill = fetchBill;
            this.outExchange = outExchange;
            this.controlScope = controlScope;
            this.sharedWorkflow = sharedWorkflow;
            this.mobileEmbed = mobileEmbed;
            this.fiPlatform = fiPlatform;
            this.fetchSources = fetchSources == null ? "" : fetchSources.trim();
            this.controlMode = controlMode == null ? "" : controlMode.trim();
            this.mobileClass = mobileClass == null ? "" : mobileClass.trim();
            this.mobileCode = mobileCode == null ? "" : mobileCode.trim();
            this.mobileName = mobileName == null ? "" : mobileName.trim();
        }

        public boolean any() {
            return fetchBill || outExchange || controlScope || sharedWorkflow || mobileEmbed || fiPlatform;
        }

        @Override
        public boolean equals(Object value) {
            if (!(value instanceof Features)) return false;
            Features other = (Features) value;
            return fetchBill == other.fetchBill && outExchange == other.outExchange
                    && controlScope == other.controlScope && sharedWorkflow == other.sharedWorkflow
                    && mobileEmbed == other.mobileEmbed && fiPlatform == other.fiPlatform
                    && fetchSources.equals(other.fetchSources) && controlMode.equals(other.controlMode)
                    && mobileClass.equals(other.mobileClass) && mobileCode.equals(other.mobileCode)
                    && mobileName.equals(other.mobileName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(fetchBill, outExchange, controlScope, sharedWorkflow, mobileEmbed, fiPlatform,
                    fetchSources, controlMode, mobileClass, mobileCode, mobileName);
        }
    }

    public static final class PcOptions {
        public final FunctionType functionType;
        public final String menuCode;
        public final String menuName;
        public final boolean attachments;
        public final boolean printing;
        public final boolean listDetails;
        public final boolean embeddedReports;
        public final boolean approvalFlow;
        public final Layout archiveReference;
        public final boolean archiveStatus;
        public final boolean codeRule;
        public final String userDefCategory;
        public final boolean openApi;
        public final boolean spreadsheet;
        public final boolean businessFlow;

        PcOptions(FunctionType functionType, String menuCode, String menuName) {
            this(functionType, menuCode, menuName, false, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing) {
            this(functionType, menuCode, menuName, attachments, printing, false, false, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    null);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    archiveReference, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference,
                  boolean archiveStatus) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    archiveReference, archiveStatus, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference,
                  boolean archiveStatus, boolean codeRule) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    archiveReference, archiveStatus, codeRule, "");
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference,
                  boolean archiveStatus, boolean codeRule, String userDefCategory) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    archiveReference, archiveStatus, codeRule, userDefCategory, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference,
                  boolean archiveStatus, boolean codeRule, String userDefCategory, boolean openApi) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    archiveReference, archiveStatus, codeRule, userDefCategory, openApi, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference,
                  boolean archiveStatus, boolean codeRule, String userDefCategory, boolean openApi, boolean spreadsheet) {
            this(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports, approvalFlow,
                    archiveReference, archiveStatus, codeRule, userDefCategory, openApi, spreadsheet, false);
        }

        PcOptions(FunctionType functionType, String menuCode, String menuName, boolean attachments, boolean printing,
                  boolean listDetails, boolean embeddedReports, boolean approvalFlow, Layout archiveReference,
                  boolean archiveStatus, boolean codeRule, String userDefCategory, boolean openApi, boolean spreadsheet,
                  boolean businessFlow) {
            // 官方代码定制 menucode：8-50 位、仅字母数字（不含下划线）。
            // 必填性与 8 位下限在代码定制对话框校验；此处允许程序化调用留空（不写菜单项）。
            if (!menuCode.isEmpty() && !menuCode.matches("[A-Za-z0-9]{1,50}")) {
                throw new IllegalArgumentException("菜单项编码" + MENU_CODE_RULE);
            }
            this.functionType = Objects.requireNonNull(functionType);
            this.menuCode = menuCode;
            this.menuName = menuName;
            this.attachments = attachments;
            this.printing = printing;
            this.listDetails = listDetails;
            this.embeddedReports = embeddedReports;
            this.approvalFlow = approvalFlow;
            this.archiveReference = archiveReference;
            this.archiveStatus = archiveStatus;
            this.codeRule = codeRule;
            if (!userDefCategory.matches("[A-Za-z0-9_]{0,20}")) {
                throw new IllegalArgumentException("用户定义属性组分类需要填写分类主键（不超过 20 位）");
            }
            this.userDefCategory = userDefCategory;
            this.openApi = openApi;
            this.spreadsheet = spreadsheet;
            this.businessFlow = businessFlow;
            if (archiveReference == Layout.MASTER_DETAIL) {
                throw new IllegalArgumentException("档案参照需要选择表型、树型或树表型");
            }
        }

        @Override
        public boolean equals(Object value) {
            if (!(value instanceof PcOptions)) {
                return false;
            }
            PcOptions other = (PcOptions) value;
            return functionType == other.functionType && menuCode.equals(other.menuCode) && menuName.equals(other.menuName)
                    && attachments == other.attachments && printing == other.printing && listDetails == other.listDetails
                    && embeddedReports == other.embeddedReports && approvalFlow == other.approvalFlow
                    && archiveReference == other.archiveReference && archiveStatus == other.archiveStatus
                    && codeRule == other.codeRule && userDefCategory.equals(other.userDefCategory) && openApi == other.openApi
                    && spreadsheet == other.spreadsheet && businessFlow == other.businessFlow;
        }

        @Override
        public int hashCode() {
            return Objects.hash(functionType, menuCode, menuName, attachments, printing, listDetails, embeddedReports,
                    approvalFlow, archiveReference, archiveStatus, codeRule, userDefCategory, openApi, spreadsheet,
                    businessFlow);
        }
    }

    public static final class Settings {
        private final Kind kind;
        private final Layout layout;
        private final String module;
        private final String code;
        private final String name;
        private final String javaPackage;
        private final String codeField;
        private final String nameField;
        private final String parentField;
        private final boolean front;
        private final boolean java;
        private final boolean vo;
        private final boolean metadata;
        private final boolean ddl;
        private final String moduleCode;
        private final String appCategory;
        private final String orgType;
        private final String menuParent;
        private final String billType;
        public final PcOptions pc;
        public final Features features;

        Settings(Kind kind, Layout layout, String module, String code, String name, String javaPackage,
                 String codeField, String nameField, String parentField, boolean front, boolean java,
                 boolean vo, boolean metadata, boolean ddl, String moduleCode, String appCategory,
                 String orgType, String menuParent, String billType) {
            this(kind, layout, module, code, name, javaPackage, codeField, nameField, parentField, front, java, vo,
                    metadata, ddl, moduleCode, appCategory, orgType, menuParent, billType,
                    new PcOptions(FunctionType.BUSINESS, "", ""), Features.DEFAULT);
        }

        Settings(Kind kind, Layout layout, String module, String code, String name, String javaPackage,
                 String codeField, String nameField, String parentField, boolean front, boolean java,
                 boolean vo, boolean metadata, boolean ddl, String moduleCode, String appCategory,
                 String orgType, String menuParent, String billType, PcOptions pc) {
            this(kind, layout, module, code, name, javaPackage, codeField, nameField, parentField, front, java, vo,
                    metadata, ddl, moduleCode, appCategory, orgType, menuParent, billType, pc, Features.DEFAULT);
        }

        Settings(Kind kind, Layout layout, String module, String code, String name, String javaPackage,
                 String codeField, String nameField, String parentField, boolean front, boolean java,
                 boolean vo, boolean metadata, boolean ddl, String moduleCode, String appCategory,
                 String orgType, String menuParent, String billType, PcOptions pc, Features features) {
            if (kind == null || layout == null || !module.matches("[A-Za-z][A-Za-z0-9_]*")
                    || !validAppCode(code) || name.isBlank()
                    || !SourceVersion.isName(javaPackage) || !javaPackage.startsWith("nccloud.web.")) {
                throw new IllegalArgumentException("请检查应用名称、应用编码（" + APP_CODE_RULE
                        + "）、模块和 nccloud.web 下的 Java 包名");
            }
            if (!(front || java || vo || metadata || ddl)) {
                throw new IllegalArgumentException("至少选择一种生成产物");
            }
            // 官方 pluBill：^[A-Za-z0-9]+$ 且最长 10；移动入口 billtypecode 同正则但无长度限制。
            if (!billType.isBlank() && (kind == Kind.REFERENCE
                    || !(kind == Kind.MOBILE ? billType.matches("[A-Za-z0-9]+") : validBillType(billType)))) {
                throw new IllegalArgumentException("单据类型编码" + BILL_TYPE_RULE);
            }
            // 官方三入口的 appcode/appname 必填、appcode 最大 50 位且 ^\w+$；appclass 必填并写回 code。
            if (kind == Kind.REFERENCE && name.length() > 20) {
                throw new IllegalArgumentException("参照名称最多 20 个字符");
            }
            if (!moduleCode.isBlank() || !appCategory.isBlank() || !orgType.isBlank() || !menuParent.isBlank()) {
                if (!moduleCode.matches("[A-Za-z0-9_]{1,20}") || !appCategory.matches("[A-Za-z0-9_]{1,50}")
                        || !orgType.matches("[A-Za-z0-9_,]{1,50}") || !menuParent.matches("[A-Za-z0-9_]{0,50}")) {
                    throw new IllegalArgumentException("应用注册需要填写有效的模块编码、应用分类编码和组织类型");
                }
            }
            if ((kind == Kind.DESKTOP || kind == Kind.MOBILE) && front && !appCategory.isBlank()) {
                if (moduleCode.isBlank() || orgType.isBlank()) {
                    throw new IllegalArgumentException("代码定制需要填写应用分类、应用注册模块和组织类型");
                }
                if (kind == Kind.DESKTOP && menuParent.isBlank()
                        && (!pc.menuCode.isBlank() || !pc.menuName.isBlank())) {
                    throw new IllegalArgumentException("配置菜单项编码或名称时，请同时指定上级菜单项");
                }
            }
            this.kind = kind;
            this.layout = layout;
            this.module = module;
            this.code = code;
            this.name = name;
            this.javaPackage = javaPackage;
            this.codeField = codeField;
            this.nameField = nameField;
            this.parentField = parentField;
            this.front = front;
            this.java = java;
            this.vo = vo;
            this.metadata = metadata;
            this.ddl = ddl;
            this.moduleCode = moduleCode;
            this.appCategory = appCategory;
            this.orgType = orgType;
            this.menuParent = menuParent;
            this.billType = billType;
            this.pc = Objects.requireNonNull(pc);
            this.features = Objects.requireNonNull(features);
            if (features.any() && kind != Kind.DESKTOP) {
                throw new IllegalArgumentException("拉单、外部交换、管控范围、共享财务工作流、内嵌移动应用和会计平台仅支持桌面代码定制");
            }
            // 官方 builder 的依赖关系：拉单/外部交换/共享财务工作流/会计平台均要求单据特性，
            // 共享财务工作流与会计平台进一步依赖审批流；移动应用依赖审批流且不支持树卡界面。
            if (features.fetchBill && billType.isBlank()) {
                throw new IllegalArgumentException("拉单插件依赖单据特性，请填写单据类型编码");
            }
            if (features.outExchange && billType.isBlank()) {
                throw new IllegalArgumentException("外部交换平台需要单据类型编码");
            }
            if (features.sharedWorkflow && (!pc.approvalFlow || billType.isBlank())) {
                throw new IllegalArgumentException("工作流（共享财务）需要启用审批流并设置单据类型编码");
            }
            if (features.fiPlatform && (!pc.approvalFlow || billType.isBlank())) {
                throw new IllegalArgumentException("会计平台需要启用审批流并设置单据类型编码");
            }
            if (features.mobileEmbed && (layout == Layout.TREE_CARD || !pc.approvalFlow || billType.isBlank())) {
                throw new IllegalArgumentException("内嵌移动应用不支持树卡界面，且需要启用审批流和单据特性");
            }
            if (kind == Kind.DESKTOP && pc.listDetails && layout != Layout.MASTER_DETAIL) {
                throw new IllegalArgumentException("列表子表明细需要使用主从表页面");
            }
            if (kind == Kind.DESKTOP && pc.approvalFlow && billType.isBlank()) {
                throw new IllegalArgumentException("审批流需要配置单据类型编码");
            }
            if (kind == Kind.DESKTOP && pc.codeRule && (billType.isBlank() || codeField.isBlank()
                    || code.length() + CODE_SEQUENCE_DIGITS > 40)) {
                throw new IllegalArgumentException("编码规则需要填写单据类型和编码属性，应用编码最长 32 位");
            }
            if (kind == Kind.DESKTOP && pc.openApi && billType.isBlank()) {
                throw new IllegalArgumentException("单据 OpenAPI 需要配置单据类型编码");
            }
            if (kind == Kind.DESKTOP && menuParent.isBlank() && (!pc.menuCode.isBlank() || !pc.menuName.isBlank())) {
                throw new IllegalArgumentException("配置菜单项编码或名称时，请同时指定上级菜单项");
            }
        }

        public Kind kind() {
            return kind;
        }

        public Layout layout() {
            return layout;
        }

        public String module() {
            return module;
        }

        public String code() {
            return code;
        }

        public String name() {
            return name;
        }

        public String javaPackage() {
            return javaPackage;
        }

        public String codeField() {
            return codeField;
        }

        public String nameField() {
            return nameField;
        }

        public String parentField() {
            return parentField;
        }

        public boolean front() {
            return front;
        }

        public boolean java() {
            return java;
        }

        public boolean vo() {
            return vo;
        }

        public boolean metadata() {
            return metadata;
        }

        public boolean ddl() {
            return ddl;
        }

        public String moduleCode() {
            return moduleCode;
        }

        public String appCategory() {
            return appCategory;
        }

        public String orgType() {
            return orgType;
        }

        public String menuParent() {
            return menuParent;
        }

        public String billType() {
            return billType;
        }

        @Override
        public boolean equals(Object value) {
            if (this == value) {
                return true;
            }
            if (!(value instanceof Settings)) {
                return false;
            }
            Settings other = (Settings) value;
            return kind == other.kind &&
                    layout == other.layout &&
                    Objects.equals(module, other.module) &&
                    Objects.equals(code, other.code) &&
                    Objects.equals(name, other.name) &&
                    Objects.equals(javaPackage, other.javaPackage) &&
                    Objects.equals(codeField, other.codeField) &&
                    Objects.equals(nameField, other.nameField) &&
                    Objects.equals(parentField, other.parentField) &&
                    front == other.front &&
                    java == other.java &&
                    vo == other.vo &&
                    metadata == other.metadata &&
                    ddl == other.ddl &&
                    Objects.equals(moduleCode, other.moduleCode) &&
                    Objects.equals(appCategory, other.appCategory) &&
                    Objects.equals(orgType, other.orgType) &&
                    Objects.equals(menuParent, other.menuParent) &&
                    Objects.equals(billType, other.billType) && pc.equals(other.pc) && features.equals(other.features);
        }

        @Override
        public int hashCode() {
            return Objects.hash(kind, layout, module, code, name, javaPackage, codeField, nameField, parentField,
                    front, java, vo, metadata, ddl, moduleCode, appCategory, orgType, menuParent, billType, pc, features);
        }


        /** DESKTOP 与 MOBILE 都会写 sm_appregister，且 appclass 写回的是分类 code。 */
        public boolean registerApp() {
            return (kind == Kind.DESKTOP || kind == Kind.MOBILE) && front && !appCategory.isBlank();
        }
    }

    public static final class Entity {
        private final String area;
        private final String table;
        private final String primaryKey;
        private final String voClass;
        private final Map<String, String> columns;
        public final String id;
        public final String label;
        public final List<PageField> pageFields;

        Entity(String area, String table, String primaryKey, String voClass, Map<String, String> columns,
               String id, String label, List<PageField> pageFields) {
            this.area = area;
            this.table = table;
            this.primaryKey = primaryKey;
            this.voClass = voClass;
            this.columns = columns;
            this.id = id;
            this.label = label;
            this.pageFields = List.copyOf(pageFields);
        }

        public String area() {
            return area;
        }

        public String table() {
            return table;
        }

        public String primaryKey() {
            return primaryKey;
        }

        public String voClass() {
            return voClass;
        }

        public Map<String, String> columns() {
            return columns;
        }

        public String column(String field) {
            String actual = columns.get(field);
            if (actual == null) {
                throw new IllegalArgumentException("元数据中没有可使用的字段：" + field);
            }
            return identifier(actual);
        }

        public boolean hasField(String field) {
            return columns.containsKey(field);
        }

        public String keyAttribute() {
            return columns.entrySet().stream().filter(entry -> entry.getValue().equals(primaryKey))
                    .map(Map.Entry::getKey).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("请设置实体主键属性：" + area));
        }
    }

    public static final class PageField {
        public final String id;
        public final String code;
        public final String label;
        public final String dataType;
        public final int length;
        public final boolean primary;

        PageField(Element field, boolean primary) {
            id = attr(field, "id");
            code = attr(field, "name");
            label = BmfCanvasDocument.label(field);
            PropertyDataTypeEnum type = PropertyDataTypeEnum.ofType(attr(field, "dataType"));
            dataType = type == null ? "" : type.getTypeName();
            String rawLength = attr(field, "length");
            length = rawLength.matches("[0-9]{1,9}") ? Integer.parseInt(rawLength) : 0;
            this.primary = primary;
        }
    }

    public final Settings settings;
    public final String component;
    public final String componentName;
    public final BmfDdlDialect dialect;
    public final LocalDateTime generatedAt = LocalDateTime.now();
    public final Entity head;
    public final List<Entity> bodies;
    public final String aggregateClass;
    public final boolean legacyRuntime;
    public final BmfLcdpBusinessFlow businessFlow;
    public BmfLcdpPlan archiveReference;
    public final Map<String, String> files = new LinkedHashMap<>();
    public final Map<String, String> extensions = new LinkedHashMap<>();
    public BmfDdlPlan ddl;

    private BmfLcdpPlan(Settings settings, String component, String componentName, BmfDdlDialect dialect,
                        Entity head, List<Entity> bodies, String aggregateClass, boolean legacyRuntime,
                        BmfLcdpBusinessFlow businessFlow) {
        this.settings = settings;
        this.component = component;
        this.componentName = componentName;
        this.dialect = dialect;
        this.head = head;
        this.bodies = List.copyOf(bodies);
        this.aggregateClass = aggregateClass;
        this.legacyRuntime = legacyRuntime;
        this.businessFlow = businessFlow;
    }

    public static BmfLcdpPlan prepare(String snapshot, Settings settings, BmfDdlDialect dialect) throws Exception {
        return prepare(snapshot, settings, dialect, false);
    }

    public static BmfLcdpPlan prepare(String snapshot, Settings settings, BmfDdlDialect dialect, boolean legacyRuntime)
            throws Exception {
        BmfCanvasDocument model = BmfCanvasDocument.read(snapshot);
        Element root = model.mainEntity();
        List<Entity> bodies = new ArrayList<>();
        if (settings.layout() == Layout.MASTER_DETAIL) {
            for (Element relation : model.relations()) {
                if ("AggregationRelation".equalsIgnoreCase(relation.getName())
                        && attr(root, "id").equals(attr(relation, "source"))) {
                    String target = attr(relation, "target");
                    model.nodes().stream().filter(BmfCanvasDocument::isEntity)
                            .filter(node -> target.equals(attr(node, "id")))
                            .map(node -> entity(model, node)).findFirst().ifPresent(bodies::add);
                }
            }
            if (bodies.isEmpty()) {
                throw new IllegalArgumentException("主从表需要在 BMF 中定义至少一条主子组合关系");
            }
        }
        if (settings.kind() == Kind.MOBILE && settings.layout() != Layout.MASTER_DETAIL) {
            throw new IllegalArgumentException("BIP 2505 移动代码定制使用主从表");
        }
        String component = attr(model.root(), "id");
        String componentName = attr(model.root(), "name");
        if (component.isBlank() || !componentName.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("组件必须有 ID，组件名称只能包含字母、数字和下划线");
        }
        String aggregateClass = "";
        Element accessor = root.element("accessor");
        if (accessor != null && accessor.element("properties") != null) {
            aggregateClass = accessor.element("properties").elements("property").stream()
                    .filter(property -> "wrapclsname".equalsIgnoreCase(attr(property, "name")))
                    .map(property -> attr(property, "value")).findFirst().orElse("");
        }
        if (!settings.billType().isBlank() || (settings.kind() == Kind.DESKTOP && !bodies.isEmpty() && settings.java())) {
            BmfCanvasCodeGeneration.requireQualifiedName(aggregateClass, "单据特性的聚合 VO 类名");
        }
        BmfLcdpBusinessFlow businessFlow = settings.pc.businessFlow
                ? BmfLcdpBusinessFlow.read(model, root, settings) : null;
        BmfLcdpPlan plan = new BmfLcdpPlan(settings, component, componentName, dialect, entity(model, root), bodies,
                aggregateClass, legacyRuntime, businessFlow);
        BmfLcdpFeatures.validate(model, plan);
        if (settings.kind() == Kind.DESKTOP && !settings.pc.userDefCategory.isBlank()
                && plan.userDefEntities().isEmpty()) {
            throw new IllegalArgumentException("当前 BMF 的主实体和子表没有自定义项属性");
        }
        if (settings.kind() == Kind.REFERENCE) {
            BmfLcdpSources.reference(plan);
        } else {
            BmfLcdpSources.bill(plan);
            if (settings.kind() == Kind.DESKTOP && settings.pc.archiveReference != null && (settings.front() || settings.java())) {
                if (settings.code().length() > 46) {
                    throw new IllegalArgumentException("启用档案参照时，应用编码最长 46 位，参照追加 _REF 后缀");
                }
                // 档案参照是内部派生的 REFERENCE，名称需遵守参照 20 字上限。
                String referenceName = settings.name().length() > 18
                        ? settings.name().substring(0, 18) + "参照" : settings.name() + "参照";
                Settings reference = new Settings(Kind.REFERENCE, settings.pc.archiveReference, settings.module(),
                        settings.code() + "_REF", referenceName, settings.javaPackage() + ".refer",
                        settings.codeField(), settings.nameField(), settings.parentField(), settings.front(),
                        settings.java(),
                        false, false, false, "", "", "", "", "");
                plan.archiveReference = prepare(snapshot, reference, dialect, legacyRuntime);
                plan.files.putAll(plan.archiveReference.files);
            }
        }
        if (settings.vo()) {
            BmfCanvasCodeGeneration.javaFiles(model).forEach((path, source) -> plan.files.put("src/public/" + path,
                    source));
        }
        if (settings.metadata()) {
            plan.files.put("METADATA/" + settings.code() + ".bmf", snapshot);
        }
        if (settings.ddl()) {
            plan.ddl = BmfCanvasCodeGeneration.ddlPlan(model, dialect);
        }
        BmfLcdpFeatures.generate(plan);
        return plan;
    }

    List<Entity> userDefEntities() {
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(head), bodies.stream())
                .filter(entity -> entity.pageFields.stream().anyMatch(field -> "CUSTOM".equals(field.dataType)))
                .collect(java.util.stream.Collectors.toList());
    }

    private static Entity entity(BmfCanvasDocument model, Element node) {
        Map<String, String> columns = new LinkedHashMap<>();
        List<PageField> pageFields = new ArrayList<>();
        String primaryKey = "";
        for (Element field : model.items(node)) {
            String name = attr(field, "name");
            String column = attr(field, "fieldName");
            if (!name.isBlank() && !column.isBlank() && !BmfCanvasCodeGeneration.isLogical(field)) {
                columns.put(name, column);
                boolean primary = attr(node, "keyAttributeId").equals(attr(field, "id"));
                pageFields.add(new PageField(field, primary));
                if (primary) {
                    primaryKey = column;
                }
            }
        }
        return new Entity(attr(node, "name"), attr(node, "tableName"), primaryKey, attr(node, "fullClassName"), columns,
                attr(node, "id"), BmfCanvasDocument.label(node), pageFields);
    }

    public static String identifier(String name) {
        if (!name.matches("[A-Za-z][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("无效或缺失的物理表名或字段名：" + name);
        }
        return name;
    }
}

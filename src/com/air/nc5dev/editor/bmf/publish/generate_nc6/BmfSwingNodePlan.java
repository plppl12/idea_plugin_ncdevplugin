package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.util.template.CodeTemplates;
import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;

import org.dom4j.Element;

import javax.lang.model.SourceVersion;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attrIgnoreCase;

/** 注册计划与生成文件共用同一组节点和模板标识。 */
public final class BmfSwingNodePlan {
    /**
     * NC6 官方 MenuPublishDaoImpl 硬编码的菜单组主键。NC6 的 sm_menuitemreg
     * 靠 menuitemcode 前缀表达上下级，pk_menu 只是固定分组，不能用"上级菜单"参照值覆盖。
     */
    private static final String NC6_MENU_PK = "1004ZZ10000000000FFL";

    public enum Kind {
        SINGLE_BILL("单表单据节点"), MASTER_DETAIL("主子表单据节点"),
        ARCHIVE("单表档案节点"), TREE_CARD("单表树卡节点");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static final class Request {
        public final Kind kind;
        public final String code;
        public final String name;
        public final String module;
        public final String moduleCode;
        public final String parentFunction;
        public final String organizationType;
        public final String menuCode;
        public final String menuParent;
        public final String basePackage;
        public final BmfSwingPublishOptions options;

        public Request(Kind kind, String code, String name, String module, String moduleCode, String parentFunction,
                String organizationType, String menuCode, String menuParent, String basePackage) {
            this(kind, code, name, module, moduleCode, parentFunction, organizationType, menuCode, menuParent,
                    basePackage, BmfSwingPublishOptions.legacy());
        }

        public Request(Kind kind, String code, String name, String module, String moduleCode, String parentFunction,
                String organizationType, String menuCode, String menuParent, String basePackage,
                BmfSwingPublishOptions options) {
            this.kind = kind;
            this.options = options;
            this.code = identifier(code, "功能编码");
            this.name = required(name, "功能名称");
            this.module = identifier(module, "模块名称");
            this.moduleCode = identifier(moduleCode, "模块编码");
            this.parentFunction = parentFunction;
            this.organizationType = organizationType;
            this.menuCode = menuCode.isEmpty() ? "" : identifier(menuCode, "菜单编码");
            // NC6 的 sm_menuitemreg 没有父键列：上下级由 menuitemcode 前缀表达，
            // 且 pk_menu 是官方硬编码常量。上级菜单参照仅作导航辅助，不再强制选择/写库。
            this.menuParent = menuParent;
            this.basePackage = BmfCanvasCodeGeneration.requireQualifiedName(basePackage, "Java 基础包名");
        }
    }

    public static final class Row {
        public final String table;
        public final Map<String, Object> columns;
        public final String primaryKey;
        public final String id;
        /** 按业务编码下钻出的删除条件；由 prepare() 在全部行就绪后统一赋值。 */
        private String naturalWhere;

        public Row(String table, String primaryKey, String id, Object... pairs) {
            this.table = table;
            this.primaryKey = primaryKey;
            this.id = id;
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(primaryKey, id);
            for (int i = 0; i < pairs.length; i += 2) values.put((String) pairs[i], pairs[i + 1]);
            this.columns = Collections.unmodifiableMap(values);
        }

        public String insert() {
            return insertSql(String.join(", ", Collections.nCopies(columns.size(), "?")));
        }

        public String script(BmfDdlDialect dialect) {
            return insertSql(columns.values().stream().map(value -> literal(value, dialect))
                    .collect(Collectors.joining(", ")));
        }

        /** 删除条件；永远按业务编码反查真实主键，不再使用本地推导 OID。 */
        public String deleteWhere(BmfDdlDialect dialect) {
            return naturalWhere == null ? primaryKey + " = " + literal(id, dialect) : naturalWhere;
        }

        Map<String, String> deleteTarget(BmfDdlDialect dialect) {
            return Map.of("table", table, "pk", primaryKey, "where", deleteWhere(dialect));
        }

        private String insertSql(String values) {
            return CodeTemplates.render("sql/insert.sql", Map.of("table", table,
                    "columns", String.join(", ", columns.keySet()), "values", values)).stripTrailing();
        }
    }

    public final Request request;
    public final Map<String, String> files;
    public final List<Row> rows;
    public final String componentId;
    public final BmfDdlDialect dialect;

    private BmfSwingNodePlan(Request request, Map<String, String> files, List<Row> rows, String componentId,
                             BmfDdlDialect dialect) {
        this.request = request;
        this.files = Collections.unmodifiableMap(new LinkedHashMap<>(files));
        this.rows = List.copyOf(rows);
        this.componentId = componentId;
        this.dialect = dialect;
    }

    public static BmfSwingNodePlan prepare(BmfCanvasDocument model, Request request, BmfDdlDialect dialect) {
        String componentId = required(attr(model.root(), "id"), "组件 ID");
        Element main = model.mainEntity();
        List<Element> entities = new ArrayList<>();
        entities.add(main);
        if (request.kind == Kind.MASTER_DETAIL) {
            for (Element link : model.relations()) {
                if ("AggregationRelation".equalsIgnoreCase(link.getName())
                        && attr(main, "id").equals(attr(link, "source"))) {
                    model.nodes().stream().filter(BmfCanvasDocument::isEntity)
                            .filter(node -> attr(link, "target").equals(attr(node, "id")))
                            .filter(node -> !entities.contains(node)).findFirst().ifPresent(entities::add);
                }
            }
            if (entities.size() < 2) throw new IllegalArgumentException("主子表节点需要主实体上的组合关系");
        }
        for (Element entity : entities) {
            required(attr(entity, "tableName"), "实体表名");
            BmfCanvasCodeGeneration.requireQualifiedName(attrIgnoreCase(entity, "fullClassName"), "实体 VO 类名");
            if (model.items(entity).stream().noneMatch(field -> attr(entity, "keyAttributeId").equals(attr(field, "id"))
                    && !attr(field, "id").isEmpty())) {
                throw new IllegalArgumentException("实体没有有效主键字段 · " + BmfCanvasDocument.label(entity));
            }
        }
        request.options.validate(model, main, request.kind);
        String prefix = componentId + "/" + request.code;
        String functionId = key(prefix, "function");
        String billId = key(prefix, "bill-template");
        String queryId = key(prefix, "query-template");
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String uiClass = request.options.value("clientPackage", request.basePackage + ".client") + ".NodePanel";
        List<Row> rows = new ArrayList<>();
        // NC6 官方 FuncPublishDaoImpl.createInsertSqls 列清单（17 列，isbuttonpower/isfunctype 固定 'N'）。
        rows.add(new Row("sm_funcregister", "cfunid", functionId,
                "class_name", uiClass, "dr", 0,
                "fun_desc", request.options.value("functionDescription", request.name),
                "fun_name", request.name, "fun_property", 0, "funcode", request.code,
                "funtype", 0, "help_name", request.options.value("helpName", request.name),
                "isbuttonpower", "N", "isenable", "Y", "isfunctype", "N",
                "mdid", componentId, "orgtypecode", nullable(request.organizationType),
                "own_module", request.moduleCode, "parent_id", nullable(request.parentFunction), "ts", now));
        rows.add(new Row("sm_paramregister", "pk_param", key(prefix, "parameter/config"),
                "parentid", functionId, "paramname", "BeanConfigFilePath",
                "paramvalue", configPath(request), "dr", 0, "ts", now));
        // NC6 官方 FuncPublishDaoImpl 同样写 sm_butnregister 子表（每按钮一行）。
        // 按钮集合取自本插件 NodePanel.java.tpl 实际生成的按钮，编码/名称对齐 NC6 现网取值。
        // 官方硬编码 btnownertype=0、dr=0、isbuttonpower='N'、isenable='Y'、resid=null。
        Map<String, String> buttons = new LinkedHashMap<>();
        buttons.put("Query", "查询");
        buttons.put("Edit", "编辑");
        if (request.options.has("maintain")) {
            buttons.put("Add", "新增");
            buttons.put("Delete", "删除");
        }
        if (request.options.has("copy")) buttons.put("Copy", "复制");
        if (request.options.has("print")) {
            buttons.put("TempPreview", "打印预览");
            buttons.put("TempPrint", "打印列表");
        }
        buttons.forEach((btncode, btnname) -> rows.add(new Row("sm_butnregister", "pk_btn",
                key(prefix, "button/" + btncode),
                "btncode", btncode, "btndesc", null, "btnname", btnname,
                "btnownertype", 0, "dr", 0, "isbuttonpower", "N", "isenable", "Y",
                "iskeyfunc", "N", "parent_id", functionId, "resid", null, "ts", now)));
        if (!request.menuCode.isEmpty()) {
            // NC6 官方 MenuPublishDaoImpl.createInsertSqls 列清单（11 列，pk_menu 为官方硬编码常量，
            // iconpath 官方写死 null，上下级由 menuitemcode 前缀表达，没有父键列）。
            rows.add(new Row("sm_menuitemreg", "pk_menuitem", key(prefix, "menu"),
                    "dr", 0, "funcode", request.code, "iconpath", null,
                    "ismenutype", "N",
                    "menudes", request.options.value("menuDescription", request.options.value("menuName", request.name)),
                    "menuitemcode", request.menuCode,
                    "menuitemname", request.options.value("menuName", request.name),
                    "pk_menu", NC6_MENU_PK,
                    "resid", request.options.value("menuResource", request.menuCode), "ts", now));
        }
        String metaClass = metadataPath(model, main);
        BmfSwingEditSources editSources = new BmfSwingEditSources(model, entities);
        rows.add(new Row("pub_billtemplet", "pk_billtemplet", billId, "pk_billtypecode", request.options.value("billType", request.code + "bt"),
                "nodecode", request.code, "bill_templetcaption", request.name, "bill_templetname", request.options.value("billTemplate", "SYSTEM"),
                "modulecode", request.moduleCode, "metadataclass", metaClass, "pk_corp", "@@@@",
                "devorg", "~", "layer", -1, "dr", 0, "ts", now));
        for (int index = 0; index < entities.size(); index++) {
            Element entity = entities.get(index);
            String name = attr(entity, "name");
            String path = index == 0 ? "" : childPath(model, main, entity);
            // NC65 IBillItem positions: HEAD = 0, BODY = 1, TAIL = 2.
            int position = index == 0 ? 0 : 1;
            rows.add(new Row("pub_billtemplet_t", "pk_billtemplet_t", key(prefix, "tab/" + name),
                    "pk_billtemplet", billId, "tabcode", name, "tabname", BmfCanvasDocument.label(entity),
                    "tabindex", index, "pos", position, "position", position, "pk_layout", "~",
                    "metadataclass", metadataPath(model, entity), "metadatapath", nullable(path), "dr", 0, "ts", now));
            int order = 0;
            for (Element field : model.items(entity)) {
                String fieldName = attr(field, "name");
                if (fieldName.isBlank() || attr(field, "fieldName").isBlank()) continue;
                order++;
                rows.add(new Row("pub_billtemplet_b", "pk_billtemplet_b", key(prefix, "field/" + name + "/" + fieldName),
                        "pk_billtemplet", billId, "itemkey", fieldName, "table_code", name,
                        "table_name", BmfCanvasDocument.label(entity), "pos", position, "itemtype", 0,
                        "defaultshowname", BmfCanvasDocument.label(field), "metadatapath", path + fieldName,
                        "metadataproperty", metadataPath(model, entity) + "." + fieldName,
                        "datatype", billDataType(field), "cardflag", 1, "listflag", 1, "showflag", 1,
                        "listshowflag", "Y", "showorder", order, "listshoworder", order,
                        "editflag", editSources.editable(name, fieldName) ? 1 : 0,
                        "pk_corp", "@@@@", "width", 120, "dr", 0, "ts", now));
            }
        }
        rows.add(templateBase(prefix, request, billId, "bt", 0, now));
        rows.add(new Row("pub_query_templet", "id", queryId, "model_code", request.options.value("queryCode", request.code),
                "model_name", request.options.value("queryName", request.name),
                "node_code", request.code, "metaclass", componentId, "pk_corp", "@@@@", "pk_org", "~",
                "parentid", "~", "devorg", "~", "dr", 0, "ts", now));
        Element primaryKey = model.items(main).stream()
                .filter(field -> attr(main, "keyAttributeId").equals(attr(field, "id"))).findFirst().orElseThrow();
        rows.add(new Row("pub_query_condition", "id", key(prefix, "condition/primary-key"), "pk_templet", queryId,
                "field_code", attr(primaryKey, "name"), "field_name", BmfCanvasDocument.label(primaryKey),
                "data_type", 0, "disp_sequence", 1, "disp_type", 1, "if_used", "Y", "if_default", "Y",
                "if_datapower", "N", "if_must", "Y", "iscondition", "Y", "opera_code", "=", "opera_name", "等于@",
                "return_type", 2, "pk_corp", "@@@@", "dr", 0, "ts", now));
        String date = request.options.value("billDate", "");
        if (!date.isEmpty() && !date.equals(attr(primaryKey, "name"))) {
            rows.add(new Row("pub_query_condition", "id", key(prefix, "condition/bill-date"), "pk_templet", queryId,
                    "field_code", date, "field_name", "单据日期", "data_type", 3, "disp_sequence", 2, "disp_type", 1,
                    "if_used", "Y", "if_default", "Y", "if_datapower", "N", "if_must", "N", "iscondition", "Y",
                    "opera_code", "=", "opera_name", "等于@", "return_type", 2, "pk_corp", "@@@@", "dr", 0, "ts", now));
        }
        rows.add(templateBase(prefix, request, queryId, "qt", 1, now));
        addOptionalRegistrations(rows, request, main, primaryKey, componentId, prefix, now);
        // 官方「多语资源设置」注册：功能/菜单名按语种写 sm_res_register + sm_res_item。
        // 必须在 register.sql / delete.sql 由 rows 生成之前并入，才能进入发布与清理脚本。
        rows.addAll(BmfSwingI18nWriter.i18nRows(request));
        assignNaturalWhere(rows, request, dialect);

        Map<String, String> files = BmfSwingNodeSources.generate(model, entities, request, billId, queryId, editSources);
        String script = CodeTemplates.render("bmf/generate_nc6/sql/publish.sql", Map.of("statements",
                rows.stream().map(row -> row.script(dialect)).collect(Collectors.toList())));
        files.put(scriptPath(request, "register.sql"), script);
        List<Map<String, String>> deleteTargets = new ArrayList<>();
        // 与 NCC 一样按表去重：同一张表的字段/按钮/语言项共用一条按父级下钻的删除条件。
        // 逆序遍历保证子表（字段→区域→模板→功能注册）优先删除。
        Set<String> seen = new LinkedHashSet<>();
        for (int index = rows.size() - 1; index >= 0; index--) {
            Row row = rows.get(index);
            if (seen.add(row.table)) deleteTargets.add(row.deleteTarget(dialect));
        }
        files.put(scriptPath(request, "delete.sql"), CodeTemplates.render("bmf/generate_nc6/sql/delete.sql",
                Map.of("code", request.code, "targets", deleteTargets)));
        return new BmfSwingNodePlan(request, files, rows, componentId, dialect);
    }

    public static String scriptPath(Request request, String filename) {
        return "script/" + request.code + "/" + filename;
    }

    public static String configPath(Request request) {
        return request.options.value("clientPackage", request.basePackage + ".client").replace('.', '/') + "/node-config.xml";
    }

    private static Row templateBase(String prefix, Request request, String templateId, String nodeKey,
                                    int style, String time) {
        return new Row("pub_systemplate_base", "pk_systemplate", key(prefix, "base/" + nodeKey),
                "funnode", request.code, "moduleid", request.moduleCode, "templateid", templateId,
                "nodekey", nodeKey, "tempstyle", style, "layer", -1, "devorg", "~", "pk_country", "~",
                "pk_industry", "~", "dr", 0, "ts", time);
    }

    private static void addOptionalRegistrations(List<Row> rows, Request request, Element main, Element primaryKey,
                                                 String componentId, String prefix, String time) {
        var options = request.options;
        String billType = options.value("billType", "");
        String billName = options.value("billName", request.name);
        String rule = options.value("billNumberRule", "");
        if (options.has("billRegistration")) {
            String id = key(prefix, "bill-type");
            rows.add(new Row("bd_billtype", "pk_billtypeid", id, "pk_billtypecode", billType,
                    "billtypename", billName, "nodecode", request.code, "component",
                    options.value("businessComponent", attr(main, "name")), "systemcode", request.moduleCode,
                    "isapprovebill", options.has("workflow") ? "Y" : "N", "isbizflowbill", "N",
                    "istransaction", "N", "isroot", "N", "pk_group", "~",
                    "pk_org", "GLOBLE00000000000000", "ncbrcode", rule.isEmpty() ? "~" : rule, "dr", 0, "ts", time));
            String resource = key(prefix, "permission-resource");
            rows.add(new Row("sm_permission_res", "pk_permission_res", resource, "ownmodule", request.moduleCode,
                    "resourcecode", billType, "resourcename", billName, "parentid", "~", "mdid", attr(main, "id"),
                    "maintablename", attr(main, "tableName"), "keycolumnname", attr(primaryKey, "fieldName"),
                    "isabstract", "N", "isenablespecialperm", "N", "issptapproverperm", "N", "dr", 0, "ts", time));
            rows.add(new Row("sm_rule_type", "pk_rule_type", key(prefix, "permission-rule"),
                    "ownmodule", request.moduleCode, "ownresource", resource, "typecode", "md_rule_type",
                    "typename", "元数据规则类型", "ismetadatatype", "Y",
                    "ruleeditorclass", "nc.uap.rbac.core.rule.impl.MetaDataRuleEditor",
                    "rulefactoryclass", "nc.uap.rbac.core.rule.impl.MetaDataRuleFactory", "dr", 0, "ts", time));
            if (options.has("workflow")) {
                for (String action : BmfSwingWorkflow.ACTIONS) {
                    rows.add(new Row("pub_billaction", "pk_billaction", key(prefix, "bill-action/" + action),
                            "pk_billtypeid", id, "pk_billtype", billType, "actiontype", action, "actionstyle", "0",
                            "constrictflag", "N", "controlflag", "Y", "finishflag", "Y", "dr", 0, "ts", time));
                    rows.add(new Row("pub_busiclass", "pk_busiclass", key(prefix, "business-class/" + action),
                            "actiontype", action, "classname", BmfSwingWorkflow.className(billType, action),
                            "isbefore", "N", "pk_billtype", billType, "pk_billtypeid", id, "pk_businesstype", "~",
                            "dr", 0, "ts", time));
                }
            }
        }
        if (!rule.isEmpty()) {
            rows.add(new Row("pub_bcr_nbcr", "pk_nbcr", key(prefix, "number-rule"), "code", rule,
                    "name", billName, "metaid", attr(main, "id"), "comp", request.module, "codelenth", rule.length() + 8,
                    "dr", 0, "ts", time));
            String ruleBase = key(prefix, "number-rule-base");
            rows.add(new Row("pub_bcr_rulebase", "pk_billcodebase", ruleBase,
                    "rulecode", rule, "rulename", billName, "nbcrcode", rule, "codemode", "after",
                    "codescope", "g", "format", "yyyyMMdd", "isdefault", "Y", "isused", "Y",
                    "pk_group", "GLOBLE00000000000000", "dr", 0, "ts", time));
            rows.add(new Row("pub_bcr_elem", "pk_billcodeelem", key(prefix, "number-rule-prefix"),
                    "pk_billcodebase", ruleBase, "pk_billcodeentity", "~", "fillstyle", 0, "isrefer", "0",
                    "elemtype", "0", "elemvalue", rule, "elemlenth", rule.length(), "eorder", 0, "dr", 0, "ts", time));
            rows.add(new Row("pub_bcr_elem", "pk_billcodeelem", key(prefix, "number-rule-series"),
                    "pk_billcodebase", ruleBase, "pk_billcodeentity", "~", "fillstyle", 0, "isrefer", "0",
                    "elemtype", "3", "elemvalue", "nc.pub.billcode.BillCodePureDigitalSNGenerator",
                    "elemlenth", 8, "eorder", 1, "dr", 0, "ts", time));
        }
        if (options.has("print")) {
            String id = key(prefix, "print-template");
            rows.add(new Row("pub_print_template", "ctemplateid", id, "vnodecode", request.code,
                    "vtemplatecode", options.value("printCode", request.code),
                    "vtemplatename", options.value("printName", request.name), "mdclass", componentId,
                    "pk_corp", "@@@@", "pk_org", "~", "devorg", "~", "bdirector", "Y",
                    "ipagewidth", 596, "ipageheight", 842, "ileftmargin", 20, "irightmargin", 20,
                    "itopmargin", 20, "ibotmargin", 20, "ifontsize", 9, "iscale", 100, "itype", 1,
                    "layer", -1, "vfontname", "SimSun", "dr", 0, "ts", time));
            rows.add(templateBase(prefix, request, id, "ot", 2, time));
        }
    }

    private static int billDataType(Element field) {
        if ("REF".equalsIgnoreCase(attr(field, "dataTypeStyle"))) return 5;
        var type = com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum.ofType(attr(field, "dataType"));
        if (type == null) return 0;
        switch (type.getTypeName()) {
            case "Integer": return 1;
            case "UFDouble":
            case "BigDecimal": return 2;
            case "UFDate":
            case "UFDate_begin":
            case "UFDate_end": return 3;
            case "UFBoolean": return 4;
            case "UFTime": return 8;
            case "UFDateTime": return 15;
            case "UFMoney": return 18;
            case "UFLiteralDate": return 20;
            default: return 0;
        }
    }

    private static String childPath(BmfCanvasDocument model, Element main, Element child) {
        String childId = attr(child, "id");
        return model.items(main).stream().filter(field -> childId.equals(attr(field, "dataType")))
                .map(field -> attr(field, "name")).filter(name -> !name.isBlank()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("组合关系没有对应的主实体子表字段 · "
                        + BmfCanvasDocument.label(child))) + ".";
    }

    private static String metadataPath(BmfCanvasDocument model, Element entity) {
        String namespace = attr(model.root(), "namespace");
        return (namespace.isBlank() ? "" : namespace + ".") + attr(entity, "name");
    }

    private static String identifier(String value, String label) {
        if (!value.matches("[A-Za-z0-9_]{1,30}")) {
            throw new IllegalArgumentException(label + "应为 1 至 30 位字母、数字或下划线");
        }
        return value;
    }

    private static String required(String value, String label) {
        if (value.isBlank()) throw new IllegalArgumentException(label + "不能为空");
        return value;
    }

    private static String nullable(String value) {
        return value.isEmpty() ? null : value;
    }

    /**
     * 为每一行生成「业务编码 → 库内真实主键」的删除定位条件。
     *
     * <p>锚点是唯一功能编码 sm_funcregister.funcode；单据类型用
     * pk_billtypecode + istransaction='N'；其余表按父子关联逐层下钻。
     * 这样官方 HOME / 旧插件发布的行（主键不是本地 TS05 OID）也能被清理。</p>
     */
    private static void assignNaturalWhere(List<Row> rows, Request request, BmfDdlDialect dialect) {
        String funcode = literal(request.code, dialect);
        String module = literal(request.moduleCode, dialect);
        String transactionFlag = literal("N", null);
        String billType = literal(value(rows, "bd_billtype", "pk_billtypecode",
                request.options.value("billType", request.code + "bt")), dialect);
        String queryCode = literal(value(rows, "pub_query_templet", "model_code",
                request.options.value("queryCode", request.code)), dialect);
        String ruleCode = value(rows, "pub_bcr_nbcr", "code", "");
        String rule = literal(ruleCode, dialect);
        String ruleName = literal(value(rows, "pub_bcr_nbcr", "name", request.name), dialect);

        String functionPk = "SELECT cfunid FROM sm_funcregister WHERE funcode = " + funcode;
        String billTypePk = "SELECT pk_billtypeid FROM bd_billtype WHERE pk_billtypecode = " + billType
                + " AND COALESCE(istransaction, 'N') = " + transactionFlag;
        String billTempletPk = "SELECT pk_billtemplet FROM pub_billtemplet WHERE nodecode = " + funcode
                + " AND pk_billtypecode = " + billType;
        String queryTempletPk = "SELECT id FROM pub_query_templet WHERE model_code = " + queryCode
                + " AND node_code = " + funcode;
        String permissionPk = "SELECT pk_permission_res FROM sm_permission_res WHERE resourcecode = " + billType;
        String numberRulePk = "SELECT pk_nbcr FROM pub_bcr_nbcr WHERE code = " + rule;
        String numberBasePk = "SELECT pk_billcodebase FROM pub_bcr_rulebase WHERE rulecode = " + rule;
        String resIds = inValues(rows, "sm_res_register", "resid", dialect);
        String resRegister = "resmodule = " + module + " AND resid IN (" + resIds + ")";

        for (Row row : rows) {
            switch (row.table) {
                case "sm_funcregister":
                    row.naturalWhere = "funcode = " + funcode;
                    break;
                case "sm_menuitemreg":
                    row.naturalWhere = "menuitemcode = " + literal(column(row, "menuitemcode"), dialect)
                            + " AND pk_menu = " + literal(column(row, "pk_menu"), dialect);
                    break;
                case "sm_butnregister":
                    row.naturalWhere = "btncode IN (" + inValues(rows, row.table, "btncode", dialect)
                            + ") AND parent_id IN (" + functionPk + ")";
                    break;
                case "sm_paramregister":
                    row.naturalWhere = "paramname IN (" + inValues(rows, row.table, "paramname", dialect)
                            + ") AND parentid IN (" + functionPk + ")";
                    break;
                case "pub_billtemplet":
                    row.naturalWhere = "nodecode = " + funcode + " AND pk_billtypecode = " + billType
                            + " AND modulecode = " + module;
                    break;
                case "pub_billtemplet_t":
                case "pub_billtemplet_b":
                    row.naturalWhere = "pk_billtemplet IN (" + billTempletPk + ")";
                    break;
                case "pub_query_templet":
                    row.naturalWhere = "model_code = " + queryCode + " AND node_code = " + funcode;
                    break;
                case "pub_query_condition":
                    row.naturalWhere = "pk_templet IN (" + queryTempletPk + ")";
                    break;
                case "pub_systemplate_base":
                    row.naturalWhere = "funnode = " + funcode + " AND moduleid = " + module;
                    break;
                case "bd_billtype":
                    row.naturalWhere = "pk_billtypecode = " + billType
                            + " AND COALESCE(istransaction, 'N') = " + transactionFlag;
                    break;
                case "sm_permission_res":
                    row.naturalWhere = "resourcecode = " + billType + " AND ownmodule = " + module;
                    break;
                case "sm_rule_type":
                    row.naturalWhere = "typecode = " + literal(column(row, "typecode"), dialect)
                            + " AND ownresource IN (" + permissionPk + ")";
                    break;
                case "pub_billaction":
                case "pub_busiclass":
                    row.naturalWhere = "pk_billtypeid IN (" + billTypePk + ")";
                    break;
                case "pub_bcr_nbcr":
                    row.naturalWhere = "code = " + rule + " AND name = " + ruleName;
                    break;
                case "pub_bcr_rulebase":
                    row.naturalWhere = "rulecode = " + rule + " AND pk_nbcr IN (" + numberRulePk + ")";
                    break;
                case "pub_bcr_elem":
                    row.naturalWhere = "pk_billcodebase IN (" + numberBasePk + ")";
                    break;
                case "pub_print_template":
                    row.naturalWhere = "vnodecode = " + funcode + " AND vtemplatecode = "
                            + literal(column(row, "vtemplatecode"), dialect);
                    break;
                case BmfSwingI18nWriter.RES_REGISTER_TABLE:
                    row.naturalWhere = resRegister;
                    break;
                case BmfSwingI18nWriter.RES_ITEM_TABLE:
                    row.naturalWhere = "pk_resregister IN (SELECT pk_resregister FROM sm_res_register WHERE "
                            + resRegister + ")";
                    break;
                default:
                    break;
            }
        }
    }

    private static Object column(Row row, String name) {
        return row.columns.get(name);
    }

    private static String value(List<Row> rows, String table, String column, String fallback) {
        for (Row row : rows) {
            if (!table.equals(row.table)) continue;
            Object value = row.columns.get(column);
            if (value != null) return value.toString();
        }
        return fallback;
    }

    private static String inValues(List<Row> rows, String table, String column, BmfDdlDialect dialect) {
        String values = rows.stream().filter(row -> table.equals(row.table))
                .map(row -> row.columns.get(column)).filter(value -> value != null)
                .map(value -> literal(value, dialect)).distinct().collect(Collectors.joining(", "));
        return values.isEmpty() ? "NULL" : values;
    }

    public static String key(String node, String resource) {
        // 官方 OidGenerator.nextOid(dataSource, groupNumber) 的 20 位主键格式。
        return com.air.nc5dev.util.NcOidUtil.stableOid(node + "/" + resource);
    }

    private static String literal(Object value, BmfDdlDialect dialect) {
        if (value == null) return "NULL";
        if (value instanceof Number) return value.toString();
        String text = value.toString();
        return dialect == null ? "'" + text.replace("'", "''") + "'" : dialect.databaseDialect().textLiteral(text);
    }
}

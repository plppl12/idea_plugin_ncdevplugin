package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.publish.generate_ncc_mobile.BmfLcdpMobileFullSources;
import com.air.nc5dev.editor.bmf.publish.generate_ncc_pc.BmfLcdpBillActions;
import com.air.nc5dev.editor.bmf.publish.generate_ncc_pc.BmfLcdpDesktopStdSources;
import com.air.nc5dev.editor.bmf.publish.generate_ncc_pc.BmfLcdpPcPages;
import com.air.nc5dev.editor.bmf.publish.generate_ncc_ref.BmfLcdpReferenceExtras;

import com.alibaba.fastjson.JSON;

import java.util.Map;

import javax.lang.model.SourceVersion;
import java.util.stream.Collectors;

public final class BmfLcdpSources {
    private BmfLcdpSources() {
    }

    public static void bill(BmfLcdpPlan plan) {
        var settings = plan.settings;
        boolean list = settings.layout() == BmfLcdpPlan.Layout.GRID || settings.layout() == BmfLcdpPlan.Layout.TREE_GRID;
        if (settings.kind() == BmfLcdpPlan.Kind.DESKTOP) {
            BmfLcdpPcPages.generate(plan);
            // 官方 codefactory/common 标准类骨架与前端多语 lang.json，1:1 对齐官方模板清单。
            BmfLcdpDesktopStdSources.generate(plan);
        }
        if (settings.kind() == BmfLcdpPlan.Kind.MOBILE) {
            // 官方 mobile 结构：list+card UI 片段、客户端标准 Action、CoreService 系列。
            BmfLcdpMobileFullSources.generate(plan);
        }
        boolean mobileKind = settings.kind() == BmfLcdpPlan.Kind.MOBILE;
        if (settings.front() && !mobileKind) {
            // 移动端 UI 片段（含 card/index.js）已由 BmfLcdpMobileFullSources.generate 生成，
            // 这里不能再写同路径，否则旧的 mobilePage 会覆盖官方结构的 card/index.js。
            String root = frontRoot(plan);
            plan.files.put(root + "afterEdit.js", afterEdit(plan));
            plan.extensions.put(root + "afterEditRules.js", localRules(plan));
        }
        if (!settings.billType().isBlank()) {
            BmfLcdpBillActions.generate(plan);
        }
        if (settings.java()) {
            // 官方 common/java/upm/upm.ftl：服务端服务接口必须通过 UPM 注册，
            // 否则客户端 NCLocator/Caller 无法 lookup 到实现类。
            generateUpm(plan);
            if (plan.legacyRuntime && (settings.kind() == BmfLcdpPlan.Kind.DESKTOP || !settings.billType().isBlank())) {
                javaFile(plan, "LegacyPageAction", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "LegacyPageAction.java"), false);
            }
            String dto = eventDto(plan);
            String dtoName = dto.substring(dto.lastIndexOf('.') + 1);
            if (list) {
                action(plan, "ListAfterEditAction");
            } else {
                action(plan, "HeadAfterEditAction");
                if (!plan.bodies.isEmpty()) {
                    action(plan, "BodyAfterEditAction");
                }
            }
            javaFile(plan, "AfterEditSupport", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "AfterEditSupport.java", Map.of("dtoClass", dto, "dtoName", dtoName)), false);
            javaFile(plan, "AfterEditRules", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "AfterEditRules.java", Map.of("dtoClass", dto, "dtoName", dtoName)), true);
        }
    }

    private static String eventDto(BmfLcdpPlan plan) {
        String vo = plan.head.voClass();
        if (!SourceVersion.isName(vo) || !vo.contains(".")) {
            throw new IllegalArgumentException("主实体 VO 需要配置带包名的 Java 类名：" + vo);
        }
        int separator = vo.lastIndexOf('.');
        String pkg = vo.substring(0, separator) + ".dto";
        String simple = vo.substring(separator + 1);
        String name = (simple.length() > 2 && simple.endsWith("VO")
                ? simple.substring(0, simple.length() - 2) : simple) + "EventDTO";
        plan.files.put("src/public/" + pkg.replace('.', '/') + "/" + name + ".java", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "EventDTO.java", Map.of("packageName", pkg, "dtoName", name)));
        return pkg + "." + name;
    }

    private static String afterEdit(BmfLcdpPlan plan) {
        return BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "afterEdit.js", Map.of(
                "pageCode", JSON.toJSONString(pageCode(plan)), "headArea", JSON.toJSONString(plan.head.area()),
                "firstBody", JSON.toJSONString(plan.bodies.isEmpty() ? null : plan.bodies.get(0).area()),
                "actionUrl", JSON.toJSONString("/nccloud/" + actionGroup(plan).replace('.', '/') + "/")));
    }

    private static String mobilePage(BmfLcdpPlan plan) {
        return BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "mobile.js", Map.of("headArea", JSON.toJSONString(plan.head.area()),
                "bodyAreas", JSON.toJSONString(plan.bodies.stream().map(BmfLcdpPlan.Entity::area).collect(Collectors.toList())),
                "actionUrl", JSON.toJSONString("/nccloud/" + actionGroup(plan).replace('.', '/') + "/"),
                "pageCode", JSON.toJSONString(pageCode(plan))));
    }

    private static String localRules(BmfLcdpPlan plan) {
        return BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "afterEditRules.js");
    }

    private static void action(BmfLcdpPlan plan, String type) {
        String kind = type.substring(0, 4).toLowerCase(java.util.Locale.ROOT);
        javaFile(plan, type, BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "AfterEditAction.java", Map.of("actionClass", type, "editKind", kind)), false);
        register(plan, type);
    }

    public static void reference(BmfLcdpPlan plan) {
        var settings = plan.settings;
        boolean tree = settings.layout() == BmfLcdpPlan.Layout.TREE_CARD;
        boolean treeGrid = settings.layout() == BmfLcdpPlan.Layout.TREE_GRID;
        String code = plan.head.column(settings.codeField());
        String name = plan.head.column(settings.nameField());
        String pk = BmfLcdpPlan.identifier(plan.head.primaryKey());
        String table = BmfLcdpPlan.identifier(plan.head.table());
        String parent = tree || treeGrid ? plan.head.column(settings.parentField()) : "";
        if (settings.java()) {
            if (treeGrid) {
                // 官方 TREEGRID 生成左树+右表两个独立 Action（TreeGridRefTreeAction / TreeGridRefGridAction），
                // 由 BmfLcdpReferenceExtras 按官方 RefCodeGenerator.generateActionCode() 生成；
                // 跳过旧的 TreeRefAction/GridRefAction，避免类名与官方不符且重复注册。
                BmfLcdpReferenceExtras.generateTreeGridActions(plan);
            } else if (tree) {
                refAction(plan, true, table, pk, code, name, parent);
            } else {
                refAction(plan, false, table, pk, code, name, parent);
            }
        }
        // 官方 RefCodeGenerator 固定产出：参照多语 JSON + 独立 bd_refinfo SQL 脚本。
        BmfLcdpReferenceExtras.generateLang(plan);
        plan.files.put(BmfLcdpReferenceExtras.standaloneSqlPath(plan),
                BmfLcdpReferenceExtras.standaloneSql(plan));
        if (settings.front()) {
            String endpoint = "/nccloud/" + actionGroup(plan).replace('.', '/') + "/";
            String refType = tree ? "tree" : (treeGrid ? "gridTree" : "grid");
            // 树表型对齐官方 TreeGridRef.ftl：前端 URL 指向 TreeGridRefTreeAction / TreeGridRefGridAction，
            // 与后端 BmfLcdpReferenceExtras.generateTreeGridActions 生成的双 Action 一致。
            String prefix = Character.toUpperCase(plan.head.area().charAt(0)) + plan.head.area().substring(1).toLowerCase(java.util.Locale.ROOT);
            String gridAction = treeGrid ? prefix + "TreeGridRefGridAction" : "GridRefAction";
            String treeAction = treeGrid ? prefix + "TreeGridRefTreeAction" : "TreeRefAction";
            plan.files.put(frontRoot(plan) + "index.js", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "reference.js", Map.of(
                    "refType", refType, "grid", !tree, "tree", tree || treeGrid, "endpoint", endpoint,
                    "gridAction", gridAction, "treeAction", treeAction,
                    "codeColumn", JSON.toJSONString(code), "nameColumn", JSON.toJSONString(name))));
        }
    }

    private static void refAction(BmfLcdpPlan plan, boolean tree, String table, String pk, String code, String name,
                                  String parent) {
        String type = tree ? "TreeRefAction" : "GridRefAction";
        String meta = tree ? "TreeRefMeta" : "RefMeta";
        javaFile(plan, type, BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "RefAction.java", Map.of(
                "metaClass", meta, "actionClass", type, "table", table, "primaryKey", pk, "codeColumn", code,
                "nameColumn", name, "tree", tree, "parentColumn", parent)), false);
        register(plan, type);
    }

    /** 主实体名转 Java 类名前缀：去掉非法字符，首字母大写；数字开头时统一补 C。 */
    public static String servicePrefix(BmfLcdpPlan plan) {
        String raw = plan.head.area();
        String cleaned = raw == null ? "" : raw.replaceAll("[^A-Za-z0-9_$]", "");
        if (cleaned.isEmpty()) {
            String vo = plan.head.voClass();
            cleaned = vo.substring(vo.lastIndexOf('.') + 1).replaceAll("[^A-Za-z0-9_$]", "");
        }
        if (cleaned.isEmpty()) {
            cleaned = "Entity";
        }
        if (Character.isDigit(cleaned.charAt(0))) {
            cleaned = "C" + cleaned;
        }
        return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
    }

    public static String coreServiceInterface(BmfLcdpPlan plan) {
        return "I" + servicePrefix(plan) + "CoreService";
    }

    public static String coreServiceImpl(BmfLcdpPlan plan) {
        return servicePrefix(plan) + "CoreServiceImpl";
    }

    /** 官方 AbstractServiceProvider#genPackageName()：服务端实现类固定落在 nc.impl.模块.组件.主实体。 */
    public static String serviceImplPackage(BmfLcdpPlan plan) {
        String module = lowerAscii(plan.settings.module(), "nccloud");
        String component = lowerAscii(plan.componentName, plan.settings.code());
        String entity = lowerAscii(plan.head.area(), "head");
        return "nc.impl." + module + "." + component + "." + entity;
    }

    public static String coreServiceImplementationFqn(BmfLcdpPlan plan) {
        return serviceImplPackage(plan) + "." + coreServiceImpl(plan);
    }

    public static String importServiceClass(BmfLcdpPlan plan) {
        return servicePrefix(plan) + "ImportService";
    }

    public static String translatorServiceClass(BmfLcdpPlan plan) {
        return servicePrefix(plan) + "TranslatorService";
    }

    public static String exportServiceClass(BmfLcdpPlan plan) {
        return servicePrefix(plan) + "ExportService";
    }

    private static void generateUpm(BmfLcdpPlan plan) {
        String component = lowerAscii(plan.componentName, plan.settings.code());
        String entity = lowerAscii(plan.head.area(), "head");
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"gb2312\"?>\n");
        xml.append("<module name=\"").append(plan.settings.module()).append("\">\n");
        xml.append("\t<public>\n");
        xml.append("\t\t<component priority=\"0\" singleton=\"true\" remote=\"true\" tx=\"CMT\" supportAlias=\"true\">\n");
        xml.append("\t\t\t<interface>").append(plan.settings.javaPackage()).append('.')
                .append(coreServiceInterface(plan)).append("</interface>\n");
        xml.append("\t\t\t<implementation>").append(coreServiceImplementationFqn(plan)).append("</implementation>\n");
        xml.append("\t\t</component>\n");
        xml.append("\t</public>\n");
        xml.append("</module>\n");
        plan.files.put("META-INF/" + component + "_" + entity + ".upm", xml.toString());
    }

    private static String lowerAscii(String value, String fallback) {
        String cleaned = value == null ? "" : value.replaceAll("[^A-Za-z0-9_]", "");
        if (cleaned.isEmpty()) {
            cleaned = fallback == null ? "" : fallback.replaceAll("[^A-Za-z0-9_]", "");
        }
        return cleaned.isEmpty() ? "app" : cleaned.toLowerCase(java.util.Locale.ROOT);
    }

    public static void javaFile(BmfLcdpPlan plan, String type, String source, boolean extension) {
        String pkg = plan.settings.javaPackage();
        var target = extension ? plan.extensions : plan.files;
        target.put("src/client/" + pkg.replace('.', '/') + "/" + type + ".java",
                BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "java-file.java", Map.of("packageName", pkg, "source", source)));
    }

    public static void privateJavaFile(BmfLcdpPlan plan, String type, String source) {
        String pkg = serviceImplPackage(plan);
        plan.files.put("src/private/" + pkg.replace('.', '/') + "/" + type + ".java",
                BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "java-file.java",
                        Map.of("packageName", pkg, "source", source)));
    }

    public static void publicJavaFile(BmfLcdpPlan plan, String type, String source) {
        String pkg = plan.settings.javaPackage();
        plan.files.put("src/public/" + pkg.replace('.', '/') + "/" + type + ".java",
                BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "java-file.java", Map.of("packageName", pkg, "source", source)));
    }

    public static void register(BmfLcdpPlan plan, String type) {
        String group = actionGroup(plan);
        String prefix = "src/client/yyconfig/modules/" + plan.settings.module() + "/" + plan.settings.code();
        String name = group + "." + type;
        plan.files.put(prefix + "/config/action/" + type + ".xml", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "action.xml", Map.of(
                "actionName", name, "packageName", plan.settings.javaPackage(), "actionClass", type)));
        plan.files.put(prefix + "/config/authorize/" + type + ".xml", BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "authorize.xml", Map.of("appCode", plan.settings.code(), "actionName", name)));
    }

    public static String pageCode(BmfLcdpPlan plan) {
        return plan.settings.code() + "_main";
    }

    public static String frontRoot(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String folder;
        switch (settings.kind()) {
            case DESKTOP:
                folder = "main";
                break;
            case REFERENCE:
                folder = "refer";
                break;
            case MOBILE:
                folder = "card";
                break;
            default:
                throw new IllegalArgumentException("未知代码定制类型：" + settings.kind());
        }
        String module = settings.kind() == BmfLcdpPlan.Kind.MOBILE ? "mobile_" + settings.module() : settings.module();
        return "hotwebs/src/" + module + "/" + plan.componentName + "/" + settings.code() + "/" + folder + "/";
    }

    public static String actionGroup(BmfLcdpPlan plan) {
        return plan.settings.module() + "." + plan.settings.code();
    }
}

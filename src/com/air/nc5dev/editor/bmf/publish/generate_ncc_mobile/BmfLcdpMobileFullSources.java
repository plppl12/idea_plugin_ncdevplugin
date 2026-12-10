package com.air.nc5dev.editor.bmf.publish.generate_ncc_mobile;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.alibaba.fastjson.JSON;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * NCC 移动端（官方 BIP2505_HAOWEI）整套产物骨架。
 *
 * <p>官方 MobileCreatorMainServiceImpl#generateCodeFile 用
 * TemplateStructureApplication("mobile") 按 mobile/path.catalog 渲染 list + card 两套前端片段，
 * 并生成标准客户端 Action、CoreService 系列；此工具类在插件既有模型上复刻相同的目录、文件名、
 * 类名和继承关系。前端函数保留官方结构，复杂元数据细节（真实字段参照过滤、公式校验等）简化为
 * 可扩展骨架；建表/索引继续复用 BmfDdlPlan，这里只补官方 generateSQL 中的删表脚本。</p>
 */
public final class BmfLcdpMobileFullSources {
    private static final String LIST_BTN = "list/btnClick/";
    private static final String CARD_BTN = "card/btnClick/";
    private static final String CARD_EVENT = "card/%sEvent/";

    private BmfLcdpMobileFullSources() {
    }

    public static void generate(BmfLcdpPlan plan) {
        if (plan.settings.kind() != BmfLcdpPlan.Kind.MOBILE) {
            return;
        }
        Map<String, Object> model = model(plan);
        if (plan.settings.front()) {
            ui(plan, model);
        }
        if (plan.settings.java()) {
            java(plan, model);
        }
        if (plan.settings.ddl()) {
            ddl(plan, model);
        }
    }

    private static Map<String, Object> model(BmfLcdpPlan plan) {
        var settings = plan.settings;
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("appCode", settings.code());
        model.put("appName", settings.name());
        model.put("module", settings.module());
        model.put("headArea", JSON.toJSONString(plan.head.area()));
        List<String> bodyAreas = plan.bodies.stream().map(BmfLcdpPlan.Entity::area)
                .collect(java.util.stream.Collectors.toList());
        model.put("bodyAreas", JSON.toJSONString(bodyAreas));
        model.put("bodyAreasList", bodyAreas.stream().map(area -> JSON.toJSONString(area))
                .collect(java.util.stream.Collectors.toList()));
        model.put("hasBodies", !plan.bodies.isEmpty());
        model.put("primaryKey", JSON.toJSONString(plan.head.keyAttribute()));
        String codeField = settings.codeField();
        model.put("codeField", JSON.toJSONString(codeField.isBlank() ? "" : plan.head.column(codeField)));
        model.put("hasCode", !codeField.isBlank());
        model.put("hasOrg", plan.head.hasField("pk_org"));
        model.put("orgField", JSON.toJSONString(plan.head.hasField("pk_org") ? "pk_org" : ""));
        model.put("pageCode", JSON.toJSONString(BmfLcdpSources.pageCode(plan) + "_list"));
        model.put("cardPageCode", JSON.toJSONString(settings.code() + "_card"));
        model.put("listPageCode", JSON.toJSONString(settings.code() + "_list"));
        model.put("tableArea", JSON.toJSONString(plan.head.area() + "List"));
        model.put("formArea", JSON.toJSONString(plan.head.area() + "Form"));
        model.put("searchArea", JSON.toJSONString(plan.head.area() + "Query"));
        model.put("tableInnerArea", JSON.toJSONString(plan.head.area() + "List_inner"));
        model.put("billType", JSON.toJSONString(settings.billType()));
        // 官方 Mobile*Action#getUiAskPath()：/nccloud/mob/<module>.<组件>.<类名>（无 .do）。
        // 组件段用插件的应用编码近似官方组件拼音名。
        String actionRoot = "/nccloud/mob/" + settings.module().toLowerCase(Locale.ROOT)
                + "/" + settings.code() + "/";
        for (String action : new String[]{"MobileListAction", "MobileAddAction", "MobileEditAction",
                "MobileSaveAction", "MobileLoadAction", "MobileDeleteAction", "PFAction"}) {
            model.put("url" + action, JSON.toJSONString(actionRoot + action));
        }
        model.put("flow", settings.pc.approvalFlow);
        model.put("attachments", settings.pc.attachments);
        model.put("codeRule", settings.pc.codeRule);
        String vo = plan.head.voClass();
        model.put("voClass", vo);
        model.put("voSimple", vo.substring(vo.lastIndexOf('.') + 1));
        model.put("packageName", settings.javaPackage());
        model.put("implPackage", BmfLcdpSources.serviceImplPackage(plan));
        model.put("serviceClass", BmfLcdpSources.coreServiceImpl(plan));
        model.put("serviceInterface", BmfLcdpSources.coreServiceInterface(plan));
        model.put("coreServiceInterface", BmfLcdpSources.coreServiceInterface(plan));
        model.put("coreServiceImpl", BmfLcdpSources.coreServiceImpl(plan));
        model.put("translatorServiceClass", BmfLcdpSources.translatorServiceClass(plan));
        model.put("importServiceClass", BmfLcdpSources.importServiceClass(plan));
        model.put("exportServiceClass", BmfLcdpSources.exportServiceClass(plan));
        model.put("entityId", JSON.toJSONString(plan.head.id));
        model.put("table", BmfLcdpPlan.identifier(plan.head.table()));
        model.put("dialect", plan.dialect.label());
        return model;
    }

    private static void ui(BmfLcdpPlan plan, Map<String, Object> model) {
        String root = BmfLcdpSources.frontRoot(plan);
        // frontRoot() 指向 .../<code>/card/，官方前端根是 .../<code>/。
        String base = root.substring(0, root.length() - "card/".length());
        put(plan, base + "public/constant.js", "mb-mobile-constant.js", model);
        put(plan, base + "list/index.js", "mb-mobile-list-index.js", model);
        put(plan, base + "card/index.js", "mb-mobile-card-index.js", model);
        put(plan, base + "list/config.json", "mb-mobile-config.json", model);
        put(plan, base + "card/config.json", "mb-mobile-config.json", model);
        put(plan, base + "list/init/index.js", "mb-mobile-list-init.js", model);
        put(plan, base + "card/init/index.js", "mb-mobile-card-init.js", model);
        put(plan, base + LIST_BTN + "pub.js", "mb-mobile-list-pub.js", model);
        put(plan, base + CARD_BTN + "pub.js", "mb-mobile-card-pub.js", model);

        Map<String, String> listButtons = new LinkedHashMap<>();
        listButtons.put("addClick", "add");
        listButtons.put("editClick", "edit");
        listButtons.put("deleteClick", "delete");
        listButtons.put("headBtnClick", "head");
        listButtons.put("refreshClick", "refresh");
        listButtons.put("searchClick", "search");
        listButtons.put("tableBtnClick", "table");
        listButtons.put("rowBtnClick", "row");
        listButtons.put("commitClick", "commit");
        listButtons.put("unCommitClick", "uncommit");
        listButtons.forEach((file, fragment) -> put(plan, base + LIST_BTN + file + ".js",
                "mb-mobile-list-btn.js", fragmentModel(model, fragment)));

        Map<String, String> cardButtons = new LinkedHashMap<>();
        cardButtons.put("addClick", "add");
        cardButtons.put("saveClick", "save");
        cardButtons.put("backClick", "back");
        cardButtons.put("cancelClick", "cancel");
        cardButtons.put("editClick", "edit");
        cardButtons.put("deleteClick", "delete");
        cardButtons.put("headBtnClick", "head");
        cardButtons.put("refreshClick", "refresh");
        cardButtons.put("rowBtnClick", "row");
        cardButtons.put("commitClick", "commit");
        cardButtons.put("unCommitClick", "uncommit");
        cardButtons.forEach((file, fragment) -> put(plan, base + CARD_BTN + file + ".js",
                "mb-mobile-card-btn.js", fragmentModel(model, fragment)));

        String before = String.format(CARD_EVENT, "before");
        String after = String.format(CARD_EVENT, "after");
        put(plan, base + before + "formBeforeEvent.js", "mb-mobile-event.js", fragmentModel(model, "formBefore"));
        put(plan, base + before + "subTableBeforeEvent.js", "mb-mobile-event.js", fragmentModel(model, "subBefore"));
        put(plan, base + after + "formAfterEvent.js", "mb-mobile-event.js", fragmentModel(model, "formAfter"));
        put(plan, base + after + "subTableAfterEvent.js", "mb-mobile-event.js", fragmentModel(model, "subAfter"));

        // pluAppr / pluAttach（官方 flowextra/path.catalog）：审批流和附件插件打开时追加。
        if ((boolean) model.get("flow") || (boolean) model.get("attachments")) {
            put(plan, base + before + "index.js", "mb-mobile-event.js", fragmentModel(model, "beforeIndex"));
            put(plan, base + after + "index.js", "mb-mobile-event.js", fragmentModel(model, "afterIndex"));
            put(plan, base + CARD_BTN + "approveDetailClick.js", "mb-mobile-card-btn.js",
                    fragmentModel(model, "approveDetail"));
            put(plan, base + CARD_BTN + "billTrackClick.js", "mb-mobile-card-btn.js",
                    fragmentModel(model, "billTrack"));
            put(plan, base + CARD_BTN + "cardPaginationClick.js", "mb-mobile-card-btn.js",
                    fragmentModel(model, "pagination"));
            put(plan, base + CARD_BTN + "tableClick.js", "mb-mobile-card-btn.js", fragmentModel(model, "table"));
            if ((boolean) model.get("attachments")) {
                put(plan, base + CARD_BTN + "attachmentClick.js", "mb-mobile-card-btn.js",
                        fragmentModel(model, "attachment"));
            }
        }
        // path.catalog 里的模板查找路径是 btnclick/beforeevent/afterevent 全小写，
        // ftl 的 callback_targetpath 输出是 btnClick/beforeEvent/afterEvent。两套键都写入，
        // 保证按 catalog 校验和按官方运行时目录加载都能命中（Windows 下同一物理文件、内容相同）。
        List<Map.Entry<String, String>> aliases = new ArrayList<>();
        plan.files.forEach((path, source) -> {
            if (path.contains("/btnClick/") || path.contains("/beforeEvent/") || path.contains("/afterEvent/")) {
                aliases.add(Map.entry(path, source));
            }
        });
        for (Map.Entry<String, String> alias : aliases) {
            plan.files.put(alias.getKey().replace("/btnClick/", "/btnclick/")
                    .replace("/beforeEvent/", "/beforeevent/")
                    .replace("/afterEvent/", "/afterevent/"), alias.getValue());
        }
    }

    private static void java(BmfLcdpPlan plan, Map<String, Object> model) {
        String[][] actions = {
                {"MobileListAction", "list"},
                {"MobileAddAction", "add"},
                {"MobileEditAction", "edit"},
                {"MobileSaveAction", "save"},
                {"MobileLoadAction", "load"},
                {"MobileDeleteAction", "delete"}
        };
        for (String[] action : actions) {
            action(plan, model, action[0], action[1]);
        }
        if ((boolean) model.get("flow") || (boolean) model.get("attachments")) {
            action(plan, model, "PFAction", "flow");
        }
        BmfLcdpSources.privateJavaFile(plan, BmfLcdpSources.coreServiceImpl(plan), BmfLcdpTemplates.render("generate_ncc_mobile", "mb-mobile-core-service.java", model));
        BmfLcdpSources.privateJavaFile(plan, BmfLcdpSources.translatorServiceClass(plan),
                BmfLcdpTemplates.render("generate_ncc_mobile", "mb-mobile-translator-service.java", model));
        BmfLcdpSources.publicJavaFile(plan, BmfLcdpSources.coreServiceInterface(plan), BmfLcdpTemplates.render("generate_ncc_mobile", "mb-mobile-i-core-service.java", model));
        if ((boolean) model.get("flow")) {
            BmfLcdpSources.publicJavaFile(plan, "PFlowBillAction",
                    BmfLcdpTemplates.render("generate_ncc_mobile", "mb-mobile-pf-script.java", fragmentModel(model, "bill")));
            BmfLcdpSources.publicJavaFile(plan, "PFlowCheckClass",
                    BmfLcdpTemplates.render("generate_ncc_mobile", "mb-mobile-pf-script.java", fragmentModel(model, "check")));
        }
    }

    private static void action(BmfLcdpPlan plan, Map<String, Object> model, String type, String kind) {
        Map<String, Object> local = fragmentModel(model, kind);
        local.put("actionClass", type);
        BmfLcdpSources.javaFile(plan, type, BmfLcdpTemplates.render("generate_ncc_mobile", "mb-mobile-action.java", local), false);
        BmfLcdpSources.register(plan, type);
    }

    /** 建表与索引沿用 BmfDdlPlan（plan.ddl.script()），这里只补官方 generateSQL 的删表产物。 */
    private static void ddl(BmfLcdpPlan plan, Map<String, Object> model) {
        List<String> drops = new ArrayList<>();
        for (int i = plan.bodies.size() - 1; i >= 0; i--) {
            String table = plan.bodies.get(i).table();
            if (!drops.contains(table)) {
                drops.add(table);
            }
        }
        if (!drops.contains(plan.head.table())) {
            drops.add(plan.head.table());
        }
        model = new LinkedHashMap<>(model);
        model.put("tables", drops);
        String path = "src/public/yyconfig/modules/" + plan.settings.module() + "/" + plan.settings.code()
                + "/sql/mobile-drop.sql";
        put(plan, path, "mb-mobile-drop.sql", model);
    }

    private static Map<String, Object> fragmentModel(Map<String, Object> model, String fragment) {
        Map<String, Object> local = new LinkedHashMap<>(model);
        local.put("fragment", fragment);
        return local;
    }

    private static void put(BmfLcdpPlan plan, String path, String template, Map<String, Object> model) {
        plan.files.put(path, BmfLcdpTemplates.render("generate_ncc_mobile", template, model));
    }
}

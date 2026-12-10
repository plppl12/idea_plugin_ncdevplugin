package com.air.nc5dev.editor.bmf.publish.generate_ncc_pc;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.alibaba.fastjson.JSON;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class BmfLcdpPcPages {
    private BmfLcdpPcPages() {
    }

    public static String listArea(BmfLcdpPlan plan) {
        var layout = plan.settings.layout();
        return layout == BmfLcdpPlan.Layout.GRID || layout == BmfLcdpPlan.Layout.TREE_GRID
                ? plan.head.area() : plan.head.area() + "_list";
    }

    public static Map<String, String> buttons(BmfLcdpPlan.Settings settings) {
        Map<String, String> buttons = new LinkedHashMap<>();
        if (!settings.billType().isBlank()) {
            buttons.put("Add", "新增");
            buttons.put("Edit", "修改");
            buttons.put("Save", "保存");
            if (settings.layout() == BmfLcdpPlan.Layout.MASTER_DETAIL || settings.layout() == BmfLcdpPlan.Layout.TREE_CARD) {
                buttons.put("Commit", "提交");
                buttons.put("UnCommit", "收回");
                buttons.put("Approve", "审核");
                buttons.put("UnApprove", "弃审");
                if (settings.pc.approvalFlow) {
                    buttons.put("ApproveDetail", "审批详情");
                }
            }
        }
        if (settings.pc.attachments) {
            buttons.put("Attachment", "附件");
        }
        if (settings.pc.printing) {
            buttons.put("Print", "打印");
            buttons.put("Output", "输出");
        }
        if (settings.pc.archiveStatus) {
            buttons.put("Enable", "启用");
            buttons.put("Disable", "停用");
        }
        if (settings.pc.spreadsheet) {
            buttons.put("Import", "Excel 导入");
            buttons.put("Export", "Excel 导出");
        }
        if (settings.features.fetchBill) {
            buttons.put("FetchBill", "拉单");
        }
        if (settings.features.fiPlatform) {
            buttons.put("FIPlatform", "会计平台");
        }
        if (settings.features.sharedWorkflow) {
            buttons.put("SharedFlow", "共享审批");
        }
        return buttons;
    }

    public static void generate(BmfLcdpPlan plan) {
        var settings = plan.settings;
        var layout = settings.layout();
        boolean tree = layout == BmfLcdpPlan.Layout.TREE_CARD || layout == BmfLcdpPlan.Layout.TREE_GRID;
        boolean editable = layout == BmfLcdpPlan.Layout.GRID || layout == BmfLcdpPlan.Layout.TREE_GRID;
        if (settings.pc.listDetails && plan.bodies.isEmpty()) {
            throw new IllegalArgumentException("当前 BMF 没有子表，无法生成列表明细");
        }
        if (settings.pc.archiveStatus && !plan.head.hasField("enablestate")) {
            throw new IllegalArgumentException("档案启停用需要主实体的 enablestate 属性");
        }
        if (tree) {
            plan.head.column(settings.parentField());
            plan.head.column(settings.nameField());
        }
        String key = plan.head.keyAttribute();
        if (settings.front()) {
            Map<String, Object> model = new LinkedHashMap<>();
            model.put("pageCode", JSON.toJSONString(BmfLcdpSources.pageCode(plan)));
            model.put("headArea", JSON.toJSONString(plan.head.area()));
            model.put("bodyAreas", JSON.toJSONString(plan.bodies.stream().map(BmfLcdpPlan.Entity::area)
                    .collect(Collectors.toList())));
            model.put("listArea", JSON.toJSONString(listArea(plan)));
            model.put("layout", JSON.toJSONString(layout.name()));
            model.put("editableGrid", editable);
            model.put("tree", tree);
            model.put("cardOnly", layout == BmfLcdpPlan.Layout.TREE_CARD);
            model.put("bill", !settings.billType().isBlank());
            model.put("keyField", JSON.toJSONString(key));
            model.put("actionUrl", JSON.toJSONString("/nccloud/" + BmfLcdpSources.actionGroup(plan).replace('.', '/') + "/"));
            model.put("attachments", settings.pc.attachments);
            model.put("printing", settings.pc.printing);
            model.put("listDetails", settings.pc.listDetails);
            model.put("embeddedReports", settings.pc.embeddedReports);
            model.put("approvalFlow", settings.pc.approvalFlow);
            model.put("archiveStatus", settings.pc.archiveStatus);
            model.put("spreadsheet", settings.pc.spreadsheet);
            // 移动定制只写 sm_appregister，不写 sm_appbutnregister；不能启用按钮权限过滤，
            // 否则前端会因查不到按钮注册而隐藏全部操作。
            model.put("registerButtons", settings.kind() == BmfLcdpPlan.Kind.DESKTOP
                    && settings.registerApp() && !buttons(settings).isEmpty());
            model.put("billType", JSON.toJSONString(settings.billType()));
            model.put("businessFlow", plan.businessFlow != null);
            if (plan.businessFlow != null) {
                model.put("businessTypeField", JSON.toJSONString(plan.businessFlow.businessTypeField));
                model.put("transactionTypeField", JSON.toJSONString(plan.businessFlow.transactionTypeField));
            }
            model.put("appCode", JSON.toJSONString(settings.code()));
            plan.files.put(BmfLcdpSources.frontRoot(plan) + "index.js", BmfLcdpTemplates.render("generate_ncc_pc", "bill.js", model));
            generateFrontDependencies(plan);
        }
        if (settings.pc.spreadsheet) {
            BmfLcdpSpreadsheet.generate(plan);
        }
        if (settings.java()) {
            var headClass = BmfCanvasCodeGeneration.requireQualifiedName(plan.head.voClass(), "主实体 VO 类名");
            Map<String, Object> backend = new LinkedHashMap<>();
            backend.put("headClass", headClass);
            backend.put("legacy", plan.legacyRuntime);
            backend.put("cardClass", plan.aggregateClass.isBlank() ? headClass : plan.aggregateClass);
            backend.put("appCode", settings.code());
            backend.put("keyField", key);
            backend.put("group", plan.head.hasField("pk_group"));
            backend.put("groupColumn", plan.head.hasField("pk_group") ? plan.head.column("pk_group") : "");
            backend.put("tree", tree);
            backend.put("parentColumn", tree ? plan.head.column(settings.parentField()) : "");
            backend.put("parentField", tree ? settings.parentField() : "");
            backend.put("nameField", tree ? settings.nameField() : "");
            for (String action : List.of("ListPcBillAction", "LoadPcBillAction", "LoadPcTreeAction")) {
                if (action.equals("LoadPcTreeAction") && !tree) {
                    continue;
                }
                backend.put("actionClass", action);
                backend.put("load", action.equals("LoadPcBillAction"));
                backend.put("loadTree", action.equals("LoadPcTreeAction"));
                BmfLcdpSources.javaFile(plan, action, BmfLcdpTemplates.render("generate_ncc_pc", "PcReadAction.java", backend), false);
                BmfLcdpSources.register(plan, action);
            }
            if (settings.pc.printing) {
                generatePrinting(plan, headClass);
            }
            if (settings.pc.archiveStatus) {
                generateArchiveStatus(plan, headClass, tree);
            }
        }
    }

    private static void generateArchiveStatus(BmfLcdpPlan plan, String headClass, boolean tree) {
        var settings = plan.settings;
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("headClass", headClass);
        model.put("appCode", settings.code());
        model.put("group", plan.head.hasField("pk_group"));
        model.put("groupColumn", plan.head.hasField("pk_group") ? plan.head.column("pk_group") : "");
        model.put("tree", tree);
        model.put("parentField", tree ? settings.parentField() : "");
        model.put("parentColumn", tree ? plan.head.column(settings.parentField()) : "");
        model.put("statusColumn", plan.head.column("enablestate"));
        for (String action : List.of("EnableArchiveAction", "DisableArchiveAction")) {
            model.put("actionClass", action);
            model.put("enable", action.equals("EnableArchiveAction"));
            BmfLcdpSources.javaFile(plan, action, BmfLcdpTemplates.render("generate_ncc_pc", "ArchiveStatusAction.java", model), false);
            BmfLcdpSources.register(plan, action);
        }
    }

    private static void generateFrontDependencies(BmfLcdpPlan plan) {
        var options = plan.settings.pc;
        List<String> modules = new ArrayList<>();
        if (options.attachments) {
            modules.add("uap/common/components/NCUploader");
        }
        if (options.approvalFlow) {
            modules.add("uap/common/components/approvalTrans");
            modules.add("uap/common/components/ApproveDetail");
        }
        List<String> scripts = modules.stream().map(name -> "../../../../" + name + "/index.js")
                .collect(Collectors.toList());
        if (options.embeddedReports) {
            scripts.add("../../../../lappreportrt/embedGraphic/embedGraphic.js");
        }
        // 官方 codefactory/{singlegrid,treecard,treegrid,masterslave}/ui/main/path.catalog
        // 固定产出 config.json 与 Utils.js，与是否勾选附件/审批/报表无关；缺文件会导致
        // 官方前端框架按约定加载资源时 404。这里无条件生成，dependencies 按实际勾选填充。
        plan.files.put(BmfLcdpSources.frontRoot(plan) + "config.json", BmfLcdpTemplates.render("generate_ncc_pc", "pc-config.json", Map.of(
                "embeddedReports", options.embeddedReports, "dependencies", JSON.toJSONString(scripts),
                "modules", JSON.toJSONString(modules))));
        plan.files.put(BmfLcdpSources.frontRoot(plan) + "Utils.js",
                BmfLcdpTemplates.render("generate_ncc_pc", "pc-Utils.js"));
    }

    private static void generatePrinting(BmfLcdpPlan plan, String headClass) {
        String servicePackage = "nc.impl." + plan.settings.module().toLowerCase(java.util.Locale.ROOT)
                + "." + plan.componentName.toLowerCase(java.util.Locale.ROOT);
        String service = servicePackage + ".PrintService";
        BmfLcdpSources.javaFile(plan, "PrintBillAction", BmfLcdpTemplates.render("generate_ncc_pc", "PrintBillAction.java", Map.of(
                "module", plan.settings.module(), "service", service)), false);
        BmfLcdpSources.register(plan, "PrintBillAction");
        plan.files.put("src/private/" + service.replace('.', '/') + ".java",
                BmfLcdpTemplates.render("generate_ncc_pc", "PrintService.java", Map.of("packageName", servicePackage,
                        "module", plan.settings.module(), "cardClass",
                        plan.aggregateClass.isBlank() ? headClass : plan.aggregateClass,
                        "group", plan.head.hasField("pk_group"))));
    }
}

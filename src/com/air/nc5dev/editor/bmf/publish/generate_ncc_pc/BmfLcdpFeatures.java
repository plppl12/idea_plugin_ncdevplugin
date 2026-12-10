package com.air.nc5dev.editor.bmf.publish.generate_ncc_pc;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import org.dom4j.Element;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

/**
 * 官方代码定制中原本灰色的 6 个特性：拉单、外部交换平台、管控范围、工作流（共享财务）、
 * 内嵌移动应用、会计平台。校验条件按 HOME 中 lcdp_codecreater 的 plugin 实现对齐，
 * 生成产物沿用 NCC 代码定制的文件布局（src/public 与 hotwebs 前端）。
 */
public final class BmfLcdpFeatures {
    /** 流程接口「审批状态」属性，NC6/NCC 一致。 */
    private static final String APPROVE_STATUS_ATTR = "0d045cc9-c178-489d-abbf-17c997e3b790";

    private BmfLcdpFeatures() {
    }

    public static void validate(BmfCanvasDocument model, BmfLcdpPlan plan) {
        BmfLcdpPlan.Settings settings = plan.settings;
        BmfLcdpPlan.Features features = settings.features;
        if (!features.any()) {
            return;
        }
        Element head = model.mainEntity();
        if (features.controlScope) {
            // 官方 ControlScopePlugin#validateMetadata：IBDObject 的 code/name/pk_org 映射 + BDMODE/URC 标签。
            if (!plan.head.hasField("pk_org") || settings.codeField().isBlank() || settings.nameField().isBlank()) {
                throw new IllegalArgumentException("管控范围要求主实体映射业务接口 IBDObject 的 code、name、pk_org 属性");
            }
            String tag = attr(head, "tag");
            if (!tag.contains("BDMODE") || !tag.contains("URC")) {
                throw new IllegalArgumentException("管控范围要求主实体标签包含 BDMODE 和 URC");
            }
        }
        if (features.sharedWorkflow || features.fiPlatform || features.mobileEmbed) {
            if (mappedField(model, head, APPROVE_STATUS_ATTR).isBlank()) {
                throw new IllegalArgumentException("工作流（共享财务）/会计平台/内嵌移动应用要求主实体映射业务接口的审批状态属性");
            }
        }
        if (features.fetchBill) {
            // 官方 FetchBillPlugin：依赖单据特性、AggVO、来源单据类型映射。
            if (!"nc.md.model.access.javamap.AggVOStyle".equalsIgnoreCase(attr(head, "accessorclassname"))
                    && !"AggVOStyle".equalsIgnoreCase(attr(head, "accessorclassname"))) {
                throw new IllegalArgumentException("拉单要求主实体访问器类型为 AggVO");
            }
            if (mappedField(model, head, "srcbilltype").isBlank()
                    && !plan.head.hasField("srcbilltype")) {
                throw new IllegalArgumentException("拉单要求主实体映射来源单据类型字段 srcbilltype");
            }
        }
        if (features.mobileEmbed && plan.settings.layout() == BmfLcdpPlan.Layout.TREE_CARD) {
            throw new IllegalArgumentException("内嵌移动应用不支持树卡界面 UI");
        }
    }

    private static String mappedField(BmfCanvasDocument model, Element head, String interfaceAttribute) {
        Element maps = head.element("busimaps");
        if (maps == null) {
            return "";
        }
        for (Element mapping : maps.elements("busimap")) {
            if (interfaceAttribute.equalsIgnoreCase(attr(mapping, "busiitfattrid"))) {
                String id = attr(mapping, "attrid");
                for (Element field : model.items(head)) {
                    if (!id.isEmpty() && id.equals(attr(field, "id"))) {
                        return attr(field, "name");
                    }
                }
            }
        }
        return "";
    }

    public static void generate(BmfLcdpPlan plan) {
        BmfLcdpPlan.Settings settings = plan.settings;
        BmfLcdpPlan.Features features = settings.features;
        if (!features.any()) {
            return;
        }
        String javaRoot = "src/public/" + settings.javaPackage().replace('.', '/') + "/";
        String frontRoot = BmfLcdpSources.frontRoot(plan);
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("appCode", settings.code());
        model.put("appName", settings.name());
        model.put("headClass", BmfCanvasCodeGeneration.requireQualifiedName(plan.head.voClass(), "主实体 VO 类名"));
        model.put("package", settings.javaPackage());
        if (features.fetchBill) {
            model.put("sources", features.fetchSources);
            plan.files.put(javaRoot + "FetchTransAction.java",
                    BmfLcdpTemplates.render("generate_ncc_pc", "FetchTransAction.java", model));
            plan.files.put(frontRoot + "fetch.js", BmfLcdpTemplates.render("generate_ncc_pc", "fetch.js", model));
        }
        if (features.outExchange) {
            plan.files.put(javaRoot + settings.code() + "PfxxPlugin.java",
                    BmfLcdpTemplates.render("generate_ncc_pc", "PfxxPlugin.java", model));
        }
        if (features.controlScope) {
            model.put("mode", features.controlMode);
            plan.files.put(frontRoot + "controlScope.js",
                    BmfLcdpTemplates.render("generate_ncc_pc", "controlScope.js", model));
        }
        if (features.sharedWorkflow) {
            plan.files.put(javaRoot + "SharedFlowAction.java",
                    BmfLcdpTemplates.render("generate_ncc_pc", "SharedFlowAction.java", model));
        }
        if (features.fiPlatform) {
            plan.files.put(javaRoot + "FIPlatformAction.java",
                    BmfLcdpTemplates.render("generate_ncc_pc", "FIPlatformAction.java", model));
        }
        if (features.mobileEmbed) {
            model.put("mobileClass", features.mobileClass);
            model.put("mobileCode", features.mobileCode);
            model.put("mobileName", features.mobileName);
            plan.files.put(frontRoot + "mobileEmbed.js",
                    BmfLcdpTemplates.render("generate_ncc_pc", "mobileEmbed.js", model));
        }
    }
}

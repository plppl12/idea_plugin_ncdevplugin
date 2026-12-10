package com.air.nc5dev.editor.bmf.publish.generate_ncc_pc;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.alibaba.fastjson.JSON;

import java.util.Map;

/** Emits the web entry points for a bill type whose PF actions are registered in the target system. */
public final class BmfLcdpBillActions {
    private BmfLcdpBillActions() {
    }

    public static void generate(BmfLcdpPlan plan) {
        if (plan.settings.pc.codeRule) {
            plan.head.column(plan.settings.codeField());
            var field = plan.head.pageFields.stream().filter(item -> item.code.equals(plan.settings.codeField()))
                    .findFirst().orElseThrow();
            if (field.primary || (!field.dataType.isBlank() && !"String".equals(field.dataType))) {
                throw new IllegalArgumentException("编码规则需要使用非主键的字符串属性");
            }
            if (field.length > 0 && field.length < plan.settings.code().length() + BmfLcdpPlan.CODE_SEQUENCE_DIGITS) {
                throw new IllegalArgumentException("编码属性长度不足，需容纳应用编码和 8 位流水号");
            }
        }
        if (plan.settings.java()) {
            if (plan.settings.pc.codeRule) {
                BmfLcdpSources.publicJavaFile(plan, "BillNumbering", BmfLcdpTemplates.render("generate_ncc_pc", "BillNumbering.java", Map.of(
                        "codeField", JSON.toJSONString(plan.settings.codeField()), "codeRuleName", JSON.toJSONString(plan.settings.code()),
                        "codeGroup", plan.head.hasField("pk_group"), "codeOrg", plan.head.hasField("pk_org"))));
            }
            if (plan.settings.pc.openApi) {
                BmfLcdpOpenApi.generate(plan);
            }
            BmfLcdpSources.javaFile(plan, "BillActionSupport", support(plan), false);
            action(plan, "SaveBillAction", null);
            action(plan, "SubmitBillAction", "SUBMIT");
            action(plan, "WithdrawBillAction", "WITHDRAW");
            action(plan, "ApproveBillAction", "APPROVE");
            action(plan, "UnapproveBillAction", "UNAPPROVE");
        }
        if (plan.settings.front()) {
            String platform = plan.settings.kind() == BmfLcdpPlan.Kind.MOBILE ? "nc-lightapp-mobile" : "nc-lightapp-front";
            plan.files.put(BmfLcdpSources.frontRoot(plan) + "billActions.js", BmfLcdpTemplates.render("generate_ncc_pc", "billActions.js", Map.of(
                    "platformModule", platform, "baseUrl", JSON.toJSONString("/nccloud/" + plan.settings.module()
                    + "/" + plan.settings.code() + "/"))));
        }
    }

    private static String support(BmfLcdpPlan plan) {
        return BmfLcdpTemplates.render("generate_ncc_pc", "BillActionSupport.java", Map.of("aggregateClass", plan.aggregateClass,
                "billType", plan.settings.billType(), "legacy", plan.legacyRuntime,
                "requestType", plan.legacyRuntime ? "LegacyPageAction.Request" : "RequestDTO",
                "codeRule", plan.settings.pc.codeRule));
    }

    private static void action(BmfLcdpPlan plan, String type, String savedAction) {
        boolean save = savedAction == null;
        BmfLcdpSources.javaFile(plan, type, BmfLcdpTemplates.render("generate_ncc_pc", "BillAction.java", Map.of(
                "actionClass", type, "save", save, "savedAction", save ? "" : savedAction,
                "saveBody", save ? BmfLcdpTemplates.render("generate_ncc_pc", "saveBillBody.txt") : "", "legacy", plan.legacyRuntime)), false);
        BmfLcdpSources.register(plan, type);
    }
}

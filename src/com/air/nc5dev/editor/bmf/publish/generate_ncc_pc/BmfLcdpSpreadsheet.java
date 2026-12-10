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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class BmfLcdpSpreadsheet {
    private static final Set<String> SYSTEM_COLUMNS = Set.of("pk_group", "ts", "dr", "creator", "modifier",
            "creationtime", "modifiedtime", "fstatusflag", "approvestatus", "billstatus");

    private BmfLcdpSpreadsheet() {
    }

    public static void generate(BmfLcdpPlan plan) {
        var settings = plan.settings;
        if (settings.front()) {
            plan.files.put(BmfLcdpSources.frontRoot(plan) + "spreadsheet.js", BmfLcdpTemplates.render("generate_ncc_pc", "spreadsheet.js"));
        }
        if (settings.java()) {
            List<Map<String, Object>> sheets = new ArrayList<>();
            sheets.add(sheet(plan.head, "主表"));
            for (int index = 0; index < plan.bodies.size(); index++) {
                sheets.add(sheet(plan.bodies.get(index), "子表" + (index + 1) + "_" + plan.bodies.get(index).area()));
            }
            boolean aggregate = !settings.billType().isBlank() || !plan.bodies.isEmpty();
            String type = "BillSpreadsheetAction";
            BmfLcdpSources.javaFile(plan, type, BmfLcdpTemplates.render("generate_ncc_pc", "BillSpreadsheetAction.java", Map.of(
                    "sheets", sheets, "bill", !settings.billType().isBlank(), "aggregate", aggregate,
                    "recordType", aggregate ? plan.aggregateClass : plan.head.voClass(),
                    "group", plan.head.hasField("pk_group"), "appCode", settings.code())), false);
            BmfLcdpSources.register(plan, type);
        }
    }

    private static Map<String, Object> sheet(BmfLcdpPlan.Entity entity, String name) {
        String sheet = name.replaceAll("[\\\\/?*:\\[\\]]", "_");
        if (sheet.length() > 31) {
            sheet = sheet.substring(0, 31);
        }
        return Map.of("name", JSON.toJSONString(sheet), "type",
                BmfCanvasCodeGeneration.requireQualifiedName(entity.voClass(), "Excel 实体 VO 类名"),
                "fields", entity.pageFields.stream()
                        .filter(field -> !field.primary && !SYSTEM_COLUMNS.contains(field.code.toLowerCase(Locale.ROOT)))
                        .map(field -> Map.of("name", JSON.toJSONString(field.code), "type", JSON.toJSONString(field.dataType)))
                        .collect(Collectors.toList()));
    }
}

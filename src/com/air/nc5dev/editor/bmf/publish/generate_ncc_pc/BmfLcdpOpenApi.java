package com.air.nc5dev.editor.bmf.publish.generate_ncc_pc;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.alibaba.fastjson.JSON;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class BmfLcdpOpenApi {
    private static final Set<String> SYSTEM_FIELDS = Set.of("ts", "dr", "pk_group", "creator", "modifier",
            "creationtime", "modifiedtime", "billstatus", "fstatusflag", "approvestatus", "status");

    private BmfLcdpOpenApi() {
    }

    public static void generate(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String type = "BillOpenApiResource";
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("type", type);
        model.put("billClass", plan.aggregateClass);
        model.put("headClass", BmfCanvasCodeGeneration.requireQualifiedName(plan.head.voClass(), "主实体 VO 类名"));
        model.put("headFields", fields(plan.head));
        model.put("module", settings.module());
        model.put("appCode", settings.code());
        model.put("billType", settings.billType());
        model.put("codeRule", settings.pc.codeRule);
        model.put("codeField", JSON.toJSONString(settings.codeField()));
        model.put("codeRuleName", JSON.toJSONString(settings.code()));
        model.put("group", plan.head.hasField("pk_group"));
        model.put("codeOrg", plan.head.hasField("pk_org"));
        model.put("children", plan.bodies.stream().map(entity -> Map.of(
                "className", BmfCanvasCodeGeneration.requireQualifiedName(entity.voClass(), "子实体 VO 类名"),
                "area", JSON.toJSONString(entity.area()), "fields", fields(entity))).collect(Collectors.toList()));
        BmfLcdpSources.publicJavaFile(plan, type, BmfLcdpTemplates.render("generate_ncc_pc", "BillOpenApiResource.java", model));
        plan.files.put("META-INF/" + settings.module() + "_" + settings.code() + ".rest",
                BmfLcdpTemplates.render("generate_ncc_pc", "openapi.rest", Map.of("resource", settings.javaPackage() + "." + type)));
    }

    private static List<String> fields(BmfLcdpPlan.Entity entity) {
        return entity.pageFields.stream().filter(field -> !field.primary && !SYSTEM_FIELDS.contains(field.code))
                .map(field -> JSON.toJSONString(field.code)).collect(Collectors.toList());
    }
}

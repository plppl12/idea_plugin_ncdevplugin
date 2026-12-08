package com.air.nc5dev.editor.bmf.publish.lcdp;

import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.alibaba.fastjson.JSON;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class BmfLcdpOpenApi {
    private static final Set<String> SYSTEM_FIELDS = Set.of("ts", "dr", "pk_group", "creator", "modifier",
            "creationtime", "modifiedtime", "billstatus", "fstatusflag", "approvestatus", "status");

    private BmfLcdpOpenApi() {
    }

    static void generate(BmfLcdpPlan plan) {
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
        model.put("group", plan.head.hasField("pk_group"));
        model.put("children", plan.bodies.stream().map(entity -> Map.of(
                "className", BmfCanvasCodeGeneration.requireQualifiedName(entity.voClass(), "子实体 VO 类名"),
                "area", JSON.toJSONString(entity.area()), "fields", fields(entity))).collect(Collectors.toList()));
        BmfLcdpSources.publicJavaFile(plan, type, BmfLcdpTemplates.render("BillOpenApiResource.java", model));
        plan.files.put("META-INF/" + settings.module() + "_" + settings.code() + ".rest",
                BmfLcdpTemplates.render("openapi.rest", Map.of("resource", settings.javaPackage() + "." + type)));
    }

    private static List<String> fields(BmfLcdpPlan.Entity entity) {
        return entity.pageFields.stream().filter(field -> !field.primary && !SYSTEM_FIELDS.contains(field.code))
                .map(field -> JSON.toJSONString(field.code)).collect(Collectors.toList());
    }
}

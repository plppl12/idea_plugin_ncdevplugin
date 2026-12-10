package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.util.template.CodeTemplates;
import org.dom4j.Element;

import java.util.Map;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.util.template.CodeTemplates.xml;

public final class BmfSwingDesignSources {
    private BmfSwingDesignSources() {
    }

    public static void generate(Map<String, String> files, BmfSwingNodePlan.Request request, BmfCanvasDocument document,
                         Element main, String billId, String queryId, String service, String implementation, String clientPackage) {
        var options = request.options;
        if (options.has("design")) {
            Map<String, Object> model = options.sourceFlags();
            String ui = "uif2model/" + request.code + ".uif2model";
            String kind = kindCode(request.kind);
            model.putAll(Map.ofEntries(Map.entry("module", xml(request.module)), Map.entry("code", xml(request.code)),
                    Map.entry("name", xml(request.name)), Map.entry("clientPackage", xml(clientPackage)),
                    Map.entry("metadata", xml(attr(document.root(), "name") + ".bmf")),
                    Map.entry("config", xml(BmfSwingNodePlan.configPath(request))), Map.entry("kind", kind),
                    Map.entry("uiModel", ui), Map.entry("entityId", xml(attr(main, "id"))),
                    Map.entry("businessComponent", xml(options.value("businessComponent", attr(document.root(), "name")))),
                    Map.entry("billType", xml(options.value("billType", ""))),
                    Map.entry("billDate", xml(options.value("billDate", ""))),
                    Map.entry("hasBillDate", !options.value("billDate", "").isEmpty()),
                    Map.entry("register", BmfSwingNodePlan.scriptPath(request, "register.sql")),
                    Map.entry("service", xml(service)), Map.entry("implementation", xml(implementation)),
                    Map.entry("billId", billId), Map.entry("queryId", queryId),
                    Map.entry("printId", BmfSwingNodePlan.key(attr(document.root(), "id") + "/" + request.code, "print-template")),
                    Map.entry("bpfPath", "METADATA/" + request.code + ".bpf")));
            files.put("client/" + request.code + ".funnode", render("funnode.xml", model));
            files.put("service/" + request.code + ".service", render("service.xml", model));
            files.put(ui, render("uif2model.xml", model));
        }
        for (String language : options.value("language", "").split("[,，]")) {
            if (language.isBlank()) {
                continue;
            }
            String key = language.trim();
            String path = "resources/lang/" + key + "/funcode/" + request.module;
            files.put(path + "_funcode.properties", render("names.properties", Map.of(
                    "resource", options.value("functionResource", request.code),
                    "name", properties(translation(options.value("functionTranslation", ""), key, request.name)))));
            if (!request.menuCode.isEmpty()) {
                files.put(path + "_menu.properties", render("names.properties", Map.of(
                        "resource", options.value("menuResource", request.menuCode),
                        "name", properties(translation(options.value("menuTranslation", ""), key,
                                options.value("menuName", request.name))))));
            }
        }
    }

    private static String translation(String values, String language, String fallback) {
        for (String item : values.split("[;；]")) {
            int separator = item.indexOf('=');
            if (separator > 0 && language.equals(item.substring(0, separator).trim())) {
                return item.substring(separator + 1).trim();
            }
        }
        return fallback;
    }

    private static String kindCode(BmfSwingNodePlan.Kind kind) {
        switch (kind) {
            case MASTER_DETAIL:
                return "multiType";
            case ARCHIVE:
                return "singleType";
            case TREE_CARD:
                return "singleTreeCardType";
            default:
                return "singleMulti";
        }
    }

    private static String render(String name, Map<String, Object> model) {
        return CodeTemplates.render("bmf/generate_nc6/design/" + name, model);
    }

    private static String properties(String value) {
        StringBuilder result = new StringBuilder();
        for (char character : value.toCharArray()) {
            if (character < 32 || character > 126 || "=:#!\\ ".indexOf(character) >= 0) {
                result.append(String.format(java.util.Locale.ROOT, "\\u%04X", (int) character));
            } else {
                result.append(character);
            }
        }
        return result.toString();
    }
}

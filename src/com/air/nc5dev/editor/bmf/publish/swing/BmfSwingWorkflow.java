package com.air.nc5dev.editor.bmf.publish.swing;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.util.template.CodeTemplates;
import org.dom4j.Element;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

final class BmfSwingWorkflow {
    static final List<String> ACTIONS = List.of("SAVE", "SAVEBASE", "START", "RECALL", "APPROVE", "UNAPPROVE", "DELETE");
    private static final Map<String, String> STATUS = Map.of(
            "START", "COMMIT", "RECALL", "FREE", "APPROVE", "APPROVED", "UNAPPROVE", "FREE");

    private BmfSwingWorkflow() {
    }

    static String className(String billType, String action) {
        return "N_" + billType + "_" + action;
    }

    static void generate(Map<String, String> files, BmfSwingNodePlan.Request request, BmfCanvasDocument document,
                         Element main, String service, String resultType, boolean aggregate) {
        if (!request.options.has("workflow") || !request.options.has("billRegistration")) {
            return;
        }
        String status = document.items(main).stream().map(field -> attr(field, "name"))
                .filter(Set.of("fstatusflag", "billstatus", "vbillstatus")::contains).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("注册流程动作需要主实体配置单据状态字段"));
        String billType = request.options.value("billType", "");
        for (String action : ACTIONS) {
            String type = className(billType, action);
            Map<String, Object> model = new LinkedHashMap<>();
            boolean save = action.equals("SAVE") || action.equals("SAVEBASE");
            boolean delete = action.equals("DELETE");
            model.putAll(Map.ofEntries(Map.entry("type", type), Map.entry("action", action),
                    Map.entry("resultType", resultType), Map.entry("service", service), Map.entry("aggregate", aggregate),
                    Map.entry("save", save), Map.entry("delete", delete), Map.entry("serviceAction", save || delete),
                    Map.entry("statusAction", STATUS.containsKey(action)), Map.entry("status", STATUS.getOrDefault(action, "")),
                    Map.entry("approve", action.equals("APPROVE")), Map.entry("statusField", BmfSwingNodeSources.quote(status))));
            model.put("saveMethod", request.options.value("saveMethod", "save"));
            model.put("deleteMethod", request.options.value("deleteMethod", "delete"));
            files.put("src/private/nc/bs/pub/action/" + type + ".java", CodeTemplates.render("bmf/swing/PfAction.java", model));
        }
    }
}

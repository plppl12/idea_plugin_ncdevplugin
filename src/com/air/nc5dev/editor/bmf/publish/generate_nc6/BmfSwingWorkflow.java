package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.util.template.CodeTemplates;
import org.dom4j.Element;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

public final class BmfSwingWorkflow {
    public static final List<String> ACTIONS = List.of("SAVE", "SAVEBASE", "START", "RECALL", "APPROVE", "UNAPPROVE",
            "DELETE");
    private static final Map<String, String> STATUS = Map.of(
            "START", "COMMIT", "RECALL", "FREE", "APPROVE", "APPROVED", "UNAPPROVE", "FREE");
    /**
     * NC6 官方流程接口 pfbizitf.bmf 中「流程信息获取、回写」接口的「审批状态」属性 ID。
     * 业务接口属性映射页把该属性映射到主实体的任意字段，映射到的字段才是注册动作要用的单据状态字段。
     */
    private static final String APPROVE_STATUS_ATTR_ID = "0d045cc9-c178-489d-abbf-17c997e3b790";

    private BmfSwingWorkflow() {
    }

    public static String className(String billType, String action) {
        return "N_" + billType + "_" + action;
    }

    /**
     * 单据状态字段取自主实体的「业务接口属性映射」：
     * 接口「流程信息获取、回写」的「审批状态」(approvestatus) 属性映射到哪个实体字段，
     * 那个字段就是流程动作使用的单据状态字段，不再按固定字段名猜。
     */
    private static String statusField(BmfCanvasDocument document, Element main) {
        Set<String> statusIds = approvedStatusIds(document);
        Element busimaps = main.element("busimaps");
        if (busimaps != null) {
            for (Element map : busimaps.elements("busimap")) {
                String property = attr(map, "busiitfattrid");
                if (!statusIds.contains(property)) continue;
                String fieldId = attr(map, "attrid");
                if (fieldId.isEmpty()) continue;
                String code = document.items(main).stream().filter(field -> fieldId.equals(attr(field, "id")))
                        .map(field -> attr(field, "name")).filter(name -> !name.isEmpty()).findFirst().orElse("");
                if (!code.isEmpty()) return code;
            }
        }
        throw new IllegalArgumentException("注册流程动作需要在「业务接口属性映射」里把接口「流程信息获取、回写」的"
                + "「审批状态」属性映射到主实体字段");
    }

    /** 接口属性 ID 优先取 BMF 内嵌定义，缺省用 NC6 官方 pfbizitf.bmf 的固定 ID。 */
    private static Set<String> approvedStatusIds(BmfCanvasDocument document) {
        Set<String> ids = new LinkedHashSet<>();
        ids.add(APPROVE_STATUS_ATTR_ID);
        for (Element node : document.nodes()) {
            Element attrs = node.element("busiItfAttrs");
            if (attrs == null) continue;
            for (Element field : attrs.elements()) {
                if ("approvestatus".equalsIgnoreCase(attr(field, "name"))
                        || "审批状态".equals(BmfCanvasDocument.label(field))) {
                    String id = attr(field, "id");
                    if (!id.isEmpty()) ids.add(id);
                }
            }
        }
        return ids;
    }

    public static void generate(Map<String, String> files, BmfSwingNodePlan.Request request, BmfCanvasDocument document,
                         Element main, String service, String resultType, boolean aggregate) {
        if (!request.options.has("workflow") || !request.options.has("billRegistration")) {
            return;
        }
        String status = statusField(document, main);
        String billType = request.options.value("billType", "");
        for (String action : ACTIONS) {
            String type = className(billType, action);
            Map<String, Object> model = new LinkedHashMap<>();
            boolean save = action.equals("SAVE") || action.equals("SAVEBASE");
            boolean delete = action.equals("DELETE");
            model.putAll(Map.ofEntries(Map.entry("type", type), Map.entry("action", action),
                    Map.entry("resultType", resultType), Map.entry("service", service), Map.entry("aggregate",
                            aggregate),
                    Map.entry("save", save), Map.entry("delete", delete), Map.entry("serviceAction", save || delete),
                    Map.entry("statusAction", STATUS.containsKey(action)), Map.entry("status",
                            STATUS.getOrDefault(action, "")),
                    Map.entry("approve", action.equals("APPROVE")), Map.entry("statusField",
                            BmfSwingNodeSources.quote(status))));
            model.put("saveMethod", request.options.value("saveMethod", "save"));
            model.put("deleteMethod", request.options.value("deleteMethod", "delete"));
            files.put("src/private/nc/bs/pub/action/" + type + ".java", CodeTemplates.render("bmf/generate_nc6/PfAction" +
                    ".java", model));
        }
    }
}

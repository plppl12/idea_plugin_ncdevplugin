package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.air.nc5dev.util.template.CodeTemplates;
import org.dom4j.Element;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attrIgnoreCase;
import static com.air.nc5dev.util.template.CodeTemplates.xml;

public final class BmfSwingNodeSources {
    private BmfSwingNodeSources() {
    }

    public static Map<String, String> generate(BmfCanvasDocument model, List<Element> entities,
                                        BmfSwingNodePlan.Request request,
                                        String billId, String queryId, BmfSwingEditSources editSources) {
        Map<String, String> files = new LinkedHashMap<>();
        Element main = entities.get(0);
        String vo = attrIgnoreCase(main, "fullClassName");
        Set<String> selected = sourceDependencies(model, entities);
        BmfCanvasCodeGeneration.javaFiles(model, false, selected)
                .forEach((path, source) -> files.put("src/public/" + path, source));
        boolean aggregate = entities.size() > 1;
        String resultType = vo;
        if (aggregate) {
            Element accessor = main.element("accessor");
            Element properties = accessor == null ? null : accessor.element("properties");
            resultType = properties == null ? "" : properties.elements("property").stream()
                    .filter(property -> "wrapclsname".equalsIgnoreCase(attr(property, "name")))
                    .map(property -> attr(property, "value")).findFirst().orElse("");
            BmfCanvasCodeGeneration.requireQualifiedName(resultType, "聚合 VO 类名");
        }

        var options = request.options;
        String servicePackage = options.value("servicePackage", request.basePackage + ".service");
        String implementationPackage = options.value("implementationPackage", servicePackage);
        String clientPackage = options.value("clientPackage", request.basePackage + ".client");
        String interfaceName = options.value("interface", "INodeQuery");
        String implementationName = options.value("implementation", "NodeQueryImpl");
        String queryMethod = options.value("queryMethod", "query");
        String service = servicePackage + "." + interfaceName;
        String implementation = implementationPackage + "." + implementationName;
        if (service.equals(implementation)) {
            throw new IllegalArgumentException("服务接口和实现必须使用不同的全限定类名");
        }
        String scheme = "nc.ui.querytemplate.querytree.IQueryScheme";
        Map<String, Object> query = options.sourceFlags();
        query.putAll(Map.of("packageName", servicePackage, "resultType", resultType,
                "scheme", scheme, "service", service, "vo", vo, "aggregate", aggregate,
                "interfaceName", interfaceName, "implementationName", implementationName, "queryMethod", queryMethod));
        addMethodNames(query, options);
        query.put("billType", quote(options.value("billType", "")));
        String numberRule = options.value("billNumberRule", "");
        String numberField = model.items(main).stream().map(field -> attr(field, "name"))
                .filter(field -> Set.of("vbillcode", "billno", "billcode").contains(field)).findFirst().orElse("");
        query.put("numberRule", quote(numberRule));
        query.put("numberField", quote(numberField));
        query.put("hasNumberRule", !numberRule.isEmpty());
        if (!numberRule.isEmpty() && (numberField.isEmpty() || !options.has("maintain"))) {
            throw new IllegalArgumentException("单据号规则需要启用维护，并在主实体配置 vbillcode、billno 或 billcode");
        }
        addJava(files, "public", servicePackage, interfaceName, "INodeQuery", query);
        query.put("packageName", implementationPackage);
        addJava(files, "private", implementationPackage, implementationName, "NodeQueryImpl", query);

        String keyName = model.items(main).stream().filter(item -> attr(item, "id").equals(attr(main, "keyAttributeId")))
                .map(item -> attr(item, "name")).findFirst().orElseThrow();
        List<Map<String, Object>> children = new java.util.ArrayList<>();
        for (int index = 1; index < entities.size(); index++) {
            Element child = entities.get(index);
            String type = attrIgnoreCase(child, "fullClassName");
            String childKey = model.items(child).stream()
                    .filter(item -> attr(item, "id").equals(attr(child, "keyAttributeId")))
                    .map(item -> attr(item, "name")).findFirst().orElseThrow();
            boolean containsHeadKey = model.items(child).stream().anyMatch(item -> keyName.equals(attr(item, "name")));
            children.add(Map.of("name", quote(attr(child, "name")), "type", type, "key", quote(childKey),
                    "quotedType", quote(type), "index", index, "containsHeadKey", containsHeadKey,
                    "accessor", "get" + type.substring(type.lastIndexOf('.') + 1) + "List"));
        }
        addJava(files, "client", clientPackage, "NodeEditHandlers", editSources.templateModel(clientPackage));
        Map<String, Object> client = options.sourceFlags();
        client.putAll(Map.of("packageName", clientPackage, "resultType", resultType, "scheme", scheme, "service", service,
                "aggregate", aggregate, "head", vo, "keyName", quote(keyName), "children", children, "queryMethod", queryMethod));
        addMethodNames(client, options);
        client.put("tree", request.kind == BmfSwingNodePlan.Kind.TREE_CARD);
        client.put("treeLabel", quote(options.value("treeLabel", "name")));
        client.put("parentField", quote(options.value("parentField", "pid")));
        client.put("billDate", quote(options.value("billDate", "")));
        client.put("printId", quote(BmfSwingNodePlan.key(attr(model.root(), "id") + "/" + request.code, "print-template")));
        client.put("billType", quote(options.value("billType", "")));
        client.put("billNumberField", quote(numberField));
        client.put("linkFlow", options.has("related") && !options.value("billType", "").isEmpty());
        client.put("editableHead", model.items(main).stream().filter(field -> !attr(field, "fieldName").isBlank())
                .map(field -> attr(field, "name")).filter(field -> editSources.editable(attr(main, "name"), field))
                .map(BmfSwingNodeSources::quote).collect(Collectors.toList()));
        addJava(files, "client", clientPackage, "NodePanel", client);

        files.put("src/client/" + BmfSwingNodePlan.configPath(request), CodeTemplates.render("bmf/generate_nc6/node-config.xml",
                Map.of("billId", xml(billId), "queryId", xml(queryId), "handlers", xml(clientPackage + ".NodeEditHandlers"))));
        files.put("META-INF/" + request.code + ".upm", CodeTemplates.render("bmf/generate_nc6/component.upm",
                Map.of("module", xml(request.module), "service", xml(service), "implementation", xml(implementation))));

        String bpfId = id(attr(model.root(), "id") + "/" + request.code + "/bpf");
        String interfaceId = id(service);
        String queryOperationId = id(service + "/" + queryMethod);
        if (options.has("bpf")) {
            files.put("METADATA/" + request.code + ".bpf", CodeTemplates.render("bmf/generate_nc6/component.bpf", Map.ofEntries(
                Map.entry("componentId", bpfId), Map.entry("code", xml(request.code)), Map.entry("name", xml(request.name)),
                Map.entry("namespace", xml(attr(model.root(), "namespace"))), Map.entry("module", xml(request.module)),
                Map.entry("interfaceId", interfaceId), Map.entry("service", xml(service)),
                Map.entry("implementation", xml(implementation)), Map.entry("operationId", queryOperationId),
                Map.entry("entityId", xml(attr(main, "id"))), Map.entry("entityName", xml(attr(main, "name"))),
                Map.entry("entityLabel", xml(BmfCanvasDocument.label(main))), Map.entry("aggregate", aggregate),
                Map.entry("scheme", xml(scheme)), Map.entry("interfaceName", xml(interfaceName)),
                Map.entry("queryMethod", xml(queryMethod)),
                Map.entry("operations", maintenanceOperations(options, service, main, resultType, aggregate)))));
        }
        BmfSwingDesignSources.generate(files, request, model, main, billId, queryId, service, implementation, clientPackage);
        BmfSwingWorkflow.generate(files, request, model, main, service, resultType, aggregate);
        return files;
    }

    private static Set<String> sourceDependencies(BmfCanvasDocument model, List<Element> entities) {
        Map<String, Element> byId = new LinkedHashMap<>();
        model.nodes().forEach(node -> byId.put(attr(node, "id"), node));
        Set<String> visited = new java.util.LinkedHashSet<>();
        var pending = new java.util.ArrayDeque<Element>(entities);
        while (!pending.isEmpty()) {
            Element node = pending.removeFirst();
            String nodeId = attr(node, "id");
            if (!visited.add(nodeId)) {
                continue;
            }
            for (Element field : model.items(node)) {
                Element target = byId.get(attr(field, "dataType"));
                if (target != null) {
                    pending.addLast(target);
                }
            }
            for (Element relation : model.relations()) {
                String type = relation.getName();
                if (nodeId.equals(attr(relation, "source")) && ("ExtendConnection".equalsIgnoreCase(type)
                        || "AggregationRelation".equalsIgnoreCase(type))) {
                    Element target = byId.get(attr(relation, "target"));
                    if (target != null) {
                        pending.addLast(target);
                    }
                }
            }
        }
        return visited;
    }

    public static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "\\r").replace("\n", "\\n") + "\"";
    }

    private static void addMethodNames(Map<String, Object> model, BmfSwingPublishOptions options) {
        model.put("saveMethod", options.value("saveMethod", "save"));
        model.put("deleteMethod", options.value("deleteMethod", "delete"));
        model.put("workflowMethod", options.value("workflowMethod", "workflow"));
    }

    private static List<Map<String, Object>> maintenanceOperations(BmfSwingPublishOptions options, String service,
                                                                     Element entity, String resultType, boolean aggregate) {
        List<Map<String, Object>> operations = new java.util.ArrayList<>();
        String entityId = xml(attr(entity, "id"));
        String entityName = xml(attr(entity, "name"));
        String label = xml(BmfCanvasDocument.label(entity));
        var pk = Map.of("name", "pk", "dataType", "BS000010000100001056", "typeName", "CUSTOM",
                "className", "java.lang.String");
        if (options.has("maintain")) {
            operations.add(Map.of("id", id(service + "/" + options.value("saveMethod", "save")), "name", options.value("saveMethod", "save"), "dataType", entityId,
                    "aggregate", aggregate, "typeName", entityName, "typeLabel", label,
                    "parameters", List.of(Map.of("name", "value", "dataType", entityId, "typeName", entityName,
                            "className", xml(resultType)))));
            operations.add(voidOperation(service, options.value("deleteMethod", "delete"), List.of(pk)));
        }
        if (options.has("related")) {
            operations.add(Map.of("id", id(service + "/findByPrimaryKey"), "name", "findByPrimaryKey",
                    "dataType", entityId, "aggregate", aggregate, "typeName", entityName,
                    "typeLabel", label, "parameters", List.of(pk)));
        }
        if (options.has("workflow")) {
            operations.add(voidOperation(service, options.value("workflowMethod", "workflow"), List.of(
                    Map.of("name", "action", "dataType", "BS000010000100001056", "typeName", "CUSTOM",
                            "className", "java.lang.String"), pk)));
        }
        return operations;
    }

    private static Map<String, Object> voidOperation(String service, String name, List<Map<String, String>> parameters) {
        return Map.of("id", id(service + "/" + name), "name", name, "dataType", "", "aggregate", false,
                "typeName", "void", "typeLabel", "void", "parameters", parameters);
    }

    private static String id(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static void addJava(Map<String, String> files, String sourceSet, String packageName, String type,
                                Map<String, Object> model) {
        addJava(files, sourceSet, packageName, type, type, model);
    }

    private static void addJava(Map<String, String> files, String sourceSet, String packageName, String type,
                                String template, Map<String, Object> model) {
        files.put("src/" + sourceSet + "/" + packageName.replace('.', '/') + "/" + type + ".java",
                CodeTemplates.render("bmf/generate_nc6/" + template + ".java", model));
    }
}

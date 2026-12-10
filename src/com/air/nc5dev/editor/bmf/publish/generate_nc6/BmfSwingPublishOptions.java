package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import org.dom4j.Element;

import javax.lang.model.SourceVersion;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

public final class BmfSwingPublishOptions {
    public final Map<String, String> values;
    public final Set<String> features;

    public BmfSwingPublishOptions(Map<String, String> values, Set<String> features) {
        this.values = Map.copyOf(values);
        this.features = Set.copyOf(features);
    }

    public static BmfSwingPublishOptions legacy() {
        return new BmfSwingPublishOptions(Map.of(), Set.of("bpf", "maintain", "copy", "rowActions", "addRow",
                "insertRow", "deleteRow", "copyRow", "pasteRow"));
    }

    public boolean has(String feature) {
        return features.contains(feature);
    }

    public String value(String key, String fallback) {
        String text = values.get(key);
        return text == null || text.isBlank() ? fallback : text;
    }

    public Map<String, Object> sourceFlags() {
        Map<String, Object> flags = new LinkedHashMap<>();
        for (String key : Set.of("maintain", "copy", "rowActions", "paging", "print", "workflow", "related", "bpf", "design",
                "addRow", "insertRow", "deleteRow", "copyRow", "pasteRow")) {
            flags.put(key, has(key));
        }
        return flags;
    }

    public void validate(BmfCanvasDocument model, Element main, BmfSwingNodePlan.Kind kind) {
        for (String key : Set.of("clientPackage", "servicePackage", "implementationPackage")) {
            String name = value(key, "");
            if (!name.isEmpty() && !SourceVersion.isName(name)) {
                throw new IllegalArgumentException("Java 包名无效：" + name);
            }
        }
        for (String key : Set.of("interface", "implementation", "billType", "queryMethod",
                "saveMethod", "deleteMethod", "workflowMethod")) {
            String name = value(key, "");
            if (!name.isEmpty() && !name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                throw new IllegalArgumentException("名称无效：" + name);
            }
            if (!name.isEmpty() && SourceVersion.isKeyword(name)) {
                throw new IllegalArgumentException("不能使用 Java 关键字：" + name);
            }
        }
        Set<String> methods = new java.util.HashSet<>();
        methods.add(value("queryMethod", "query"));
        if ((has("maintain") && (!methods.add(value("saveMethod", "save")) || !methods.add(value("deleteMethod", "delete"))))
                || (has("workflow") && !methods.add(value("workflowMethod", "workflow")))
                || (has("related") && !methods.add("findByPrimaryKey"))) {
            throw new IllegalArgumentException("请为所选的服务操作配置不同的方法名");
        }
        if ((has("workflow") || has("billRegistration")) && value("billType", "").isEmpty()) {
            throw new IllegalArgumentException("启用流程动作或单据注册时请填写单据类型");
        }
        if (has("workflow") && !has("maintain")) {
            throw new IllegalArgumentException("流程动作需要启用单据维护");
        }
        if (!value("language", "").isEmpty() && !value("language", "").matches("[A-Za-z0-9_-]+(?:\\s*[,，]\\s*[A-Za-z0-9_-]+)*")) {
            throw new IllegalArgumentException("语言编码无效，请使用逗号分隔语言编码");
        }
        for (String key : Set.of("functionResource", "menuResource")) {
            String name = value(key, "");
            if (!name.isEmpty() && !name.matches("[A-Za-z0-9_.-]+")) {
                throw new IllegalArgumentException("语言或资源编码无效：" + name);
            }
            if (name.equals(".") || name.equals("..")) {
                throw new IllegalArgumentException("语言或资源编码无效：" + name);
            }
        }
        if (kind == BmfSwingNodePlan.Kind.TREE_CARD) {
            requireField(model, main, value("parentField", "pid"), "树父字段");
            requireField(model, main, value("treeLabel", "name"), "树显示字段");
        }
        if (!value("billDate", "").isEmpty()) {
            requireField(model, main, value("billDate", ""), "单据日期字段");
        }
    }

    private static void requireField(BmfCanvasDocument model, Element main, String name, String label) {
        if (model.items(main).stream().noneMatch(item -> name.equals(attr(item, "name")))) {
            throw new IllegalArgumentException(label + "在主实体中不存在：" + name);
        }
    }
}

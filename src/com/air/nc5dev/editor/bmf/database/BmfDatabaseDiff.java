package com.air.nc5dev.editor.bmf.database;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;

import org.dom4j.Attribute;
import org.dom4j.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEntity;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEnum;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.label;

/**
 * 数据库快照与本地草稿的字段级差异。 <br>
 * Field-level differences between the database snapshot and the local draft. <br>
 * <br>
 * 只比对结构（类型、长度、必填、缺省值、显示名），不做整文件覆盖；删除类差异只提示，不自动执行。
 */
public final class BmfDatabaseDiff {
    private BmfDatabaseDiff() {
    }

    /** 一项差异。copyKeys 非空表示可以把数据库值写回本地。 */
    public static final class Change {
        final String kind;
        final Element node;
        final Element field;
        final Element remoteField;
        final String object;
        final String member;
        final String localValue;
        final String remoteValue;
        final String[] copyKeys;
        boolean selected = true;

        Change(String kind, Element node, Element field, Element remoteField, String object, String member,
               String localValue, String remoteValue, String[] copyKeys) {
            this.kind = kind;
            this.node = node;
            this.field = field;
            this.remoteField = remoteField;
            this.object = object;
            this.member = member;
            this.localValue = localValue;
            this.remoteValue = remoteValue;
            this.copyKeys = copyKeys;
        }

        boolean applicable() {
            return copyKeys != null && field != null && remoteField != null;
        }

        /** 追加/删除类差异：由现有「合并新增项」处理，或只提示。 */
        boolean addition() {
            return kind.startsWith("新增");
        }
    }

    private static final String[] TYPE_KEYS =
            {"dataType", "dataTypeStyle", "typeDisplayName", "typeName", "dbtype", "fieldType"};
    private static final String[] STORAGE_KEYS = {"length", "precise"};
    private static final String[] REQUIRED_KEYS = {"isNullable", "nullable"};
    private static final String[] DEFAULT_KEYS = {"defaultValue"};
    private static final String[] LABEL_KEYS = {"displayName"};
    private static final String[] ENUM_KEYS = {"enumDisplay", "description"};

    public static List<Change> compare(BmfCanvasDocument local, BmfCanvasDocument remote) {
        List<Change> changes = new ArrayList<>();
        if (remote == null) return changes;
        Map<String, Element> remoteById = new LinkedHashMap<>();
        Map<String, Element> remoteByName = new LinkedHashMap<>();
        for (Element node : remote.nodes()) {
            remoteById.put(attr(node, "id"), node);
            String name = nodeKey(node);
            if (name != null) remoteByName.put(name, node);
        }
        for (Element node : local.nodes()) {
            Element match = remoteById.get(attr(node, "id"));
            if (match != null && !match.getName().equalsIgnoreCase(node.getName())) match = null;
            if (match == null) {
                String name = nodeKey(node);
                Element byName = name == null ? null : remoteByName.get(name);
                if (byName != null && byName.getName().equalsIgnoreCase(node.getName())) match = byName;
            }
            if (match == null) {
                changes.add(new Change("本地多出" + kindName(node), node, null, null, label(node), "",
                        "本地存在", "数据库无", null));
                continue;
            }
            remoteById.remove(attr(match, "id"));
            if (isEntity(node) && isEntity(match)) compareEntity(node, match, changes);
            else if (isEnum(node) && isEnum(match)) compareEnum(node, match, changes);
        }
        for (Element node : remoteById.values()) {
            if (!isEntity(node) && !isEnum(node)) continue;
            changes.add(new Change("新增" + kindName(node), null, null, node, label(node), "",
                    "数据库有", "本地无", null));
        }
        return changes;
    }

    private static void compareEntity(Element local, Element remote, List<Change> changes) {
        String object = label(local);
        Map<String, Element> remoteById = new LinkedHashMap<>();
        Map<String, Element> remoteByName = new LinkedHashMap<>();
        for (Element field : items(remote)) {
            remoteById.put(attr(field, "id"), field);
            String name = memberKey(field);
            if (name != null) remoteByName.put(name, field);
        }
        for (Element field : items(local)) {
            Element match = remoteById.get(attr(field, "id"));
            if (match == null) {
                String name = memberKey(field);
                match = name == null ? null : remoteByName.get(name);
            }
            if (match == null) {
                changes.add(new Change("本地多出字段", local, field, null, object, label(field),
                        "本地存在", "数据库无", null));
                continue;
            }
            remoteById.remove(attr(match, "id"));
            compareField(local, field, match, object, changes);
        }
        for (Element field : remoteById.values()) {
            changes.add(new Change("新增字段", local, null, field, object, label(field), "数据库有", "本地无", null));
        }
    }

    private static void compareField(Element entity, Element local, Element remote, String object,
                                     List<Change> changes) {
        String member = label(local);
        String type = text(local, "dataType");
        if (!type.equals(text(remote, "dataType"))) {
            changes.add(new Change("字段类型", entity, local, remote, object, member, typeName(local),
                    typeName(remote), TYPE_KEYS));
        }
        String storage = storage(local);
        if (!storage.equals(storage(remote))) {
            changes.add(new Change("长度/精度", entity, local, remote, object, member, storage, storage(remote),
                    STORAGE_KEYS));
        }
        String required = required(local) ? "必填" : "可空";
        if (!required.equals(required(remote) ? "必填" : "可空")) {
            changes.add(new Change("必填", entity, local, remote, object, member, required,
                    required(remote) ? "必填" : "可空", REQUIRED_KEYS));
        }
        String defaultValue = blank(text(local, "defaultValue"));
        if (!defaultValue.equals(blank(text(remote, "defaultValue")))) {
            changes.add(new Change("缺省值", entity, local, remote, object, member, defaultValue,
                    blank(text(remote, "defaultValue")), DEFAULT_KEYS));
        }
        String display = blank(attr(local, "displayName"));
        if (!display.equals(blank(attr(remote, "displayName")))) {
            changes.add(new Change("显示名", entity, local, remote, object, member, display,
                    blank(attr(remote, "displayName")), LABEL_KEYS));
        }
    }

    private static void compareEnum(Element local, Element remote, List<Change> changes) {
        String object = label(local);
        Map<String, Element> remoteByValue = new LinkedHashMap<>();
        for (Element item : items(remote)) remoteByValue.put(text(item, "enumValue"), item);
        for (Element item : items(local)) {
            Element match = remoteByValue.remove(text(item, "enumValue"));
            if (match == null) {
                changes.add(new Change("本地多出枚举值", local, item, null, object, text(item, "enumValue"),
                        "本地存在", "数据库无", null));
                continue;
            }
            String display = blank(attr(item, "enumDisplay"));
            if (!display.equals(blank(attr(match, "enumDisplay")))) {
                changes.add(new Change("枚举显示名", local, item, match, object, text(item, "enumValue"), display,
                        blank(attr(match, "enumDisplay")), ENUM_KEYS));
            }
        }
        for (Element item : remoteByValue.values()) {
            changes.add(new Change("新增枚举值", local, null, item, object, text(item, "enumValue"),
                    "数据库有", "本地无", null));
        }
    }

    /** 把选中的差异写回本地草稿，返回实际覆盖的项数。 */
    public static int apply(BmfCanvasDocument document, List<Change> changes) {
        int applied = 0;
        for (Change change : changes) {
            if (!change.selected || !change.applicable()) continue;
            boolean typeChanged = false;
            for (String key : change.copyKeys) {
                Attribute remote = attribute(change.remoteField, key);
                if (remote == null) continue;
                value(change.field, key, remote.getValue());
                if ("dataType".equalsIgnoreCase(key)) typeChanged = true;
            }
            if (typeChanged) document.ensureTypeDependency(attr(change.field, "dataType"));
            applied++;
        }
        return applied;
    }

    static List<Change> selected(List<Change> changes) {
        List<Change> result = new ArrayList<>();
        for (Change change : changes) {
            if (change.selected && change.applicable()) result.add(change);
        }
        return result;
    }

    private static List<Element> items(Element node) {
        Element list = node.element(isEnum(node) ? "enumitemlist" : "attributelist");
        if (list == null) return List.of();
        List<Element> items = new ArrayList<>(list.elements(isEnum(node) ? "enumitem" : "attribute"));
        items.sort(java.util.Comparator.comparingInt(item -> BmfCanvasDocument.integer(item, "sequence", Integer.MAX_VALUE)));
        return items;
    }

    private static String nodeKey(Element node) {
        String name = attr(node, "name").trim();
        return name.isEmpty() ? null : node.getName().toLowerCase(Locale.ROOT) + ":" + name.toLowerCase(Locale.ROOT);
    }

    private static String memberKey(Element field) {
        String name = attr(field, "name").trim();
        if (name.isEmpty()) name = attr(field, "fieldName").trim();
        return name.isEmpty() ? null : name.toLowerCase(Locale.ROOT);
    }

    private static String kindName(Element node) {
        return isEnum(node) ? "枚举" : "实体";
    }

    private static String typeName(Element field) {
        String id = text(field, "dataType");
        com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum type =
                com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum.ofType(id);
        return type == null ? blank(id) : type.getTypeDisplayName();
    }

    private static boolean required(Element field) {
        return "false".equalsIgnoreCase(attr(field, "isNullable"))
                || "false".equalsIgnoreCase(attr(field, "nullable"));
    }

    private static String storage(Element field) {
        String length = text(field, "length");
        String precise = text(field, "precise");
        if (length.isEmpty() && precise.isEmpty()) return "默认";
        return length + (precise.isEmpty() ? "" : "," + precise);
    }

    private static String text(Element element, String key) {
        return attr(element, key).trim();
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? "（空）" : value;
    }

    private static Attribute attribute(Element element, String name) {
        Attribute attribute = element.attribute(name);
        if (attribute != null) return attribute;
        for (Attribute candidate : element.attributes()) {
            if (candidate.getName().equalsIgnoreCase(name)) return candidate;
        }
        return null;
    }

    /** 按 XML 中的实际属性名写入，避免大小写不敏感匹配到的属性被新开一份。 */
    private static void value(Element element, String key, String value) {
        Attribute existing = attribute(element, key);
        element.addAttribute(existing == null ? key : existing.getName(), value == null ? "" : value);
    }
}

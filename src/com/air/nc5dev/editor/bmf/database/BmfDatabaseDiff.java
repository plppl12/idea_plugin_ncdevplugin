package com.air.nc5dev.editor.bmf.database;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;

import org.dom4j.Attribute;
import org.dom4j.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attrIgnoreCase;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEntity;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEnum;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.label;

/**
 * 数据库快照与本地草稿的结构差异：实体、字段、引用、实现、枚举。 <br>
 * Structural differences between the database snapshot and the local draft. <br>
 * <br>
 * 只比对结构（类型、长度、必填、缺省值、显示名、引用目标、实现关系等），不做整文件覆盖；删除类差异只提示，不自动执行。
 */
public final class BmfDatabaseDiff {
    private BmfDatabaseDiff() {
    }

    /** 一项差异。copyKeys 非空表示可以把数据库值写回本地；objectCode 供界面「对象编码」列显示。 */
    public static final class Change {
        final String kind;
        final Element node;
        final Element field;
        final Element remoteField;
        final String object;
        final String objectCode;
        final String member;
        final String localValue;
        final String remoteValue;
        final String[] copyKeys;
        boolean selected = true;

        Change(String kind, Element node, Element field, Element remoteField, String object, String member,
               String localValue, String remoteValue, String[] copyKeys, String objectCode) {
            this.kind = kind;
            this.node = node;
            this.field = field;
            this.remoteField = remoteField;
            this.object = object;
            this.member = member;
            this.localValue = localValue;
            this.remoteValue = remoteValue;
            this.copyKeys = copyKeys;
            this.objectCode = objectCode;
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
        return compare(local, remote, id -> id);
    }

    /** refResolver 只用于引用节点「对象编码」列的显示文本，不影响 copyKeys 与写回逻辑。 */
    public static List<Change> compare(BmfCanvasDocument local, BmfCanvasDocument remote,
                                       Function<String, String> refResolver) {
        Function<String, String> resolver = refResolver == null ? id -> id : refResolver;
        List<Change> changes = new ArrayList<>();
        if (remote == null) return changes;
        Map<String, Element> remoteById = new LinkedHashMap<>();
        Map<String, Element> remoteByName = new LinkedHashMap<>();
        Map<String, Element> remoteRefs = new LinkedHashMap<>();
        for (Element node : remote.nodes()) {
            remoteById.put(attr(node, "id"), node);
            String name = nodeKey(node);
            if (name != null) remoteByName.put(name, node);
            // 引用节点由数据库快照动态生成，id/name 都是每次重算的展示值；
            // 只有 refId 是稳定的业务标识，按它匹配才不会整片误报差异。
            if (isReferenceNode(node)) {
                String refId = referenceId(node);
                if (!refId.isEmpty()) remoteRefs.put(refId.toLowerCase(Locale.ROOT), node);
            }
        }
        for (Element node : local.nodes()) {
            String kind = kindName(node);
            if (kind == null) continue;
            if (isReferenceNode(node)) {
                String refId = referenceId(node);
                Element refMatch = refId.isEmpty() ? null
                        : remoteRefs.remove(refId.toLowerCase(Locale.ROOT));
                if (refMatch == null) {
                    changes.add(new Change("本地多出引用", node, null, null, label(node), refId,
                            "本地存在", "数据库无", null, objectCode(node, resolver)));
                    continue;
                }
                remoteById.remove(attr(refMatch, "id"));
                continue;
            }
            Element match = remoteById.get(attr(node, "id"));
            if (match != null && !match.getName().equalsIgnoreCase(node.getName())) match = null;
            if (match == null) {
                String name = nodeKey(node);
                Element byName = name == null ? null : remoteByName.get(name);
                if (byName != null && byName.getName().equalsIgnoreCase(node.getName())) match = byName;
            }
            if (match == null) {
                changes.add(new Change("本地多出" + kind, node, null, null, label(node), "",
                        "本地存在", "数据库无", null, objectCode(node, resolver)));
                continue;
            }
            remoteById.remove(attr(match, "id"));
            if (isEntity(node) && isEntity(match)) compareEntity(node, match, changes);
            else if (isEnum(node) && isEnum(match)) compareEnum(node, match, changes);
            else if (isImplementationNode(node) && isImplementationNode(match)) compareImplementation(node, match, changes);
        }
        for (Element node : remoteById.values()) {
            String kind = kindName(node);
            if (kind == null) continue;
            changes.add(new Change("新增" + kind, null, null, node, label(node), referenceId(node),
                    "数据库有", "本地无", null, objectCode(node, resolver)));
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
                        "本地存在", "数据库无", null, code(field)));
                continue;
            }
            remoteById.remove(attr(match, "id"));
            compareField(local, field, match, object, changes);
        }
        for (Element field : remoteById.values()) {
            changes.add(new Change("新增字段", local, null, field, object, label(field), "数据库有", "本地无", null,
                    code(field)));
        }
    }

    private static void compareField(Element entity, Element local, Element remote, String object,
                                     List<Change> changes) {
        String member = label(local);
        String fieldCode = code(local);
        String type = text(local, "dataType");
        if (!type.equals(text(remote, "dataType"))) {
            changes.add(new Change("字段类型", entity, local, remote, object, member, typeName(local),
                    typeName(remote), TYPE_KEYS, fieldCode));
        }
        String storage = storage(local);
        String remoteStorage = storage(remote);
        if (!storageKey(local).equals(storageKey(remote))) {
            changes.add(new Change("长度/精度", entity, local, remote, object, member, storage, remoteStorage,
                    STORAGE_KEYS, fieldCode));
        }
        String required = required(local) ? "必填" : "可空";
        if (!required.equals(required(remote) ? "必填" : "可空")) {
            changes.add(new Change("必填", entity, local, remote, object, member, required,
                    required(remote) ? "必填" : "可空", REQUIRED_KEYS, fieldCode));
        }
        String defaultValue = blank(defaultValue(local));
        String remoteDefaultValue = blank(defaultValue(remote));
        if (!defaultValue.equals(remoteDefaultValue)) {
            changes.add(new Change("缺省值", entity, local, remote, object, member, defaultValue,
                    remoteDefaultValue, DEFAULT_KEYS, fieldCode));
        }
        String display = blank(attr(local, "displayName"));
        if (!display.equals(blank(attr(remote, "displayName")))) {
            changes.add(new Change("显示名", entity, local, remote, object, member, display,
                    blank(attr(remote, "displayName")), LABEL_KEYS, fieldCode));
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
                        "本地存在", "数据库无", null, text(item, "enumValue")));
                continue;
            }
            String display = blank(attr(item, "enumDisplay"));
            if (!display.equals(blank(attr(match, "enumDisplay")))) {
                changes.add(new Change("枚举显示名", local, item, match, object, text(item, "enumValue"), display,
                        blank(attr(match, "enumDisplay")), ENUM_KEYS, text(item, "enumValue")));
            }
        }
        for (Element item : remoteByValue.values()) {
            changes.add(new Change("新增枚举值", local, null, item, object, text(item, "enumValue"),
                    "数据库有", "本地无", null, text(item, "enumValue")));
        }
    }

    /** 引用节点唯一稳定的业务标识；数据库快照每次生成的 id/name/显示名都不可用于匹配。 */
    private static String referenceId(Element node) {
        return attrIgnoreCase(node, "refId").trim();
    }

    /** 实现配置：比对实体 busiitfs/itfid、busimaps/busimap 与 connectlist/busiitfconnection。 */
    private static void compareImplementation(Element local, Element remote, List<Change> changes) {
        String object = label(local);
        String entityCode = code(local);
        compareKeys(implementationIds(local), implementationIds(remote), "本地多出实现", "新增实现",
                local, object, entityCode, changes);
        compareKeys(implementationLinks(local), implementationLinks(remote), "本地多出实现关系", "新增实现关系",
                local, object, entityCode, changes);
        compareKeys(implementationMappings(local), implementationMappings(remote), "本地多出实现映射", "新增实现映射",
                local, object, entityCode, changes);
    }

    private static void compareKeys(Set<String> localKeys, Set<String> remoteKeys, String localKind, String remoteKind,
                                    Element node, String object, String objectCode, List<Change> changes) {
        Set<String> remaining = new LinkedHashSet<>(remoteKeys);
        for (String key : localKeys) {
            if (!remaining.remove(key)) {
                changes.add(new Change(localKind, node, null, null, object, key,
                        "本地存在", "数据库无", null, objectCode));
            }
        }
        for (String key : remaining) {
            changes.add(new Change(remoteKind, node, null, null, object, key,
                    "数据库有", "本地无", null, objectCode));
        }
    }

    private static Set<String> implementationIds(Element entity) {
        Set<String> ids = new LinkedHashSet<>();
        Element section = entity.element("busiitfs");
        if (section == null) return ids;
        for (Element entry : section.elements("itfid")) {
            String id = entry.getTextTrim();
            if (!id.isEmpty()) ids.add(id);
        }
        return ids;
    }

    private static Set<String> implementationMappings(Element entity) {
        Set<String> keys = new LinkedHashSet<>();
        Element section = entity.element("busimaps");
        if (section == null) return keys;
        for (Element map : section.elements("busimap")) {
            String interfaceId = attrIgnoreCase(map, "busiitfid");
            String propertyId = attrIgnoreCase(map, "busiitfattrid");
            String fieldId = attrIgnoreCase(map, "attrid");
            String path = attrIgnoreCase(map, "attrpath");
            if (interfaceId.isEmpty() && propertyId.isEmpty() && fieldId.isEmpty() && path.isEmpty()) continue;
            keys.add(interfaceId + "|" + propertyId + "|" + fieldId + "|" + path);
        }
        return keys;
    }

    private static Set<String> implementationLinks(Element entity) {
        Set<String> links = new LinkedHashSet<>();
        String id = attr(entity, "id");
        if (id.isEmpty()) return links;
        var document = entity.getDocument();
        Element root = document == null ? null : document.getRootElement();
        Element connectlist = root == null ? null : root.element("connectlist");
        if (connectlist == null) return links;
        for (Element link : connectlist.elements("busiitfconnection")) {
            String source = attr(link, "source");
            String realSource = attr(link, "realsource");
            if (!id.equals(source) && !id.equals(realSource)) continue;
            String target = attr(link, "realtarget");
            if (target.isEmpty()) target = attr(link, "target");
            if (!target.isEmpty()) links.add(target);
        }
        return links;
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

    /** 按节点标签分类；注释等不参与差异对比的节点返回 null。 */
    private static String kindName(Element node) {
        String tag = node.getName().toLowerCase(Locale.ROOT);
        if ("entity".equals(tag)) return "实体";
        if ("enumerate".equals(tag)) return "枚举";
        if ("reference".equals(tag)) return "引用";
        if (isImplementationNode(node)) return "实现";
        return null;
    }

    private static boolean isReferenceNode(Element node) {
        return "reference".equalsIgnoreCase(node.getName());
    }

    private static boolean isImplementationNode(Element node) {
        String tag = node.getName().toLowerCase(Locale.ROOT);
        return "busiiterface".equals(tag) || "busiinterface".equals(tag);
    }

    /** 大小写不敏感取 name 属性，作为对象编码。 */
    private static String code(Element element) {
        return attrIgnoreCase(element, "name").trim();
    }

    /** 优先用 refResolver 得到可读名称，其次取 displayName 去掉「引用：」前缀，再退 refId / fullClassName。 */
    private static String referenceCode(Element node, Function<String, String> resolver) {
        String refId = attrIgnoreCase(node, "refId").trim();
        if (!refId.isEmpty() && resolver != null) {
            String resolved = resolver.apply(refId);
            if (resolved != null && !resolved.trim().isEmpty()) return resolved.trim();
        }
        String display = attrIgnoreCase(node, "displayName").trim();
        String prefix = "引用：";
        if (display.startsWith(prefix)) {
            String name = display.substring(prefix.length()).trim();
            if (!name.isEmpty()) return name;
        }
        return refId.isEmpty() ? attrIgnoreCase(node, "fullClassName").trim() : refId;
    }

    private static String objectCode(Element node, Function<String, String> resolver) {
        return isReferenceNode(node) ? referenceCode(node, resolver) : code(node);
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

    /** 比较键：空的小数位等价于 0，空的长度也按 0 处理（数据库字典未设置时返回 0）。 */
    private static String storageKey(Element field) {
        return number(text(field, "length")) + "," + number(text(field, "precise"));
    }

    private static String number(String value) {
        return value == null || value.isBlank() ? "0" : value;
    }

    private static String text(Element element, String key) {
        return attr(element, key).trim();
    }

    /** BMF 中缺省值 "~" 表示没有缺省值，比较时按空值处理。 */
    private static String defaultValue(Element field) {
        String value = text(field, "defaultValue");
        return "~".equals(value) ? "" : value;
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

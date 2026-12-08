package com.air.nc5dev.editor.common;

import com.air.nc5dev.util.PinyinSearchUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Generic data factories and pure filtering helpers for the shared picker dialogs. */
public final class SearchPickers {
    private SearchPickers() {
    }

    /** Returns an immutable flat list, dropping nulls and duplicate keys. */
    public static List<PickerItem> fromItems(List<PickerItem> items) {
        return normalize(items, false);
    }

    /** Returns an immutable tree list; orphans and cycles are attached to the root. */
    public static List<PickerItem> fromTreeItems(List<PickerItem> items) {
        return normalize(items, true);
    }

    /** Creates flat options from fixed enum-like values. */
    public static List<PickerItem> fromEnums(String[] values) {
        if (values == null || values.length == 0) {
            return Collections.emptyList();
        }
        List<PickerItem> result = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                result.add(new PickerItem(value, value, ""));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Table filtering: case-insensitive substring match over key, label and detail. */
    public static List<PickerItem> filterTable(List<PickerItem> items, String query) {
        List<PickerItem> normalized = normalize(items, false);
        if (isBlank(query)) {
            return normalized;
        }
        List<PickerItem> result = new ArrayList<>();
        for (PickerItem item : normalized) {
            if (matches(item, query)) {
                result.add(item);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Tree filtering: returns matched items plus every ancestor required to reach them.
     * Parent links are normalized first, so malformed hierarchies never loop.
     */
    public static List<PickerItem> filterTree(List<PickerItem> items, String query) {
        List<PickerItem> normalized = normalize(items, true);
        if (isBlank(query)) {
            return normalized;
        }
        Map<String, PickerItem> byKey = new LinkedHashMap<>();
        for (PickerItem item : normalized) {
            byKey.put(item.key(), item);
        }
        Set<String> required = new HashSet<>();
        for (PickerItem item : normalized) {
            if (!matches(item, query)) {
                continue;
            }
            String cursor = item.key();
            Set<String> guard = new HashSet<>();
            while (cursor != null && guard.add(cursor)) {
                PickerItem current = byKey.get(cursor);
                if (current == null) {
                    break;
                }
                required.add(cursor);
                cursor = current.parentKey();
            }
        }
        List<PickerItem> result = new ArrayList<>();
        for (PickerItem item : normalized) {
            if (required.contains(item.key())) {
                result.add(item);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Returns true when any visible field contains the query. */
    public static boolean matches(PickerItem item, String query) {
        if (item == null || isBlank(query)) {
            return item != null;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        return contains(item.key(), needle) || contains(item.label(), needle) || contains(item.detail(), needle);
    }

    private static List<PickerItem> normalize(List<PickerItem> items, boolean tree) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, PickerItem> byKey = new LinkedHashMap<>();
        for (PickerItem item : items) {
            if (item != null && !item.key().isEmpty() && !byKey.containsKey(item.key())) {
                byKey.put(item.key(), item);
            }
        }
        if (!tree) {
            return Collections.unmodifiableList(new ArrayList<>(byKey.values()));
        }
        Map<String, String> parents = new LinkedHashMap<>();
        for (Map.Entry<String, PickerItem> entry : byKey.entrySet()) {
            String parent = entry.getValue().parentKey();
            if (parent == null || parent.equals(entry.getKey()) || !byKey.containsKey(parent)) {
                parent = null;
            }
            parents.put(entry.getKey(), parent);
        }
        for (String key : new ArrayList<>(parents.keySet())) {
            Set<String> seen = new HashSet<>();
            seen.add(key);
            String cursor = parents.get(key);
            while (cursor != null) {
                if (!seen.add(cursor)) {
                    parents.put(key, null);
                    break;
                }
                cursor = parents.get(cursor);
            }
        }
        List<PickerItem> result = new ArrayList<>();
        for (Map.Entry<String, PickerItem> entry : byKey.entrySet()) {
            PickerItem original = entry.getValue();
            result.add(new PickerItem(original.key(), original.label(), original.detail(),
                    parents.get(entry.getKey()), original.writeBack()));
        }
        return Collections.unmodifiableList(result);
    }

    private static boolean contains(String value, String needle) {
        if (value == null) return false;
        // 字段扩展为「原文 + 全拼 + 首字母」，中文、全拼、首字母三种输入都能命中。
        // needle 在 matches 中已 trim + 小写；此处保持原文匹配不变，仅额外放开拼音。
        String searchable = PinyinSearchUtil.searchable(value).toLowerCase(Locale.ROOT);
        if (searchable.contains(needle)) return true;
        // 全拼可检索串按字用空格分隔（ying yong fen lei），用户常连写输入（yingyongfenlei）。
        // 去掉双方空白后再比较，覆盖连写全拼/首字母；中文与带空格输入仍由上面的原始比较覆盖。
        return searchable.replaceAll("\\s+", "").contains(needle.replaceAll("\\s+", ""));
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

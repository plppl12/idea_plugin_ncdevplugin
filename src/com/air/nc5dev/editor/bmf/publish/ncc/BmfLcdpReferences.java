package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.util.NcSearchQuery;
import com.air.nc5dev.util.PinyinSearchUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

final class BmfLcdpReferences {
    enum Kind { APP_CATEGORY, MOBILE_APP_CATEGORY, PARENT_MENU, USER_DEF_CATEGORY, PUBLISHED_APP, ORG_TYPE }

    static final class Choice {
        final String key;
        final String value;
        final String code;
        final String name;
        final String scope;
        final String parent;
        final String path;
        /** 官方参照中的 dap_dapsystem 模块是分组节点，不能作为最终 appclass 值写回。 */
        final boolean group;

        Choice(String key, String value, String code, String name, String scope, String parent, String path) {
            this(key, value, code, name, scope, parent, path, "DAP".equals(scope));
        }

        Choice(String key, String value, String code, String name, String scope, String parent, String path,
               boolean group) {
            this.key = clean(key);
            this.value = clean(value);
            this.code = clean(code);
            this.name = clean(name);
            this.scope = clean(scope);
            this.parent = clean(parent);
            this.path = clean(path);
            this.group = group;
        }

        String label() {
            if (code.isEmpty() || code.equals(name)) {
                return name;
            }
            return name.isEmpty() ? code : code + " / " + name;
        }

        @Override
        public String toString() {
            return name.isEmpty() ? value : name;
        }
    }

    private BmfLcdpReferences() {
    }

    static List<Choice> load(Connection connection, Kind kind, String component) throws SQLException {
        List<Choice> choices = new ArrayList<>();
        try (var query = connection.prepareStatement(BmfLcdpTemplates.render("configuration-references.sql", Map.of("kind", kind.name())))) {
            query.setQueryTimeout(20);
            if (kind == Kind.PUBLISHED_APP) {
                query.setString(1, component);
            }
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    Choice choice = new Choice(rows.getString(1), rows.getString(2), rows.getString(3),
                            rows.getString(4), rows.getString(5), rows.getString(6), "");
                    if (!choice.value.isEmpty()) {
                        choices.add(choice);
                    }
                }
            }
        }
        return kind == Kind.PARENT_MENU || kind == Kind.APP_CATEGORY || kind == Kind.MOBILE_APP_CATEGORY
                ? withPaths(choices, kind) : choices;
    }

    static List<Choice> search(List<Choice> choices, String text) {
        var query = new NcSearchQuery(text);
        return choices.stream().map(choice -> Map.entry(choice,
                        // 每个字段同时传原始值与拼音扩展值：原始值保留中文精确匹配的原有打分，
                        // 扩展值让全拼/首字母命中；NcSearchQuery 的 folded 逻辑会去掉分隔符，
                        // 因此连写全拼（yingyongfenlei）与首字母（yyfl）均可匹配。
                        // 只在本调用点扩展，不触碰 NcSearchQuery 的 SQL 生成与其它调用方。
                        query.score(
                                choice.code, PinyinSearchUtil.searchable(choice.code),
                                choice.name, PinyinSearchUtil.searchable(choice.name),
                                choice.path, PinyinSearchUtil.searchable(choice.path),
                                choice.scope, PinyinSearchUtil.searchable(choice.scope),
                                choice.value, PinyinSearchUtil.searchable(choice.value))))
                .filter(row -> row.getValue() >= 0)
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .map(Map.Entry::getKey).collect(Collectors.toList());
    }

    private static List<Choice> withPaths(List<Choice> choices, Kind kind) {
        Map<String, Choice> byKey = new LinkedHashMap<>();
        boolean menu = kind == Kind.PARENT_MENU;
        boolean category = kind == Kind.APP_CATEGORY || kind == Kind.MOBILE_APP_CATEGORY;
        for (Choice choice : choices) {
            // 应用分类的 parent_id 存的是父节点 code（dap_dapsystem.moduleid 或
            // sm_appregister.code），而 pk_appregister 与父子关系无关；必须按 code 建索引。
            String index = category ? choice.code : menu ? choice.scope + "/" + choice.value : choice.key;
            byKey.put(index, choice);
        }
        List<Choice> result = new ArrayList<>();
        for (Choice choice : choices) {
            var visited = new HashSet<String>();
            var names = new java.util.ArrayDeque<String>();
            for (Choice current = choice; current != null && visited.add(current.key);
                 current = byKey.get(category ? current.parent
                         : menu ? choice.scope + "/" + current.parent : current.parent)) {
                names.addFirst(current.name.isEmpty() ? current.code : current.name);
            }
            result.add(new Choice(choice.key, choice.value, choice.code, choice.name, choice.scope, choice.parent,
                    String.join(" / ", names), choice.group));
        }
        return result;
    }

    private static String clean(String value) {
        return Objects.toString(value, "").trim();
    }
}

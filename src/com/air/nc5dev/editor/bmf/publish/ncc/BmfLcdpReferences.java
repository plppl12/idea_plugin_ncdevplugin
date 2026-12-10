package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.util.NcSearchQuery;
import com.air.nc5dev.util.PinyinSearchUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

public class BmfLcdpReferences {
    enum Kind {APP_CATEGORY, MOBILE_APP_CATEGORY, PARENT_MENU, USER_DEF_CATEGORY, PUBLISHED_APP, ORG_TYPE}

    /**
     * 显式写出访问器，保持与 Lombok @Getter/@Setter/@Accessors(chain = true) 完全一致的二进制接口，
     * 避免命令行 javac 在没有 Lombok 注解处理器时无法单独编译本类。
     */
    public static class Choice {
        String key;
        String value;
        String code;
        String name;
        String scope;
        String parent;
        String path;
        String entity;
        /**
         * 官方参照中的 dap_dapsystem 模块是分组节点，不能作为最终 appclass 值写回。
         */
        boolean group;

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

        public String getKey() {
            return key;
        }

        public Choice setKey(String key) {
            this.key = key;
            return this;
        }

        public String getValue() {
            return value;
        }

        public Choice setValue(String value) {
            this.value = value;
            return this;
        }

        public String getCode() {
            return code;
        }

        public Choice setCode(String code) {
            this.code = code;
            return this;
        }

        public String getName() {
            return name;
        }

        public Choice setName(String name) {
            this.name = name;
            return this;
        }

        public String getScope() {
            return scope;
        }

        public Choice setScope(String scope) {
            this.scope = scope;
            return this;
        }

        public String getParent() {
            return parent;
        }

        public Choice setParent(String parent) {
            this.parent = parent;
            return this;
        }

        public String getPath() {
            return path;
        }

        public Choice setPath(String path) {
            this.path = path;
            return this;
        }

        public String getEntity() {
            return entity;
        }

        public Choice setEntity(String entity) {
            this.entity = entity;
            return this;
        }

        public boolean isGroup() {
            return group;
        }

        public Choice setGroup(boolean group) {
            this.group = group;
            return this;
        }
    }

    /**
     * 参照查询 SQL 直接内嵌在 Java 里：这些 SQL 只用于 IDEA 插件界面查询数据库，
     * 不属于发布产物，不能放到 templates 里（模板只保留发布最终生成的 SQL/代码）。
     * 列序固定：1=key、2=value、3=code、4=name、5=scope、6=parent。
     */
    /**
     * 顶层模块子查询，供下面两种"应用分类"SQL 拼接使用：
     * 官方把 dap_dapsystem 顶/二级当分组节点（isleaf=N），不能写回 appclass，
     * 这里先取出顶层模块编码，用于区分分组与可选末级分类。
     */
    private static String MODULE_HELPER =
            "SELECT t.moduleid FROM dap_dapsystem t WHERE COALESCE(t.dr, 0) = 0 AND t.islightmodule = 'Y' "
                    + "AND (t.parentcode = '~' OR t.parentcode IS NULL)";

    private static String appCategorySql(String def1) {
        return "SELECT d.moduleid, d.moduleid, d.moduleid, COALESCE(d.systypename, d.systypecode), 'DAP', d.parentcode "
                + "FROM dap_dapsystem d WHERE COALESCE(d.dr, 0) = 0 AND d.islightmodule = 'Y' "
                + "AND (d.parentcode = '~' OR d.parentcode IS NULL OR (d.parentcode IN (" + MODULE_HELPER + ") "
                + "AND COALESCE(d.def1, ' ') " + def1 + " 'isMobile')) "
                + "UNION ALL "
                + "SELECT a.pk_appregister, a.code, a.code, a.name, COALESCE(a.own_module, ' '), a.parent_id "
                + "FROM sm_appregister a WHERE a.apptype NOT IN (1, 2) AND COALESCE(a.dr, 0) = 0";
    }

    /**
     * NCC 代码定制/PC 发布：发布弹框"应用分类"字段旁的选择按钮（"选择应用分类"）弹出的参照列表。
     * 取 PC 侧末级应用分类（def1 != 'isMobile'），含可展开的模块分组节点。
     */
    private static String APP_CATEGORY_SQL = appCategorySql("<>")
            + " ORDER BY 3, 4";

    /**
     * NCC 移动端发布：发布弹框"应用分类"字段的参照按钮，取移动端分类（def1='isMobile'）。
     * 与 {@link #APP_CATEGORY_SQL} 共用主体，仅 def1 条件相反。
     */
    private static String MOBILE_APP_CATEGORY_SQL = appCategorySql("=")
            + " AND (a.parent_id IN (SELECT m.moduleid FROM dap_dapsystem m WHERE COALESCE(m.dr, 0) = 0 "
            + "AND m.islightmodule = 'Y' AND COALESCE(m.def1, ' ') = 'isMobile') "
            + "OR a.parent_id IN (SELECT c.code FROM sm_appregister c WHERE COALESCE(c.dr, 0) = 0 "
            + "AND c.apptype NOT IN (1, 2) AND c.parent_id IN (SELECT m.moduleid FROM dap_dapsystem m "
            + "WHERE COALESCE(m.dr, 0) = 0 AND m.islightmodule = 'Y' AND COALESCE(m.def1, ' ') = 'isMobile'))) "
            + "ORDER BY 3, 4";

    /**
     * NCC PC 发布：发布弹框"上级菜单"字段旁的"选择上级菜单项"按钮弹出的参照列表。
     * 只列默认菜单组（sm_appmenureg.isdefault='Y'）下的菜单项。
     */
    private static String PARENT_MENU_SQL =
            "SELECT m.pk_menuitem, m.menuitemcode, m.menuitemcode, m.menuitemname, m.pk_menu, m.parentcode "
                    + "FROM sm_appmenuitem m WHERE COALESCE(m.dr, 0) = 0 AND EXISTS ("
                    + "SELECT 1 FROM sm_appmenureg r WHERE r.pk_menu = m.pk_menu AND r.isdefault = 'Y' "
                    + "AND COALESCE(r.dr, 0) = 0) ORDER BY m.menuitemcode, m.menuitemname";

    /**
     * NCC PC 发布：勾选"自定义项"后出现的"选择用户定义属性组分类"按钮弹出的参照列表。
     * 只列顶层规则（parent_id IS NULL）。
     */
    private static String USER_DEF_CATEGORY_SQL =
            "SELECT r.pk_userdefrule, r.pk_userdefrule, r.code, r.name, NULL, NULL FROM bd_userdefrule r "
                    + "WHERE r.parent_id IS NULL AND COALESCE(r.dr, 0) = 0 ORDER BY r.code, r.name";

    /**
     * NCC 代码定制：发布弹框顶部"从已发布应用新增"按钮弹出的参照列表。
     * 按当前组件 mdid 过滤已发布应用（apptype=1）；query 只需一个参数（component）。
     */
    private static String PUBLISHED_APP_SQL =
            "SELECT a.pk_appregister, a.code, a.code, a.name, a.own_module, a.parent_id "
                    + "FROM sm_appregister a WHERE a.apptype = 1 AND COALESCE(a.dr, 0) = 0 AND a.mdid = ? "
                    + "ORDER BY a.code, a.name";

    /**
     * NCC 代码定制/移动端：发布弹框"组织类型"下拉框的数据源，切换数据源时异步加载。
     * 列序与上面一致，但界面只读 name 作为下拉项。
     */
    private static String ORG_TYPE_SQL =
            "SELECT o.pk_orgtype, o.pk_orgtype, o.pk_orgtype, o.name, NULL, NULL FROM org_orgtype o "
                    + "WHERE COALESCE(o.dr, 0) = 0 ORDER BY o.name, o.pk_orgtype";

    private static String referenceSql(Kind kind) {
        switch (kind) {
            case APP_CATEGORY:
                return APP_CATEGORY_SQL;
            case MOBILE_APP_CATEGORY:
                return MOBILE_APP_CATEGORY_SQL;
            case PARENT_MENU:
                return PARENT_MENU_SQL;
            case USER_DEF_CATEGORY:
                return USER_DEF_CATEGORY_SQL;
            case PUBLISHED_APP:
                return PUBLISHED_APP_SQL;
            case ORG_TYPE:
                return ORG_TYPE_SQL;
            default:
                throw new IllegalArgumentException("未知参照类型：" + kind);
        }
    }

    private BmfLcdpReferences() {
    }

    public static List<Choice> load(Connection connection, Kind kind, String component) throws SQLException {
        List<Choice> choices = new ArrayList<>();
        try (var query = connection.prepareStatement(referenceSql(kind))) {
            query.setQueryTimeout(20);
            if (kind == Kind.PUBLISHED_APP) {
                query.setString(1, component);
            }
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    Choice choice = new Choice(rows.getString(1)
                            , rows.getString(2)
                            , rows.getString(3)
                            , rows.getString(4)
                            , rows.getString(5)
                            , rows.getString(6)
                            , ""
                    )
                            .setEntity(rows.getString(2));
                    if (!choice.value.isEmpty()) {
                        choices.add(choice);
                    }
                }
            }
        }
        return kind == Kind.PARENT_MENU || kind == Kind.APP_CATEGORY || kind == Kind.MOBILE_APP_CATEGORY
                ? withPaths(choices, kind) : choices;
    }

    public static List<Choice> search(List<Choice> choices, String text) {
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
                                choice.value, PinyinSearchUtil.searchable(choice.value),
                                choice.entity, PinyinSearchUtil.searchable(choice.entity)
                        )))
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

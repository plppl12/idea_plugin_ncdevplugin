package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.common.PickerItem;
import com.intellij.openapi.progress.ProgressIndicator;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Swing 发布对话框的参照数据源。集中管理 SQL、列映射与树形层级，
 * 由对话框在用户点击参照按钮时后台加载，避免对话框继续膨胀。
 *
 * <p><b>重要：本类是纯 NC6（UAP-STUDIO 6.5）实现。</b>NC6 没有 NCC 那套应用注册/
 * 菜单项/菜单组三张表，所有参照只使用 sm_funcregister、dap_dapsystem、
 * org_orgtype、sm_menuitemreg，绝不与 NCC 共用表。
 * SQL 依据反编译官方 jar 的 FunDBService / FuncPublishDaoImpl / MenuPublishDaoImpl。
 * 本类只承载 IDEA 插件自身的 UI 查询，不参与任何模板或生成代码。</p>
 */
public final class BmfSwingLookupSources {
    /** 结果展示形态：平铺表格或带 parentKey 的树。 */
    public enum Shape { TABLE, TREE }

    /** 占位祖先的 detail 前缀：只在树中撑起层级，不允许作为最终选择写回。 */
    public static final String PLACEHOLDER_DETAIL_PREFIX = "（上级分组·仅供展开）";

    /** 单个参照源的不可变定义；所有列号均从 1 开始，parentColumn 为 0 表示平铺。 */
    public static final class Source {
        private final String title;
        private final String sql;
        private final int parameters;
        private final Shape shape;
        private final int keyColumn;
        private final int labelColumn;
        private final int detailColumn;
        private final int parentColumn;
        /** 按 key 回查祖先用的单参数 SQL；返回列序与主 SQL 相同。 */
        private final String ancestorSql;
        /** 独立于树键的写回列（0 表示写回用 key）。NC6 菜单 pk_menu 为官方常量，已不再需要。 */
        private final int writeBackColumn;

        Source(String title, String sql, int parameters, Shape shape,
               int keyColumn, int labelColumn, int detailColumn, int parentColumn) {
            this(title, sql, parameters, shape, keyColumn, labelColumn, detailColumn, parentColumn, null, 0);
        }

        Source(String title, String sql, int parameters, Shape shape,
               int keyColumn, int labelColumn, int detailColumn, int parentColumn,
               String ancestorSql) {
            this(title, sql, parameters, shape, keyColumn, labelColumn, detailColumn, parentColumn, ancestorSql, 0);
        }

        Source(String title, String sql, int parameters, Shape shape,
               int keyColumn, int labelColumn, int detailColumn, int parentColumn,
               String ancestorSql, int writeBackColumn) {
            this.title = title;
            this.sql = sql;
            this.parameters = parameters;
            this.shape = shape;
            this.keyColumn = keyColumn;
            this.labelColumn = labelColumn;
            this.detailColumn = detailColumn;
            this.parentColumn = parentColumn;
            this.ancestorSql = ancestorSql;
            this.writeBackColumn = writeBackColumn;
        }

        String title() {
            return title;
        }

        String sql() {
            return sql;
        }

        int parameters() {
            return parameters;
        }

        Shape shape() {
            return shape;
        }

        int keyColumn() {
            return keyColumn;
        }

        int labelColumn() {
            return labelColumn;
        }

        int detailColumn() {
            return detailColumn;
        }

        int parentColumn() {
            return parentColumn;
        }

        String ancestorSql() {
            return ancestorSql;
        }

        int writeBackColumn() {
            return writeBackColumn;
        }
    }

    /**
     * NC6 功能参照主 SQL（功能编码 / 上级功能共用），表 sm_funcregister（官方 getParentIds）。
     * 列序固定：1=cfunid、2=funcode、3=fun_name、4=parent_id（父功能主键）、5=p.funcode（父功能编码）。
     * NC6 顶层功能的 parent_id 为 NULL 或 '~'；NULLIF 归一为 NULL，避免树里出现无意义的 '~' 占位节点。
     * 内嵌为 Java 常量而非外部 .tpl：避免运行 classpath 里的模板与 Java 列号不同步，
     * 导致 getString(5) 抛"无效的列索引"。
     */
    private static String PARENT_FUNCTIONS_SQL =
            "SELECT f.cfunid, f.funcode, f.fun_name, NULLIF(f.parent_id, '~'), p.funcode "
                    + "FROM sm_funcregister f "
                    + "LEFT JOIN sm_funcregister p ON p.cfunid = NULLIF(f.parent_id, '~') "
                    + "AND COALESCE(p.dr, 0) = 0 "
                    + "WHERE COALESCE(f.dr, 0) = 0 "
                    + "AND (UPPER(f.funcode) LIKE ? OR UPPER(f.fun_name) LIKE ?) "
                    + "ORDER BY f.funcode";

    /**
     * NC6 重量端发布弹框"模块名"字段的参照按钮，表 dap_dapsystem（官方 getPOwnModules / getOwnModules）。
     * 列序：1=moduleid（编码）、2=systypename（名称）、3=parentcode（上级编码，'~' 表示顶层）。
     */
    private static String MODULES_SQL =
            "SELECT m.moduleid, m.systypename, m.parentcode FROM dap_dapsystem m "
                    + "WHERE COALESCE(m.dr, 0) = 0 "
                    + "AND (UPPER(m.moduleid) LIKE ? OR UPPER(m.systypename) LIKE ?) "
                    + "ORDER BY m.moduleid";

    /**
     * NC6 重量端发布弹框"模块编码"/"模块树（辅助回填）"字段的参照按钮（dap_dapsystem），
     * 替代原 NCC 的应用注册树。
     * 列序：1=moduleid（树键/回写编码）、2=systypename（名称）、3=parentcode、4=上级 moduleid。
     * parentcode 为 '~' 的顶层模块归一为 NULL，作为树的根。
     */
    private static String MODULE_TREE_SQL =
            "SELECT m.moduleid, m.systypename, m.parentcode, NULLIF(m.parentcode, '~') "
                    + "FROM dap_dapsystem m "
                    + "WHERE COALESCE(m.dr, 0) = 0 "
                    + "AND (UPPER(m.moduleid) LIKE ? OR UPPER(m.systypename) LIKE ?) "
                    + "ORDER BY m.moduleid";

    /**
     * NC6 重量端发布弹框"菜单编码（可选）"/"上级菜单"字段的参照按钮，表 sm_menuitemreg。
     * 官方 getPMenuItems 顶层 ismenutype='Y'，getMenuItems 子级 menuitemcode like '<上级>__'；
     * 即层级完全由编码前缀表达（每级两位），表里没有 parentcode / pk_menuitem 父字段。
     * 这里用自连接按 SUBSTR(menuitemcode, 1, LENGTH(menuitemcode) - 2) 还原父编码。
     * 列序：1=menuitemcode（树键/回写编码）、2=menuitemname、3=funcode（绑定功能）、4=上级 menuitemcode。
     */
    private static String MENU_TREE_SQL =
            "SELECT DISTINCT m.menuitemcode, m.menuitemname, m.funcode, p.menuitemcode "
                    + "FROM sm_menuitemreg m "
                    + "LEFT JOIN sm_menuitemreg p "
                    + "ON p.menuitemcode = SUBSTR(m.menuitemcode, 1, LENGTH(m.menuitemcode) - 2) "
                    + "AND COALESCE(p.dr, 0) = 0 "
                    + "WHERE COALESCE(m.dr, 0) = 0 "
                    + "AND (UPPER(m.menuitemcode) LIKE ? OR UPPER(m.menuitemname) LIKE ?) "
                    + "ORDER BY m.menuitemcode";

    /** 功能祖先：点"功能编码"参照按 funcode 回查父链，补齐树节点；列序与 PARENT_FUNCTIONS_SQL 一致（1..5）。 */
    private static String FUNCTION_ANCESTOR_BY_CODE_SQL =
            "SELECT f.cfunid, f.funcode, f.fun_name, NULLIF(f.parent_id, '~'), p.funcode "
                    + "FROM sm_funcregister f "
                    + "LEFT JOIN sm_funcregister p ON p.cfunid = NULLIF(f.parent_id, '~') "
                    + "AND COALESCE(p.dr, 0) = 0 "
                    + "WHERE COALESCE(f.dr, 0) = 0 AND f.funcode = ?";

    /** 功能祖先：点"上级功能"参照按 cfunid 回查父链，补齐树节点；列序与 PARENT_FUNCTIONS_SQL 一致（1..5）。 */
    private static String FUNCTION_ANCESTOR_BY_ID_SQL =
            "SELECT f.cfunid, f.funcode, f.fun_name, NULLIF(f.parent_id, '~'), p.funcode "
                    + "FROM sm_funcregister f "
                    + "LEFT JOIN sm_funcregister p ON p.cfunid = NULLIF(f.parent_id, '~') "
                    + "AND COALESCE(p.dr, 0) = 0 "
                    + "WHERE COALESCE(f.dr, 0) = 0 AND f.cfunid = ?";

    /** 模块树祖先："模块编码"/"模块树"参照按 moduleid 回查父链，补齐树节点；列序与 MODULE_TREE_SQL 一致（1..4）。 */
    private static String MODULE_TREE_ANCESTOR_SQL =
            "SELECT m.moduleid, m.systypename, m.parentcode, NULLIF(m.parentcode, '~') "
                    + "FROM dap_dapsystem m "
                    + "WHERE COALESCE(m.dr, 0) = 0 AND m.moduleid = ?";

    /** 菜单树祖先："菜单编码"/"上级菜单"参照按 menuitemcode 回查父链，补齐树节点；列序与 MENU_TREE_SQL 一致（1..4）。 */
    private static String MENU_TREE_ANCESTOR_SQL =
            "SELECT DISTINCT m.menuitemcode, m.menuitemname, m.funcode, p.menuitemcode "
                    + "FROM sm_menuitemreg m "
                    + "LEFT JOIN sm_menuitemreg p "
                    + "ON p.menuitemcode = SUBSTR(m.menuitemcode, 1, LENGTH(m.menuitemcode) - 2) "
                    + "AND COALESCE(p.dr, 0) = 0 "
                    + "WHERE COALESCE(m.dr, 0) = 0 AND m.menuitemcode = ?";

    private BmfSwingLookupSources() {
    }

    /**
     * 功能编码：树按 funcode 串联（SQL 第 5 列是父功能编码），key/funcode 与回写语义均不变。
     * 列序：1=cfunid、2=funcode、3=fun_name、4=parent_id、5=父功能 funcode。
     */
    public static Source functionCode() {
        return new Source("功能编码", PARENT_FUNCTIONS_SQL,
                2, Shape.TREE, 2, 3, 1, 5, FUNCTION_ANCESTOR_BY_CODE_SQL);
    }

    /**
     * 上级功能：树按 cfunid/parent_id 串联（SQL 第 4 列），key/cfunid 与回写语义均不变。
     */
    public static Source parentFunction() {
        return new Source("上级功能", PARENT_FUNCTIONS_SQL,
                2, Shape.TREE, 1, 2, 3, 4, FUNCTION_ANCESTOR_BY_ID_SQL);
    }

    /**
     * NC6 重量端发布弹框"组织类型"参照按钮，官方 org_orgtype（业务单元/部门），回写 pk_orgtype。
     * 界面查询 SQL 内嵌在 Java 中，不走模板；列序：1=pk_orgtype、2=displayname、3=code。
     */
    private static String ORGANIZATION_SQL =
            "SELECT pk_orgtype, displayname, code FROM org_orgtype "
                    + "WHERE COALESCE(dr, 0) = 0 AND (isbusinessunittype = 'Y' OR isdepttype = 'Y') "
                    + "AND (UPPER(code) LIKE ? OR UPPER(displayname) LIKE ?) ORDER BY taborder";

    public static Source organization() {
        return new Source("组织类型", ORGANIZATION_SQL, 2, Shape.TABLE, 1, 2, 3, 0);
    }

    /** 模块名：NC6 dap_dapsystem，回写 moduleid。 */
    public static Source module() {
        return new Source("模块", MODULES_SQL, 2, Shape.TABLE, 1, 2, 3, 0);
    }

    /**
     * 模块编码：NC6 dap_dapsystem，模块本身有上下级（16 个顶层 parentcode='~'/NULL，
     * 子模块 parentcode 指向顶层模块编码），所以按树展示，key/label/detail 仍为
     * 1=moduleid、2=systypename、3=parentcode，第 4 列为父键；回写仍是 moduleid。
     */
    public static Source moduleCode() {
        return new Source("模块编码", MODULE_TREE_SQL, 2, Shape.TREE, 1, 2, 3, 4, MODULE_TREE_ANCESTOR_SQL);
    }

    /** 菜单编码：NC6 sm_menuitemreg 前缀树，回写 menuitemcode。 */
    public static Source menuCode() {
        return new Source("菜单编码", MENU_TREE_SQL, 2, Shape.TREE, 1, 2, 3, 4, MENU_TREE_ANCESTOR_SQL);
    }

    /**
     * 上级菜单：NC6 用编码前缀表达层级，因此树键与写回值都是 menuitemcode。
     * NC6 注册 sm_menuitemreg 时 pk_menu 是官方硬编码常量，不再由本参照提供。
     */
    public static Source menuParent() {
        return new Source("上级菜单", MENU_TREE_SQL, 2, Shape.TREE, 1, 2, 3, 4, MENU_TREE_ANCESTOR_SQL);
    }

    /**
     * 模块树（辅助入口）：NC6 用 dap_dapsystem 取代原 NCC 的应用注册树。
     * 选中后回填模块编码（moduleid）与模块名（systypename）。
     */
    public static Source moduleTree() {
        return new Source("模块树", MODULE_TREE_SQL, 2, Shape.TREE, 1, 2, 3, 4, MODULE_TREE_ANCESTOR_SQL);
    }

    /** 占位祖先不可作为最终选择：detail 带专用前缀即判定为占位。 */
    public static boolean isPlaceholder(PickerItem item) {
        return item != null && item.detail().startsWith(PLACEHOLDER_DETAIL_PREFIX);
    }

    /**
     * 执行参照查询并映射为 {@link PickerItem}。保留 200 行上限，
     * 由对话框在标题中提示上限，避免静默截断。
     * 树形源额外补齐缺失的祖先链，避免搜索过滤或行数截断后退化成平铺。
     */
    public static List<PickerItem> load(@NotNull Connection connection, @NotNull Source source,
                                 String filter, @NotNull ProgressIndicator indicator) throws SQLException {
        String like = "%" + (filter == null ? "" : filter.trim().toUpperCase(Locale.ROOT)) + "%";
        List<PickerItem> result = new ArrayList<>();
        try (var statement = connection.prepareStatement(source.sql())) {
            statement.setQueryTimeout(20);
            statement.setMaxRows(200);
            for (int index = 1; index <= source.parameters(); index++) {
                statement.setString(index, like);
            }
            try (var rows = statement.executeQuery()) {
                // 列数防御：现场库若缺少 SQL 引用的列，getString(N) 会抛含糊的
                // "无效的列索引"，这里提前给出可读的诊断信息。
                requireColumns(rows.getMetaData().getColumnCount(), requiredColumns(source), source);
                while (rows.next()) {
                    indicator.checkCanceled();
                    String key = column(rows, source.keyColumn());
                    if (key.isEmpty()) {
                        continue;
                    }
                    String parent = source.parentColumn() == 0 ? null : column(rows, source.parentColumn());
                    String writeBack = source.writeBackColumn() == 0 ? "" : column(rows, source.writeBackColumn());
                    result.add(new PickerItem(key, column(rows, source.labelColumn()),
                            column(rows, source.detailColumn()), parent, writeBack));
                }
            }
        }
        if (source.shape() == Shape.TREE) {
            ensureAncestors(connection, source, result, indicator);
        }
        return result;
    }

    /**
     * 补齐结果集中缺失的祖先：先按祖先 SQL 回查真实记录，查不到则用 key 造占位节点。
     * 占位节点 detail 带专用前缀，树中只用于展开层级，回写前由调用方拦截。
     * key 必须保持真实值才能与子节点的 parentKey 串起来。
     */
    private static void ensureAncestors(@NotNull Connection connection, @NotNull Source source,
                                        @NotNull List<PickerItem> items,
                                        @NotNull ProgressIndicator indicator) throws SQLException {
        Map<String, PickerItem> byKey = new LinkedHashMap<>();
        for (PickerItem item : items) {
            byKey.putIfAbsent(item.key(), item);
        }
        List<String> pending = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        for (PickerItem item : items) {
            String parent = item.parentKey();
            if (parent != null && !byKey.containsKey(parent) && visited.add(parent)) {
                pending.add(parent);
            }
        }
        // 正常层级远小于 500；上限仅防御异常数据造成的长链，避免后台任务卡死。
        int guard = 0;
        while (!pending.isEmpty() && guard++ < 500) {
            indicator.checkCanceled();
            String key = pending.remove(0);
            if (byKey.containsKey(key)) {
                continue;
            }
            PickerItem ancestor = findAncestor(connection, source, key);
            PickerItem placeholder;
            if (ancestor == null) {
                placeholder = new PickerItem(key, key, PLACEHOLDER_DETAIL_PREFIX + "未匹配记录", null);
            } else {
                String label = ancestor.label().isEmpty() ? ancestor.key() : ancestor.label();
                String detail = ancestor.detail().isEmpty()
                        ? PLACEHOLDER_DETAIL_PREFIX : PLACEHOLDER_DETAIL_PREFIX + ancestor.detail();
                // 祖先自身成环时断开，交给 SearchPickers.normalize 兜底。
                String parent = key.equals(ancestor.parentKey()) ? null : ancestor.parentKey();
                placeholder = new PickerItem(ancestor.key(), label, detail, parent, ancestor.writeBack());
            }
            byKey.put(key, placeholder);
            items.add(placeholder);
            String next = placeholder.parentKey();
            if (next != null && !byKey.containsKey(next) && visited.add(next)) {
                pending.add(next);
            }
        }
    }

    /** 按 key 回查一条祖先记录；返回列序与主 SQL 相同，未查到返回 null。 */
    private static PickerItem findAncestor(@NotNull Connection connection, @NotNull Source source,
                                           @NotNull String key) throws SQLException {
        String sql = source.ancestorSql();
        if (sql == null || sql.isEmpty()) {
            return null;
        }
        try (var statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(10);
            statement.setMaxRows(1);
            statement.setString(1, key);
            try (var rows = statement.executeQuery()) {
                requireColumns(rows.getMetaData().getColumnCount(), requiredColumns(source), source);
                if (!rows.next()) {
                    return null;
                }
                String rowKey = column(rows, source.keyColumn());
                if (rowKey.isEmpty()) {
                    return null;
                }
                String parent = source.parentColumn() == 0 ? null : column(rows, source.parentColumn());
                String writeBack = source.writeBackColumn() == 0 ? "" : column(rows, source.writeBackColumn());
                return new PickerItem(rowKey, column(rows, source.labelColumn()),
                        column(rows, source.detailColumn()), parent, writeBack);
            }
        }
    }

    private static String column(ResultSet rows, int index) throws SQLException {
        String value = rows.getString(index);
        return value == null ? "" : value.trim();
    }

    /** 本 Source 用到的最大列号（列号从 1 开始）。 */
    private static int requiredColumns(Source source) {
        return Math.max(Math.max(source.keyColumn(), source.labelColumn()),
                Math.max(Math.max(source.detailColumn(), source.parentColumn()), source.writeBackColumn()));
    }

    /**
     * 列数不足时抛带上下文的 SQLException，替代 JDBC 含糊的"无效的列索引"。
     * 常见于现场库表结构与 SQL 引用列不一致（NC6 / NCC 表结构差异）。
     */
    private static void requireColumns(int actual, int required, Source source) throws SQLException {
        if (actual < required) {
            String sql = source.sql() == null ? "" : source.sql();
            throw new SQLException("参照[" + source.title() + "]查询列数不足：需要 " + required
                    + " 列，实际 " + actual + " 列（请核对数据源版本与表结构）。SQL: "
                    + sql.substring(0, Math.min(120, sql.length())));
        }
    }
}

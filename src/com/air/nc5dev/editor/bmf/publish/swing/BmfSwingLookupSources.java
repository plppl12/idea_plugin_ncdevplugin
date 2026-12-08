package com.air.nc5dev.editor.bmf.publish.swing;

import com.air.nc5dev.editor.common.PickerItem;
import com.air.nc5dev.util.template.CodeTemplates;
import com.intellij.openapi.progress.ProgressIndicator;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Swing 发布对话框的参照数据源。集中管理 SQL、列映射与树形层级，
 * 由对话框在用户点击参照按钮时后台加载，避免对话框继续膨胀。
 * 注意：本类只承载 IDEA 插件自身的 UI 查询，不参与任何模板或生成代码。
 */
final class BmfSwingLookupSources {
    /** 结果展示形态：平铺表格或带 parentKey 的树。 */
    enum Shape { TABLE, TREE }

    /** 单个参照源的不可变定义；所有列号均从 1 开始，parentColumn 为 0 表示平铺。 */
    static final class Source {
        private final String title;
        private final String sql;
        private final int parameters;
        private final Shape shape;
        private final int keyColumn;
        private final int labelColumn;
        private final int detailColumn;
        private final int parentColumn;

        Source(String title, String sql, int parameters, Shape shape,
               int keyColumn, int labelColumn, int detailColumn, int parentColumn) {
            this.title = title;
            this.sql = sql;
            this.parameters = parameters;
            this.shape = shape;
            this.keyColumn = keyColumn;
            this.labelColumn = labelColumn;
            this.detailColumn = detailColumn;
            this.parentColumn = parentColumn;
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
    }

    /** 应用注册（apptype=0）：编码、名称、所属模块。 */
    private static final String MODULES_SQL =
            "SELECT a.code, a.name, a.own_module FROM sm_appregister a "
                    + "WHERE a.apptype = 0 AND COALESCE(a.dr, 0) = 0 "
                    + "AND (UPPER(a.code) LIKE ? OR UPPER(a.name) LIKE ?) ORDER BY a.code";

    /** 菜单项：编码、名称、菜单组主键、上级编码，用于按 parentcode 组树。 */
    private static final String MENU_CODES_SQL =
            "SELECT m.menuitemcode, m.menuitemname, m.pk_menu, m.parentcode "
                    + "FROM sm_appmenuitem m WHERE COALESCE(m.dr, 0) = 0 "
                    + "AND (UPPER(m.menuitemcode) LIKE ? OR UPPER(m.menuitemname) LIKE ?) "
                    + "ORDER BY m.menuitemcode";

    /** 菜单组：主键、名称、编码、上级菜单组主键，用于上级菜单树形参照。 */
    private static final String MENU_PARENTS_SQL =
            "SELECT m.pk_menu, m.menuitemname, m.menuitemcode, p.pk_menu "
                    + "FROM sm_appmenuitem m "
                    + "LEFT JOIN sm_appmenuitem p ON p.menuitemcode = m.parentcode AND COALESCE(p.dr, 0) = 0 "
                    + "WHERE COALESCE(m.dr, 0) = 0 "
                    + "AND (UPPER(m.menuitemcode) LIKE ? OR UPPER(m.menuitemname) LIKE ?) "
                    + "ORDER BY m.menuitemcode";

    /** 应用注册树：主键、编码、名称、上级主键。 */
    private static final String APP_REGISTER_SQL =
            "SELECT a.pk_appregister, a.code, a.name, a.parent_id FROM sm_appregister a "
                    + "WHERE a.apptype = 0 AND COALESCE(a.dr, 0) = 0 "
                    + "AND (UPPER(a.code) LIKE ? OR UPPER(a.name) LIKE ?) ORDER BY a.code";

    private BmfSwingLookupSources() {
    }

    /** 功能编码：回写 funcode（模板列序 cfunid/funcode/fun_name）。 */
    static Source functionCode() {
        return new Source("功能编码", CodeTemplates.render("bmf/swing/sql/parent-functions.sql"),
                2, Shape.TABLE, 2, 3, 1, 0);
    }

    /** 上级功能：回写 cfunid（sm_funcregister.parent_id）。 */
    static Source parentFunction() {
        return new Source("上级功能", CodeTemplates.render("bmf/swing/sql/parent-functions.sql"),
                2, Shape.TABLE, 1, 2, 3, 0);
    }

    /** 组织类型：回写 pk_orgtype。 */
    static Source organization() {
        return new Source("组织类型", CodeTemplates.render("bmf/swing/sql/organization-types.sql"),
                2, Shape.TABLE, 1, 2, 3, 0);
    }

    /** 模块名：回写应用编码（Request 对模块名同样按标识符校验）。 */
    static Source module() {
        return new Source("模块", MODULES_SQL, 2, Shape.TABLE, 1, 2, 3, 0);
    }

    /** 模块编码：回写应用编码（own_module / moduleid）。 */
    static Source moduleCode() {
        return new Source("模块编码", MODULES_SQL, 2, Shape.TABLE, 1, 2, 3, 0);
    }

    /** 菜单编码：树形，回写 menuitemcode，上级按 parentcode 关联。 */
    static Source menuCode() {
        return new Source("菜单编码", MENU_CODES_SQL, 2, Shape.TREE, 1, 2, 3, 4);
    }

    /** 上级菜单：树形，回写 pk_menu，上级按父菜单组主键关联。 */
    static Source menuParent() {
        return new Source("上级菜单", MENU_PARENTS_SQL, 2, Shape.TREE, 1, 2, 3, 4);
    }

    /** 应用注册树：辅助入口，选中后可回填模块编码与模块名。 */
    static Source appRegister() {
        return new Source("应用注册", APP_REGISTER_SQL, 2, Shape.TREE, 1, 2, 3, 4);
    }

    /**
     * 执行参照查询并映射为 {@link PickerItem}。保留 200 行上限，
     * 由对话框在标题中提示上限，避免静默截断。
     */
    static List<PickerItem> load(@NotNull Connection connection, @NotNull Source source,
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
                while (rows.next()) {
                    indicator.checkCanceled();
                    String key = column(rows, source.keyColumn());
                    if (key.isEmpty()) {
                        continue;
                    }
                    String parent = source.parentColumn() == 0 ? null : column(rows, source.parentColumn());
                    result.add(new PickerItem(key, column(rows, source.labelColumn()),
                            column(rows, source.detailColumn()), parent));
                }
            }
        }
        return result;
    }

    private static String column(ResultSet rows, int index) throws SQLException {
        String value = rows.getString(index);
        return value == null ? "" : value.trim();
    }
}

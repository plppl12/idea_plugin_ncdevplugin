package com.air.nc5dev.editor.bmf.ddl;

import com.air.nc5dev.util.template.CodeTemplates;
import com.intellij.openapi.progress.ProgressIndicator;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 预览、导出、建表与增量升级共用同一份建表计划。 <br>
 * Preview, export, create and in-place upgrade share one DDL plan. <br>
 * <br>
 * 每张表固定带 NC 标准列 dr / ts；方言只影响类型写法，不影响语句顺序。
 */
public final class BmfDdlPlan {
    private final BmfDdlDialect dialect;
    private final Map<String, Table> tables = new LinkedHashMap<>();
    private final List<String> notes = new ArrayList<>();

    public BmfDdlPlan(BmfDdlDialect dialect) {
        this.dialect = dialect == null ? BmfDdlDialect.ORACLE : dialect;
    }

    BmfDdlDialect dialect() {
        return dialect;
    }

    public Table addTable(String name, String comment) {
        String key = name.toUpperCase(Locale.ROOT);
        if (tables.containsKey(key)) throw new IllegalArgumentException("重复的物理表：" + name);
        Table table = new Table(name, comment);
        tables.put(key, table);
        return table;
    }

    public List<Table> tables() {
        return new ArrayList<>(tables.values());
    }

    Table table(String name) {
        return tables.get(name.toUpperCase(Locale.ROOT));
    }

    /** 生成说明，例如标准列覆盖提示。 */
    public void addNote(String note) {
        if (note != null && !note.isBlank() && !notes.contains(note)) notes.add(note);
    }

    List<String> notes() {
        return List.copyOf(notes);
    }

    String tableNames() {
        List<String> names = new ArrayList<>();
        tables.values().forEach(table -> names.add(table.name));
        return String.join("、", names);
    }

    /** 完整脚本：说明注释 + 每张表的建表/注释/索引语句。 */
    public String script() {
        List<List<String>> statements = new ArrayList<>();
        tables.values().forEach(table -> statements.add(table.statements(dialect)));
        return CodeTemplates.render("bmf/ddl/script.sql", Map.of(
                "dialect", dialect.label(), "drType", dialect.type("NUMBER(1)"), "tsType", dialect.type("VARCHAR2(19)"),
                "sqlServer", dialect == BmfDdlDialect.SQLSERVER, "notes", notes, "tables", statements));
    }

    /**
     * 执行建表。已有表在 upgradeExisting=true 时改为增量升级（ADD/MODIFY，不删列），否则报错。 <br>
     * 语句本身就是按当前方言生成的，因此 Oracle / MySQL / SQL Server / 达梦 / 金仓 / PostgreSQL 走同一套流程，
     * 表结构比对统一用 JDBC 元数据（DatabaseMetaData），不再依赖 Oracle 的数据字典视图。
     */
    public void execute(Connection connection, ProgressIndicator indicator, List<String> created, List<String> upgraded,
                 boolean upgradeExisting) throws SQLException {
        verifyConnection(connection);
        // 先读取全部表的现状：DDL 基本都会隐式提交，避免"建到一半才发现同名表"。
        // Inspect every table first: DDL usually commits implicitly, so a late conflict leaves partial results.
        Map<String, Map<String, BmfDdlDiff.DbColumn>> existingColumns = new LinkedHashMap<>();
        Map<String, Set<String>> existingIndexes = new LinkedHashMap<>();
        for (Table table : tables.values()) {
            indicator.checkCanceled();
            TableRef ref = findTable(connection, table.name);
            if (ref == null) continue;
            if (!"TABLE".equalsIgnoreCase(ref.type)) {
                throw new SQLException("当前库已存在同名对象 " + ref.name + " (" + ref.type + ")");
            }
            Map<String, BmfDdlDiff.DbColumn> columns = readColumns(connection, ref);
            if (columns.isEmpty()) {
                throw new SQLException("当前库已存在同名表，但读取不到字段：" + table.name);
            }
            if (!upgradeExisting) {
                throw new SQLException("当前库已存在同名表 " + table.name + "（可勾选「增量升级已存在的表」后重试）");
            }
            existingColumns.put(table.name.toUpperCase(Locale.ROOT), columns);
            existingIndexes.put(table.name.toUpperCase(Locale.ROOT), readIndexes(connection, ref));
        }

        try (Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(60);
            for (Table table : tables.values()) {
                indicator.checkCanceled();
                Map<String, BmfDdlDiff.DbColumn> columns = existingColumns.get(table.name.toUpperCase(Locale.ROOT));
                if (columns == null) {
                    indicator.setText("正在建表 · " + table.name);
                    run(statement, table.statements(dialect), table.name);
                    created.add(table.name);
                } else {
                    indicator.setText("正在升级表结构 · " + table.name);
                    BmfDdlDiff.Result diff = BmfDdlDiff.alter(table, dialect, columns);
                    run(statement, diff.statements, table.name);
                    run(statement, table.commentStatements(dialect), table.name);
                    Set<String> indexes = existingIndexes.getOrDefault(table.name.toUpperCase(Locale.ROOT), Set.of());
                    List<String> createIndexes = new ArrayList<>();
                    for (Index index : table.indexes) {
                        if (!indexes.contains(index.name.toUpperCase(Locale.ROOT))) {
                            createIndexes.add(index.statement(dialect, table.name));
                        }
                    }
                    run(statement, createIndexes, table.name);
                    if (diff.hasChanges() || !createIndexes.isEmpty()) {
                        List<String> parts = new ArrayList<>();
                        if (diff.hasChanges()) parts.add(diff.summary());
                        if (!createIndexes.isEmpty()) parts.add("新增索引 " + createIndexes.size());
                        upgraded.add(table.name + "（" + String.join("；", parts) + "）");
                    }
                }
            }
        }
    }

    private static void run(Statement statement, List<String> sql, String table) throws SQLException {
        for (int index = 0; index < sql.size(); index++) {
            try {
                statement.execute(sql.get(index));
            } catch (SQLException error) {
                throw new SQLException("表 " + table + " 的第 " + (index + 1) + " 条语句失败 · " + error.getMessage(),
                        error);
            }
        }
    }

    /** 校验连接的真实数据库与脚本方言一致，避免把 MySQL 脚本发到 Oracle 连接上。 */
    private void verifyConnection(Connection connection) throws SQLException {
        String product = connection.getMetaData().getDatabaseProductName();
        BmfDdlDialect actual = BmfDdlDialect.detectProduct(product);
        if (actual != null && actual != dialect) {
            throw new SQLException("当前连接是 " + actual.label() + "（" + product + "），而脚本方言是 "
                    + dialect.label() + "；请把方言切到 " + actual.label() + " 后再执行");
        }
    }

    /** 数据库里真实存在的同名表/视图：元数据查询需要真实的大小写和 schema。 */
    private static final class TableRef {
        private final String catalog;
        private final String schema;
        private final String name;
        private final String type;

        private TableRef(String catalog, String schema, String name, String type) {
            this.catalog = catalog;
            this.schema = schema;
            this.name = name;
            this.type = type == null || type.isBlank() ? "TABLE" : type;
        }
    }

    /** 按元数据查同名对象；不存在返回 null。标识符大小写按各库的存储规则归一，并转义 _ 与 % 通配符。 */
    private static TableRef findTable(Connection connection, String table) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        String catalog = connection.getCatalog();
        // 先限定当前 schema，避免误匹配到别的 schema 里的同名表；找不到再放宽。
        String schema = currentSchema(connection);
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(normalizeIdentifier(meta, table));
        candidates.add(table);
        // 少数驱动（例如 MySQL 在 Linux 上）按原样存储标识符，补一轮大小写兜底。
        candidates.add(table.toLowerCase(Locale.ROOT));
        candidates.add(table.toUpperCase(Locale.ROOT));
        for (String candidate : candidates) {
            TableRef ref = readTable(meta, catalog, schema, candidate);
            if (ref == null) ref = readTable(meta, catalog, null, candidate);
            if (ref != null) return ref;
        }
        return null;
    }

    private static TableRef readTable(DatabaseMetaData meta, String catalog, String schema, String name)
            throws SQLException {
        try (ResultSet rows = meta.getTables(catalog, escapePattern(meta, schema), escapePattern(meta, name),
                new String[]{"TABLE", "VIEW"})) {
            while (rows.next()) {
                String found = rows.getString("TABLE_NAME");
                if (found == null || !found.equalsIgnoreCase(name)) continue;
                String foundCatalog = rows.getString("TABLE_CAT");
                return new TableRef(foundCatalog == null ? catalog : foundCatalog, rows.getString("TABLE_SCHEM"),
                        found, rows.getString("TABLE_TYPE"));
            }
        }
        return null;
    }

    /** 标识符按库的存储规则归一：Oracle 大写、PostgreSQL 小写、MySQL/SQL Server 保持原样。 */
    private static String normalizeIdentifier(DatabaseMetaData meta, String name) throws SQLException {
        if (meta.storesLowerCaseIdentifiers()) return name.toLowerCase(Locale.ROOT);
        if (meta.storesUpperCaseIdentifiers()) return name.toUpperCase(Locale.ROOT);
        return name;
    }

    /** 元数据的表名/列名参数是 LIKE 模式，_ 和 % 需要转义，否则 t_test 会匹配到 txtest。 */
    private static String escapePattern(DatabaseMetaData meta, String value) throws SQLException {
        if (value == null) return null;
        String escape = meta.getSearchStringEscape();
        if (escape == null || escape.isEmpty()) return value;
        return value.replace(escape, escape + escape).replace("_", escape + "_").replace("%", escape + "%");
    }

    /** 当前 schema；老驱动不支持 JDBC 4.1 的 getSchema 时返回 null（不限定 schema）。 */
    private static String currentSchema(Connection connection) {
        try {
            return connection.getSchema();
        } catch (Exception | LinkageError ignored) {
            return null;
        }
    }

    private Map<String, BmfDdlDiff.DbColumn> readColumns(Connection connection, TableRef ref) throws SQLException {
        Map<String, BmfDdlDiff.DbColumn> columns = new LinkedHashMap<>();
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rows = meta.getColumns(ref.catalog, escapePattern(meta, ref.schema),
                escapePattern(meta, ref.name), "%")) {
            while (rows.next()) {
                String name = rows.getString("COLUMN_NAME");
                if (name == null || name.isBlank()) continue;
                String type = nativeType(rows.getString("TYPE_NAME"), rows.getInt("COLUMN_SIZE"),
                        rows.getInt("DECIMAL_DIGITS"));
                columns.put(name.toUpperCase(Locale.ROOT),
                        new BmfDdlDiff.DbColumn(type, "NO".equalsIgnoreCase(rows.getString("IS_NULLABLE"))));
            }
        }
        return columns;
    }

    /**
     * 把 JDBC 元数据的类型名 + 长度还原成与生成语句同一种写法，便于归一化比较。 <br>
     * 例如 Oracle {@code VARCHAR2/50} → {@code VARCHAR2(50)}，MySQL {@code DECIMAL/38,10} → {@code DECIMAL(38,10)}，
     * SQL Server 的 {@code nvarchar(max)} 长度是 1073741823，还原为 {@code NVARCHAR(MAX)}。
     */
    private String nativeType(String typeName, int size, int digits) {
        String base = typeName == null ? "" : typeName.trim().toUpperCase(Locale.ROOT);
        int space = base.indexOf(' ');
        // 去掉 MySQL 的 unsigned、SQL Server 的 identity 之类修饰。
        if (space > 0) base = base.substring(0, space);
        switch (base) {
            case "VARCHAR":
            case "NVARCHAR":
            case "VARCHAR2":
            case "NVARCHAR2":
            case "CHAR":
            case "NCHAR":
                if (size <= 0) return base;
                if (dialect == BmfDdlDialect.SQLSERVER && size > 8000) return base + "(MAX)";
                return base + "(" + size + ")";
            case "NUMBER":
            case "NUMERIC":
            case "DECIMAL":
                if (size <= 0) return base;
                return base + "(" + size + "," + Math.max(0, digits) + ")";
            default:
                return base;
        }
    }

    private static Set<String> readIndexes(Connection connection, TableRef ref) throws SQLException {
        Set<String> names = new LinkedHashSet<>();
        try (ResultSet rows = connection.getMetaData().getIndexInfo(ref.catalog, ref.schema, ref.name, false, true)) {
            while (rows.next()) {
                String name = rows.getString("INDEX_NAME");
                if (name != null && !name.isBlank()) names.add(name.toUpperCase(Locale.ROOT));
            }
        }
        return names;
    }

    /** 一张物理表：列、主键、列注释与索引。 */
    public static final class Table {
        private final String name;
        private final String comment;
        private final List<Column> columns = new ArrayList<>();
        private final Map<String, String> columnComments = new LinkedHashMap<>();
        private final List<Index> indexes = new ArrayList<>();
        private String primaryKey = "";

        Table(String name, String comment) {
            this.name = name;
            this.comment = comment == null ? "" : comment;
        }

        public String name() {
            return name;
        }

        public List<Column> columns() {
            return List.copyOf(columns);
        }

        Map<String, String> columnComments() {
            return Map.copyOf(columnComments);
        }

        List<Index> indexes() {
            return List.copyOf(indexes);
        }

        public void addColumn(Column column, String columnComment) {
            columns.add(column);
            if (columnComment != null && !columnComment.isBlank()) columnComments.put(column.name(), columnComment);
        }

        public void primaryKey(String column) {
            primaryKey = column == null ? "" : column;
        }

        public String primaryKey() {
            return primaryKey;
        }

        public void addIndex(Index index) {
            for (Index prior : indexes) {
                if (prior.name.equalsIgnoreCase(index.name)) return;
            }
            indexes.add(index);
        }

        /** 建表 + 注释 + 索引，执行和预览共用。 */
        List<String> statements(BmfDdlDialect dialect) {
            List<String> statements = new ArrayList<>();
            List<String> definitions = new ArrayList<>();
            for (Column column : columns) {
                definitions.add(column.definition(dialect, columnComments.get(column.name())));
            }
            statements.add(dialect.createTable(name, definitions, primaryKey, comment));
            statements.addAll(commentStatements(dialect));
            for (Index index : indexes) statements.add(index.statement(dialect, name));
            return statements;
        }

        /** 表/列注释语句；MySQL 已在列定义里内联，返回空。 */
        List<String> commentStatements(BmfDdlDialect dialect) {
            List<String> statements = new ArrayList<>(dialect.tableComments(name, comment));
            columnComments.forEach((column, text) -> statements.addAll(dialect.columnComments(name, column, text)));
            return statements;
        }
    }

    /** 一个物理列。类型是逻辑类型，由方言翻译。 */
    public static final class Column {
        private final String name;
        private final String type;
        private final boolean notNull;
        private final String defaultClause;

        public Column(String name, String type, boolean notNull, String defaultClause) {
            this.name = name;
            this.type = type;
            this.notNull = notNull;
            this.defaultClause = defaultClause == null ? "" : defaultClause;
        }

        public String name() {
            return name;
        }

        String type() {
            return type;
        }

        boolean notNull() {
            return notNull;
        }

        String definition(BmfDdlDialect dialect) {
            return definition(dialect, null);
        }

        /** 列定义；comment 只对 MySQL 生效（内联注释），其它方言忽略。 */
        String definition(BmfDdlDialect dialect, String comment) {
            return name + " " + body(dialect, comment);
        }

        /** 不含列名的定义：类型 + 缺省值 + 必填 + 内联注释。增量升级改列时也用它，避免丢掉缺省值和注释。 */
        String body(BmfDdlDialect dialect, String comment) {
            return BmfDdlDialect.ddl("column", Map.of("type", dialect.type(type),
                    "defaultClause", dialect.defaultClause(defaultClause), "notNull", notNull,
                    "commentClause", dialect.columnCommentClause(comment)));
        }
    }

    /** 一个索引。 */
    public static final class Index {
        private final String name;
        private final boolean unique;
        private final List<String> columns;

        public Index(String name, boolean unique, List<String> columns) {
            this.name = name;
            this.unique = unique;
            this.columns = List.copyOf(columns);
        }

        String statement(BmfDdlDialect dialect, String table) {
            return BmfDdlDialect.ddl("index", Map.of("unique", unique, "index", name,
                    "table", table, "columns", String.join(", ", columns)));
        }
    }
}

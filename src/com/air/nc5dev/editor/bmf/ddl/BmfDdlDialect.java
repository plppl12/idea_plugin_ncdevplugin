package com.air.nc5dev.editor.bmf.ddl;

import com.air.nc5dev.util.template.CodeTemplates;
import com.air.nc5dev.editor.database.DatabaseDialect;
import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.project.Project;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 建表语句的目标数据库方言。 <br>
 * Target database dialect for generated DDL. <br>
 * <br>
 * 模型里的字段类型先按 Oracle 习惯归一到一份"逻辑类型"（VARCHAR2 / NUMBER / CLOB …），
 * 再由方言翻译成目标库的实际写法，避免每种方言重复一遍字段类型判断。
 * <br>
 * 注释和增量升级语法差异也集中在这里：MySQL 列注释写在列定义里，SQL Server 用扩展属性，
 * 其余库用 COMMENT ON；ADD/MODIFY 的写法各库不同。
 */
public enum BmfDdlDialect {
    ORACLE("oracle", 30),
    MYSQL("mysql", 64),
    SQLSERVER("sqlserver", 128),
    DM("dm", 30),
    KINGBASE("kingbase", 63),
    POSTGRESQL("postgresql", 63);

    private final String fileSuffix;
    private final int maxIdentifierLength;

    BmfDdlDialect(String fileSuffix, int maxIdentifierLength) {
        this.fileSuffix = fileSuffix;
        this.maxIdentifierLength = maxIdentifierLength;
    }

    public String label() {
        return databaseDialect().toString();
    }

    /** 导出文件名后缀，如 metadata_oracle.sql。 */
    public String fileSuffix() {
        return fileSuffix;
    }

    @Override
    public String toString() {
        return label();
    }

    /**
     * 把逻辑类型翻译成目标方言写法。无法识别的原样返回，交由数据库报错。
     */
    String type(String logical) {
        if (logical == null || logical.isBlank()) return logical;
        String upper = logical.trim().toUpperCase(Locale.ROOT);
        String base = upper;
        String args = "";
        int bracket = upper.indexOf('(');
        if (bracket > 0) {
            base = upper.substring(0, bracket).trim();
            args = upper.substring(bracket);
        }
        switch (this) {
            case DM:
                // 达梦在 Oracle 兼容模式下与 Oracle 写法基本一致，仅浮点类型用 DOUBLE。
                return "BINARY_DOUBLE".equals(base) ? "DOUBLE" : base + args;
            case KINGBASE:
            case POSTGRESQL:
                return postgresType(base, args);
            case MYSQL:
                return mysqlType(base, args);
            case SQLSERVER:
                return sqlServerType(base, args);
            case ORACLE:
            default:
                return base + args;
        }
    }

    /** 人大金仓 / PostgreSQL 的类型写法。 */
    private static String postgresType(String base, String args) {
        switch (base) {
            case "VARCHAR2":
            case "NVARCHAR2":
            case "NVARCHAR":
            case "VARCHAR":
                return "VARCHAR" + args;
            case "NCHAR":
                return "CHAR" + args;
            case "NUMBER":
            case "NUMERIC":
            case "DECIMAL":
                return "NUMERIC" + args;
            case "BINARY_DOUBLE":
                return "DOUBLE PRECISION";
            case "CLOB":
            case "NCLOB":
                return "TEXT";
            case "BLOB":
                return "BYTEA";
            default:
                return base + args;
        }
    }

    /** MySQL 的类型写法；无精度的 NUMBER 落到 DECIMAL(38,10)。 */
    private static String mysqlType(String base, String args) {
        switch (base) {
            case "VARCHAR2":
            case "NVARCHAR2":
            case "NVARCHAR":
            case "VARCHAR":
                return "VARCHAR" + args;
            case "NCHAR":
                return "CHAR" + args;
            case "NUMBER":
            case "NUMERIC":
            case "DECIMAL":
                return "DECIMAL" + (args.isEmpty() ? "(38,10)" : args);
            case "BINARY_DOUBLE":
                return "DOUBLE";
            case "CLOB":
            case "NCLOB":
                return "LONGTEXT";
            case "BLOB":
                return "LONGBLOB";
            case "TIMESTAMP":
                return "DATETIME";
            default:
                return base + args;
        }
    }

    /** SQL Server 的类型写法；字符串统一用 NVARCHAR 以支持中文。 */
    private static String sqlServerType(String base, String args) {
        switch (base) {
            case "VARCHAR2":
            case "NVARCHAR2":
            case "NVARCHAR":
            case "VARCHAR":
                return "NVARCHAR" + args;
            case "CHAR":
            case "NCHAR":
                return "NCHAR" + args;
            case "NUMBER":
            case "NUMERIC":
            case "DECIMAL":
                return "DECIMAL" + (args.isEmpty() ? "(38,10)" : args);
            case "BINARY_DOUBLE":
                return "FLOAT";
            case "CLOB":
            case "NCLOB":
                return "NVARCHAR(MAX)";
            case "BLOB":
                return "VARBINARY(MAX)";
            case "TIMESTAMP":
                return "DATETIME2";
            default:
                return base + args;
        }
    }

    /**
     * 把 Oracle 风格的缺省子句（{@code " DEFAULT 0"}）翻成目标库写法。
     * 主要处理 SYSDATE / SYSTIMESTAMP / DATE '…' / TIMESTAMP '…' 这类 Oracle 专有写法。
     */
    String defaultClause(String oracleClause) {
        if (oracleClause == null || oracleClause.isBlank()) return "";
        String clause = oracleClause.trim();
        if (!clause.regionMatches(true, 0, "DEFAULT ", 0, 8)) return oracleClause;
        String body = clause.substring(8).trim();
        if (body.isEmpty()) return "";
        String upper = body.toUpperCase(Locale.ROOT);
        if ("SYSDATE".equals(upper)) {
            switch (this) {
                case MYSQL:
                case KINGBASE:
                case POSTGRESQL:
                    return " DEFAULT CURRENT_TIMESTAMP";
                case SQLSERVER:
                    return " DEFAULT GETDATE()";
                default:
                    return " DEFAULT SYSDATE";
            }
        }
        if ("SYSTIMESTAMP".equals(upper)) {
            switch (this) {
                case MYSQL:
                case KINGBASE:
                case POSTGRESQL:
                    return " DEFAULT CURRENT_TIMESTAMP";
                case SQLSERVER:
                    return " DEFAULT SYSDATETIME()";
                default:
                    return " DEFAULT SYSTIMESTAMP";
            }
        }
        // DATE '2020-01-01' / TIMESTAMP '…' 的显式类型前缀只有 Oracle 系需要，其余库接受普通字符串。
        if (upper.startsWith("DATE '") || upper.startsWith("TIMESTAMP '")) {
            body = body.substring(body.indexOf('\'')).trim();
        }
        return " DEFAULT " + body;
    }

    String columnCommentClause(String comment) {
        return this == MYSQL && comment != null && !comment.isBlank()
                ? ddl("mysql/column-comment", Map.of("comment", quote(comment))) : "";
    }

    String createTable(String table, List<String> columns, String primaryKey, String comment) {
        String createTable = ddl("create-table", Map.of("table", table, "columns", columns, "primaryKey", primaryKey));
        if (this == MYSQL && comment != null && !comment.isBlank()) {
            return ddl("mysql/create-table", Map.of("createTable", createTable, "hasComment", true, "comment", quote(comment)));
        }
        return createTable;
    }

    List<String> tableComments(String table, String comment) {
        return comments(table, "", comment);
    }

    List<String> columnComments(String table, String column, String comment) {
        return comments(table, column, comment);
    }

    private List<String> comments(String table, String column, String comment) {
        if (this == MYSQL || comment == null || comment.isBlank()) {
            return List.of();
        }
        boolean columnComment = !column.isEmpty();
        String template = this == SQLSERVER ? "sqlserver/comment" : (columnComment ? "comment-column" : "comment-table");
        return List.of(ddl(template, Map.of("table", this == SQLSERVER ? quote(table) : table,
                "column", this == SQLSERVER ? quote(column) : column, "comment", quote(comment),
                "columnComment", columnComment)));
    }

    /** definition 已包含列名、类型、缺省值和必填约束。 */
    List<String> addColumn(String table, String definition) {
        String template;
        switch (this) {
            case ORACLE:
            case DM:
                template = "oracle/add-column";
                break;
            case SQLSERVER:
                template = "sqlserver/add-column";
                break;
            default:
                template = "add-column";
        }
        return List.of(ddl(template, Map.of("table", table, "definition", definition)));
    }

    /** 增量升级时保留现有默认值，MySQL 需要写完整的列定义。 */
    List<String> modifyColumn(String table, BmfDdlPlan.Column column, String comment) {
        Map<String, Object> model = Map.of("table", table, "column", column.name(),
                "type", type(column.type()), "notNull", column.notNull());
        switch (this) {
            case ORACLE:
            case DM:
                return List.of(ddl("oracle/modify-column", model));
            case MYSQL:
                return List.of(ddl("mysql/modify-column", Map.of("table", table, "column", column.name(),
                        "definition", column.body(this, comment))));
            case SQLSERVER:
                return List.of(ddl("sqlserver/modify-column", model));
            default:
                return List.of(ddl("postgresql/modify-type", model), ddl("postgresql/modify-nullability", model));
        }
    }

    static String ddl(String name, Map<String, Object> model) {
        return CodeTemplates.render("bmf/ddl/" + name + ".sql", model).stripTrailing();
    }

    static String normalize(String type) {
        if (type == null) return "";
        String value = type.toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        if (value.endsWith(",0)")) value = value.substring(0, value.length() - 3) + ")";
        return value;
    }

    /**
     * 索引名：uk_/idx_ + 表 + 列；超过标识符上限时保留前缀并追加名称哈希，避免截断后重名。
     */
    public String indexName(String table, String column, boolean unique) {
        String name = ((unique ? "uk_" : "idx_") + table + "_" + column).toUpperCase(Locale.ROOT);
        if (name.length() <= maxIdentifierLength) return name;
        String hash = Integer.toHexString(name.hashCode()).toUpperCase(Locale.ROOT).replace('-', '0');
        int keep = Math.max(1, maxIdentifierLength - hash.length() - 1);
        return name.substring(0, keep) + "_" + hash;
    }

    /**
     * 从 JDBC 链接推断数据库类型；无法识别时返回 null（由调用方回退 Oracle）。
     */
    public static BmfDdlDialect detect(String jdbcUrl) {
        return from(DatabaseDialect.fromUrl(jdbcUrl));
    }

    /**
     * 从驱动返回的数据库产品名推断方言，用于执行前核对连接与脚本方言是否一致。 <br>
     * DatabaseMetaData.getDatabaseProductName() 的典型取值：Oracle / MySQL / MariaDB / Microsoft SQL Server /
     * DM DBMS / KingbaseES / PostgreSQL。
     */
    public static BmfDdlDialect detectProduct(String productName) {
        return from(DatabaseDialect.fromProduct(productName));
    }

    public static BmfDdlDialect from(DatabaseDialect dialect) {
        return dialect == null ? null : valueOf(dialect.name());
    }

    public DatabaseDialect databaseDialect() {
        return DatabaseDialect.valueOf(name());
    }

    /**
     * 默认方言：取项目默认数据源的链接推断；链接识别不出来时回退 Oracle。
     */
    public static BmfDdlDialect preferred(Project project) {
        try {
            List<NCDataSourceVO> sources = NCPropXmlUtil.readDataSources(project);
            int index = NCPropXmlUtil.getDefaultDataSourceIndex(project, sources);
            BmfDdlDialect detected = index < 0 ? null : detect(sources.get(index).getDatabaseUrl());
            return detected == null ? ORACLE : detected;
        } catch (RuntimeException ignored) {
            // 读不到数据源配置时不影响预览，默认 Oracle。
            return ORACLE;
        }
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
}

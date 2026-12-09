package com.air.nc5dev.editor.database;

import com.air.nc5dev.util.template.CodeTemplates;
import com.intellij.openapi.progress.ProgressIndicator;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Makes a full data copy before a publish transaction changes the source tables. */
public final class DatabaseTableBackup {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT);
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    private DatabaseTableBackup() {
    }

    /** 本次备份默认追加到原表名后的后缀：下划线 + 当前时间戳。 */
    public static String defaultSuffix() {
        return "_" + STAMP.format(LocalDateTime.now());
    }

    /**
     * 读取保存的后缀。若是上一次自动生成的纯时间戳后缀，则换成当前时间戳，
     * 保证「本次备份」默认显示本次时间；用户手工改过的后缀原样保留。
     */
    public static String freshSuffix(String saved) {
        if (saved == null || saved.trim().isEmpty() || saved.trim().matches("_?[0-9]{14}(_[0-9]+)?")) {
            return defaultSuffix();
        }
        return saved.trim();
    }

    public static void copy(Connection connection, DatabaseDialect dialect, Collection<String> tables,
                            List<String> completed, ProgressIndicator progress) throws SQLException {
        copy(connection, dialect, tables, completed, progress, null);
    }

    /** 使用调用方指定的表名后缀备份；后缀只保留字母、数字和下划线，为空时回退到时间戳后缀。 */
    public static void copy(Connection connection, DatabaseDialect dialect, Collection<String> tables,
                            List<String> completed, ProgressIndicator progress, String suffix) throws SQLException {
        if (!connection.getAutoCommit()) {
            throw new SQLException("请在发布事务开始前创建备份表");
        }
        DatabaseMetaData metadata = connection.getMetaData();
        int limit = metadata.getMaxTableNameLength();
        if (limit <= 0) {
            limit = identifierLimit(dialect);
        } else if (dialect == DatabaseDialect.ORACLE && metadata.getDatabaseMajorVersion() < 12) {
            limit = Math.min(limit, 30);
        }
        String stampSuffix = suffix == null ? "" : suffix.trim().replaceAll("[^A-Za-z0-9_]", "");
        if (stampSuffix.isEmpty()) {
            stampSuffix = defaultSuffix();
        }
        int sequence = 0;
        for (String table : new LinkedHashSet<>(tables)) {
            progress.checkCanceled();
            if (!IDENTIFIER.matcher(table).matches()) {
                throw new SQLException("无法备份表名：" + table);
            }
            String backup;
            do {
                if (sequence >= 9999) {
                    throw new SQLException("备份表可用编号已用完：" + table);
                }
                backup = name(table, stampSuffix, ++sequence, limit);
            } while (exists(connection, metadata, backup));
            progress.setText2("备份 " + table + " → " + backup);
            String sql = sql(dialect, table, backup);
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(300);
                statement.executeUpdate(sql);
                completed.add(backup);
            } catch (SQLException error) {
                throw new SQLException("备份表失败：" + table + " → " + backup + "\n" + sql,
                        error.getSQLState(), error.getErrorCode(), error);
            }
        }
    }

    static String name(String original, String suffix, int sequence, int limit) throws SQLException {
        String tail = suffix + "_" + sequence;
        int prefixLength = Math.min(original.length(), limit - tail.length());
        if (prefixLength < 1) {
            throw new SQLException("数据库限制的表名长度不足以存放备份后缀：" + limit);
        }
        return original.substring(0, prefixLength) + tail;
    }

    static String sql(DatabaseDialect dialect, String table, String backup) {
        String template = dialect == DatabaseDialect.SQLSERVER ? "sqlserver/copy-table.sql" : "copy-table.sql";
        return CodeTemplates.render("database/backup/" + template, Map.of("table", table, "backup", backup)).stripTrailing();
    }

    private static int identifierLimit(DatabaseDialect dialect) {
        switch (dialect) {
            case ORACLE:
            case DM:
                return 30;
            case SQLSERVER:
                return 128;
            case MYSQL:
                return 64;
            default:
                return 63;
        }
    }

    private static boolean exists(Connection connection, DatabaseMetaData metadata, String table) throws SQLException {
        String name = table;
        if (metadata.storesUpperCaseIdentifiers()) {
            name = table.toUpperCase(Locale.ROOT);
        } else if (metadata.storesLowerCaseIdentifiers()) {
            name = table.toLowerCase(Locale.ROOT);
        }
        String escape = metadata.getSearchStringEscape();
        String pattern = escape == null || escape.isEmpty() ? name : name.replace("_", escape + "_");
        String schema;
        try {
            schema = connection.getSchema();
        } catch (java.sql.SQLFeatureNotSupportedException | AbstractMethodError unsupported) {
            schema = null;
        }
        try (ResultSet rows = metadata.getTables(connection.getCatalog(), schema, pattern, null)) {
            while (rows.next()) {
                if (name.equalsIgnoreCase(rows.getString("TABLE_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }
}

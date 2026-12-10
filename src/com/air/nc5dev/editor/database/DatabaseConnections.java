package com.air.nc5dev.editor.database;

import com.air.nc5dev.util.jdbc.ConnectionUtil;
import com.air.nc5dev.vo.NCDataSourceVO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class DatabaseConnections {
    private DatabaseConnections() {
    }

    public static Connection connect(NCDataSourceVO source) throws SQLException, ClassNotFoundException {
        String url = source.getDatabaseUrl().trim();
        DatabaseDialect dialect = DatabaseDialect.fromUrl(url);
        if (dialect == null) throw new SQLException("不支持该数据源的 JDBC 类型");
        String driver = driverClass(dialect, url);
        String configuredDriver = source.getDriverClassName();
        if (configuredDriver != null && !configuredDriver.isBlank()) {
            try {
                Class.forName(configuredDriver.trim());
            } catch (ClassNotFoundException missing) {
                // Older prop.xml files may refer to a driver class replaced by the bundled driver.
                Class.forName(driver);
            }
        } else {
            Class.forName(driver);
        }
        Connection connection = ConnectionUtil.getConn(source, connectionUrl(dialect, url), connectionOptions(dialect));
        if (dialect == DatabaseDialect.ORACLE) {
            applyOracleSchema(source, connection);
        }
        return connection;
    }

    /**
     * NC/NCC 的 JDBC 用户通常就是业务表 schema，但 YONPROD 等高版本环境可能用普通连接用户登录。
     * 连接后把 CURRENT_SCHEMA 指向配置用户；若配置用户下没有 sm_appregister，再按业务表归属自动纠正一次。
     */
    private static void applyOracleSchema(NCDataSourceVO source, Connection connection) {
        String preferred = plainOracleIdentifier(source == null ? null : source.getUser());
        if (preferred == null) return;
        alterSchema(connection, preferred);
        if (hasTable(connection, "SM_APPREGISTER")) return;

        List<String> owners = businessSchemaOwners(connection);
        if (owners.isEmpty()) return;
        String selected = null;
        for (String owner : owners) {
            if (owner.equalsIgnoreCase(preferred)) {
                selected = owner;
                break;
            }
        }
        if (selected == null && owners.size() == 1) selected = owners.get(0);
        if (selected != null && !selected.equalsIgnoreCase(preferred)) alterSchema(connection, selected);
    }

    private static void alterSchema(Connection connection, String schema) {
        if (schema == null || schema.isEmpty()) return;
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER SESSION SET CURRENT_SCHEMA = " + quotedOracleIdentifier(schema));
        } catch (SQLException ignored) {
            // 老用户可能没有 ALTER SESSION 权限，保留原连接行为，由后续校验给出明确提示。
        }
    }

    private static boolean hasTable(Connection connection, String tableName) {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT 1 FROM USER_TABLES WHERE TABLE_NAME = ?")) {
            query.setString(1, tableName);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        } catch (SQLException ignored) {
            return false;
        }
    }

    /** 找出同时拥有应用注册、单据类型、编码规则三张核心表的 schema，避免误切到空 schema。 */
    private static List<String> businessSchemaOwners(Connection connection) {
        List<String> owners = new ArrayList<>();
        String sql = "SELECT DISTINCT t.owner FROM ALL_TABLES t "
                + "WHERE t.table_name = 'SM_APPREGISTER' "
                + "AND EXISTS (SELECT 1 FROM ALL_TABLES b WHERE b.owner = t.owner AND b.table_name = 'BD_BILLTYPE') "
                + "AND EXISTS (SELECT 1 FROM ALL_TABLES p WHERE p.owner = t.owner AND p.table_name = 'PUB_BCR_NBCR')";
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                String owner = rows.getString(1);
                if (owner != null && !owner.isBlank()) owners.add(owner);
            }
        } catch (SQLException ignored) {
            // 数据字典视图不可访问时不做自动纠正。
        }
        return owners;
    }

    private static String plainOracleIdentifier(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1).replace("\"\"", "\"");
        }
        if (!value.matches("[A-Za-z][A-Za-z0-9_$#]*")) return null;
        return value.toUpperCase(Locale.ROOT);
    }

    private static String quotedOracleIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    public static String driverClass(DatabaseDialect dialect, String url) {
        switch (dialect) {
            case ORACLE: return "oracle.jdbc.OracleDriver";
            case SQLSERVER: return "com.microsoft.sqlserver.jdbc.SQLServerDriver";
            case POSTGRESQL: return "org.postgresql.Driver";
            case DM: return "dm.jdbc.driver.DmDriver";
            case KINGBASE: return "com.kingbase8.Driver";
            case MYSQL: return url.regionMatches(true, 0, "jdbc:mariadb:", 0, 13)
                    ? "org.mariadb.jdbc.Driver" : "com.mysql.cj.jdbc.Driver";
            default: throw new IllegalArgumentException("没有 JDBC 驱动映射 · " + dialect);
        }
    }

    public static String connectionUrl(DatabaseDialect dialect, String url) {
        if (dialect == DatabaseDialect.KINGBASE && url.toLowerCase(Locale.ROOT).startsWith("jdbc:kingbase9:")) {
            return "jdbc:kingbase8:" + url.substring("jdbc:kingbase9:".length());
        }
        return url;
    }

    private static Properties connectionOptions(DatabaseDialect dialect) {
        Properties options = new Properties();
        switch (dialect) {
            case ORACLE:
                options.setProperty("oracle.net.CONNECT_TIMEOUT", "10000");
                options.setProperty("oracle.jdbc.ReadTimeout", "60000");
                break;
            case SQLSERVER:
                options.setProperty("loginTimeout", "10");
                options.setProperty("socketTimeout", "60000");
                break;
            case POSTGRESQL:
            case KINGBASE:
                options.setProperty("connectTimeout", "10");
                options.setProperty("socketTimeout", "60");
                break;
            case MYSQL:
            case DM:
                options.setProperty("connectTimeout", "10000");
                options.setProperty("socketTimeout", "60000");
                break;
        }
        return options;
    }

}

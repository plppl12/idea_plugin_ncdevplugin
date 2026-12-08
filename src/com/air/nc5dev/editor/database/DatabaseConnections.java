package com.air.nc5dev.editor.database;

import com.air.nc5dev.util.jdbc.ConnectionUtil;
import com.air.nc5dev.vo.NCDataSourceVO;

import java.sql.Connection;
import java.sql.SQLException;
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
        return ConnectionUtil.getConn(source, connectionUrl(dialect, url), connectionOptions(dialect));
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

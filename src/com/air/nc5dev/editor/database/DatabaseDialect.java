package com.air.nc5dev.editor.database;

import java.util.Locale;

/** The database identity shared by metadata designers and their publish workflows. */
public enum DatabaseDialect {
    ORACLE("Oracle"),
    MYSQL("MySQL"),
    SQLSERVER("SQL Server"),
    DM("达梦"),
    KINGBASE("人大金仓"),
    POSTGRESQL("PostgreSQL");

    private final String label;

    DatabaseDialect(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }

    public static DatabaseDialect fromUrl(String url) {
        if (url == null) return null;
        String jdbc = url.trim().toLowerCase(Locale.ROOT);
        if (jdbc.startsWith("jdbc:oracle:")) return ORACLE;
        if (jdbc.startsWith("jdbc:mysql:") || jdbc.startsWith("jdbc:mariadb:")) return MYSQL;
        if (jdbc.startsWith("jdbc:sqlserver:")) return SQLSERVER;
        if (jdbc.startsWith("jdbc:dm:")) return DM;
        if (jdbc.startsWith("jdbc:kingbase8:") || jdbc.startsWith("jdbc:kingbase9:")) return KINGBASE;
        if (jdbc.startsWith("jdbc:postgresql:")) return POSTGRESQL;
        return null;
    }

    public static DatabaseDialect fromProduct(String name) {
        if (name == null) return null;
        String product = name.toLowerCase(Locale.ROOT);
        if (product.contains("kingbase")) return KINGBASE;
        if (product.contains("dm dbms") || product.contains("dameng") || product.contains("达梦")) return DM;
        if (product.contains("oracle")) return ORACLE;
        if (product.contains("mysql") || product.contains("mariadb")) return MYSQL;
        if (product.contains("sql server") || product.contains("sqlserver")) return SQLSERVER;
        if (product.contains("postgres")) return POSTGRESQL;
        return null;
    }

    public String tableForRead(String table, boolean lock) {
        return lock && this == SQLSERVER ? table + " WITH (UPDLOCK, HOLDLOCK)" : table;
    }

    public String rowLockSuffix(boolean lock) {
        return lock && this != SQLSERVER ? " FOR UPDATE" : "";
    }

    public String textLiteral(String value) {
        if (this == MYSQL && value.indexOf((char) 92) >= 0) {
            StringBuilder hex = new StringBuilder();
            for (byte unit : value.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                hex.append(Character.forDigit((unit & 0xff) >>> 4, 16));
                hex.append(Character.forDigit(unit & 0xf, 16));
            }
            return "CONVERT(X'" + hex + "' USING utf8mb4)";
        }
        String prefix = this == SQLSERVER && value.chars().anyMatch(ch -> ch > 127) ? "N" : "";
        return prefix + "'" + value.replace("'", "''") + "'";
    }
}

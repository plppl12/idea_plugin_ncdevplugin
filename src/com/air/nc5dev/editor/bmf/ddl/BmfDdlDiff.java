package com.air.nc5dev.editor.bmf.ddl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 字段级增量脚本：把模型期望的列与数据库已有列对比，生成 ADD / MODIFY 语句。 <br>
 * Field-level upgrade script: compare desired columns with existing ones and emit ADD / MODIFY. <br>
 * <br>
 * 只做新增和类型/必填调整，不删除数据库里多出的列（删除列会丢数据，只在报告里列出）。
 */
final class BmfDdlDiff {
    private BmfDdlDiff() {
    }

    /** 数据库里已有列的简化信息。 */
    static final class DbColumn {
        final String type;
        final boolean notNull;

        DbColumn(String type, boolean notNull) {
            this.type = type == null ? "" : type;
            this.notNull = notNull;
        }
    }

    static final class Result {
        final List<String> statements = new ArrayList<>();
        final List<String> added = new ArrayList<>();
        final List<String> modified = new ArrayList<>();
        final List<String> extra = new ArrayList<>();

        boolean hasChanges() {
            return !statements.isEmpty();
        }

        /** 一行中文摘要，用于执行结果提示。 */
        String summary() {
            List<String> parts = new ArrayList<>();
            if (!added.isEmpty()) parts.add("新增列 " + added.size() + "（" + String.join("、", added) + "）");
            if (!modified.isEmpty()) parts.add("调整列 " + modified.size() + "（" + String.join("、", modified) + "）");
            if (!extra.isEmpty()) parts.add("库中多出列 " + extra.size() + "（" + String.join("、", extra) + "，未删除）");
            return String.join("；", parts);
        }
    }

    /**
     * 生成某张表的增量语句。existing 的键必须是 UPPER CASE 列名。
     */
    static Result alter(BmfDdlPlan.Table table, BmfDdlDialect dialect, Map<String, DbColumn> existing) {
        Result result = new Result();
        Map<String, DbColumn> current = new LinkedHashMap<>();
        existing.forEach((name, column) -> current.put(name.toUpperCase(Locale.ROOT), column));
        Map<String, String> comments = table.columnComments();
        for (BmfDdlPlan.Column column : table.columns()) {
            String key = column.name().toUpperCase(Locale.ROOT);
            DbColumn db = current.remove(key);
            if (db == null) {
                result.statements.addAll(dialect.addColumn(table.name(),
                        column.definition(dialect, comments.get(column.name()))));
                result.added.add(column.name());
                continue;
            }
            String wanted = BmfDdlDialect.normalize(dialect.type(column.type()));
            String actual = BmfDdlDialect.normalize(db.type);
            boolean typeChanged = !sameType(dialect, wanted, actual);
            boolean tighten = column.notNull() && !db.notNull;
            boolean relax = !column.notNull() && db.notNull;
            if (!typeChanged && !tighten && !relax) continue;
            result.statements.addAll(dialect.modifyColumn(table.name(), column, comments.get(column.name())));
            List<String> details = new ArrayList<>();
            if (typeChanged) details.add(db.type + " → " + dialect.type(column.type()));
            if (tighten) details.add("增加 NOT NULL");
            if (relax) details.add("取消 NOT NULL");
            result.modified.add(column.name() + (details.isEmpty() ? "" : "（" + String.join("，", details) + "）"));
        }
        result.extra.addAll(current.keySet());
        return result;
    }

    /**
     * 类型是否等价。 <br>
     * 只要有一边没写长度/精度（例如逻辑上的 NUMBER、各库元数据对无精度数值给出的默认精度），就只比类型名，
     * 避免把默认精度差异当成需要改写的变更，反复生成 MODIFY。
     */
    private static boolean sameType(BmfDdlDialect dialect, String wanted, String actual) {
        if (wanted.equals(actual)) return true;
        String wantedBase = baseOf(wanted);
        String actualBase = baseOf(actual);
        if (!wantedBase.equals(actualBase)) return false;
        int wantedSize = sizeOf(wanted);
        int actualSize = sizeOf(actual);
        if (wantedSize <= 0 || actualSize <= 0) return true;
        // SQL Server 的 NCHAR/NVARCHAR 在部分驱动里按字节返回长度，差 2 倍视为同一列。
        return dialect == BmfDdlDialect.SQLSERVER && wantedBase.startsWith("N") && wantedSize * 2 == actualSize;
    }

    private static String baseOf(String type) {
        int bracket = type.indexOf('(');
        return bracket < 0 ? type : type.substring(0, bracket);
    }

    private static int sizeOf(String type) {
        int open = type.indexOf('(');
        int close = type.indexOf(')');
        if (open < 0 || close <= open) return -1;
        String args = type.substring(open + 1, close);
        int comma = args.indexOf(',');
        try {
            return Integer.parseInt((comma < 0 ? args : args.substring(0, comma)).trim());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }
}

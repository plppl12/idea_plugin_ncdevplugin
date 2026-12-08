//
// Source code recreated from a .class file by IntelliJ IDEA
// (powered by FernFlower decompiler)
//

package nc.uap.studio.pub.db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.template.CodeTemplates;
import com.air.nc5dev.vo.ItemsItemVO;
import nc.uap.studio.pub.db.model.IColumn;
import nc.uap.studio.pub.db.model.ITable;
import nc.uap.studio.pub.db.script.export.IScriptExportStratege;
import nc.uap.studio.pub.db.script.export.InitDataExportStratege2;

public class ScriptHelper {
    public ScriptHelper() {
    }

    public static String getSelectTable(String sql) {
        String regex = "";
        if (Pattern.matches("^.*\\swhere\\s.*$", sql)) {
            regex = "(from)(.+?)(where)";
        } else {
            regex = "(from)(.+)$";
        }

        Pattern pattern = Pattern.compile(regex, 2);
        Matcher matcher = pattern.matcher(sql);
        return matcher.find() ? matcher.group(2) : null;
    }

    public static String convert2DeleteSql(ITable table, Map<String, Object> result, String separator,
                                           ItemsItemVO itemVO) {
        List<IColumn> primaryKeys = table.getPkConstraint().getColumns();
        if (primaryKeys == null || primaryKeys.isEmpty()) {
            return "";
        }
        List<Map<String, String>> keys = new ArrayList<>();
        for (IColumn column : primaryKeys) {
            keys.add(Map.of("name", column.getName(), "value",
                    SqlUtil.formatSql(result.get(column.getName()), column.getDataType())));
        }
        return CodeTemplates.render("sql/export/delete.sql", Map.of(
                "table", qualifiedTable(table, itemVO), "keys", keys, "separator", separator));
    }

    public static String convert2InsertSqls(ITable table, Map<String, Object> result, String separator,
                                             IScriptExportStratege strategy, ItemsItemVO itemVO) {
        List<String> columns = new ArrayList<>();
        List<String> values = new ArrayList<>();
        List<IColumn> primaryKeys = table.getPkConstraint().getColumns();
        if (primaryKeys != null) {
            for (IColumn column : primaryKeys) {
                if (column != null) {
                    String name = column.getName();
                    columns.add(name);
                    values.add(SqlUtil.formatSql(result.get(name), column.getDataType()));
                }
            }
        }
        List<String> primaryColumns = new ArrayList<>(columns);
        List<String> multilingualColumns = new ArrayList<>();
        for (Entry<String, Object> entry : result.entrySet()) {
            String name = entry.getKey();
            if (primaryColumns.contains(name)) {
                continue;
            }
            IColumn column = table.getColumnByName(name);
            String value;
            if (isBlobColumn(column)) {
                value = "null";
            } else if (!isMultColumn(column, table, strategy) && !multilingualColumns.contains(name)) {
                value = SqlUtil.formatSql(entry.getValue(), column.getDataType());
            } else {
                if (Character.isDigit(name.charAt(name.length() - 1))) {
                    continue;
                }
                value = "'~'";
                multilingualColumns.clear();
                for (int suffix = 2; suffix <= 6; suffix++) {
                    multilingualColumns.add(name + suffix);
                }
            }
            columns.add(name);
            values.add(value);
        }
        return CodeTemplates.render("sql/export/insert.sql", Map.of(
                "table", qualifiedTable(table, itemVO), "columns", String.join(",", columns),
                "values", String.join(",", values), "separator", separator));
    }

    private static String qualifiedTable(ITable table, ItemsItemVO item) {
        String schema = item.getSchema();
        return StringUtil.isNotBlank(schema) ? schema + table.getName() : table.getName();
    }

    public static boolean isBlobColumn(IColumn col) {
        return col.getTypeName().equalsIgnoreCase("image")
                || col.getTypeName().equalsIgnoreCase("blob")
                || col.getTypeName().equalsIgnoreCase("blob(128m)");
    }

    public static boolean isMultColumn(IColumn col, ITable table, IScriptExportStratege stratege) {
        if (stratege instanceof InitDataExportStratege2) {
            Map<String, List<String>> mlTableInfo = ((InitDataExportStratege2) stratege).getMlTableInfo();
            List<String> list = (List) mlTableInfo.get(table.getName());
            if (list != null) {
                return list.contains(col.getName().toLowerCase());
            }
        }

        return false;
    }
}

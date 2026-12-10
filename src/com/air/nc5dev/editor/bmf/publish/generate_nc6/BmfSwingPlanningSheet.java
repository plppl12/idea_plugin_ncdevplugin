package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BmfSwingPlanningSheet {
    private static final Map<String, String> HEADERS = Map.ofEntries(
            Map.entry("功能编码", "code"), Map.entry("节点编码", "code"), Map.entry("功能名称", "name"),
            Map.entry("模块名", "module"), Map.entry("模块编码", "moduleCode"),
            Map.entry("上级功能主键", "parentFunction"), Map.entry("组织类型编码", "organization"),
            Map.entry("菜单编码", "menuCode"), Map.entry("菜单名称", "menuName"),
            Map.entry("上级菜单主键", "menuParent"), Map.entry("单据类型", "billType"),
            Map.entry("单据类型名称", "billName"));

    private BmfSwingPlanningSheet() {
    }

    public static List<Map<String, String>> read(Workbook workbook) {
        var formatter = new DataFormatter();
        List<Map<String, String>> rows = new ArrayList<>();
        for (var sheet : workbook) {
            Map<Integer, String> headers = new LinkedHashMap<>();
            for (Row row : sheet) {
                if (headers.isEmpty()) {
                    Map<Integer, String> candidate = new LinkedHashMap<>();
                    row.forEach(cell -> {
                        String key = HEADERS.get(formatter.formatCellValue(cell).trim());
                        if (key != null) {
                            candidate.put(cell.getColumnIndex(), key);
                        }
                    });
                    if (candidate.containsValue("code")) {
                        headers.putAll(candidate);
                    }
                } else {
                    Map<String, String> item = new LinkedHashMap<>();
                    headers.forEach((column, key) -> item.put(key, formatter.formatCellValue(row.getCell(column)).trim()));
                    if (!item.getOrDefault("code", "").isEmpty()) {
                        rows.add(item);
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("表格中找不到带「功能编码」列的功能规划记录");
        }
        return rows;
    }
}

package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum;
import org.dom4j.Element;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

/** Derives card edit defaults shared by the client listeners and the bill template. */
public final class BmfSwingEditSources {
    private static final Set<String> SYSTEM_FIELDS = Set.of("dr", "ts", "creator", "creationtime", "modifier",
            "modifiedtime", "approver", "approvetime", "billstatus", "vbillstatus", "fstatusflag");
    private static final Set<String> NUMERIC_TYPES = Set.of("Integer", "UFDouble", "UFMoney", "BigDecimal");

    private final Map<String, Set<String>> lockedByEntity = new LinkedHashMap<>();
    private final Set<String> amountTables = new LinkedHashSet<>();
    private final String headKey;

    public BmfSwingEditSources(BmfCanvasDocument model, List<Element> entities) {
        Element head = entities.get(0);
        headKey = attr(head, "name");
        String headPrimaryKey = model.items(head).stream().filter(field -> isPrimary(head, field))
                .map(field -> attr(field, "name")).findFirst().orElseThrow();
        for (Element entity : entities) {
            String tableCode = attr(entity, "name");
            Set<String> locked = new LinkedHashSet<>();
            List<Element> fields = model.items(entity);
            if (entity != head && hasNumericField(fields, "nquantity", false)
                    && hasNumericField(fields, "nprice", false) && hasNumericField(fields, "namount", true)) {
                amountTables.add(tableCode);
                locked.add("namount");
            }
            for (Element field : fields) {
                String key = attr(field, "name");
                if (isPrimary(entity, field) || (entity != head && headPrimaryKey.equals(key))
                        || SYSTEM_FIELDS.contains(key.toLowerCase(java.util.Locale.ROOT))
                        || "true".equalsIgnoreCase(attr(field, "isReadOnly"))
                        || BmfCanvasCodeGeneration.isLogical(field)) {
                    locked.add(key);
                }
            }
            lockedByEntity.put(tableCode, locked);
        }
    }

    public boolean editable(String tableCode, String field) {
        return !lockedByEntity.get(tableCode).contains(field);
    }

    private static boolean isPrimary(Element entity, Element field) {
        String id = attr(entity, "keyAttributeId");
        return !id.isEmpty() && id.equals(attr(field, "id"));
    }

    private static boolean hasNumericField(List<Element> fields, String name, boolean decimal) {
        return fields.stream().anyMatch(field -> {
            if (!name.equals(attr(field, "name")) || attr(field, "fieldName").isBlank()
                    || BmfCanvasCodeGeneration.isLogical(field) || "REF".equalsIgnoreCase(attr(field, "dataTypeStyle"))) {
                return false;
            }
            PropertyDataTypeEnum type = PropertyDataTypeEnum.ofType(attr(field, "dataType"));
            return type != null && NUMERIC_TYPES.contains(type.getTypeName())
                    && (!decimal || !"Integer".equals(type.getTypeName()));
        });
    }

    public Map<String, Object> templateModel(String packageName) {
        List<Map<String, String>> bodyRules = lockedByEntity.entrySet().stream()
                .filter(entry -> !headKey.equals(entry.getKey()))
                .map(entry -> Map.of("tableName", BmfSwingNodeSources.quote(entry.getKey()),
                        "readOnly", set(entry.getValue())))
                .collect(Collectors.toList());
        return Map.of("packageName", packageName, "headReadOnly", set(lockedByEntity.get(headKey)),
                "amountTables", set(amountTables), "bodyRules", bodyRules);
    }

    private static String set(Set<String> values) {
        if (values.isEmpty()) return "java.util.Collections.emptySet()";
        // NC6 运行在 JDK6，禁止 diamond 语法，必须显式写泛型参数。
        return values.stream().map(BmfSwingNodeSources::quote)
                .collect(Collectors.joining(", ", "new HashSet<String>(Arrays.asList(", "))"));
    }
}

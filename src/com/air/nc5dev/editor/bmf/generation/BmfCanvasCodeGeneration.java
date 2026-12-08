package com.air.nc5dev.editor.bmf.generation;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.util.template.CodeTemplates;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlPlan;

import com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum;
import org.dom4j.Element;

import javax.lang.model.SourceVersion;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEntity;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEnum;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.label;

public final class BmfCanvasCodeGeneration {
    private BmfCanvasCodeGeneration() {
    }

    public static String requireQualifiedName(String value, String label) {
        if (!SourceVersion.isName(value) || !value.contains(".")) {
            throw new IllegalArgumentException(label + "需要使用带包名的 Java 名称 · " + value);
        }
        return value;
    }

    // 按 NC 的 SuperVO、MDEnum 和聚合 VO 约定生成，保留模型的包名、类名和字段顺序。
    // Generate NC-style SuperVO, MDEnum and aggregate VO sources using the model's classes and field order.
    public static Map<String, String> javaFiles(BmfCanvasDocument model) {
        return javaFiles(model, false, null);
    }

    /**
     * @param lombok true 时用 Lombok @Getter/@Setter 注解，不再输出 get/set 方法文本
     * @param only   非空时只生成这些节点（当前选中实体/枚举）；null 表示生成全部
     */
    public static Map<String, String> javaFiles(BmfCanvasDocument model, boolean lombok, Set<String> only) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Element node : model.nodes()) {
            if (!isEntity(node) && !isEnum(node)) continue;
            if (only != null && !only.contains(attr(node, "id"))) continue;
            String fqn = qualifiedName(attr(node, "fullClassName"), "Java 类名 · " + label(node));
            addSource(result, fqn,
                    isEntity(node) ? entityCode(model, node, fqn, lombok) : enumCode(model, node, fqn));
        }
        for (Element node : model.nodes()) {
            if (!isEntity(node)) continue;
            if (only != null && !only.contains(attr(node, "id"))) continue;
            Element accessor = node.element("accessor");
            if (accessor == null || accessor.element("properties") == null) continue;
            String wrapper = accessor.element("properties").elements("property").stream()
                    .filter(property -> "wrapclsname".equalsIgnoreCase(attr(property, "name")))
                    .map(property -> attr(property, "value")).filter(value -> !value.isBlank()).findFirst().orElse("");
            if (!wrapper.isBlank()) {
                String fqn = qualifiedName(wrapper, "聚合 VO 类名");
                addSource(result, fqn, aggregateCode(model, node, fqn));
            }
        }
        if (result.isEmpty()) throw new IllegalArgumentException("当前组件没有可生成的 Java 类");
        return result;
    }

    private static String entityCode(BmfCanvasDocument model, Element node, String name, boolean lombok) {
        String superclass = "nc.vo.pub.SuperVO";
        String id = attr(node, "id");
        for (Element link : model.relations()) {
            if ("ExtendConnection".equalsIgnoreCase(link.getName()) && id.equals(attr(link, "source"))) {
                Element base = nodeById(model, attr(link, "target"));
                if (base != null) superclass = qualifiedName(attr(base, "fullClassName"), "父实体 Java 类名");
            }
        }
        List<Map<String, String>> fields = new ArrayList<>();
        Set<String> fieldNames = new HashSet<>();
        Set<String> accessorNames = new HashSet<>();
        for (Element field : model.items(node)) {
            String property = qualifiedName(attr(field, "name"), "Java 字段名 · " + label(node));
            if (property.indexOf('.') >= 0 || !accessorNames.add(capital(property))) {
                throw new IllegalArgumentException("重复或无效的 Java 字段名：" + property);
            }
            if (Set.of("class", "primaryKey", "PKFieldName", "tableName", "entityName").contains(property)
                    || !fieldNames.add(property)) {
                throw new IllegalArgumentException("字段名与 NC VO 方法冲突：" + property);
            }
            String text = label(field);
            fields.add(Map.of("label", comment(text.isBlank() ? property : text),
                    "name", property, "suffix", capital(property), "type", javaType(model, field)));
        }
        String key = attr(node, "keyAttributeId");
        String keyName = model.items(node).stream().filter(field -> key.equals(attr(field, "id")))
                .map(field -> attr(field, "name")).findFirst().orElse("");
        Map<String, Object> code = sourceModel(name, label(node));
        code.put("superclass", superclass);
        code.put("lombok", lombok);
        code.put("fields", fields);
        code.put("keyName", keyName.isBlank() ? "null" : javaString(keyName));
        code.put("tableName", javaString(attr(node, "tableName")));
        return CodeTemplates.render("bmf/vo/entity.java", code);
    }

    private static String javaType(BmfCanvasDocument model, Element field) {
        String style = attr(field, "dataTypeStyle").toUpperCase(Locale.ROOT);
        String id = attr(field, "dataType");
        PropertyDataTypeEnum type = PropertyDataTypeEnum.ofType(id);
        if ("REF".equals(style)) return "String";
        Element target = nodeById(model, id);
        String typeName = type != null ? type.getTypeName() : "";
        if (typeName.isBlank() && target != null && isEnum(target)) {
            PropertyDataTypeEnum valueType = PropertyDataTypeEnum.ofType(attr(target, "dataType"));
            typeName = valueType == null ? "" : valueType.getTypeName();
        }
        String base;
        switch (typeName) {
            case "UFDate_begin":
            case "UFDate_end":
                base = "nc.vo.pub.lang.UFDate";
                break;
            case "UFDouble":
            case "UFBoolean":
            case "UFDate":
            case "UFDateTime":
            case "UFTime":
            case "UFLiteralDate":
                base = "nc.vo.pub.lang." + typeName;
                break;
            case "UFMoney":
                base = "nc.vo.pub.lang.UFDouble";
                break;
            case "Integer":
                base = "Integer";
                break;
            case "BigDecimal":
                base = "java.math.BigDecimal";
                break;
            case "IMAGE":
            case "BLOB":
                base = "byte[]";
                break;
            default:
                base = target != null && isEntity(target)
                        ? qualifiedName(attr(target, "fullClassName"), "关联实体 Java 类名") : "String";
        }
        if ("ARRAY".equals(style)) return base + "[]";
        if ("SET".equals(style)) return "java.util.Set<" + base + ">";
        if ("VECTOR".equals(style)) return "java.util.Vector<" + base + ">";
        if ("LIST".equals(style)) return "java.util.List<" + base + ">";
        return base;
    }

    private static String enumCode(BmfCanvasDocument model, Element node, String name) {
        List<Map<String, String>> values = new ArrayList<>();
        Set<String> constants = new HashSet<>();
        boolean numeric = PropertyDataTypeEnum.BS000010000100001004.getDataType().equals(attr(node, "dataType"));
        int index = 0;
        for (Element value : model.items(node)) {
            String wire = attr(value, "enumValue");
            String codeName = attr(value, "description").trim().toUpperCase(Locale.ROOT);
            if (!SourceVersion.isIdentifier(codeName) || SourceVersion.isKeyword(codeName) || !constants.add(codeName)) {
                do {
                    codeName = "VALUE_" + index++;
                } while (!constants.add(codeName));
            }
            values.add(Map.of("label", comment(attr(value, "enumDisplay")), "name", codeName,
                    "type", numeric ? "int" : "String",
                    "value", numeric ? Integer.toString(Integer.parseInt(wire)) : javaString(wire)));
        }
        Map<String, Object> code = sourceModel(name, label(node));
        code.put("constants", values);
        return CodeTemplates.render("bmf/vo/enum.java", code);
    }

    private static String aggregateCode(BmfCanvasDocument model, Element node, String name) {
        String parent = qualifiedName(attr(node, "fullClassName"), "聚合主实体类名");
        List<Map<String, String>> children = new ArrayList<>();
        for (Element link : model.relations()) {
            if (!"AggregationRelation".equalsIgnoreCase(link.getName()) || !attr(node, "id").equals(attr(link,
                    "source")))
                continue;
            Element child = nodeById(model, attr(link, "target"));
            if (child == null || !isEntity(child)) continue;
            String childType = qualifiedName(attr(child, "fullClassName"), "聚合子实体类名");
            children.add(Map.of("type", childType, "className", simple(childType), "label", comment(label(child))));
        }
        Map<String, Object> code = sourceModel(name, label(node));
        code.put("parentType", parent);
        code.put("children", children);
        return CodeTemplates.render("bmf/vo/aggregate.java", code);
    }

    // 只生成物理列，跳过动态、计算和聚合属性；类型先归一到逻辑类型，再由方言翻译，保留主键及列说明。
    // Generate physical columns with logical types translated per dialect, keys and comments; omit virtual fields.
    public static BmfDdlPlan ddlPlan(BmfCanvasDocument model, BmfDdlDialect dialect) {
        BmfDdlPlan plan = new BmfDdlPlan(dialect);
        for (Element node : model.nodes()) {
            if (!isEntity(node) || "false".equalsIgnoreCase(attr(node, "isCreateSQL"))) continue;
            String table = sqlName(attr(node, "tableName"), "表名");
            BmfDdlPlan.Table target = plan.addTable(table, label(node));
            Map<String, String> definitions = new LinkedHashMap<>();
            String keyAttributeId = attr(node, "keyAttributeId");
            String primary = "";
            boolean overrodeDr = false;
            boolean overrodeTs = false;
            for (Element field : model.items(node)) {
                if (isLogical(field)) continue;
                String fieldName = attr(field, "fieldName");
                if (fieldName.isBlank()) continue;
                String name = sqlName(fieldName, "字段名 · " + table);
                String key = name.toUpperCase(Locale.ROOT);
                if (definitions.putIfAbsent(key, name) != null)
                    throw new IllegalArgumentException("重复的物理字段：" + table + "." + name);
                // NC 表固定包含 dr、ts 两列；模型已声明时记下覆盖事实，按标准定义输出，也不校验其原类型。
                // NC tables always carry dr/ts; remember model declarations so the override is reported.
                if ("DR".equals(key)) {
                    overrodeDr = true;
                    continue;
                }
                if ("TS".equals(key)) {
                    overrodeTs = true;
                    continue;
                }
                String type = oracleType(field, table + "." + name);
                boolean isPrimary = !keyAttributeId.isBlank() && keyAttributeId.equals(attr(field, "id"));
                boolean required = isPrimary || "false".equalsIgnoreCase(attr(field, "isNullable"))
                        || "false".equalsIgnoreCase(attr(field, "nullable"));
                target.addColumn(new BmfDdlPlan.Column(name, type, required, oracleDefault(field, type)), label(field));
                if (isPrimary) primary = name;
            }
            if (definitions.isEmpty()) throw new IllegalArgumentException("实体没有可生成的物理字段：" + table);
            if (!keyAttributeId.isBlank() && primary.isBlank()) {
                throw new IllegalArgumentException("主键未对应物理字段：" + table);
            }
            if ("DR".equalsIgnoreCase(primary) || "TS".equalsIgnoreCase(primary)) {
                throw new IllegalArgumentException("NC 标准列 dr/ts 不能作为主键：" + table);
            }
            target.addColumn(new BmfDdlPlan.Column("dr", "NUMBER(1)", false, " DEFAULT 0"), null);
            target.addColumn(new BmfDdlPlan.Column("ts", "VARCHAR2(19)", false, ""), null);
            target.primaryKey(primary);
            if (overrodeDr) plan.addNote(table + ".dr 已按 NC 标准列输出（NUMBER(1) DEFAULT 0），模型中的原定义不生效");
            if (overrodeTs) plan.addNote(table + ".ts 已按 NC 标准列输出（VARCHAR2(19)），模型中的原定义不生效");
            addIndexes(model, node, table, primary, target, dialect);
        }
        if (plan.tables().isEmpty()) throw new IllegalArgumentException("当前组件没有启用建表的实体");
        return plan;
    }

    /**
     * 生成索引：模型标注唯一（isUnique/unique）的列建唯一索引，指向其它实体的引用列建普通索引。
     * 主键列不重复建索引；没有标注时只依赖引用关系，避免给每张表堆一堆用不到的索引。
     */
    private static void addIndexes(BmfCanvasDocument model, Element node, String table, String primary,
                                   BmfDdlPlan.Table target, BmfDdlDialect dialect) {
        for (BmfDdlPlan.Column column : target.columns()) {
            if (column.name().equalsIgnoreCase(primary)) continue;
            Element field = model.items(node).stream()
                    .filter(item -> column.name().equals(attr(item, "fieldName")))
                    .findFirst().orElse(null);
            if (field == null) continue;
            boolean unique = Boolean.parseBoolean(attr(field, "isUnique")) || Boolean.parseBoolean(attr(field, "unique"));
            boolean reference = "REF".equalsIgnoreCase(attr(field, "dataTypeStyle")) || targetsEntity(model, field);
            if (!unique && !reference) continue;
            target.addIndex(new BmfDdlPlan.Index(dialect.indexName(table, column.name(), unique), unique,
                    List.of(column.name())));
        }
    }

    /** 字段类型是否指向本组件里的实体（枚举、标量不需要索引）。 */
    private static boolean targetsEntity(BmfCanvasDocument model, Element field) {
        Element type = nodeById(model, attr(field, "dataType"));
        return type != null && isEntity(type);
    }
    /** 虚拟列（无物理存储）：动态表、计算属性、集合类型样式、聚合访问器。 */
    public static boolean isLogical(Element field) {
        // 一些正式 NC 文件的物理列也带 dynamic=true，需结合动态表、访问策略和类型样式识别虚拟列。
        // Some shipped NC models set dynamic=true on physical columns, so also inspect the table, accessor and type
        // style.
        return !attr(field, "dynamicTable").isBlank() || Boolean.parseBoolean(attr(field, "calculation"))
                || Set.of("array", "list", "set", "vector").contains(attr(field, "dataTypeStyle").toLowerCase(Locale.ROOT))
                || attr(field, "accessStrategy").endsWith("BodyOfAggVOAccessor");
    }

    public static String oracleType(Element field, String context) {
        String storage = attr(field, "fieldType");
        if (storage.isBlank()) storage = attr(field, "dbtype");
        if (storage.isBlank()) {
            PropertyDataTypeEnum type = PropertyDataTypeEnum.ofType(attr(field, "dataType"));
            storage = type == null ? "char" : type.getFieldType();
        }
        int length = BmfCanvasDocument.integer(field, "length", 0);
        int scale = BmfCanvasDocument.integer(field, "precise", 0);
        switch (storage.toLowerCase(Locale.ROOT)) {
            case "char":
            case "nchar":
                return storage.toUpperCase(Locale.ROOT) + "(" + (length > 0 ? length : 20) + ")";
            case "varchar":
            case "varchar2":
            case "nvarchar":
            case "nvarchar2":
                if (length > 4000) return "CLOB";
                return (storage.toLowerCase(Locale.ROOT).startsWith("n") ? "NVARCHAR2" : "VARCHAR2")
                        + "(" + (length > 0 ? length : 255) + ")";
            case "smallint":
            case "int":
            case "integer":
            case "bigint":
                return "NUMBER(" + (storage.equalsIgnoreCase("bigint") ? 19 : 10) + ")";
            case "number":
            case "numeric":
            case "decimal":
                if (length > 38 || scale < 0 || (length > 0 && scale > length)) {
                    throw new IllegalArgumentException("数值精度无效：" + context);
                }
                return length > 0 ? "NUMBER(" + length + "," + scale + ")" : "NUMBER";
            case "float":
            case "real":
            case "double":
                return "BINARY_DOUBLE";
            case "boolean":
            case "bool":
            case "bit":
                return "CHAR(1)";
            case "date":
                return "DATE";
            case "datetime":
            case "timestamp":
                return "TIMESTAMP";
            case "blob":
            case "image":
            case "binary":
            case "varbinary":
                return "BLOB";
            case "text":
            case "clob":
            case "nclob":
                return "CLOB";
            default:
                throw new IllegalArgumentException("无法映射字段类型：" + context + " (" + storage + ")");
        }
    }

    public static String oracleDefault(Element field, String type) {
        String value = attr(field, "defaultValue").trim();
        if (value.isBlank() || "~".equals(value) || "null".equalsIgnoreCase(value)) return "";
        if (type.startsWith("NUMBER") || type.equals("BINARY_DOUBLE")) {
            try {
                return " DEFAULT " + new BigDecimal(value).toString();
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("无法生成字段的数值缺省值：" + attr(field, "name"));
            }
        }
        if (type.equals("DATE") && "SYSDATE".equalsIgnoreCase(value)) return " DEFAULT SYSDATE";
        if (type.equals("TIMESTAMP") && "SYSTIMESTAMP".equalsIgnoreCase(value)) return " DEFAULT SYSTIMESTAMP";
        if (type.equals("DATE") && value.matches("\\d{4}-\\d{2}-\\d{2}")) return " DEFAULT DATE " + sqlString(value);
        if (type.equals("TIMESTAMP") && value.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?")) {
            return " DEFAULT TIMESTAMP " + sqlString(value);
        }
        if (type.equals("DATE") || type.equals("TIMESTAMP") || type.endsWith("LOB")) {
            throw new IllegalArgumentException("无法生成字段的缺省值：" + attr(field, "name"));
        }
        if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'"))
            value = value.substring(1, value.length() - 1).replace("''", "'");
        return " DEFAULT " + sqlString(value);
    }

    private static String qualifiedName(String name, String context) {
        if (!SourceVersion.isName(name)) throw new IllegalArgumentException(context + " 无效：" + name);
        return name;
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static String capital(String name) {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static String comment(String text) {
        return text.replace("*/", "* /").replace("\\", "／").replaceAll("[\\r\\n]", " ");
    }

    private static String javaString(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t") + "\"";
    }

    private static String sqlString(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    private static String sqlName(String name, String context) {
        if (!name.matches("[A-Za-z][A-Za-z0-9_$#]{0,29}"))
            throw new IllegalArgumentException("Oracle " + context + "无效：" + name);
        return name;
    }

    private static Element nodeById(BmfCanvasDocument model, String id) {
        return model.nodes().stream().filter(node -> attr(node, "id").equals(id)).findFirst().orElse(null);
    }

    private static Map<String, Object> sourceModel(String name, String label) {
        int separator = name.lastIndexOf('.');
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("hasPackage", separator >= 0);
        model.put("packageName", separator < 0 ? "" : name.substring(0, separator));
        model.put("className", simple(name));
        model.put("label", comment(label));
        return model;
    }

    private static void addSource(Map<String, String> files, String name, String content) {
        if (files.putIfAbsent(name.replace('.', '/') + ".java", content) != null)
            throw new IllegalArgumentException("重复的 Java 类：" + name);
    }
}

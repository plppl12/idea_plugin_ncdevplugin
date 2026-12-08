package com.air.nc5dev.editor.bmf.validation;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;

import com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum;
import org.dom4j.Element;

import javax.lang.model.SourceVersion;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.hasPhysicalColumn;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEntity;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.isEnum;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.label;

/**
 * 元数据体检：把"建表或运行期才会暴露"的问题提前到编辑阶段。 <br>
 * Metadata lint: surface problems that would otherwise appear at DDL time or at runtime. <br>
 * <br>
 * 只读检查，不修改模型；可自动修复的问题带一个 fix 动作，由界面在用户确认后执行。
 * Read-only checks; fixable issues carry an action the UI can run after confirmation.
 */
public final class BmfMetadataLint {
    private BmfMetadataLint() {
    }

    public enum Severity {
        ERROR("错误"), WARN("建议");

        final String label;

        Severity(String label) {
            this.label = label;
        }
    }

    public static final class Issue {
        final Severity severity;
        final Element node;
        final Element field;
        final String object;
        final String message;
        final String hint;
        public final Runnable fix;

        Issue(Severity severity, Element node, Element field, String object, String message, String hint,
              Runnable fix) {
            this.severity = severity;
            this.node = node;
            this.field = field;
            this.object = object;
            this.message = message;
            this.hint = hint;
            this.fix = fix;
        }

        boolean fixable() {
            return fix != null;
        }
    }

    /** Oracle 标识符：1-30 位，字母开头，仅字母、数字、_、$、#。 */
    private static final String SQL_NAME = "[A-Za-z][A-Za-z0-9_$#]{0,29}";
    /** SuperVO 已有方法名，作为字段名会让生成的 Java 无法编译。 */
    private static final Set<String> NC_RESERVED_FIELDS =
            Set.of("class", "primarykey", "pkfieldname", "tablename", "entityname");
    /** 常见 Oracle 保留字。建表不会报错，但后续查询必须加引号，容易埋坑，按"建议"提示。 */
    private static final Set<String> ORACLE_RESERVED = Set.of(
            "ACCESS", "ADD", "ALL", "ALTER", "AND", "ANY", "AS", "ASC", "AUDIT", "BETWEEN", "BY", "CHAR", "CHECK",
            "CLUSTER", "COLUMN", "COMMENT", "COMPRESS", "CONNECT", "CREATE", "CURRENT", "DATE", "DECIMAL", "DEFAULT",
            "DELETE", "DESC", "DISTINCT", "DROP", "ELSE", "EXCLUSIVE", "EXISTS", "FILE", "FLOAT", "FOR", "FROM",
            "GRANT", "GROUP", "HAVING", "IDENTIFIED", "IMMEDIATE", "IN", "INCREMENT", "INDEX", "INITIAL", "INSERT",
            "INTEGER", "INTERSECT", "INTO", "IS", "LEVEL", "LIKE", "LOCK", "LONG", "MAXEXTENTS", "MINUS", "MODE",
            "MODIFY", "NOAUDIT", "NOCOMPRESS", "NOT", "NOWAIT", "NULL", "NUMBER", "OF", "OFFLINE", "ON", "ONLINE",
            "OPTION", "OR", "ORDER", "PCTFREE", "PRIOR", "PRIVILEGES", "PUBLIC", "RAW", "RENAME", "RESOURCE",
            "REVOKE", "ROW", "ROWID", "ROWNUM", "ROWS", "SELECT", "SESSION", "SET", "SHARE", "SIZE", "SMALLINT",
            "START", "SUCCESSFUL", "SYNONYM", "SYSDATE", "TABLE", "THEN", "TO", "TRIGGER", "UID", "UNION", "UNIQUE",
            "UPDATE", "USER", "VALIDATE", "VALUES", "VARCHAR", "VARCHAR2", "VIEW", "WHENEVER", "WHERE", "WITH");

    public static List<Issue> check(BmfCanvasDocument model) {
        List<Issue> issues = new ArrayList<>();
        Map<String, Element> tables = new LinkedHashMap<>();
        Set<String> knownTypes = new LinkedHashSet<>();
        for (Element node : model.nodes()) {
            knownTypes.add(attr(node, "id"));
            knownTypes.add(attr(node, "refId"));
        }
        Element depends = model.root().element("refdepends");
        if (depends != null) depends.elements("dependfile").forEach(entry -> knownTypes.add(attr(entry, "entityid")));
        knownTypes.remove("");
        for (Element node : model.nodes()) {
            if (isEntity(node)) checkEntity(model, node, tables, knownTypes, issues);
            else if (isEnum(node)) checkJavaClass(node, "枚举", issues);
        }
        return issues;
    }

    private static void checkEntity(BmfCanvasDocument model, Element node, Map<String, Element> tables,
                                    Set<String> knownTypes, List<Issue> issues) {
        String object = "实体 " + label(node);
        checkJavaClass(node, "实体", issues);
        boolean createTable = !"false".equalsIgnoreCase(attr(node, "isCreateSQL"));
        String table = attr(node, "tableName").trim();
        if (createTable) {
            if (table.isEmpty()) {
                issues.add(new Issue(Severity.ERROR, node, null, object, "未设置表名，无法生成建表语句",
                        "在右侧属性里填写表名（建议用 UFIDA 前缀的小写字母）", null));
            } else {
                if (!table.matches(SQL_NAME)) {
                    issues.add(new Issue(Severity.ERROR, node, null, object,
                            "表名 " + table + " 不符合 Oracle 标识符规则（30 位以内，字母开头，只能含字母/数字/_/$/#）",
                            "缩短或改写表名", null));
                }
                if (ORACLE_RESERVED.contains(table.toUpperCase(Locale.ROOT))) {
                    issues.add(new Issue(Severity.WARN, node, null, object, "表名 " + table + " 是 Oracle 保留字",
                            "改写表名，避免 SQL 必须加双引号", null));
                }
                Element prior = tables.putIfAbsent(table.toUpperCase(Locale.ROOT), node);
                if (prior != null) {
                    issues.add(new Issue(Severity.ERROR, node, null, object,
                            "表名 " + table + " 与实体 " + label(prior) + " 重复", "改成不同的表名", null));
                }
            }
        }
        checkFields(model, node, object, table, createTable, knownTypes, issues);
    }

    private static void checkFields(BmfCanvasDocument model, Element node, String object, String table,
                                    boolean createTable, Set<String> knownTypes, List<Issue> issues) {
        Set<String> javaNames = new LinkedHashSet<>();
        Set<String> columns = new LinkedHashSet<>();
        String keyId = attr(node, "keyAttributeId");
        Element keyField = null;
        Element firstPhysical = null;
        int keyFlags = 0;
        for (Element field : model.items(node)) {
            String name = attr(field, "name");
            String fieldObject = object + " · " + (label(field).isBlank() ? name : label(field));
            // Java 侧检查：字段名会直接变成 VO 的属性。
            if (name.isBlank()) {
                issues.add(new Issue(Severity.ERROR, node, field, fieldObject, "字段编码为空", "填写字段编码", null));
            } else if (!SourceVersion.isIdentifier(name) || SourceVersion.isKeyword(name)) {
                issues.add(new Issue(Severity.ERROR, node, field, fieldObject,
                        "字段编码 " + name + " 不能用作 Java 变量名", "改成合法的 Java 标识符", null));
            } else {
                String capital = Character.toUpperCase(name.charAt(0)) + name.substring(1);
                if (!javaNames.add(capital)) {
                    issues.add(new Issue(Severity.ERROR, node, field, fieldObject,
                            "字段编码与同实体其它字段生成相同的 Java 方法（get" + capital + "）", "改掉其中一个字段编码", null));
                }
                if (NC_RESERVED_FIELDS.contains(name.toLowerCase(Locale.ROOT))) {
                    issues.add(new Issue(Severity.ERROR, node, field, fieldObject,
                            "字段编码 " + name + " 与 SuperVO 已有方法冲突", "换一个字段编码", null));
                }
            }
            String type = attr(field, "dataType");
            boolean known = type.isBlank() || knownTypes.contains(type)
                    || PropertyDataTypeEnum.ofType(type) != null;
            if (!known) {
                issues.add(new Issue(Severity.WARN, node, field, fieldObject,
                        "字段类型 " + type + " 不是内置类型，也不在本组件/依赖里",
                        "确认引用对象存在，或用「选择引用类型…」重新选择", null));
            }
            if ("true".equalsIgnoreCase(attr(field, "isKey"))) keyFlags++;
            boolean physical = hasPhysicalColumn(field) && !BmfCanvasCodeGeneration.isLogical(field);
            if (physical && firstPhysical == null) firstPhysical = field;
            if (keyId.equals(attr(field, "id"))) keyField = field;
            if (!physical || !createTable) continue;
            checkColumn(node, field, table, fieldObject, columns, issues);
        }
        if (createTable && columns.isEmpty()) {
            issues.add(new Issue(Severity.ERROR, node, null, object, "启用建表但没有任何物理字段",
                    "至少新增一个带物理列名的字段", null));
        }
        if (!createTable) return;
        // 主键：必须存在、必须是物理列、必须标记 isKey，且只能有一个。
        if (keyId.isBlank()) {
            final Element candidate = firstPhysical;
            issues.add(new Issue(Severity.ERROR, node, null, object, "未设置主键",
                    candidate == null ? "先新增主键字段，再点「设为主键」" : "可一键把字段 " + label(candidate) + " 设为主键",
                    candidate == null ? null : () -> {
                        node.addAttribute("keyAttributeId", attr(candidate, "id"));
                        candidate.addAttribute("isKey", "true");
                    }));
        } else if (keyField == null) {
            issues.add(new Issue(Severity.ERROR, node, null, object, "主键指向的字段已被删除",
                    "重新选择一个字段设为「设为主键」", null));
        } else {
            final Element key = keyField;
            if (!hasPhysicalColumn(key) || BmfCanvasCodeGeneration.isLogical(key)) {
                issues.add(new Issue(Severity.ERROR, node, key, "实体 " + label(node) + " · " + label(key),
                        "主键字段没有物理列，建表时缺少主键", "给主键字段填写物理列名", null));
            }
            if (!"true".equalsIgnoreCase(attr(key, "isKey"))) {
                issues.add(new Issue(Severity.WARN, node, key, "实体 " + label(node) + " · " + label(key),
                        "主键字段未标记 isKey=true，官方发布校验会失败", "一键修正主键标记",
                        () -> markOnlyKey(model, node, key)));
            } else if (keyFlags > 1) {
                issues.add(new Issue(Severity.WARN, node, key, "实体 " + label(node) + " · " + label(key),
                        "存在 " + keyFlags + " 个 isKey=true 的字段，官方要求每表恰有一个",
                        "一键只保留当前主键", () -> markOnlyKey(model, node, key)));
            }
        }
    }

    private static void checkColumn(Element entity, Element field, String table, String fieldObject,
                                    Set<String> columns, List<Issue> issues) {
        String column = attr(field, "fieldName").trim();
        if (!column.matches(SQL_NAME)) {
            issues.add(new Issue(Severity.ERROR, entity, field, fieldObject,
                    "物理列名 " + column + " 不符合 Oracle 标识符规则", "改成 30 位以内的字母开头标识符", null));
            return;
        }
        String upper = column.toUpperCase(Locale.ROOT);
        if (!columns.add(upper)) {
            issues.add(new Issue(Severity.ERROR, entity, field, fieldObject,
                    "物理列名 " + column + " 在同一张表里重复", "改成不同的列名", null));
        }
        if ("DR".equals(upper) || "TS".equals(upper)) {
            issues.add(new Issue(Severity.WARN, entity, field, fieldObject,
                    "字段占用了 NC 标准列 " + column + "，建表时会按标准定义覆盖（dr NUMBER(1) DEFAULT 0、ts VARCHAR2(19)）",
                    "换一个列名，避免模型定义与标准列冲突", null));
        } else if (ORACLE_RESERVED.contains(upper)) {
            issues.add(new Issue(Severity.WARN, entity, field, fieldObject,
                    "列名 " + column + " 是 Oracle 保留字", "改写列名，避免 SQL 必须加双引号", null));
        }
        try {
            String type = BmfCanvasCodeGeneration.oracleType(field, table + "." + column);
            BmfCanvasCodeGeneration.oracleDefault(field, type);
        } catch (IllegalArgumentException error) {
            issues.add(new Issue(Severity.ERROR, entity, field, fieldObject,
                    error.getMessage(), "按提示修正长度/精度或缺省值", null));
        }
    }

    private static void markOnlyKey(BmfCanvasDocument model, Element node, Element key) {
        for (Element field : model.items(node)) {
            field.addAttribute("isKey", Boolean.toString(field == key));
        }
        node.addAttribute("keyAttributeId", attr(key, "id"));
    }

    private static void checkJavaClass(Element node, String kind, List<Issue> issues) {
        String name = BmfCanvasDocument.attrIgnoreCase(node, "fullClassName");
        String object = kind + " " + label(node);
        if (name.isBlank()) {
            issues.add(new Issue(Severity.WARN, node, null, object, "未设置 Java 类名（fullClassName）",
                    "生成 Java 源码需要完整类名，如 a.b.c.FooVO", null));
        } else if (!SourceVersion.isName(name)) {
            issues.add(new Issue(Severity.ERROR, node, null, object,
                    "Java 类名 " + name + " 不是合法的全限定名", "改成 a.b.c.FooVO 形式", null));
        }
    }
}

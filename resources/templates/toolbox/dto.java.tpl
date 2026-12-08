/*[- JSON 或 SQL 转 DTO。嵌套 DTO 同样可序列化，保留清洗前的 JSON 字段名。
-]*/[# th:if="${lombok}"][(${indent})]@Data
[/][(${indent})]public [# th:if="${nested}"]static [/]class [(${className})] implements java.io.Serializable {
[(${indent})]    private static final long serialVersionUID = 1L;
[# th:each="field : ${fields}"][# th:if="${field.renamed}"][(${indent})]    @JSONField(name="[(${field.original})]")
[/][(${indent})]    private [(${field.type})] [(${field.name})];
[/][# th:unless="${lombok}"][# th:each="field : ${fields}"]
[(${indent})]    public [(${field.type})] get[(${field.suffix})]() {
[(${indent})]        return [(${field.name})];
[(${indent})]    }

[(${indent})]    public void set[(${field.suffix})]([(${field.type})] [(${field.name})]) {
[(${indent})]        this.[(${field.name})] = [(${field.name})];
[(${indent})]    }
[/][/][# th:if="${hasNestedSource}"]
[(${nestedSource})][/][(${indent})]}

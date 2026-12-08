/*[- 实体 VO 继承 NC SuperVO（或模型指定的父实体），沿用父类的序列化接口。普通模式生成访问器，Lombok 模式使用注解。
-]*/[# th:if="${hasPackage}"]package [(${packageName})];

[/][# th:if="${lombok}"]import lombok.Getter;
import lombok.Setter;

[/]/** [(${label})] */
[# th:if="${lombok}"]@Getter
@Setter
[/]public class [(${className})] extends [(${superclass})] {
    private static final long serialVersionUID = 1L;
[# th:each="field : ${fields}"]
    /** [(${field.label})] */
    private [(${field.type})] [(${field.name})];
[/][# th:unless="${lombok}"][# th:each="field : ${fields}"]
    public [(${field.type})] get[(${field.suffix})]() {
        return [(${field.name})];
    }

    public void set[(${field.suffix})]([(${field.type})] value) {
        this.[(${field.name})] = value;
    }
[/][/]
    @Override
    public String getPKFieldName() {
        return [(${keyName})];
    }

    @Override
    public String getTableName() {
        return [(${tableName})];
    }
}

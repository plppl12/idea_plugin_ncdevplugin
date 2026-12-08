/*[- NC 元数据枚举。常量名称和数值由模型解析及校验。
-]*/[# th:if="${hasPackage}"]package [(${packageName})];

[/]/** [(${label})] */
public class [(${className})] extends nc.md.model.impl.MDEnum {
    public [(${className})](nc.md.model.IEnumValue value) {
        super(value);
    }
[# th:each="constant : ${constants}"]
    /** [(${constant.label})] */
    public static final [(${constant.type})] [(${constant.name})] = [(${constant.value})];
[/]}

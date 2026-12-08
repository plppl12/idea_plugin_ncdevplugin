/*[- NC 聚合 VO。每个子实体生成一个按类型过滤的子表访问器。
-]*/[# th:if="${hasPackage}"]package [(${packageName})];

[/]/** [(${label})] */
public class [(${className})] extends nc.vo.trade.pub.HYBillVO {
    private static final long serialVersionUID = 1L;

    @Override
    public [(${parentType})] getParentVO() {
        return ([(${parentType})]) super.getParentVO();
    }
[# th:each="child : ${children}"]
    /** [(${child.label})] */
    public java.util.List<[(${child.type})]> get[(${child.className})]List() {
        java.util.List<[(${child.type})]> children = new java.util.ArrayList<>();
        nc.vo.pub.CircularlyAccessibleValueObject[] rows = getChildrenVO();
        if (rows != null) for (nc.vo.pub.CircularlyAccessibleValueObject row : rows) {
            if (row instanceof [(${child.type})]) children.add(([(${child.type})]) row);
        }
        return children;
    }
[/]}

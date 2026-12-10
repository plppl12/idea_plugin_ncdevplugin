/*[- NC65 节点服务接口，按发布选项声明维护和流程操作。
-]*/package [(${packageName})];

public interface [(${interfaceName})] {
    [(${resultType})][] [(${queryMethod})]([(${scheme})] scheme) throws nc.vo.pub.BusinessException;
[# th:if="${related}"]    [(${resultType})] findByPrimaryKey(String pk) throws nc.vo.pub.BusinessException;
[/][# th:if="${maintain}"]    [(${resultType})] [(${saveMethod})]([(${resultType})] value) throws nc.vo.pub.BusinessException;
    void [(${deleteMethod})](String pk) throws nc.vo.pub.BusinessException;
[/][# th:if="${workflow}"]    void [(${workflowMethod})](String action, String pk) throws nc.vo.pub.BusinessException;
[/]}

import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nc.md.persist.framework.MDPersistenceService;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;
import nc.vo.pub.SuperVO;
import nccloud.framework.web.container.SessionContext;
[# th:unless="${legacy}"]
import nccloud.framework.web.container.IRequest;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.RequestDTO;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;
import nccloud.web.codeplatform.framework.action.base.VOTransform;
[/]

public final class [(${actionClass})] extends [(${legacy ? 'LegacyPageAction' : 'BaseAction'})] {
    private static final Class<[(${headClass})]> HEAD_CLASS = [(${headClass})].class;
    private static final String APP_CODE = "[(${appCode})]";

    @Override
[# th:if="${legacy}"]
    protected Object execute(Request input) throws Exception {
[/]
[# th:unless="${legacy}"]
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        RequestDTO input = VOTransform.toVO(wrapper.requestString, RequestDTO.class);
        if (input == null) {
            throw new BusinessException("缺少页面请求参数");
        }
[/]
[# th:if="${load}"]
        String pk = input.getPk();
        if (pk == null || pk.isEmpty()) {
            throw new BusinessException("请选择一张单据");
        }
        Object value = MDPersistenceService.lookupPersistenceQueryService()
                .queryBillOfVOByPK([(${cardClass})].class, pk, true);
        SuperVO head = value instanceof AggregatedValueObject ? (SuperVO) ((AggregatedValueObject) value).getParentVO()
                : (SuperVO) value;
        if (head == null) {
            throw new BusinessException("记录不存在");
        }
[# th:if="${group}"]
        if (!group().equals(head.getAttributeValue("pk_group"))) {
            throw new BusinessException("记录不属于当前集团");
        }
[/]
        checkDataPermission(APP_CODE, "query", "query", new Object[]{head});
        return buildResult(input, true, null, value);
[/]
[# th:unless="${load}"]
        String where = "COALESCE(dr, 0) = 0";
[# th:if="${group}"]
        where += " AND [(${groupColumn})] = " + literal(group());
[/]
[# th:if="${tree and !loadTree}"]
        String parent = input.getTreeNodePk();
        if (parent != null && !parent.isEmpty()) {
            where += " AND [(${parentColumn})] = " + literal(parent);
        }
[/]
        [(${headClass})][] rows = MDPersistenceService.lookupPersistenceQueryService()
                .queryBusiVOByCond(HEAD_CLASS, null, where, true, false, null)
                .toArray(new [(${headClass})][0]);
        checkDataPermission(APP_CODE, "query", "query", rows);
[# th:if="${loadTree}"]
        List<Map<String, Object>> nodes = new ArrayList<>();
        for ([(${headClass})] row : rows) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", row.getPrimaryKey());
            node.put("parentId", row.getAttributeValue("[(${parentField})]"));
            node.put("label", row.getAttributeValue("[(${nameField})]"));
            nodes.add(node);
        }
        return nodes;
[/]
[# th:unless="${loadTree}"]
        Map<String, [(${headClass})]> byPk = new LinkedHashMap<>();
        for ([(${headClass})] row : rows) {
            byPk.put(row.getPrimaryKey(), row);
        }
[# th:unless="${legacy}"]
        String[] keys = byPk.keySet().toArray(new String[0]);
        input.setAllpks(keys);
        if (input.getPageInfo() != null && keys.length > 0) {
            String[] current = wrapper.pageResult(input.getPageInfo(), keys);
            rows = Arrays.stream(current).map(byPk::get).toArray([(${headClass})][]::new);
        }
[/]
[# th:if="${legacy}"]
        if (input.pageInfo != null && input.pageInfo.getPageSize() > 0) {
            int start = Math.min(rows.length, Math.max(0, input.pageInfo.getPageIndex()) * input.pageInfo.getPageSize());
            rows = Arrays.copyOfRange(rows, start, Math.min(rows.length, start + input.pageInfo.getPageSize()));
        }
[/]
        return buildResult(input, false, null, (Object[]) rows);
[/]
[/]
    }

[# th:if="${group}"]
    private String group() throws BusinessException {
        String value = SessionContext.getInstance().getClientInfo().getPk_group();
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException("当前会话没有集团");
        }
        return value;
    }
[/]
[# th:if="${(group and !load) or (tree and !load and !loadTree)}"]
    private String literal(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
[/]
}

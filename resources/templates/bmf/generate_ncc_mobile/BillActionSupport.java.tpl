/*[- 通过单据类型和聚合 VO 调用 NC 平台流程动作。
-]*/import java.lang.reflect.Array;
import java.util.HashMap;
import java.util.Map;
import nc.itf.uap.pf.IPFBusiAction;
import nc.md.persist.framework.MDPersistenceService;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;
import nccloud.framework.service.ServiceLocator;
[# th:unless="${legacy}"]import nccloud.web.codeplatform.framework.action.base.RequestDTO;
[/]

final class BillActionSupport {
    static final Class<[(${aggregateClass})]> BILL_CLASS = [(${aggregateClass})].class;
    private static final String BILL_TYPE = "[(${billType})]";
    private static final String SAVE = "SAVEBASE";
    static final String SUBMIT = "SAVE";
    static final String WITHDRAW = "UNSAVE";
    static final String APPROVE = "APPROVE";
    static final String UNAPPROVE = "UNAPPROVE";

    private BillActionSupport() {
    }

    static AggregatedValueObject save(AggregatedValueObject bill) throws BusinessException {
[# th:if="${codeRule}"]
        Object result = BillNumbering.save(bill, numbered -> dispatch(SAVE, numbered, null));
[/]
[# th:unless="${codeRule}"]
        Object result = dispatch(SAVE, bill, null);
[/]
        if (result != null && result.getClass().isArray() && Array.getLength(result) == 1) {
            result = Array.get(result, 0);
        }
        if (!BILL_CLASS.isInstance(result)) {
            throw new BusinessException("保存动作未返回单据，请核对保存结果和动作脚本配置");
        }
        return BILL_CLASS.cast(result);
    }

    static Object executeSaved(String action, [(${requestType})] request) throws BusinessException {
        Map<String, String> timestamps = request.getTsMap();
        if (timestamps == null || timestamps.size() != 1) {
            throw new BusinessException("请选择一张已保存的单据");
        }
        Map.Entry<String, String> item = timestamps.entrySet().iterator().next();
        if (item.getKey() == null || item.getKey().trim().isEmpty()
                || item.getValue() == null || item.getValue().trim().isEmpty()) {
            throw new BusinessException("单据动作需传入已保存单据的主键和时间戳");
        }
        AggregatedValueObject bill = MDPersistenceService.lookupPersistenceQueryService()
                .queryBillOfVOByPK(BILL_CLASS, item.getKey(), false);
        if (bill == null || bill.getParentVO() == null) {
            throw new BusinessException("单据已不存在，请刷新后重试");
        }
        Object timestamp = bill.getParentVO().getAttributeValue("ts");
        if (timestamp == null || !item.getValue().equals(timestamp.toString())) {
            throw new BusinessException("单据已被修改，请刷新后重试");
        }
        Object assign = request.getUserJson() == null ? null : request.getUserJson().get("assign");
        return dispatch(action, bill, assign);
    }

    private static Object dispatch(String action, AggregatedValueObject bill, Object assign)
            throws BusinessException {
        HashMap<String, Object> parameters = new HashMap<String, Object>();
        if (assign != null) {
            parameters.put("content", assign);
        }
        return ServiceLocator.find(IPFBusiAction.class).processAction(
                action, BILL_TYPE, null, bill, null, parameters);
    }
}

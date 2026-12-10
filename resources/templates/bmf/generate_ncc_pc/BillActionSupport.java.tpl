/*[- 通过单据类型和聚合 VO 调用 NC 平台流程动作；客户端一律用 ServiceLocator 获取 EJB。 -]*/import java.lang.reflect.Array;
import java.util.HashMap;
import java.util.Map;
[# th:if="${codeRule}"]import nc.bs.framework.common.InvocationInfoProxy;
import nc.pub.billcode.itf.IBillcodeManage;
import nc.vo.pub.CircularlyAccessibleValueObject;
[/]
import nc.itf.uap.pf.IPFBusiAction;
import nc.md.persist.framework.MDPersistenceService;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;
import nccloud.framework.service.ServiceLocator;
[# th:unless="${legacy}"]import nccloud.web.codeplatform.framework.action.base.RequestDTO;
[/]

final class BillActionSupport4Client {
    static final Class<[(${aggregateClass})]> BILL_CLASS = [(${aggregateClass})].class;
    private static final String BILL_TYPE = "[(${billType})]";
    private static final String SAVE = "SAVEBASE";
    static final String SUBMIT = "SAVE";
    static final String WITHDRAW = "UNSAVE";
    static final String APPROVE = "APPROVE";
    static final String UNAPPROVE = "UNAPPROVE";

    private BillActionSupport4Client() {
    }

    static AggregatedValueObject save(AggregatedValueObject bill) throws BusinessException {
[# th:if="${codeRule}"]
        Object result = saveWithNumbering(bill, numbered -> dispatch(SAVE, numbered, null));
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

[# th:if="${codeRule}"]
    @FunctionalInterface
    private interface SaveOperation {
        Object save(AggregatedValueObject bill) throws BusinessException;
    }

    private static Object saveWithNumbering(AggregatedValueObject bill, SaveOperation operation)
            throws BusinessException {
        CircularlyAccessibleValueObject head = bill.getParentVO();
        String field = [(${codeField})];
        String pk = head.getPrimaryKey();
        Object currentCode = head.getAttributeValue(field);
        if ((pk != null && !pk.trim().isEmpty()) || (currentCode != null && !currentCode.toString().trim().isEmpty())) {
            return operation.save(bill);
        }
        String group = InvocationInfoProxy.getInstance().getGroupId();
[/]
[# th:if="${codeRule and codeGroup}"]
        Object billGroup = head.getAttributeValue("pk_group");
        if (billGroup != null && !billGroup.equals(group)) {
            throw new BusinessException("单据集团与当前集团不一致");
        }
[/]
[# th:if="${codeRule}"]
        if (group == null || group.trim().isEmpty()) {
            throw new BusinessException("取号前需要确定当前集团");
        }
        String org = group;
[/]
[# th:if="${codeRule and codeOrg}"]
        Object billOrg = head.getAttributeValue("pk_org");
        if (billOrg != null && !billOrg.toString().trim().isEmpty()) {
            org = billOrg.toString();
        }
[/]
[# th:if="${codeRule}"]
        IBillcodeManage manager = ServiceLocator.find(IBillcodeManage.class);
        Object result;
        try {
            String code = manager.getBillCode_RequiresNew([(${codeRuleName})], group, org, bill);
            if (code == null || code.trim().isEmpty()) {
                throw new BusinessException("编码规则未返回编号");
            }
            head.setAttributeValue(field, code);
            result = operation.save(bill);
        } catch (BusinessException | RuntimeException error) {
            head.setAttributeValue(field, currentCode);
            try {
                manager.commitWhileFailed();
            } catch (BusinessException cleanup) {
                error.addSuppressed(cleanup);
            }
            throw error;
        }
        manager.commitWhileSuccess();
        return result;
    }
[/]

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

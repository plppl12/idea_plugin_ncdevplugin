import nc.bs.framework.common.InvocationInfoProxy;
import nc.bs.framework.common.NCLocator;
import nc.pub.billcode.itf.IBillcodeManage;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;
import nc.vo.pub.CircularlyAccessibleValueObject;

public final class BillNumbering {
    private BillNumbering() {
    }

    @FunctionalInterface
    public interface SaveOperation {
        Object save(AggregatedValueObject bill) throws BusinessException;
    }

    public static Object save(AggregatedValueObject bill, SaveOperation operation) throws BusinessException {
        CircularlyAccessibleValueObject head = bill.getParentVO();
        String field = [(${codeField})];
        String pk = head.getPrimaryKey();
        Object currentCode = head.getAttributeValue(field);
        if ((pk != null && !pk.trim().isEmpty()) || (currentCode != null && !currentCode.toString().trim().isEmpty())) {
            return operation.save(bill);
        }
        String group = InvocationInfoProxy.getInstance().getGroupId();
[# th:if="${codeGroup}"]
        Object billGroup = head.getAttributeValue("pk_group");
        if (billGroup != null && !billGroup.equals(group)) {
            throw new BusinessException("单据集团与当前集团不一致");
        }
[/]
        if (group == null || group.trim().isEmpty()) {
            throw new BusinessException("取号前需要确定当前集团");
        }
        String org = group;
[# th:if="${codeOrg}"]
        Object billOrg = head.getAttributeValue("pk_org");
        if (billOrg != null && !billOrg.toString().trim().isEmpty()) {
            org = billOrg.toString();
        }
[/]
        IBillcodeManage manager = NCLocator.getInstance().lookup(IBillcodeManage.class);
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
}

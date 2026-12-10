/*[- 官方 mobile/common/java/pub/PFlowBillAction.ftl / PFlowCheckClass.ftl：
    pluAppr 审批流动作脚本与状态检查类骨架。 -]*/
[# th:if="${fragment == 'bill'}"]
import nc.bs.framework.common.NCLocator;
import nc.bs.pub.compiler.IWorkFlowRet;
import nc.vo.pub.BusinessException;
import nc.vo.pub.compiler.PfParameterVO;
import nc.vo.pub.VOStatus;
import nccloud.framework.service.ServiceLocator;
import nc.codeplatform.framework.service.AbstractPfScriptAction;

/** 审批流单据动作脚本（官方 PFlowBillAction）。 */
public final class PFlowBillAction extends AbstractPfScriptAction<[(${voClass})]> {
    public PFlowBillAction() {
        super();
    }

    @Override
    protected Object process(PfParameterVO paraVO) throws BusinessException {
        [(${serviceClass})] service = ServiceLocator.find([(${serviceClass})].class);
        [(${voClass})][] vos = ([(${voClass})][]) this.getVos();
        for ([(${voClass})] vo : vos) {
            vo.setStatus(VOStatus.UPDATED);
        }
        Object result = service.executeFlow(String.valueOf(paraVO.m_actionName), null, null);
        return result == null ? vos : result;
    }
}
[/][# th:if="${fragment == 'check'}"]
import nc.bs.dao.BaseDAO;
import nc.bs.pub.pf.CheckStatusCallbackContext;
import nc.bs.pub.pf.ICheckStatusCallback;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;

/** 审批流状态检查类（官方 PFlowCheckClass）。 */
public final class PFlowCheckClass implements ICheckStatusCallback {
    private final BaseDAO dao = new BaseDAO();

    @Override
    public void check(AggregatedValueObject billVO, CheckStatusCallbackContext context) throws BusinessException {
        if (billVO == null || billVO.getParentVO() == null) {
            throw new BusinessException("审批流回调单据为空");
        }
        dao.updateVO(billVO.getParentVO());
    }
}
[/]
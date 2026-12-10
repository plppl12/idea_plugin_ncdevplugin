/*[- 官方 java/pub/PFlowBillAction.ftl 的审批流单据动作脚本骨架。 -]*/package [(${packageName})];

import nc.codeplatform.framework.service.AbstractPfScriptAction;
import nc.vo.pub.BusinessException;
import nc.vo.pub.compiler.PfParameterVO;
import [(${headClass})];

/**
 * 审批流单据动作脚本。
 * 对齐官方 AbstractPfScriptAction 泛型入口，保留 process 回调；
 * 具体审批回调可在此调用 [(${coreServiceInterface})] 的 callbackXxx 方法。
 */
public final class PFlowBillAction extends AbstractPfScriptAction<[(${headSimple})]> {

    public PFlowBillAction() {
        super();
    }

    @Override
    protected Object process(PfParameterVO paraVO) throws BusinessException {
        [(${headSimple})][] vos = ([(${headSimple})][]) this.getVos();
        // 示例：return service.callbackApprove(vos);
        return vos;
    }
}

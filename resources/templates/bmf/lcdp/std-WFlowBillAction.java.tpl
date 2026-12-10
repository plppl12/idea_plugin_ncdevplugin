/*[- 官方 java/pub/WFlowBillAction.ftl 的工作流动作脚本骨架。 -]*/package [(${packageName})];

import nc.bs.pub.compiler.AbstractCompiler2;
import nc.vo.pub.BusinessException;
import nc.vo.pub.compiler.PfParameterVO;

/**
 * 工作流动作脚本。
 * 对齐官方 AbstractCompiler2 的 runComClass 入口，可按动作类型在此调用
 * procActionFlow / procUnApproveFlow / procRecallFlow 等流程方法。
 */
public final class WFlowBillAction extends AbstractCompiler2 {

    public WFlowBillAction() {
    }

    @Override
    public Object runComClass(PfParameterVO paraVO) throws BusinessException {
        super.m_tmpVo = paraVO;
        // 示例：procActionFlow(paraVO); 并保存流程后的单据
        return null;
    }

    @Override
    public String getCodeRemark() {
        return "[(${appCode})] workflow action script";
    }
}

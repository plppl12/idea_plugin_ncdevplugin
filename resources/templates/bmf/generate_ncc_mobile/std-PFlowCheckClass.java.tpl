/*[- 官方 java/pub/PFlowCheckClass.ftl 的审批流状态回调检查类骨架。 -]*/package [(${packageName})];

import nc.bs.pub.pf.CheckStatusCallbackContext;
import nc.bs.pub.pf.ICheckStatusCallback;
import nc.vo.pub.BusinessException;

/**
 * 单据类型审批流检查类。
 * 对齐官方 ICheckStatusCallback 契约：流程终止或收回单据时回写审批状态，
 * 具体实现（通过 IFlowBizItf 定位审批状态字段并持久化）在生成工程中补充。
 */
public final class PFlowCheckClass implements ICheckStatusCallback {

    @Override
    public void callCheckStatus(CheckStatusCallbackContext context) throws BusinessException {
        // 示例：if (context.isTerminate()) { ... 回写审批状态 ... }
    }
}

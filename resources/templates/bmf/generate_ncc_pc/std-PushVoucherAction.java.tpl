/*[- 官方 java/client/PushVoucherAction.ftl 的联查凭证动作骨架。 -]*/package [(${packageName})];

import nccloud.framework.web.container.IRequest;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;

/**
 * 联查凭证 Action。
 * 对齐官方 BaseAction + pk_bill 参数入口，具体推送凭证逻辑可在此调用
 * 核心服务的 pushVoucherXxx(bills) 方法（会计平台特性）。
 */
public final class PushVoucherAction extends BaseAction {

    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        String[] bills = wrapper.getStrings("pk_bill");
        if (bills == null || bills.length == 0) {
            return null;
        }
        // 示例：ServiceLocator.find([(${coreServiceImpl})].class).pushVoucher(bills);
        return null;
    }
}

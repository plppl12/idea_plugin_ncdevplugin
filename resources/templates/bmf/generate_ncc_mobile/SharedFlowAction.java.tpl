package [(${package})];

import nc.vo.pub.BusinessException;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.IRequest;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;

/** 工作流（共享财务）：对应 HOME 的 pluWorkFlow 审批入口，依赖审批流与单据特性。 */
public final class SharedFlowAction extends BaseAction {
    private static final String APP_CODE = "[(${appCode})]";

    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        if (request == null) {
            throw new BusinessException("审批请求参数为空");
        }
        return super.doAction(request, wrapper);
    }
}

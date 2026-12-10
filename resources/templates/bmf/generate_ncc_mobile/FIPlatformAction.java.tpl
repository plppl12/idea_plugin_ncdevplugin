package [(${package})];

import nc.vo.pub.BusinessException;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.IRequest;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;

/** 会计平台（pluFIPlatform）：生成凭证/推凭证/取消推凭证入口，依赖审批流与单据特性。 */
public final class FIPlatformAction extends BaseAction {
    private static final String APP_CODE = "[(${appCode})]";

    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        if (request == null) {
            throw new BusinessException("会计平台请求参数为空");
        }
        return super.doAction(request, wrapper);
    }
}

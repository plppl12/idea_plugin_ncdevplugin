package [(${package})];

import nc.vo.pub.BusinessException;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.IRequest;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;

/**
 * 拉单（pluFetch）：按 HOME 中 FetchTransAction 的入口生成，来源单据类型由参数配置。
 * 来源单据类型：[(${sources})]
 */
public final class FetchTransAction extends BaseAction {
    private static final String APP_CODE = "[(${appCode})]";

    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        if (request == null) {
            throw new BusinessException("拉单请求参数为空");
        }
        return super.doAction(request, wrapper);
    }
}

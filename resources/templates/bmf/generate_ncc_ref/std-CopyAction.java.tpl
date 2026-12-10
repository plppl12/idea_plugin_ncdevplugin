/*[- 官方 java/client/CopyAction.ftl 的复制动作骨架。 -]*/package [(${packageName})];

import nccloud.framework.web.container.IRequest;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.RequestDTO;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;
import nccloud.web.codeplatform.framework.action.base.VOTransform;

/**
 * 复制单据 Action。
 * 沿用官方 BaseAction + RequestDTO + VOTransform 的 action 模式；
 * 复制逻辑可在此调用 [(${coreServiceInterface})].copy(pk) 后通过 buildResult 返回。
 */
public final class CopyAction extends BaseAction {

    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        RequestDTO param = VOTransform.toVO(wrapper.requestString, RequestDTO.class);
        if (param == null) {
            return null;
        }
        // 示例：[(${coreServiceImpl})] service = ServiceLocator.find([(${coreServiceImpl})].class);
        //       Object vo = service.copy(param.getPk());
        return buildResult(param, true, null, (Object) null);
    }
}

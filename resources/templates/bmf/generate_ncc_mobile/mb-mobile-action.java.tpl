/*[- 官方 mobile/common/java/client/*.ftl：标准移动端 Action 骨架（包声明由 java-file.java.tpl 添加）。 -]*/
import java.util.Map;

import nc.vo.pub.BusinessException;
import nccloud.framework.service.ServiceLocator;
import nccloud.framework.web.container.IRequest;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.RequestDTO;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;
import nccloud.web.codeplatform.framework.action.base.VOTransform;

/** 移动端标准动作 [(${actionClass})]，与官方 Mobile*Action 同名同继承。 */
public final class [(${actionClass})] extends BaseAction {
    private static final String ACTION_CODE = "[(${actionClass})]";

    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        RequestDTO param = VOTransform.toVO(wrapper.requestString, RequestDTO.class);
        if (param == null) {
            throw new BusinessException("缺少移动端动作参数：" + ACTION_CODE);
        }
        Map<String, Object> userJson = param.getUserJson();
        [(${serviceClass})] service = ServiceLocator.find([(${serviceClass})].class);
        [# th:if="${fragment == 'list'}"]
        String condition = userJson == null ? "" : String.valueOf(userJson.getOrDefault("condition", ""));
        return service.listByCondition(condition);
        [/][# th:if="${fragment == 'load' || fragment == 'edit'}"]
        String pk = userJson == null ? "" : String.valueOf(userJson.getOrDefault("pk", ""));
        return service.findByPk(pk);
        [/][# th:if="${fragment == 'add'}"]
        return service.initDefault();
        [/][# th:if="${fragment == 'save'}"]
        [(${voClass})][] vos = this.getVOs(param, [(${voClass})].class);
        service.save(vos);
        return vos;
        [/][# th:if="${fragment == 'delete'}"]
        Map<String, String> tsMap = param.getTsMap();
        if (tsMap == null || tsMap.isEmpty()) {
            throw new BusinessException("请先选择要删除的数据");
        }
        service.delete(tsMap);
        return tsMap;
        [/][# th:if="${fragment == 'flow'}"]
        String actionName = userJson == null ? "" : String.valueOf(userJson.getOrDefault("actionName", ""));
        Map<String, String> tsMap = param.getTsMap();
        if (tsMap == null || tsMap.isEmpty()) {
            throw new BusinessException("请选择需要操作的数据");
        }
        Object assign = userJson == null ? null : userJson.get("assign");
        return service.executeFlow(actionName, tsMap, assign);
        [/]    }
}

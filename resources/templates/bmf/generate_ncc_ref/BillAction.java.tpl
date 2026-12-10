/*[- NCC 单据动作入口，委托保存或其他流程动作。
-]*/import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;
[# th:if="${save}"]
import nccloud.framework.web.processor.template.ExtBillCardConvertProcessor;
[/]
[# th:unless="${legacy}"]
import nccloud.framework.web.container.IRequest;
import nccloud.web.codeplatform.framework.action.base.BaseAction;
import nccloud.web.codeplatform.framework.action.base.RequestDTO;
import nccloud.web.codeplatform.framework.action.base.RequstParamWapper;
import nccloud.web.codeplatform.framework.action.base.VOTransform;
[/]

[# th:if="${legacy}"]
public final class [(${actionClass})] extends LegacyPageAction {
    @Override
    protected Object execute(Request param) throws Exception {
[/]
[# th:unless="${legacy}"]
public final class [(${actionClass})] extends BaseAction {
    @Override
    public Object doAction(IRequest request, RequstParamWapper wrapper) throws Throwable {
        RequestDTO param = VOTransform.toVO(wrapper.requestString, RequestDTO.class);
        if (param == null) {
            throw new BusinessException("缺少单据动作参数");
        }
[/]
[# th:if="${save}"][(${saveBody})][/][# th:unless="${save}"]        return BillActionSupport4Client.executeSaved(BillActionSupport4Client.[(${savedAction})], param);
[/]    }
}

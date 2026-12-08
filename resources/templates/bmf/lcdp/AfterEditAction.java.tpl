/*[- NCC 编辑后事件入口，按表头、表体或列表类型分发。
-]*/import nccloud.framework.web.action.itf.ICommonAction;
import nccloud.framework.web.container.IRequest;

public final class [(${actionClass})] implements ICommonAction {
    @Override
    public Object doAction(IRequest request) {
        return AfterEditSupport.handle(request, "[(${editKind})]");
    }
}

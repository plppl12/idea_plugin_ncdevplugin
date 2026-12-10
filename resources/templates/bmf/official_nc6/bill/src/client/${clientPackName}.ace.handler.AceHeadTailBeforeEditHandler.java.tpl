package [(${clientPackName})].ace.handler;

import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.card.CardHeadTailBeforeEditEvent;
import [(${headVoClassFullName})];
/**
 * 单据表头表尾字段编辑前事件处理类
 *
 * @since 6.0
 * @version 2011-7-7 下午02:51:21
 * @author duy
 */
public class AceHeadTailBeforeEditHandler implements IAppEventHandler<CardHeadTailBeforeEditEvent> {

    @Override
    public void handleAppEvent(CardHeadTailBeforeEditEvent e) {
[# th:if="${HTBEHpara.itemList.size()} >0"]
        e.setReturnValue(Boolean.TRUE);
        String key = e.key;
[/]
[# th:each="hTBEHpara : ${HTBEHpara.itemList}"]
        if (key.equals("[(${hTBEHpara.key})]")) {
            [(${hTBEHpara.fullClassName})] handler = new [(${hTBEHpara.fullClassName})]();
            handler.[(${hTBEHpara.methodName})](e);
        }
[/]
    }

}

package [(${clientPackName})].ace.handler;

import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.card.CardHeadTailAfterEditEvent;
import [(${headVoClassFullName})];
/**
 * 单据表头表尾字段编辑后事件处理类
 *
 * @since 6.0
 * @version 2011-7-7 下午02:52:22
 * @author duy
 */
public class AceHeadTailAfterEditHandler implements IAppEventHandler<CardHeadTailAfterEditEvent> {

    @Override
    public void handleAppEvent(CardHeadTailAfterEditEvent e) {
[# th:if="${HTAEHpara.itemList.size()} >0"]
        String key = e.key;
[/]
[# th:each="hTAEHpara : ${HTAEHpara.itemList}"]
        if (key.equals("[(${hTAEHpara.key})]")) {
            [(${hTAEHpara.fullClassName})] handler = new [(${hTAEHpara.fullClassName})]();
            handler.[(${hTAEHpara.methodName})](e);
        }
[/]
    }

}

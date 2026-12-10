package [(${clientPackName})].ace.handler;

import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.card.CardBodyAfterEditEvent;
import [(${bodyVoClassFullName})];
/**
 *单据表体字段编辑后事件
 *
 * @since 6.0
 * @version 2011-7-12 下午08:17:33
 * @author duy
 */
public class AceBodyAfterEditHandler implements IAppEventHandler<CardBodyAfterEditEvent> {

    @Override
    public void handleAppEvent(CardBodyAfterEditEvent e) {
[# th:if="${BAEHpara.itemList.size()} >0"]
        String key = e.key;
[/]
[# th:each="bAEHpara : ${BAEHpara.itemList}"]
        if (key.equals("[(${bAEHpara.key})]")) {
            [(${bAEHpara.fullClassName})] handler = new [(${bAEHpara.fullClassName})]();
            handler.[(${bAEHpara.methodName})](e);
        }
[/]
    }

}

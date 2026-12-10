package [(${clientPackName})].ace.handler;

import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.card.CardBodyBeforeEditEvent;
import [(${bodyVoClassFullName})];
/**
 * 表体字段编辑前事件处理类
 *
 * @since 6.0
 * @version 2011-7-7 下午02:52:57
 * @author duy
 */
public class AceBodyBeforeEditHandler implements IAppEventHandler<CardBodyBeforeEditEvent> {

    @Override
    public void handleAppEvent(CardBodyBeforeEditEvent e) {
[# th:if="${BBEHpara.itemList.size()} >0"]
        e.setReturnValue(Boolean.TRUE);
         // 物料
        String key = e.key;
[/]
[# th:each="bBEHpara : ${BBEHpara.itemList}"]
        if (key.equals("[(${bBEHpara.key})]")) {
            [(${bBEHpara.fullClassName})] handler = new [(${bBEHpara.fullClassName})]();
            handler.[(${bBEHpara.methodName})](e);
        }
[/]
    }

}

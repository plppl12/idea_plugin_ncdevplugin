package [(${clientPackName})].handler;

import nc.ui.pub.bill.BillCardPanel;
import nc.ui.pub.bill.BillListPanel;
import nc.ui.pubapp.scale.CardPaneScaleProcessor;
import nc.ui.pubapp.scale.ListPaneScaleProcessor;
import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.OrgChangedEvent;
import nc.ui.pubapp.uif2app.view.BillForm;
import nc.ui.pubapp.uif2app.view.ShowUpableBillListView;
import nc.ui.pubapp.uif2app.view.util.BillPanelUtils;
import nc.vo.pubapp.scale.BillScaleProcessor;
import nc.vo.uif2.LoginContext;

/**
 * 组织切换事件
 *
 * @since 6.0
 * @version 2011-7-7 上午10:41:59
 * @author duy
 */
public class OrgChangedHandler implements IAppEventHandler<OrgChangedEvent> {
    @Override
	    public void handleAppEvent(OrgChangedEvent e) {
		       // TODO Auto-generated method stub
	    }
}

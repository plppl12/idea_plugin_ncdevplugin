package [(${clientPackName})].ace.handler;

import nc.ui.pub.bill.BillCardPanel;
import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.billform.AddEvent;
import [(${headVoClassFullName})];
[# th:if="${billStatusClassFullName}"]
import [(${billStatusClassFullName})];
[/]
import nc.vo.pub.lang.UFDate;
import nc.vo.pubapp.AppContext;

public class AceAddHandler implements IAppEventHandler<AddEvent> {

  @Override
  public void handleAppEvent(AddEvent e) {
    String pk_group = e.context.pk_group;
    String pk_org = e.context.pk_org;
    BillCardPanel panel = e.billForm.billCardPanel;
    //设置主组织默认值
    panel.setHeadItem("pk_group", pk_group);
    panel.setHeadItem("pk_org", pk_org);
    //设置单据状态、日期默认值
[# th:if="${billStatusClassFullName}"]
    panel.setHeadItem("[(${fbillstatus})]", [(${billStatusClassName})].FREE.value());
[/]
[# th:if="${vbilldate}"]
    panel.setHeadItem("[(${vbilldate})]", AppContext.instance.busiDate);
[/]
  }

}

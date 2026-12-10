package [(${clientPackName})].ace.handler;

import nc.ui.pub.beans.UIRefPane;
import nc.ui.pub.bill.BillCardPanel;
import nc.ui.pub.bill.BillItem;
import nc.ui.pubapp.uif2app.event.IAppEventHandler;
import nc.ui.pubapp.uif2app.event.billform.AddEvent;
import nc.vo.pubapp.AppContext;
import [(${headVoClassFullName})];

public class AceAddHandler implements IAppEventHandler<AddEvent>{

    	@Override
	    public void handleAppEvent(AddEvent e) {
		        BillCardPanel cardPanel = e.billForm.billCardPanel;
		        String pk_group = AppContext.instance.pkGroup;
		        cardPanel.setHeadItem([(${headVoClassName})].PK_GROUP, pk_group);
		[# th:if="${treeType}=='PKTree'"]
		        initParentCode(e);
		[/]
	    }
			[# th:if="${treeType}=='PKTree'"]
	    private void initParentCode(AddEvent e) {
		        BillItem parentCode = e.billForm.billCardPanel.getHeadItem([(${headVoClassName})].[(${parentCode})]);
		        if(e.billForm.model.selectedData != null) {
			            [(${headVoClassName})] vo = ([(${headVoClassName})])e.billForm.model.selectedData;
			            ((UIRefPane)parentCode.component).setPK(vo.primaryKey);
			            parentCode.setEdit(false);
		        } else {
			            parentCode.setEdit(true);
		        }
	    }
		[/]
}

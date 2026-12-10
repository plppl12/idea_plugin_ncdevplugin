package [(${clientPackName})].ace.maintain;

import nc.ui.pubapp.uif2app.model.BaseBillModelDataManager;
import nc.vo.pubapp.AppContext;

public class Ace[(${entityName})]DataManager extends BaseBillModelDataManager {

	    @Override
	    public void initModel() {
		        String pk_group = AppContext.instance.pkGroup;
		        String sqlwhere = " and pk_group = '" + pk_group + "' ";
		        super.initModelBySqlWhere(sqlwhere);
	    }

}

package [(${clientPackName})].action;

import nc.ui.pubapp.uif2app.actions.batch.BatchAddLineAction;
import [(${headVoClassFullName})];

public class [(${entityName})]AddLineAction extends BatchAddLineAction {

  private static final long serialVersionUID = 1L;
  
  @Override
  protected void setDefaultData(Object obj) {
    super.setDefaultData(obj);
    [(${headVoClassName})] baseDocVO = ([(${headVoClassName})]) obj;
    baseDocVO.setPk_group(this.model.context.pk_group);
    baseDocVO.setPk_org(this.model.context.pk_org);
  }


}

package [(${implClassParaNew.implPackage})];

import nc.impl.pub.ace.Ace[(${entityName})]PubServiceImpl;
import [(${servBsPackName})].ace.rule.DataUniqueCheckRule;
import nc.impl.pubapp.pub.smart.BatchSaveAction;
import nc.vo.bd.meta.BatchOperateVO;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.vo.pub.BusinessException;
import [(${headVoClassFullName})];

public class [(${implClassParaNew.implName})] extends Ace[(${entityName})]PubServiceImpl implements [(${implClassParaNew.itflist})] {

[# th:if="${implClassParaNew.implhasQueryMethod}"]
  @Override
  public [(${headVoClassName})][] [(${implClassParaNew.implQueryMethodName})](IQueryScheme queryScheme)
      throws BusinessException {
      return super.pubquerybasedoc(queryScheme);
  }

[/]

  @Override
  public BatchOperateVO batchSave(BatchOperateVO batchVO) throws BusinessException {
    //调用编码、名称唯一性校验规则
    new DataUniqueCheckRule().process(new BatchOperateVO[] {
      batchVO    });
	BatchSaveAction<[(${headVoClassName})]> saveAction = new BatchSaveAction<[(${headVoClassName})]>();
	BatchOperateVO retData = saveAction.batchSave(batchVO);
    return retData;
  }
}

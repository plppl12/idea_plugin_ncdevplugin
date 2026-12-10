package [(${servImplPackName})].ace;

import [(${servBsPackName})].bp.[(${entityName})]BP;
import [(${servBsPackName})].ace.rule.DataUniqueCheckRule;
import nc.impl.pubapp.pub.smart.BatchSaveAction;
import nc.impl.pubapp.pub.smart.SmartServiceImpl;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.vo.bd.meta.BatchOperateVO;
import nc.vo.pub.ISuperVO;
import [(${headVoClassFullName})];
import nc.vo.uif2.LoginContext;

public abstract class Ace[(${implPara.implName1})]  extends SmartServiceImpl implements [(${implPara.itflist1})] {

[# th:if="${implPara.impl1hasQueryMethod}"]

@Override
  public BatchOperateVO batchSave(BatchOperateVO batchVO) throws Exception {
    //调用编码、名称唯一性校验规则
    new DataUniqueCheckRule().process(new BatchOperateVO[] {
      batchVO
    });
	BatchSaveAction<[(${headVoClassName})]> saveAction = new BatchSaveAction<[(${headVoClassName})]>();
    BatchOperateVO retData = saveAction.batchSave(batchVO);
    return retData;
  }
  @Override
  public ISuperVO[] queryByDataVisibilitySetting(LoginContext context,
      Class<? extends ISuperVO> clz) throws Exception {
    return super.queryByDataVisibilitySetting(context, clz);
  }

  @Override
  public ISuperVO[] selectByWhereSql(String whereSql,
      Class<? extends ISuperVO> clz) throws Exception {
    return super.selectByWhereSql(whereSql, clz);
  }
  
  @Override
  public [(${headVoClassName})][] [(${implPara.impl1QueryMethodName})](IQueryScheme querySheme)
      throws Exception {
    return new [(${entityName})]BP().queryByQueryScheme(querySheme);
  }
	
[/]
 
}

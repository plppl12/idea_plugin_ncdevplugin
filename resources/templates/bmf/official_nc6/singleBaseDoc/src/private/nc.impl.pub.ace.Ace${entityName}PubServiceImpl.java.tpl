package nc.impl.pub.ace;

import [(${servBsPackName})].bp.[(${entityName})]BP;
import nc.impl.pubapp.pub.smart.SmartServiceImpl;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.vo.pub.ISuperVO;
import [(${headVoClassFullName})];
import nc.vo.uif2.LoginContext;
import nc.vo.pub.BusinessException;

public abstract class Ace[(${entityName})]PubServiceImpl extends SmartServiceImpl {
 public [(${headVoClassName})][] pubquerybasedoc(IQueryScheme querySheme)throws nc.vo.pub.BusinessException {
   return new [(${entityName})]BP().queryByQueryScheme(querySheme);
 }
 
 @Override
  public ISuperVO[] queryByDataVisibilitySetting(LoginContext context,
      Class<? extends ISuperVO> clz) throws BusinessException {
    return super.queryByDataVisibilitySetting(context, clz);
  }
  @Override
  public ISuperVO[] selectByWhereSql(String whereSql,
      Class<? extends ISuperVO> clz) throws BusinessException {
    return super.selectByWhereSql(whereSql, clz);
  }
 
}
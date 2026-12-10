package [(${servImplPackName})].ace;

import [(${servBsPackName})].ace.bp.Ace[(${entityName})]DeleteBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]InsertBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]UpdateBP;
import nc.impl.pubapp.pattern.data.bill.tool.BillTransferTool;
import [(${aggVoClassFullName})];
import nc.impl.pubapp.pattern.data.bill.BillLazyQuery;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.vo.pubapp.query2.sql.process.QuerySchemeProcessor;
import nc.impl.pubapp.pattern.database.DataAccessUtils;
import nc.vo.pubapp.pattern.data.IRowSet;
import nc.vo.pubapp.bill.pagination.PaginationTransferObject;
import nc.vo.pubapp.bill.pagination.util.PaginationUtils;
import nc.impl.pubapp.pattern.data.bill.BillQuery;

public abstract class Ace[(${implPara.implName4})] implements [(${implPara.itflist4})] {

[# th:if="${implPara.impl4hasDelMethod}"]
  @Override
  public void [(${implPara.impl4DelMethodName})]([(${aggVoClassName})][] vos) throws BusinessException {
    try {
			      // 加锁 比较ts
      BillTransferTool<[(${aggVoClassName})]> transferTool =
          new BillTransferTool<[(${aggVoClassName})]>(vos);

      [(${aggVoClassName})][] fullBills = transferTool.clientFullInfoBill;

      Ace[(${entityName})]DeleteBP deleteBP = new Ace[(${entityName})]DeleteBP();
      deleteBP.delete(fullBills);
			
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
  }
[/]

[# th:if="${implPara.impl4hasAddMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implPara.impl4AddMethodName})]([(${aggVoClassName})][] vos) throws BusinessException {
    try {
      // 数据库中数据和前台传递过来的差异VO合并后的结果
      BillTransferTool<[(${aggVoClassName})]> transferTool =
          new BillTransferTool<[(${aggVoClassName})]>(vos);
      [(${aggVoClassName})][] mergedVO = transferTool.clientFullInfoBill;

      // 调用BP
      Ace[(${entityName})]InsertBP action = new Ace[(${entityName})]InsertBP();
      [(${aggVoClassName})][] retvos = action.insert(mergedVO);

      // 构造返回数据
      return transferTool.getBillForToClient(retvos);
    
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
    return null;
  }
[/]
  
[# th:if="${implPara.impl4hasUpdateMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implPara.impl4UpMethodName})]([(${aggVoClassName})][] vos) throws BusinessException {
    try {
    	 //加锁 + 检查ts
		BillTransferTool<[(${aggVoClassName})]> transTool = new BillTransferTool<[(${aggVoClassName})]>(
vos);
		 //补全前台VO
[(${aggVoClassName})][] fullBills = transTool.clientFullInfoBill;
	 //获得修改前vo
[(${aggVoClassName})][] originBills = transTool.originBills;
      // 调用BP
      Ace[(${entityName})]UpdateBP bp = new Ace[(${entityName})]UpdateBP();
      [(${aggVoClassName})][] retBills = bp.update(fullBills, originBills);
      // 构造返回数据
      retBills = transTool.getBillForToClient(retBills);
      return retBills;
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
    return null;
  }
[/]

[# th:if="${implPara.impl4hasQueryMethod}"]
    @Override
  public [(${aggVoClassName})][] [(${implPara.impl4QueryMethodName})](IQueryScheme queryScheme)
      throws BusinessException {
    [(${aggVoClassName})][] bills = null;
    try {
      this.preQuery(queryScheme);
      BillLazyQuery<[(${aggVoClassName})]> query =
          new BillLazyQuery<[(${aggVoClassName})]>([(${aggVoClassName})].class);
      bills = query.query(queryScheme, null);
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
    return bills;
  }

	  /**
   * 由子类实现，查询之前对queryScheme进行加工，加入自己的逻辑
   *
   * @param queryScheme
   */
  protected void preQuery(IQueryScheme queryScheme) {
    // 查询之前对queryScheme进行加工，加入自己的逻辑
  }
	
[/]

[# th:if="${implPara.impl4hasQueryPkMethod}"]
	  @Override
  public String[] [(${implPara.impl4QueryPkMethodName})](IQueryScheme queryScheme)
      throws BusinessException {
    // String beanId=(String) queryScheme.get(QueryConstants.BEAN_ID);
    StringBuffer sql = new StringBuffer();
    QuerySchemeProcessor processor = new QuerySchemeProcessor(queryScheme);
    String mainAlias = processor.mainTableAlias;
    sql.append(" select distinct ");
    sql.append(mainAlias);
    sql.append(".");
    sql.append("[(${pkFieldName})]");
    sql.append(processor.finalFromWhere);
    DataAccessUtils dao = new DataAccessUtils();
    IRowSet rowset = dao.query(sql.toString());
    String[] keys = rowset.toOneDimensionStringArray();
    return keys;
  }
[/]
[# th:if="${implPara.impl4hasQueryBillByPkMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implPara.impl4QueryBillByPkMethodName})](String[] pks)
      throws BusinessException {
    [(${aggVoClassName})][] bills = null;
    BillQuery<[(${aggVoClassName})]> query =
        new BillQuery<[(${aggVoClassName})]>([(${aggVoClassName})].class);
    bills = query.query(pks);
    return PaginationUtils.filterNotExistBills(bills, pks);
  }
[/]
 
}

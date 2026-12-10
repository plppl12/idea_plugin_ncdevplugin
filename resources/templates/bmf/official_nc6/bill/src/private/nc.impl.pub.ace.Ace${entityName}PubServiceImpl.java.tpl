package nc.impl.pub.ace;

import [(${servBsPackName})].ace.bp.Ace[(${entityName})]DeleteBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]InsertBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]UpdateBP;
[# th:if="${approveChecked}"]
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]SendApproveBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]UnSendApproveBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]ApproveBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]UnApproveBP;
[/]
import nc.impl.pubapp.pattern.data.bill.tool.BillTransferTool;
		import [(${aggVoClassFullName})];
import nc.impl.pubapp.pattern.data.bill.BillLazyQuery;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.vo.pub.BusinessException;
import nc.vo.pub.VOStatus;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.vo.pubapp.query2.sql.process.QuerySchemeProcessor;
import nc.impl.pubapp.pattern.database.DataAccessUtils;
		import nc.vo.pubapp.pattern.data.IRowSet;
import nc.vo.pubapp.bill.pagination.PaginationTransferObject;
import nc.vo.pubapp.bill.pagination.util.PaginationUtils;
import nc.impl.pubapp.pattern.data.bill.BillQuery;

public abstract class Ace[(${entityName})]PubServiceImpl {
[# th:if="${scriptChecked}"]
		    //新增
    public [(${aggVoClassName})][] pubinsertBills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException {
        try {
          // 数据库中数据和前台传递过来的差异VO合并后的结果
          BillTransferTool<[(${aggVoClassName})]> transferTool =new BillTransferTool<[(${aggVoClassName})]>(clientFullVOs);
          // 调用BP
          Ace[(${entityName})]InsertBP action = new Ace[(${entityName})]InsertBP();
          [(${aggVoClassName})][] retvos = action.insert(clientFullVOs);
          // 构造返回数据
          return transferTool.getBillForToClient(retvos);
        }catch (Exception e) {
          ExceptionUtils.marsh(e);
        }
        return null;
    }
    //删除
				    public void pubdeleteBills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException {
				        try {
				          // 调用BP
				          new Ace[(${entityName})]DeleteBP().delete(clientFullVOs);
				        } catch (Exception e) {
				          ExceptionUtils.marsh(e);
				        }
				    }
				    //修改
				    public [(${aggVoClassName})]				[] pubupdateBills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException {
				        try {
				          //加锁 + 检查ts
				          BillTransferTool<[(${aggVoClassName})]				> transferTool =new BillTransferTool<[(${aggVoClassName})]>(clientFullVOs);
				          Ace[(${entityName})]UpdateBP bp = new Ace[(${entityName})]UpdateBP();
				          [(${aggVoClassName})][] retvos = bp.update(clientFullVOs, originBills);
				          // 构造返回数据
				          return transferTool.getBillForToClient(retvos);
				        }catch (Exception e) {
				          ExceptionUtils.marsh(e);
        }
				          return null;
  				  }
[/]
[# th:unless="${scriptChecked}"]
    //新增
    public [(${aggVoClassName})][] pubinsertBills([(${aggVoClassName})][] vos) throws BusinessException {
        try {
          // 数据库中数据和前台传递过来的差异VO合并后的结果
          BillTransferTool<[(${aggVoClassName})]> transferTool =new BillTransferTool<[(${aggVoClassName})]>(vos);
          [(${aggVoClassName})][] mergedVO = transferTool.clientFullInfoBill;

          // 调用BP
          Ace[(${entityName})]InsertBP action = new Ace[(${entityName})]InsertBP();
          [(${aggVoClassName})][] retvos = action.insert(mergedVO);
          // 构造返回数据
          return transferTool.getBillForToClient(retvos);
        }catch (Exception e) {
          ExceptionUtils.marsh(e);
        }
        return null;
    }
    //删除
    public void pubdeleteBills([(${aggVoClassName})][] vos) throws BusinessException {
        try {
			          // 加锁 比较ts
          BillTransferTool<[(${aggVoClassName})]> transferTool = new BillTransferTool<[(${aggVoClassName})]>(vos);
          [(${aggVoClassName})][] fullBills = transferTool.clientFullInfoBill;
          Ace[(${entityName})]DeleteBP deleteBP = new Ace[(${entityName})]DeleteBP();
          deleteBP.delete(fullBills);
        }catch (Exception e) {
          ExceptionUtils.marsh(e);
        }
    }
  	  //修改
    public [(${aggVoClassName})][] pubupdateBills([(${aggVoClassName})][] vos) throws BusinessException {
        try {
    	      //加锁 + 检查ts
		          BillTransferTool<[(${aggVoClassName})]> transTool = new BillTransferTool<[(${aggVoClassName})]>(vos);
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
        }catch (Exception e) {
          ExceptionUtils.marsh(e);
        }
          return null;
     }
[/]

[# th:if="${pageChecked}"]

  //分页查询方法，查询所有PK
  public String[] pubquerypkbills(IQueryScheme queryScheme)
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
  
  //分页查询方法，根据PK查单据
  public [(${aggVoClassName})][] pubquerybillbypkbills(String[] pks)
      throws BusinessException {
    [(${aggVoClassName})][] bills = null;
    BillQuery<[(${aggVoClassName})]> query =
        new BillQuery<[(${aggVoClassName})]>([(${aggVoClassName})].class);
    bills = query.query(pks);
    return PaginationUtils.filterNotExistBills(bills, pks);
  }
[/]
[# th:unless="${pageChecked}"]

  public [(${aggVoClassName})][] pubquerybills(IQueryScheme queryScheme)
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

[# th:if="${approveChecked}"]

		  //提交
				  public [(${aggVoClassName})][] pubsendapprovebills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
				      throws BusinessException {
				    Ace[(${entityName})]SendApproveBP bp = new Ace[(${entityName})]SendApproveBP();
				    [(${aggVoClassName})][] retvos = bp.sendApprove(clientFullVOs, originBills);
				    return retvos;
				  }
				  
				  //收回
				  public [(${aggVoClassName})][] pubunsendapprovebills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
				      throws BusinessException {
				    Ace[(${entityName})]UnSendApproveBP bp = new Ace[(${entityName})]UnSendApproveBP();
				    [(${aggVoClassName})][] retvos = bp.unSend(clientFullVOs, originBills);
				    return retvos;
				  };

  //审批
				  public [(${aggVoClassName})][] pubapprovebills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
				      throws BusinessException {
				    for (int i = 0; clientFullVOs != null && i < clientFullVOs.length; i++) {
				      clientFullVOs[i].parentVO.setStatus(VOStatus.UPDATED);
				    }
				    Ace[(${entityName})]ApproveBP bp = new Ace[(${entityName})]ApproveBP();
				    [(${aggVoClassName})][] retvos = bp.approve(clientFullVOs, originBills);
				    return retvos;
				  }
				  
				  //弃审
				
				  public [(${aggVoClassName})][] pubunapprovebills([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
				      throws BusinessException {
    				for (int i = 0; clientFullVOs != null && i < clientFullVOs.length; i++) {
				      clientFullVOs[i].parentVO.setStatus(VOStatus.UPDATED);
				    }
				    Ace[(${entityName})]UnApproveBP bp = new Ace[(${entityName})]UnApproveBP();
				    [(${aggVoClassName})][] retvos = bp.unApprove(clientFullVOs, originBills);
				    return retvos;
				  }
				  
[/]
				
}
package [(${implClassParaNew.implPackage})];

import nc.impl.pub.ace.Ace[(${entityName})]PubServiceImpl;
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

public class [(${implClassParaNew.implName})] extends Ace[(${entityName})]PubServiceImpl implements [(${implClassParaNew.itflist})] {
[# th:if="${scriptChecked}"]

  [# th:if="${implClassParaNew.implhasDelMethod}"]
    @Override
    public void [(${implClassParaNew.implDelMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException {
        super.pubdeleteBills(clientFullVOs,originBills);
    }
  [/]

  [# th:if="${implClassParaNew.implhasAddMethod}"]
    @Override
    public [(${aggVoClassName})][] [(${implClassParaNew.implAddMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException {
        return super.pubinsertBills(clientFullVOs,originBills);
    }
  [/]
  
  [# th:if="${implClassParaNew.implhasUpdateMethod}"]
    @Override
    public [(${aggVoClassName})][] [(${implClassParaNew.implUpMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException {
        return super.pubupdateBills(clientFullVOs,originBills);
    }
  [/]

[/]
[# th:unless="${scriptChecked}"]

  [# th:if="${implClassParaNew.implhasDelMethod}"]
    @Override
    public void [(${implClassParaNew.implDelMethodName})]([(${aggVoClassName})][] vos) throws BusinessException {
        super.pubdeleteBills(vos);
    }
  [/]

  [# th:if="${implClassParaNew.implhasAddMethod}"]
    @Override
    public [(${aggVoClassName})][] [(${implClassParaNew.implAddMethodName})]([(${aggVoClassName})][] vos) throws BusinessException {
        return super.pubinsertBills(vos);
    }
  [/]
  
  [# th:if="${implClassParaNew.implhasUpdateMethod}"]
    @Override
    public [(${aggVoClassName})][] [(${implClassParaNew.implUpMethodName})]([(${aggVoClassName})][] vos) throws BusinessException {
        return super.pubupdateBills(vos);
    }
  [/]

[/]

[# th:if="${implClassParaNew.implhasQueryMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implClassParaNew.implQueryMethodName})](IQueryScheme queryScheme)
      throws BusinessException {
      return super.pubquerybills(queryScheme);
  }

[/]

[# th:if="${implClassParaNew.implhasQueryPkMethod}"]
	  @Override
  public String[] [(${implClassParaNew.implQueryPkMethodName})](IQueryScheme queryScheme)
      throws BusinessException {
      return super.pubquerypkbills(queryScheme);
  }
[/]
[# th:if="${implClassParaNew.implhasQueryBillByPkMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implClassParaNew.implQueryBillByPkMethodName})](String[] pks)
      throws BusinessException {
      return super.pubquerybillbypkbills(pks);
  }
[/]

[# th:if="${implClassParaNew.implhasSaveMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implClassParaNew.implSaveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException {
      return super.pubsendapprovebills(clientFullVOs,originBills);
  }
[/]

[# th:if="${implClassParaNew.implhasUNSaveMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implClassParaNew.implUNSaveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException {
      return super.pubunsendapprovebills(clientFullVOs,originBills);
  }
[/]

[# th:if="${implClassParaNew.implhasApproveMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implClassParaNew.implApproveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException {
      return super.pubapprovebills(clientFullVOs,originBills);
  }
[/]

[# th:if="${implClassParaNew.implhasUNApproveMethod}"]
  @Override
  public [(${aggVoClassName})][] [(${implClassParaNew.implUNApproveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException {
      return super.pubunapprovebills(clientFullVOs,originBills);
  }
[/]

}

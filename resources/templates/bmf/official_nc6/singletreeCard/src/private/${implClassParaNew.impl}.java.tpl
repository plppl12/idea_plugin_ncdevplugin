package [(${implClassParaNew.implPackage})];

import nc.impl.pub.ace.Ace[(${entityName})]PubServiceImpl;
import nc.impl.pubapp.pattern.data.bill.tool.BillTransferTool;
import [(${headVoClassFullName})];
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

  [# th:if="${implClassParaNew.implhasDelMethod}"]
    @Override
    public void [(${implClassParaNew.implDelMethodName})]([(${headVoClassName})] vos) throws BusinessException {
        super.deletetreeinfo(vos);
    }
  [/]

  [# th:if="${implClassParaNew.implhasAddMethod}"]
    @Override
    public [(${headVoClassName})] [(${implClassParaNew.implAddMethodName})]([(${headVoClassName})] vos) throws BusinessException {
        return super.inserttreeinfo(vos);
    }
  [/]
  
  [# th:if="${implClassParaNew.implhasUpdateMethod}"]
    @Override
    public [(${headVoClassName})] [(${implClassParaNew.implUpMethodName})]([(${headVoClassName})] vos) throws BusinessException {
        return super.updatetreeinfo(vos);
    }
  [/]

  [# th:if="${implClassParaNew.implhasQueryMethod}"]
    @Override
    public [(${headVoClassName})][] [(${implClassParaNew.implQueryMethodName})](String whereSql)
        throws BusinessException {
        return super.querytreeinfo(whereSql);
    }

  [/]

}

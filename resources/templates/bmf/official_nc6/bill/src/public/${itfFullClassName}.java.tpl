package [(${itfPackageName})];

import nc.ui.querytemplate.querytree.IQueryScheme;
import [(${aggVoClassFullName})];
import nc.vo.pub.BusinessException;

public interface [(${itfClassName})] {
[# th:if="${iduChecked}"]
[# th:if="${scriptChecked}"]

    public void [(${implClassParaNew.implDelMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException;

    public [(${aggVoClassName})][] [(${implClassParaNew.implAddMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException;
  
    public [(${aggVoClassName})][] [(${implClassParaNew.implUpMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) throws BusinessException;

[/]
[# th:unless="${scriptChecked}"]

    public void [(${implClassParaNew.implDelMethodName})]([(${aggVoClassName})][] vos) throws BusinessException ;

    public [(${aggVoClassName})][] [(${implClassParaNew.implAddMethodName})]([(${aggVoClassName})][] vos) throws BusinessException ;
  
    public [(${aggVoClassName})][] [(${implClassParaNew.implUpMethodName})]([(${aggVoClassName})][] vos) throws BusinessException ;

[/]
[/]

[# th:if="${pageChecked}"]
    public String[] [(${implClassParaNew.implQueryPkMethodName})](IQueryScheme queryScheme)
      throws BusinessException;
    public [(${aggVoClassName})][] [(${implClassParaNew.implQueryBillByPkMethodName})](String[] pks)
      throws BusinessException ;
[/]
[# th:unless="${pageChecked}"]
    public [(${aggVoClassName})][] [(${implClassParaNew.implQueryMethodName})](IQueryScheme queryScheme)
      throws BusinessException;
[/]

[# th:if="${approveChecked}"]
  public [(${aggVoClassName})][] [(${implClassParaNew.implSaveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException ;

  public [(${aggVoClassName})][] [(${implClassParaNew.implUNSaveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException ;

  public [(${aggVoClassName})][] [(${implClassParaNew.implApproveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException ;

  public [(${aggVoClassName})][] [(${implClassParaNew.implUNApproveMethodName})]([(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills)
      throws BusinessException ;
[/]
}

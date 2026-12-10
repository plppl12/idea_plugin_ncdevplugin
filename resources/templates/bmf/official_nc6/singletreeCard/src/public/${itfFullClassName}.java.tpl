package [(${itfPackageName})];

import [(${headVoClassFullName})];
import nc.vo.pub.BusinessException;

public interface [(${itfClassName})] {

    public void [(${implClassParaNew.implDelMethodName})]([(${headVoClassName})] vo) throws BusinessException ;
    
    public [(${headVoClassName})] [(${implClassParaNew.implAddMethodName})]([(${headVoClassName})] vo) throws BusinessException;
  
    public [(${headVoClassName})] [(${implClassParaNew.implUpMethodName})]([(${headVoClassName})] vo) throws BusinessException ;

    public [(${headVoClassName})][] [(${implClassParaNew.implQueryMethodName})](String whereSql)
        throws BusinessException;
}

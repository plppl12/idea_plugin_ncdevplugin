package [(${itfPackageName})];

import nc.ui.querytemplate.querytree.IQueryScheme;
import [(${headVoClassFullName})];
import nc.vo.pub.BusinessException;
import nc.itf.pubapp.pub.smart.ISmartService;

public interface [(${itfClassName})] extends ISmartService{
    public [(${headVoClassName})][] [(${implClassParaNew.implQueryMethodName})](IQueryScheme queryScheme)
      throws BusinessException, Exception;
}

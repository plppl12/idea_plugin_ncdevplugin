package [(${servBsPackName})].bp;

import nc.impl.pubapp.pattern.data.vo.SchemeVOQuery;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.vo.pubapp.query2.sql.process.QuerySchemeProcessor;
import [(${headVoClassFullName})];

public class [(${entityName})]BP {
  
  public [(${headVoClassName})][] queryByQueryScheme(IQueryScheme querySheme) {
    QuerySchemeProcessor p = new QuerySchemeProcessor(querySheme);
    p.appendFuncPermissionOrgSql();
    return new SchemeVOQuery<[(${headVoClassName})]>([(${headVoClassName})].class).query(
        querySheme, null);
  }

}

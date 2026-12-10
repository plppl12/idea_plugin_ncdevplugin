package [(${clientPackName})].ace.maintain;

import nc.bs.framework.common.NCLocator;
import [(${headVoClassFullName})];
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.model.entity.bill.IBill;
import nc.ui.pubapp.uif2app.model.IQueryService;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.ui.uif2.model.IAppModelService;
import nc.vo.uif2.LoginContext;

/**
 * 示例单据的操作代理
 *
 * @since 6.0
 * @version 2011-7-6 上午08:31:09
 * @author duy
 */
public class Ace[(${entityName})]Service
             implements IAppModelService,IQueryService
                     {
[# th:if="${SerPropara.insert.fullClassName}"]
    @Override
    public Object insert(Object object) throws Exception {
        [(${SerPropara.insert.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.insert.fullClassName})].class);
        return operator.[(${SerPropara.insert.methodName})](([(${headVoClassName})]) object);
    }
[/]
[# th:if="${SerPropara.update.fullClassName}"]
    @Override
    public Object update(Object object) throws Exception {
        [(${SerPropara.update.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.update.fullClassName})].class);
        return operator.[(${SerPropara.update.methodName})](([(${headVoClassName})]) object);
    }
[/]
[# th:if="${SerPropara.delete.fullClassName}"]
    @Override
    public void delete(Object object) throws Exception {
        [(${SerPropara.delete.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.delete.fullClassName})].class);
        operator.[(${SerPropara.delete.methodName})](([(${headVoClassName})]) object);
    }
[/]
[# th:if="${SerPropara.queryByQueryScheme.fullClassName}"]
    @Override
    public Object[] queryByWhereSql(String whereSql) throws Exception {
        [(${SerPropara.queryByQueryScheme.fullClassName})] query = NCLocator.instance.lookup([(${SerPropara.queryByQueryScheme.fullClassName})].class);
        return query.[(${SerPropara.queryByQueryScheme.methodName})](whereSql);
    }
[/]
    @Override
	    public Object[] queryByDataVisibilitySetting(LoginContext context)throws Exception {
		        return null;
	    }
}

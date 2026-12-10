package [(${clientPackName})].ace.serviceproxy;

import nc.bs.framework.common.NCLocator;
import [(${aggVoClassFullName})];
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.model.entity.bill.IBill;
import nc.ui.querytemplate.querytree.IQueryScheme;
import nc.ui.pubapp.uif2app.actions.IDataOperationService;
import nc.ui.pubapp.uif2app.query2.model.IQueryService;
import nc.ui.uif2.components.pagination.IPaginationQueryService;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;

/**
 * 示例单据的操作代理
 *
 * @since 6.0
 * @version 2011-7-6 上午08:31:09
 * @author duy
 */
public class Ace[(${entityName})]MaintainProxy
             implements
[# th:if="${SerPropara.insert.fullClassName}"]
                  IDataOperationService,
[/]
[# th:if="${SerPropara.queryByQueryScheme.methodName}"]
                  IQueryService
[/]
[# th:if="${SerPropara.queryBillByPk.methodName}"]
                  IPaginationQueryService
[/]
                     {
[# th:if="${SerPropara.insert.fullClassName}"]
    @Override
    public IBill[] insert(IBill[] value) throws BusinessException {
        [(${SerPropara.insert.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.insert.fullClassName})].class);
        [(${aggVoClassName})][] vos = operator.[(${SerPropara.insert.methodName})](([(${aggVoClassName})][]) value);
        return vos;
    }
[/]
[# th:if="${SerPropara.update.fullClassName}"]
    @Override
    public IBill[] update(IBill[] value) throws BusinessException {
        [(${SerPropara.update.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.update.fullClassName})].class);
        [(${aggVoClassName})][] vos = operator.[(${SerPropara.update.methodName})](([(${aggVoClassName})][]) value);
        return vos;
    }
[/]
[# th:if="${SerPropara.delete.fullClassName}"]
    @Override
    public IBill[] delete(IBill[] value) throws BusinessException {
        // 目前的删除并不是走这个方法，由于pubapp不支持从这个服务中执行删除操作
        // 单据的删除实际上使用的是：nc.ui.mmpd.samplebill.serviceproxy.SampleDeleteProxy
        [(${SerPropara.delete.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.delete.fullClassName})].class);
        operator.[(${SerPropara.delete.methodName})](([(${aggVoClassName})][]) value);
        return value;
    }
[/]
[# th:if="${SerPropara.queryByQueryScheme.fullClassName}"]
    @Override
    public Object[] queryByQueryScheme(IQueryScheme queryScheme) throws Exception {
        [(${SerPropara.queryByQueryScheme.fullClassName})] query = NCLocator.instance.lookup([(${SerPropara.queryByQueryScheme.fullClassName})].class);
        return query.[(${SerPropara.queryByQueryScheme.methodName})](queryScheme);
    }
[/]
[# th:if="${SerPropara.queryBillByPk.methodName}"]
    @Override
    public Object[] queryObjectByPks(String[] pks) throws BusinessException {
        [(${aggVoClassName})][] rets = null;
        [(${SerPropara.queryBillByPk.fullClassName})] service = NCLocator.instance.lookup([(${SerPropara.queryBillByPk.fullClassName})].class);
        try {
            rets = service.[(${SerPropara.queryBillByPk.methodName})](pks);
        }
        catch (BusinessException e) {
            ExceptionUtils.wrappException(e);
        }
        return rets;
    }
[/]
}

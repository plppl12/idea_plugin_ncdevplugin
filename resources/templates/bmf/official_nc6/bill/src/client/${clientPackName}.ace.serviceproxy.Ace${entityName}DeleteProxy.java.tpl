package [(${clientPackName})].ace.serviceproxy;

import nc.bs.framework.common.NCLocator;
import nc.ui.pubapp.pub.task.ISingleBillService;
import [(${aggVoClassFullName})];
/**
 * 示例单据的删除代理，支持批删除
 *
 * @since 6.0
 * @version 2011-8-4 上午07:22:35
 * @author duy
 */
public class Ace[(${entityName})]DeleteProxy implements ISingleBillService<[(${aggVoClassName})]> {

    @Override
    public [(${aggVoClassName})] operateBill([(${aggVoClassName})] bill) throws Exception {
        [(${SerPropara.delete.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.delete.fullClassName})].class);
        operator.[(${SerPropara.delete.methodName})](new [(${aggVoClassName})][] {
            bill
        });
        return bill;
    }

}

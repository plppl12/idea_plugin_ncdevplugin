package nc.bs.pub.action;

import nc.bs.pubapp.pf.action.AbstractPfAction;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]InsertBP;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]UpdateBP;
import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.rule.processer.CompareAroundProcesser;
import nc.impl.pubapp.pattern.data.bill.tool.BillTransferTool;
import nc.vo.jcom.lang.StringUtil;
import nc.impl.pubapp.pattern.rule.IRule;
import [(${aggVoClassFullName})];
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.bs.framework.common.NCLocator;

public class N_[(${billType})]_SAVEBASE extends AbstractPfAction<[(${aggVoClassName})]> {

  @Override
  protected CompareAroundProcesser<[(${aggVoClassName})]> getCompareAroundProcesserWithRules(
      Object userObj) {
      CompareAroundProcesser<[(${aggVoClassName})]> processor = null;
		[(${aggVoClassName})][] clientFullVOs = ([(${aggVoClassName})][]) this.vos;
		/*BillTransferTool<[(${aggVoClassName})]> tool = new BillTransferTool<[(${aggVoClassName})]>(
				clientFullVOs);
		clientFullVOs = tool.clientFullInfoBill;*/
		if (!StringUtil.isEmptyWithTrim(clientFullVOs[0].parentVO
				.primaryKey)) {
			processor = new CompareAroundProcesser<[(${aggVoClassName})]>(
					[(${entityName})]PluginPoint.SCRIPT_UPDATE);
		} else {
			processor = new CompareAroundProcesser<[(${aggVoClassName})]>(
					[(${entityName})]PluginPoint.SCRIPT_INSERT);
		}
		// TODO 在此处添加前后规则
		   IRule<[(${aggVoClassName})]> rule=null;
	[# th:if="${actionD}"]
				  [# th:each="beforerule : ${actionD.beforeRules}"]
				   [# th:if="${beforerule.className}"]
				     rule = new [(${beforerule.className})]();
				   [/]
				   [# th:each="ruleproperty : ${beforerule.properties}"]
				    [# th:if="${ruleproperty.getpName()}"]
				     (([(${beforerule.className})])rule).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				    [/]
				   [/]
				   
				   [# th:if="${beforerule.className}"]
				     processor.addBeforeRule(rule);
				   [/]
				   
  [/]
[/]

[# th:if="${actionD}"]
				  [# th:each="afterrule : ${actionD.afterRules}"]
				   [# th:if="${afterrule.className}"]
				     rule = new [(${afterrule.className})]();
				   [/]
				   [# th:each="ruleproperty : ${afterrule.properties}"]
				    [# th:if="${ruleproperty.getpName()}"]
				     (([(${afterrule.className})])rule).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				    [/]
				   [/]
				   
				   [# th:if="${afterrule.className}"]
				     processor.addAfterRule(rule);
				   [/]
				   
  [/]
[/]
    return processor;
  }

  @Override
  protected [(${aggVoClassName})][] processBP(Object userObj,
      [(${aggVoClassName})][] clientFullVOs,[(${aggVoClassName})][] originBills) {
      
      [(${aggVoClassName})][] bills = null;
		      try {
		            [(${SerPropara.update.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.update.fullClassName})].class);
            if (!StringUtil.isEmptyWithTrim(clientFullVOs[0].parentVO.primaryKey)) {
              bills = operator.[(${SerPropara.update.methodName})](clientFullVOs,originBills);
		            } else {
              bills = operator.[(${SerPropara.insert.methodName})](clientFullVOs,originBills);
		            }
      } catch (BusinessException e) {
				          ExceptionUtils.wrappBusinessException(e.message);
			      }
		      return bills;
  }
}

package nc.bs.pub.action;

import nc.bs.pubapp.pf.action.AbstractPfAction;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]SendApproveBP;
import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.rule.processer.CompareAroundProcesser;
import [(${aggVoClassFullName})];
import [(${billStatusClassFullName})];
import nc.vo.pub.VOStatus;
import nc.impl.pubapp.pattern.rule.IRule;
import nc.vo.pub.pf.IPfRetCheckInfo;
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.bs.framework.common.NCLocator;

public class N_[(${billType})]_SAVE extends AbstractPfAction<[(${aggVoClassName})]> {
  public N_[(${billType})]_SAVE() {
    super();
  }

  protected CompareAroundProcesser<[(${aggVoClassName})]> getCompareAroundProcesserWithRules(
	      Object userObj) {
	    CompareAroundProcesser<[(${aggVoClassName})]> processor = new CompareAroundProcesser<[(${aggVoClassName})]>(
	        		[(${entityName})]PluginPoint.SEND_APPROVE);
	    // TODO 在此处添加审核前后规则
	   IRule<[(${aggVoClassName})]> rule=null;
	[# th:if="${actionC}"]
				  [# th:each="beforerule : ${actionC.beforeRules}"]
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

[# th:if="${actionC}"]
				  [# th:each="afterrule : ${actionC.afterRules}"]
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
  protected [(${aggVoClassName})][] processBP(Object userObj,[(${aggVoClassName})][] clientFullVOs,
		      [(${aggVoClassName})][] originBills) {
		      [(${SerPropara.save.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.save.fullClassName})].class);
      [(${aggVoClassName})][] bills = null;
      try {
          bills=operator.[(${SerPropara.save.methodName})](clientFullVOs,originBills);
      } catch (BusinessException e) {
				          ExceptionUtils.wrappBusinessException(e.message);
			      }
      return bills;
  }

}

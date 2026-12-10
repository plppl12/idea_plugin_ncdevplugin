package nc.bs.pub.action;

import nc.bs.pubapp.pf.action.AbstractPfAction;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]ApproveBP;
import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.rule.processer.CompareAroundProcesser;
import [(${aggVoClassFullName})];
import nc.impl.pubapp.pattern.rule.IRule;
import nc.vo.pub.VOStatus;
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.bs.framework.common.NCLocator;

public class N_[(${billType})]_APPROVE extends AbstractPfAction<[(${aggVoClassName})]> {

  public N_[(${billType})]_APPROVE() {
    super();
  }

  @Override
  protected CompareAroundProcesser<[(${aggVoClassName})]> getCompareAroundProcesserWithRules(
      Object userObj) {
    CompareAroundProcesser<[(${aggVoClassName})]> processor =
        new CompareAroundProcesser<[(${aggVoClassName})]>(
            [(${entityName})]PluginPoint.APPROVE);
   IRule<[(${aggVoClassName})]> rule=null;
[# th:if="${actionA}"]
				  [# th:each="beforerule : ${actionA.beforeRules}"]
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

[# th:if="${actionA}"]
				  [# th:each="afterrule : ${actionA.afterRules}"]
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
      [(${aggVoClassName})][] clientFullVOs, [(${aggVoClassName})][] originBills) {
		      [(${aggVoClassName})][] bills = null;
		      [(${SerPropara.approve.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.approve.fullClassName})].class);
      try {
          bills=operator.[(${SerPropara.approve.methodName})](clientFullVOs,originBills);
      } catch (BusinessException e) {
				          ExceptionUtils.wrappBusinessException(e.message);
			      }
      return bills;
  }

}

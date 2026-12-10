package nc.bs.pub.action;

import nc.bs.pubapp.pf.action.AbstractPfAction;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]DeleteBP;
import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.rule.processer.CompareAroundProcesser;
import nc.impl.pubapp.pattern.rule.IRule;
import [(${aggVoClassFullName})];
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.bs.framework.common.NCLocator;

public class N_[(${billType})]_DELETE extends AbstractPfAction<[(${aggVoClassName})]> {

  @Override
  protected CompareAroundProcesser<[(${aggVoClassName})]> getCompareAroundProcesserWithRules(
      Object userObj) {
    CompareAroundProcesser<[(${aggVoClassName})]> processor =
      new CompareAroundProcesser<[(${aggVoClassName})]>([(${entityName})]PluginPoint.SCRIPT_DELETE);
    // TODO 在此处添加前后规则
   IRule<[(${aggVoClassName})]> rule=null;
[# th:if="${actionB}"]
				  [# th:each="beforerule : ${actionB.beforeRules}"]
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

[# th:if="${actionB}"]
				  [# th:each="afterrule : ${actionB.afterRules}"]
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
    [(${SerPropara.delete.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.delete.fullClassName})].class);
    try {
          operator.[(${SerPropara.delete.methodName})](clientFullVOs,originBills);
      } catch (BusinessException e) {
				          ExceptionUtils.wrappBusinessException(e.message);
			      }
    return clientFullVOs;
  }

}

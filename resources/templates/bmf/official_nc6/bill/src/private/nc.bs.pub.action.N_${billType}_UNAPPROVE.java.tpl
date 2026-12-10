package nc.bs.pub.action;

import nc.bs.pubapp.pf.action.AbstractPfAction;
import [(${servBsPackName})].ace.bp.Ace[(${entityName})]UnApproveBP;
import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.rule.processer.CompareAroundProcesser;
import [(${aggVoClassFullName})];
import nc.impl.pubapp.pattern.rule.IRule;
import nc.vo.pub.VOStatus;
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import nc.bs.framework.common.NCLocator;

public class N_[(${billType})]_UNAPPROVE extends AbstractPfAction<[(${aggVoClassName})]> {

  public N_[(${billType})]_UNAPPROVE() {
    super();
  }

  @Override
  protected CompareAroundProcesser<[(${aggVoClassName})]> getCompareAroundProcesserWithRules(
      Object userObj) {
    CompareAroundProcesser<[(${aggVoClassName})]> processor =
        new CompareAroundProcesser<[(${aggVoClassName})]>(
            [(${entityName})]PluginPoint.UNAPPROVE);
   // TODO 在此处添加前后规则
		   IRule<[(${aggVoClassName})]> rule=null;
	[# th:if="${actionE}"]
				  [# th:each="beforerule : ${actionE.beforeRules}"]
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

[# th:if="${actionE}"]
				  [# th:each="afterrule : ${actionE.afterRules}"]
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
    for (int i = 0; clientFullVOs != null && i < clientFullVOs.length; i++) {
			        clientFullVOs[i].parentVO.setStatus(VOStatus.UPDATED);
		    }
		    [(${aggVoClassName})][] bills = null;
      try {
          [(${SerPropara.unapprove.fullClassName})] operator = NCLocator.instance.lookup([(${SerPropara.unapprove.fullClassName})].class);
          bills=operator.[(${SerPropara.unapprove.methodName})](clientFullVOs,originBills);
      } catch (BusinessException e) {
				          ExceptionUtils.wrappBusinessException(e.message);
			      }
    return bills;
  }

}

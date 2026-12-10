package [(${servBsPackName})].ace.bp;

import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.data.bill.template.UpdateBPTemplate;
import nc.impl.pubapp.pattern.rule.ICompareRule;
import nc.impl.pubapp.pattern.rule.IRule;
import nc.impl.pubapp.pattern.rule.processer.CompareAroundProcesser;
import [(${aggVoClassFullName})];
import [(${bodyVoClassFullName})];

/**
 * 修改保存的BP
 *
 */
public class Ace[(${entityName})]UpdateBP {

  public [(${aggVoClassName})][] update([(${aggVoClassName})][] bills, [(${aggVoClassName})][] originBills) {

    		    // 调用修改模板
        UpdateBPTemplate<[(${aggVoClassName})]> bp = new UpdateBPTemplate<[(${aggVoClassName})]>([(${entityName})]PluginPoint.UPDATE);

        // 执行前规则
        this.addBeforeRule(bp.aroundProcesser);
[# th:if="${approveChecked}"]
        // 执行后规则
        this.addAfterRule(bp.aroundProcesser);
[/]
        return bp.update(bills, originBills);
  }
[# th:if="${approveChecked}"]
  private void addAfterRule(CompareAroundProcesser<[(${aggVoClassName})]> processer) {
  IRule<[(${aggVoClassName})]> rule=null;
[# th:if="${bpG}"]
				  [# th:each="afterrule : ${bpG.afterRules}"]
				   [# th:if="${afterrule.className}"]
				    [# th:if="${afterrule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     ICompareRule<[(${aggVoClassName})]> ruleCom = new [(${afterrule.className})]();
				    [/]
				    [# th:unless="${afterrule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     rule = new [(${afterrule.className})]();
				    [/]
				   [/]
				   [# th:each="ruleproperty : ${afterrule.properties}"]
				    [# th:if="${afterrule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     (([(${afterrule.className})])ruleCom).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				    [/]
				    [# th:unless="${afterrule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     [# th:if="${ruleproperty.getpName()}"]
				      (([(${afterrule.className})])rule).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				     [/]
				    [/]
				   [/]
				   
				   [# th:if="${afterrule.className}"]
				     processer.addAfterRule(rule);
				   [/]
				     
  [/]
[/]
  }
[/]
  private void addBeforeRule(CompareAroundProcesser<[(${aggVoClassName})]> processer) {
   IRule<[(${aggVoClassName})]> rule=null;
	[# th:if="${bpG}"]
				  [# th:each="beforerule : ${bpG.beforeRules}"]
				   [# th:if="${beforerule.className}"]
				   [# th:if="${beforerule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     ICompareRule<[(${aggVoClassName})]> ruleCom = new [(${beforerule.className})]();
				    [/]
				    [# th:unless="${beforerule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     rule = new [(${beforerule.className})]();
				    [/]
				   [/]
				   [# th:each="ruleproperty : ${beforerule.properties}"]
				    [# th:if="${beforerule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     (([(${beforerule.className})])ruleCom).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				    [/]
				    [# th:unless="${beforerule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				     [# th:if="${ruleproperty.getpName()}"]
				      (([(${beforerule.className})])rule).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				     [/]
				    [/]
				   [/]
				    [# th:if="${beforerule.className}"]
				      [# th:if="${beforerule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				       processer.addBeforeRule(ruleCom);
				      [/]
				      [# th:unless="${beforerule.className}=='nc.bs.pubapp.pub.rule.UpdateBillCodeRule'"]
				       processer.addBeforeRule(rule);
				      [/]
				    [/]
  [/]
[/]
  }

}

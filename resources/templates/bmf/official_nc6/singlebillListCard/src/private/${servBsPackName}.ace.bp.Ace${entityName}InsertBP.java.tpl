package [(${servBsPackName})].ace.bp;

import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.data.bill.template.InsertBPTemplate;
import nc.impl.pubapp.pattern.rule.IRule;
import nc.impl.pubapp.pattern.rule.processer.AroundProcesser;
import [(${aggVoClassFullName})];

/**
 * 标准单据新增BP
 */
public class Ace[(${entityName})]InsertBP {

  public [(${aggVoClassName})][] insert([(${aggVoClassName})][] bills) {

    InsertBPTemplate<[(${aggVoClassName})]> bp =
        new InsertBPTemplate<[(${aggVoClassName})]>([(${entityName})]PluginPoint.INSERT);
    this.addBeforeRule(bp.aroundProcesser);
[# th:if="${approveChecked}"]
    this.addAfterRule(bp.aroundProcesser);
[/]
    return bp.insert(bills);
  }
[# th:if="${approveChecked}"]
  /**
   * 新增后规则
   *
   * @param processor
   *
   */
  private void addAfterRule(AroundProcesser<[(${aggVoClassName})]> processor) {
   IRule<[(${aggVoClassName})]> rule=null;
[# th:if="${bpC}"]
				  [# th:each="afterrule : ${bpC.afterRules}"]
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
  }
[/]
  /**
   * 新增前规则
   *
   * @param processor
   */
  private void addBeforeRule(AroundProcesser<[(${aggVoClassName})]> processer) {
   IRule<[(${aggVoClassName})]> rule=null;
[# th:if="${bpC}"]
				  [# th:each="beforerule : ${bpC.beforeRules}"]
				   [# th:if="${beforerule.className}"]
				     rule = new [(${beforerule.className})]();
				   [/]
				   [# th:each="ruleproperty : ${beforerule.properties}"]
				    [# th:if="${ruleproperty.getpName()}"]
				     (([(${beforerule.className})])rule).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				    [/]
				   [/]
				   
				   [# th:if="${beforerule.className}"]
				     processer.addBeforeRule(rule);
				   [/]
				   
  [/]
[/]
  }
}

package [(${servBsPackName})].ace.bp;

import [(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint;
import nc.impl.pubapp.pattern.data.bill.template.DeleteBPTemplate;
import nc.impl.pubapp.pattern.rule.IRule;
import nc.impl.pubapp.pattern.rule.processer.AroundProcesser;
import [(${aggVoClassFullName})];

/**
 * 标准单据删除BP
 */
public class Ace[(${entityName})]DeleteBP {

  public void delete([(${aggVoClassName})][] bills) {

      DeleteBPTemplate<[(${aggVoClassName})]> bp =
          new DeleteBPTemplate<[(${aggVoClassName})]>([(${entityName})]PluginPoint.DELETE);
     
[# th:if="${approveChecked}"]
	      // 增加执行前规则
      this.addBeforeRule(bp.aroundProcesser);
      // 增加执行后业务规则
      this.addAfterRule(bp.aroundProcesser);
[/]
      bp.delete(bills);
  }
[# th:if="${approveChecked}"]
	   private void addBeforeRule(AroundProcesser<[(${aggVoClassName})]> processer) {
	   IRule<[(${aggVoClassName})]> rule=null;
	[# th:if="${bpB}"]
				  [# th:each="beforerule : ${bpB.beforeRules}"]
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
  /**
   * 删除后业务规则
   *
   * @param processer
   */
  private void addAfterRule(AroundProcesser<[(${aggVoClassName})]> processer) {
  IRule<[(${aggVoClassName})]> rule=null;
[# th:if="${bpB}"]
				  [# th:each="afterrule : ${bpB.afterRules}"]
				   [# th:if="${afterrule.className}"]
				     rule = new [(${afterrule.className})]();
				   [/]
				   [# th:each="ruleproperty : ${afterrule.properties}"]
				    [# th:if="${ruleproperty.getpName()}"]
				     (([(${afterrule.className})])rule).set[(${ruleproperty.getpName()})]("[(${ruleproperty.getpValue()})]");
				    [/]
				   [/]
				   
				   [# th:if="${afterrule.className}"]
				     processer.addAfterRule(rule);
				   [/]
				   
  [/]
[/]
  }
[/]
}

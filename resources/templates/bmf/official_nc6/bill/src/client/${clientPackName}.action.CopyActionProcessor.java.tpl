package [(${clientPackName})].action;

import nc.desktop.ui.ServerTimeProxy;
import nc.ui.pubapp.uif2app.actions.intf.ICopyActionProcessor;
import [(${aggVoClassFullName})];
import [(${headVoClassFullName})];
[# th:if="${billStatusClassFullName}"]
import [(${billStatusClassFullName})];
[/]
import nc.vo.pub.ISuperVO;
import nc.vo.pub.IVOMeta;
import nc.vo.pub.lang.UFDateTime;
import nc.vo.uif2.LoginContext;
/**
 * 单据复制时表头表体处理
 *
 * @since 6.0
 * @version 2011-7-7 下午02:31:23
 * @author duy
 */
public class CopyActionProcessor implements ICopyActionProcessor<[(${aggVoClassName})]> {

  @Override
  public void processVOAfterCopy([(${aggVoClassName})] billVO, LoginContext context) {
    this.processHeadVO(billVO, context);
    this.processBodyVO(billVO);
  }

  private void processBodyVO([(${aggVoClassName})] vo) {
  	  vo.parent.setAttributeValue(
    vo.metaData.parent.primaryAttribute.name, null);
    vo.parent.setAttributeValue("ts", null);
    for (IVOMeta meta : vo.metaData.children) {
      if(vo.getChildren(meta)==null)
      			     continue;
      for (ISuperVO childvo : vo.getChildren(meta)) {
          childvo.setAttributeValue(meta.primaryAttribute.name, null);
          childvo.setAttributeValue("pk_group", null);
          childvo.setAttributeValue("pk_org", null);
          childvo.setAttributeValue("ts", null);
      }
    }
  }

  private void processHeadVO([(${aggVoClassName})] vo, LoginContext context) {
[# th:if="${billDateFieldUp}"]
    UFDateTime datetime = ServerTimeProxy.instance.serverTime;
[/]
    [(${headVoClassName})] hvo = vo.parentVO;
    // 设置空处理
[# th:if="${billCodeFieldUp}"]
    hvo.set[(${billCodeFieldUp})](null);
[/]
[# th:if="${approver}"]
    hvo.set[(${approver})](null);
[/]
[# th:if="${audittime}"]
    hvo.set[(${audittime})](null);
[/]
    hvo.setModifier(null);
    hvo.setModifiedtime(null);
    hvo.setCreator(null);
    hvo.setCreationtime(null);
    //hvo.setTs(null);
    // 设置默认值
[# th:if="${billDateFieldUp}"]
    hvo.set[(${billDateFieldUp})](datetime.date);
[/]
    hvo.setPk_group(context.pk_group);
    hvo.setPk_org(context.pk_org);
[# th:if="${billStatusClassName}"]
    hvo.setAttributeValue("[(${fbillstatus})]", [(${billStatusClassName})].FREE.value());
[/]
  }

}

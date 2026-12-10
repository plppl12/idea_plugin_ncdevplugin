package [(${servBsPackName})].ace.bp;

import nc.impl.pubapp.pattern.data.bill.BillUpdate;
import [(${aggVoClassFullName})];
import [(${billStatusClassFullName})];
import nc.vo.pub.VOStatus;

/**
 * 标准单据送审的BP
 */
public class Ace[(${entityName})]SendApproveBP {
  /**
   * 送审动作
   *
   * @param vos 单据VO数组
   * @param script 单据动作脚本对象
   * @return 送审后的单据VO数组
   */
  
  public [(${aggVoClassName})][] sendApprove([(${aggVoClassName})][] clientBills,
      [(${aggVoClassName})][] originBills) {
      for([(${aggVoClassName})] clientFullVO:clientBills){
		          clientFullVO.parentVO.setAttributeValue("[(${fbillstatus})]", [(${billStatusClassName})].COMMIT.value());
		          clientFullVO.parentVO.setStatus(VOStatus.UPDATED);
	      }
    // 数据持久化
    [(${aggVoClassName})][] returnVos =
        new BillUpdate<[(${aggVoClassName})]>().update(clientBills, originBills);
    return returnVos;
  }
}

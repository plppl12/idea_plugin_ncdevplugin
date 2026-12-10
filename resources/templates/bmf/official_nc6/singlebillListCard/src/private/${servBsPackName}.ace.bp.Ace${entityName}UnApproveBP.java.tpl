package [(${servBsPackName})].ace.bp;

import nc.impl.pubapp.pattern.data.bill.BillUpdate;
import [(${aggVoClassFullName})];
import nc.vo.pub.VOStatus;

/**
 * 标准单据弃审的BP
 */
public class Ace[(${entityName})]UnApproveBP {

  public [(${aggVoClassName})][] unApprove([(${aggVoClassName})][] clientBills,
      [(${aggVoClassName})][] originBills) {
    // 把VO持久化到数据库中
    BillUpdate<[(${aggVoClassName})]> update = new BillUpdate<[(${aggVoClassName})]>();
    [(${aggVoClassName})][] returnVos = update.update(clientBills, originBills);
    return returnVos;
  }
  
  private void setHeadVOStatus([(${aggVoClassName})][] clientBills) {
        for ([(${aggVoClassName})] clientBill : clientBills) {
            clientBill.parentVO.setStatus(VOStatus.UPDATED);
        }
    }
}

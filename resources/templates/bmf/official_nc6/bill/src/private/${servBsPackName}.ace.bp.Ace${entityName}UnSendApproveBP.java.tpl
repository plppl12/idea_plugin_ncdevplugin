package [(${servBsPackName})].ace.bp;

import nc.impl.pubapp.pattern.data.bill.BillUpdate;
import [(${aggVoClassFullName})];
import nc.vo.pub.VOStatus;
import [(${billStatusClassFullName})];

/**
 * 标准单据收回的BP
 */
public class Ace[(${entityName})]UnSendApproveBP {
  public [(${aggVoClassName})][] unSend([(${aggVoClassName})][] clientBills,
      [(${aggVoClassName})][] originBills) {
    // 把VO持久化到数据库中
    this.setHeadVOStatus(clientBills);
    BillUpdate<[(${aggVoClassName})]> update = new BillUpdate<[(${aggVoClassName})]>();
    [(${aggVoClassName})][] returnVos = update.update(clientBills, originBills);
    return returnVos;
  }
  
  private void setHeadVOStatus([(${aggVoClassName})][] clientBills) {
        for ([(${aggVoClassName})] clientBill : clientBills) {
        clientBill.parentVO.setAttributeValue("[(${fbillstatus})]", [(${billStatusClassName})].FREE.value());
            clientBill.parentVO.setStatus(VOStatus.UPDATED);
        }
    }
}

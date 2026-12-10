package [(${servBsPackName})].ace.rule;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;

import nc.impl.pubapp.pattern.data.vo.VOQuery;
import nc.impl.pubapp.pattern.database.DataAccessUtils;
import nc.impl.pubapp.pattern.pub.LockOperator;
import nc.impl.pubapp.pattern.rule.IRule;
import nc.vo.bd.meta.BatchOperateVO;
import nc.vo.pubapp.pattern.data.IRowSet;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;
import [(${headVoClassFullName})];

public class DataUniqueCheckRule implements IRule<BatchOperateVO>{

  @Override
  public void process(BatchOperateVO[] vos) {
    if (vos == null || vos.length == 0) {
      return;
    }
    Object[] oadd = vos[0].addObjs;
    Object[] oupd = vos[0].updObjs;
    // 如果没有新增和修改的数据，则不需要校验
    [(${headVoClassName})][] vosadd = null;
    if (oadd != null && oadd.length > 0) {
      vosadd = this.convertArrayType(oadd);
      this.checkDBUnique(vosadd);
      // return;
    }
    [(${headVoClassName})][] vosupd = null;
    if (oupd != null && oupd.length > 0) {
      vosupd = this.convertArrayType(oupd);
      this.checkDBUnique(vosupd);
      // return;
    }
  }
  
  public void checkDBUnique([(${headVoClassName})][] bills) {
    if (bills == null || bills.length == 0) {
      return;
    }
    for (int j = 0; j < bills.length; j++) {
      [(${headVoClassName})] vo = bills[j];
      // String[][] voCheckedColumnsArray = vo.checkedColumnsArray;
      [(${headVoClassName})][] dbvo =
          new VOQuery<[(${headVoClassName})]>([(${headVoClassName})].class).query(new String[] {
            vo.primaryKey
          });
      this.doLock(dbvo);
      IRowSet rowSet = new DataAccessUtils().query(this.getCheckSql(dbvo[0]));
      if (rowSet.size() > 1) {
        ExceptionUtils.wrappBusinessException("保存失败，当前所新增或修改的信息在该集团已经存在编码或名称相同的记录。");
      }
    }
  }



  private [(${headVoClassName})][] convertArrayType(Object[] vos) {
    [(${headVoClassName})][] smartVOs =
        ([(${headVoClassName})][]) Array.newInstance([(${headVoClassName})].class, vos.length);
    System.arraycopy(vos, 0, smartVOs, 0, vos.length);
    return smartVOs;
  }

  private void doLock([(${headVoClassName})][] bills) {
    List<String> lockobj = new ArrayList<String>();
    for (int i = 0; i < bills.length; i++) {
      lockobj.add("#code_name#");
    }
    LockOperator lock = new LockOperator();
    lock.lock(lockobj.toArray(new String[lockobj.size()]),
        "当前单据记录有其他用户在操作，请稍候刷新后再操作");
  }

  /**
   * 拼接唯一性校验的sql
   *
   * @param bill
   * @return
   */
  private String getCheckSql([(${headVoClassName})] vo) {
    StringBuffer sql = new StringBuffer();
    sql.append("select code,name ");
    sql.append("  from ");
    sql.append(vo.tableName);

    sql.append(" where dr=0 ");
    sql.append(" and ");
    sql.append(" (code ='");
    sql.append(vo.code);
    sql.append("' ");
    sql.append(" or ");
    sql.append(" name='");
    sql.append(vo.name);
    sql.append("' ");
    sql.append(");");
    //sql.append(" group by code ");
    //sql.append(" having count(1) > 1;");
    return sql.toString();
  }

}

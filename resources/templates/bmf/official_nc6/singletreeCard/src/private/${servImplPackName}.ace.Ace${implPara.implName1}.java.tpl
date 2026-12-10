package [(${servImplPackName})].ace;

import [(${headVoClassFullName})];
import nc.impl.pubapp.pattern.data.vo.VODelete;
import nc.impl.pubapp.pattern.data.vo.VOInsert;
import nc.impl.pubapp.pattern.data.vo.VOQuery;
import nc.impl.pubapp.pattern.data.vo.VOUpdate;
import nc.impl.pubapp.pattern.rule.processer.AroundProcesser;
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;

public abstract class Ace[(${implPara.implName1})] implements [(${implPara.itflist1})] {

[# th:if="${implPara.impl1hasDelMethod}"]
  @Override
  public void [(${implPara.impl1DelMethodName})]([(${headVoClassName})] vo) throws BusinessException {
    try {
			      AroundProcesser<[(${headVoClassName})]> processer = new AroundProcesser<[(${headVoClassName})]>(null);

			      // 添加BP规则
			      processer.before(new [(${headVoClassName})][] { vo });

			      VODelete<[(${headVoClassName})]> voDel = new VODelete<[(${headVoClassName})]>();
			      voDel.delete(new [(${headVoClassName})][] { vo });
			
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
  }
[/]

[# th:if="${implPara.impl1hasAddMethod}"]
  @Override
  public [(${headVoClassName})] [(${implPara.impl1AddMethodName})]([(${headVoClassName})] vo) throws BusinessException {
    try {
      AroundProcesser<[(${headVoClassName})]> processer = new AroundProcesser<[(${headVoClassName})]>(null);

			      // 添加BP规则
			      processer.before(new [(${headVoClassName})][] { vo });

			      VOInsert<[(${headVoClassName})]> ins = new VOInsert<[(${headVoClassName})]>();
			      [(${headVoClassName})][] superVOs = ins.insert(new [(${headVoClassName})][] { vo });
			      return superVOs[0];
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
    return null;
  }
[/]
  
[# th:if="${implPara.impl1hasUpdateMethod}"]
  @Override
  public [(${headVoClassName})] [(${implPara.impl1UpMethodName})]([(${headVoClassName})] vo) throws BusinessException {
    try {
    	 AroundProcesser<[(${headVoClassName})]> processer = new AroundProcesser<[(${headVoClassName})]>(null);

			     // 取得数据库中的vo
			     [(${headVoClassName})][] originVOs = this.getTreeCardVOs(new [(${headVoClassName})][] { vo });

			     processer.before(new [(${headVoClassName})][] { vo });

			     VOUpdate<[(${headVoClassName})]> upd = new VOUpdate<[(${headVoClassName})]>();
			     [(${headVoClassName})][] superVOs = upd.update(new [(${headVoClassName})][] { vo },originVOs);
			     return superVOs[0];
    }
    catch (Exception e) {
      ExceptionUtils.marsh(e);
    }
    return null;
  }
  
  private [(${headVoClassName})][] getTreeCardVOs([(${headVoClassName})][] vos) {
		    String[] ids = this.getIDS(vos);
		    VOQuery<[(${headVoClassName})]> query = new VOQuery<[(${headVoClassName})]>([(${headVoClassName})].class);
		    return query.query(ids);
	  }

	  private String[] getIDS([(${headVoClassName})][] vos) {
		    int size = vos.length;
		    String[] ids = new String[size];
		    for (int i = 0; i < size; i++) {
			       ids[i] = vos[i].primaryKey;
		    }
		    return ids;
	  }
[/]

[# th:if="${implPara.impl1hasQueryMethod}"]
  @Override
  public [(${headVoClassName})][] [(${implPara.impl1QueryMethodName})](String whereSql)
      throws BusinessException {
    VOQuery<[(${headVoClassName})]> qurey = new VOQuery<[(${headVoClassName})]>([(${headVoClassName})].class);
		    return qurey.query(whereSql, null);
  }
[/]
 
}

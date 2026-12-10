package nc.impl.pub.ace;

import [(${headVoClassFullName})];
import nc.impl.pubapp.pattern.data.vo.VODelete;
import nc.impl.pubapp.pattern.data.vo.VOInsert;
import nc.impl.pubapp.pattern.data.vo.VOQuery;
import nc.impl.pubapp.pattern.data.vo.VOUpdate;
import nc.impl.pubapp.pattern.rule.processer.AroundProcesser;
import nc.vo.pub.BusinessException;
import nc.vo.pubapp.pattern.exception.ExceptionUtils;

public abstract class Ace[(${entityName})]PubServiceImpl {

  //增加方法
			  public [(${headVoClassName})] inserttreeinfo	([(${headVoClassName})]			 vo) throws BusinessException {
			    try {
			      // 添加BP规则
			      AroundProcesser<[(${headVoClassName})]> processer =			new AroundProcesser<[(${headVoClassName})]>(null);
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
  //删除方法
			  public void deletetreeinfo			([(${headVoClassName})] vo) throws BusinessException {
			    try {
			      // 添加BP规则
			      AroundProcesser<[(${headVoClassName})]> processer =new AroundProcesser<[(${headVoClassName})]>(null);
			      processer.before(new [(${headVoClassName})][] { vo });
			      VODelete<[(${headVoClassName})]> voDel = new VODelete<[(${headVoClassName})]>();
      			voDel.delete(new [(${headVoClassName})][] { vo });
			    }
			    catch (Exception e) {
			      ExceptionUtils.marsh(e);
			    }
			
			  }
			  //修改方法
			  public [(${headVoClassName})] 			updatetreeinfo	([(${headVoClassName})] vo) throws BusinessException {
			    try {
			      // 添加BP规则
			      AroundProcesser<[(${headVoClassName})]> processer = new AroundProcesser<[(${headVoClassName})]>(null);
		      	[(${headVoClassName})][] originVOs = this.getTreeCardVOs(new [(${headVoClassName})][] { vo });
			      processer.before(new [(${headVoClassName})][] { vo });
			      VOUpdate<[(${headVoClassName})]> upd = new VOUpdate<[(${headVoClassName})]>();
      [(${headVoClassName})][] superVOs = upd.update(new [(${headVoClassName})][] { vo },originVOs);
 			     return superVOs[0];
			    } catch (Exception e) {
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
				  
				  //查询方法
				  public [(${headVoClassName})][] querytreeinfo(String whereSql)
			      throws BusinessException {
			    VOQuery<[(${headVoClassName})]> query = new VOQuery<[(${headVoClassName})]>([(${headVoClassName})].class);
					    return query.query(whereSql, null);
				  }
}
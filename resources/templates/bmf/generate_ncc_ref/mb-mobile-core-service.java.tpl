/*[- 官方 mobile/common/java/priv/[(${coreServiceImpl})].ftl：[(${coreServiceImpl})] extends ServiceSupport 骨架。 -]*/
import java.util.Map;

import nc.bs.dao.BaseDAO;
import nc.vo.pub.BusinessException;
import nc.codeplatform.framework.service.ServiceSupport;

/** 移动端核心服务实现，对应官方 core_IService 的 serviceProvider。 */
public final class [(${coreServiceImpl})] extends ServiceSupport implements [(${coreServiceInterface})] {
    private final BaseDAO dao = new BaseDAO();

    public [(${coreServiceImpl})]() {
        super([(${entityId})]);
    }

    @Override
    public Object initDefault() throws BusinessException {
        return new [(${voClass})]();
    }

    @Override
    public Object[] listByCondition(String condition) throws BusinessException {
        return dao.retrieveByClause([(${voClass})].class, condition == null ? "" : condition);
    }

    @Override
    public Object findByPk(String pk) throws BusinessException {
        return dao.retrieveByPK([(${voClass})].class, pk);
    }

    @Override
    public void save(Object[] vos) throws BusinessException {
        if (vos == null) {
            return;
        }
        for (Object vo : vos) {
            if (vo instanceof nc.vo.pub.SuperVO) {
                nc.vo.pub.SuperVO row = (nc.vo.pub.SuperVO) vo;
                if (row.getPrimaryKey() == null || row.getPrimaryKey().isEmpty()) {
                    dao.insertVO(row);
                } else {
                    dao.updateVO(row);
                }
            }
        }
    }

    @Override
    public void delete(Map<String, String> tsMap) throws BusinessException {
        if (tsMap == null) {
            return;
        }
        for (String pk : tsMap.keySet()) {
            dao.deleteByPK([(${voClass})].class, pk);
        }
    }

    @Override
    public Object executeFlow(String actionName, Map<String, String> tsMap, Object assign) throws BusinessException {
        // 官方 pluAppr：提交/收回由单据动作脚本 PFlowBillAction 接管；此处保留扩展入口。
        return tsMap;
    }
}

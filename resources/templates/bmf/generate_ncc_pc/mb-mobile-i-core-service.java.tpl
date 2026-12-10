/*[- 官方 mobile/common/java/pub/[(${coreServiceInterface})].ftl：服务接口骨架。 -]*/
import java.util.Map;

import nc.vo.pub.BusinessException;

/** 移动端核心服务接口，对应官方 core_IService。 */
public interface [(${coreServiceInterface})] {
    Object initDefault() throws BusinessException;

    Object[] listByCondition(String condition) throws BusinessException;

    Object findByPk(String pk) throws BusinessException;

    void save(Object[] vos) throws BusinessException;

    void delete(Map<String, String> tsMap) throws BusinessException;

    Object executeFlow(String actionName, Map<String, String> tsMap, Object assign) throws BusinessException;
}

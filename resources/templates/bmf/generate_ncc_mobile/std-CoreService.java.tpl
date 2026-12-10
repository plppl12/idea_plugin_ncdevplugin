/*[- 官方 java/priv/[(${coreServiceImpl})].ftl 的核心服务实现骨架。 -]*/package [(${implPackage})];

import java.util.Map;
import nc.codeplatform.framework.service.ServiceSupport;
import nc.vo.pub.BusinessException;
import [(${headClass})];

/**
 * 标准核心服务实现。
 * 继承官方 ServiceSupport 并实现 [(${coreServiceInterface})]，保留构造方式（绑定主实体 ID）与关键方法签名。
 * 方法体为可编译的安全骨架，具体持久化与业务规则在开发时补充。
 */
public class [(${coreServiceImpl})] extends ServiceSupport implements [(${coreServiceInterface})] {

    public [(${coreServiceImpl})]() {
        super("[(${entityId})]");
    }

    @Override
    public [(${headSimple})][] listByPk(String... pks) throws BusinessException {
        return new [(${headSimple})][0];
    }

    @Override
    public [(${headSimple})] findByPk(String pk) throws BusinessException {
        return null;
    }

    @Override
    public String[] listPkByCond(String condition) throws BusinessException {
        return new String[0];
    }

    @Override
    public [(${headSimple})] preAdd(Map<String, Object> userJson) throws BusinessException {
        return null;
    }

    @Override
    public [(${headSimple})] preEdit(String pk) throws BusinessException {
        return null;
    }

    @Override
    public [(${headSimple})] copy(String pk) throws BusinessException {
        return null;
    }

    @Override
    public [(${headSimple})][] save([(${headSimple})] vo) throws BusinessException {
        return new [(${headSimple})][] { vo };
    }

    @Override
    public [(${headSimple})][] delete(Map<String, String> tsMap) throws BusinessException {
        return new [(${headSimple})][0];
    }
}

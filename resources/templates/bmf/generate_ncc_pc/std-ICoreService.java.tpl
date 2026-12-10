/*[- 官方 java/pub/[(${coreServiceInterface})].ftl 的核心服务接口骨架。 -]*/package [(${packageName})];

import java.util.Map;
import nc.vo.pub.BusinessException;
import [(${headClass})];

/**
 * 标准核心服务接口。
 * 对齐官方 codefactory/common 的 [(${coreServiceInterface})] 契约，保留查询、增删改与复制等关键方法；
 * 由低代码工厂生成，业务项目可在此接口上继续扩展。
 */
public interface [(${coreServiceInterface})] {

    /** 按主键查询主实体 VO 数组。 */
    [(${headSimple})][] listByPk(String... pks) throws BusinessException;

    /** 按主键查询单个主实体 VO。 */
    [(${headSimple})] findByPk(String pk) throws BusinessException;

    /** 按条件字符串查询主键数组。 */
    String[] listPkByCond(String condition) throws BusinessException;

    /** 新增前置处理。 */
    [(${headSimple})] preAdd(Map<String, Object> userJson) throws BusinessException;

    /** 编辑前置处理。 */
    [(${headSimple})] preEdit(String pk) throws BusinessException;

    /** 复制单据。 */
    [(${headSimple})] copy(String pk) throws BusinessException;

    /** 保存单据。 */
    [(${headSimple})][] save([(${headSimple})] vo) throws BusinessException;

    /** 按时间戳映射删除单据。 */
    [(${headSimple})][] delete(Map<String, String> tsMap) throws BusinessException;
}

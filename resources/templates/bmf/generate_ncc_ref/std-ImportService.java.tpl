/*[- 官方 java/priv/[(${importServiceClass})].ftl 的 Excel 导入处理骨架。 -]*/package [(${implPackage})];

import nc.vo.pub.BusinessException;
import nccloud.bs.excel.IXChangeContext;
import nccloud.bs.excel.plugin.AbstractImportProceeWithContext;

/**
 * Excel 导入处理类。
 * 继承官方 AbstractImportProceeWithContext，保留带上下文的导入处理入口，
 * 具体 VO 转换与保存逻辑在生成工程中补全。
 */
public class [(${importServiceClass})] extends AbstractImportProceeWithContext {

    @Override
    protected void processBillWithContext(Object vo, IXChangeContext context) throws BusinessException {
        // 示例：将 vo 转换为业务 VO 后调用 [(${coreServiceInterface})].save(...)
    }
}

/*[- 官方 java/priv/[(${exportServiceClass})].ftl 的 Excel 导出处理骨架。 -]*/package [(${packageName})];

import java.util.List;
import nc.vo.pub.BusinessException;
import nccloud.bs.excel.process.AbstractExcelOutputProcessor;
import nccloud.itf.trade.excelimport.ExportDataInfo;
import nccloud.ui.trade.excelimport.InputItem;
import nccloud.vo.excel.scheme.BillDefination;
import [(${headClass})];

/**
 * Excel 导出处理类。
 * 继承官方 AbstractExcelOutputProcessor，保留按主键取数与导出值转换入口；
 * 具体查询可在此调用 [(${coreServiceInterface})].listByPk(pks)。
 */
public class [(${exportServiceClass})] extends AbstractExcelOutputProcessor {

    @Override
    public Object[] getObjectValueByPks(String[] pks) throws BusinessException {
        // 示例：return NCLocator.getInstance().lookup([(${coreServiceInterface})].class).listByPk(pks);
        return new [(${headSimple})][0];
    }

    @Override
    protected ExportDataInfo getValue(Object[] vos, List<InputItem> exportItems, BillDefination billdefination)
            throws BusinessException {
        // 可在此调用 convertDataFromEditorData(...) 完成导出数据转换
        return null;
    }
}

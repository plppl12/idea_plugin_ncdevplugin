/*[- 官方 java/priv/[(${translatorServiceClass})].ftl 的导入导出翻译类骨架。 -]*/package [(${implPackage})];

import nc.ui.bd.ref.AbstractRefModel;
import nc.vo.pfxx.exception.PfxxException;
import nccloud.bs.excel.ITranslateContext;
import nccloud.bs.excel.bdtranslate.AbstractRefTranslator;

/**
 * 导入导出自定义翻译类。
 * 继承官方 AbstractRefTranslator，保留外部值到 NC 值的翻译入口与参照模型处理钩子。
 */
public class [(${translatorServiceClass})] extends AbstractRefTranslator {

    @Override
    public String translateExToNC(String srcValue, String metaDataID, ITranslateContext translateContext)
            throws PfxxException {
        return srcValue;
    }

    @Override
    protected void processRefModel(AbstractRefModel refmodel, ITranslateContext translateContext) {
        // 可在此扩展参照模型的翻译规则
    }
}

/*[- 官方 TreeGridRefTreeAction.ftl：树表参照左树查询 Action。-]*/package [(${packageName})];

import nccloud.framework.web.processor.refgrid.RefQueryInfo;
import nccloud.framework.web.ui.meta.TreeRefMeta;
import nccloud.web.refer.DefaultTreeRefAction;

/**
 * [(${refName})]-树表参照-查询左树action
 *
 * @since [(${date})]
 */
public final class [(${actionTree})] extends DefaultTreeRefAction {

    public [(${actionTree})]() {
        super();
    }

    @Override
    public TreeRefMeta getRefMeta(RefQueryInfo refQueryInfo) {
        TreeRefMeta refMeta = new TreeRefMeta();

        // 参照主键字段
        refMeta.setPkField("[(${pkColumn})]");
        // 参照编码字段
        refMeta.setCodeField("[(${codeColumn})]");
        // 参照名称字段
        refMeta.setNameField("[(${nameColumn})]");
        // 参照 pid（上级）字段
        refMeta.setPidField("[(${pidColumn})]");

        refMeta.setTableName(getTableName());
        refMeta.setMutilLangNameRef(true);
        return refMeta;
    }

    private String getTableName() {
        return "[(${table})]";
    }
}

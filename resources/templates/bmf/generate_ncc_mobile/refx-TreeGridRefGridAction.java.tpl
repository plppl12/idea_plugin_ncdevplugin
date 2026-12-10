/*[- 官方 TreeGridRefGridAction.ftl：树表参照右表查询 Action。-]*/package [(${packageName})];

import nccloud.framework.web.processor.refgrid.RefQueryInfo;
import nccloud.framework.web.processor.reftree.TreeRefQueryInfo;
import nccloud.framework.web.ui.meta.RefMeta;
import nccloud.web.refer.DefaultGridRefAction;

/**
 * [(${refName})]-树表参照-查询右表action
 *
 * @since [(${date})]
 */
public final class [(${actionGrid})] extends DefaultGridRefAction {

    public [(${actionGrid})]() {
        super();
    }

    @Override
    public RefMeta getRefMeta(RefQueryInfo refQueryInfo) {
        RefMeta refMeta = new RefMeta();

        // 参照主键字段
        refMeta.setPkField("[(${pkColumn})]");
        // 参照编码字段
        refMeta.setCodeField("[(${codeColumn})]");
        // 参照名称字段
        refMeta.setNameField("[(${nameColumn})]");
        // 参照额外字段，extraFields 未设置时参照默认显示“编码”和“名称”两列
        refMeta.setExtraFields(new String[] {"[(${codeColumn})]", "[(${nameColumn})]"[# th:each="column : ${extraColumns}"], "[(${column})]"[/]});

        refMeta.setTableName(getTableName());
        refMeta.setMutilLangNameRef(true);
        return refMeta;
    }

    @Override
    public String getExtraSql(RefQueryInfo refQueryInfo, RefMeta refMeta) {
        if (refQueryInfo instanceof TreeRefQueryInfo) {
            String pid = ((TreeRefQueryInfo) refQueryInfo).getPid();
            if (pid != null && !"".equals(pid.trim())) {
                return " and [(${leftTreeColumn})] = '" + pid + "' ";
            }
        }
        return super.getExtraSql(refQueryInfo, refMeta);
    }

    private String getTableName() {
        return "[(${table})]";
    }
}

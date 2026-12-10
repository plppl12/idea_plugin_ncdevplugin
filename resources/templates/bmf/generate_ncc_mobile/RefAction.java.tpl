/*[- NCC 参照查询 Action。树类型参照额外声明父节点字段。
-]*/import nccloud.framework.web.processor.refgrid.RefQueryInfo;
import nccloud.framework.web.ui.meta.[(${metaClass})];
import nccloud.web.refer.Default[(${actionClass})];

public final class [(${actionClass})] extends Default[(${actionClass})] {
    @Override
    public [(${metaClass})] getRefMeta(RefQueryInfo query) {
        [(${metaClass})] meta = new [(${metaClass})]();
        meta.setTableName("[(${table})]");
        meta.setPkField("[(${primaryKey})]");
        meta.setCodeField("[(${codeColumn})]");
        meta.setNameField("[(${nameColumn})]");
[# th:if="${tree}"]        meta.setPidField("[(${parentColumn})]");
[/]        return meta;
    }
}

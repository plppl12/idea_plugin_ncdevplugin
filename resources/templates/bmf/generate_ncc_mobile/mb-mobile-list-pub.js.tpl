/*[- 官方 mobile/ui/list/btnClick/pub.ftl：查询列表、填充列表、审批流操作。
-]*/import { pageModel, ajax, toast, promptBox } from 'nc-lightapp-mobile';
import { EMPTY_FN, FIELDS, URLS, AREA } from '../../public/constant';

function listTableData({ callback = EMPTY_FN } = {}) {
    let queryInfo = pageModel.get(AREA.SEARCH_AREA).getQueryInfo();
    let pageInfo = pageModel.pageScope.pageInfo;
    let param = {
        appcode: pageModel.pageScope.appcode,
        pageCode: pageModel.pageScope.pagecode,
        formId: AREA.LIST_TABLE,
        queryTreeFormatVO: { ...queryInfo, pageCode: pageModel.pageScope.pagecode },
        pageInfo
    };
    if (!param.queryTreeFormatVO.oid) {
        return;
    }
    ajax({
        url: URLS.listUrl,
        data: param,
        success: res => {
            let { data: { data } = {} } = res;
            callback(data);
        }
    });
}

function fillListData({ data, callback = EMPTY_FN } = {}) {
    let tableData = data && data[AREA.LIST_TABLE] ? data[AREA.LIST_TABLE] : { rows: [] };
    pageModel.get(AREA.LIST_TABLE).setData(tableData);
    callback();
}

[# th:if="${flow}"]/** 提交/收回等审批流操作（官方 pluAppr）。 */
function onFlow(param = {}) {
    let { actionName, assign, callback, record } = param;
    let tsMap = { [record[FIELDS.PRIMARYKEY].value]: record.ts.value };
    let pks = Object.keys(tsMap);
    if (!pks || !pks.length) {
        toast({ content: '请先选择操作的记录', type: 'success' });
        return false;
    }
    ajax({
        loading: true,
        data: { tsMap, actionName, userJson: { assign } },
        url: URLS.auditUrl,
        success: res => {
            let assignData = (res.data ? pks.map(pk => res.data[pk] || []) : [])
                .filter(d => d && (d.workflow == "approveflow" || d.workflow == "workflow"));
            if (assignData.length > 0) {
                promptBox({
                    title: '提示',
                    content: '移动端提交单据不支持指派，请前往PC端提交单据',
                    beSureBtnName: '确定', cancelBtnName: '取消', beSureBtnClick: () => { }
                });
                return;
            }
            callback && callback();
        }
    });
}
[/]export { listTableData, fillListData[# th:if="${flow}"], onFlow[/] };

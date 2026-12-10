/*[- 官方 mobile/ui/card/btnClick/pub.ftl：卡片区域、加载、填充、状态切换与流程操作。
-]*/import { ajax, toast, pageModel, promptBox } from 'nc-lightapp-mobile';
import { EMPTY_FN, FIELDS, URLS, EDITMODE_BROWSE, EDITMODE_EDIT, AREA } from '../../public/constant';

function updateCardStatus({ areaInfo, editmode, callback = EMPTY_FN } = {}) {
    pageModel.get(areaInfo.formId).setStatus(editmode);
    areaInfo.tableId.forEach(id => {
        pageModel.get(id).setStatus(editmode == EDITMODE_BROWSE ? EDITMODE_BROWSE : EDITMODE_EDIT);
    });
    callback();
}

[# th:if="${flow}"]/** 提交/收回等流程操作（官方 pluAppr）。 */
function onFlow(param = {}) {
    let { actionName, assign, callback, data } = param;
    let tsMap = { [data[FIELDS.PRIMARYKEY].value]: data.ts.value };
    let pks = Object.keys(tsMap);
    if (!pks || !pks.length) {
        toast({ type: 'success', content: '请先选择操作的记录' });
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
                    title: '提示', content: '移动端提交单据不支持指派，请前往PC端提交单据',
                    beSureBtnName: '确定', cancelBtnName: '取消', beSureBtnClick: () => { }
                });
                return;
            }
            callback && callback();
        }
    });
}
[/]function getCardAreaCode() {
    return {
        tableId: [[# th:each="area : ${bodyAreasList}"][(${area})][/]],
        formId: AREA.FORM_AREA
    };
}

function loadCardData({ billId, areaInfo, callback = EMPTY_FN } = {}) {
    ajax({
        url: URLS.loadUrl,
        data: { pageCode: pageModel.pageScope.pagecode, pk: billId, ...areaInfo },
        success: res => {
            let { data: { data } = {} } = res;
            callback({ data });
        }
    });
}

function fillCardData({ data, callback = EMPTY_FN } = {}) {
    let area = getCardAreaCode();
    pageModel.get(area.formId).setData(data && data.head && data.head[area.formId] || {});
    area.tableId.forEach(id => {
        if (data && data.bodys && data.bodys[id]) {
            pageModel.get(id).setData(data.bodys[id]);
        } else {
            pageModel.get(id).clearData();
        }
    });
    setTimeout(callback);
}

function clearCardData({ callback = EMPTY_FN } = {}) {
    let area = getCardAreaCode();
    pageModel.get(area.formId).clearData();
    area.tableId.forEach(id => pageModel.get(id).clearData());
    setTimeout(callback);
}

function getCardData() {
    let area = getCardAreaCode();
    return pageModel.createExtCardData(pageModel.pageScope.pagecode, area.formId, area.tableId);
}

[# th:if="${codeRule}"]/** 编码规则：后编码时禁止编辑编码字段。 */
function handleCodeRule({ billCodeContext } = {}) {
    if (!billCodeContext) return;
    let isEditable = billCodeContext.isPrecode && billCodeContext.isEditable;
    pageModel.get(AREA.FORM_AREA).setFormItemsDisabled({ [FIELDS.CODE]: !isEditable });
}
[/]export {
    [# th:if="${flow}"]onFlow,[/]
    getCardAreaCode, loadCardData, fillCardData, clearCardData, updateCardStatus, getCardData
    [# th:if="${codeRule}"], handleCodeRule[/]
};

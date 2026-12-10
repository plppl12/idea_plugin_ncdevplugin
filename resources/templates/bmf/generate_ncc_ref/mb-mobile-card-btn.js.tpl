/*[- 官方 mobile/ui/card/btnclick/*.ftl + flowextra：按 fragment 生成卡片按钮事件文件。 -]*/
[# th:if="${fragment == 'add'}"]import { ajax, toast, pageModel } from 'nc-lightapp-mobile';
import { FIELDS, EDITMODE_ADD, EMPTY_FN, URLS, AREA } from '../../public/constant';
import { getCardAreaCode, clearCardData, getCardData, fillCardData } from './pub'

export function onAdd() {
    let { context } = pageModel.pageScope;
    pageModel.pageScope.editmode = EDITMODE_ADD;
    pageModel.setPageStatus('add');
    clearCardData();
    let billCard = getCardData();
    let areaInfo = getCardAreaCode();
    add({
        pageModel, billCard, areaInfo,
        callback: ({ data }) => {
            data && fillCardData({ data });
            if (context && context.pk_org) {
                pageModel.get(areaInfo.formId).setItemsValue({
                    [FIELDS.PK_ORG]: { display: context.org_Name, value: context.pk_org }
                });
            }
        }
    });
}

function add({ billCard, areaInfo, callback = EMPTY_FN } = {}) {
    ajax({
        url: URLS.addUrl,
        data: { pageCode: pageModel.pageScope.pagecode, billCard, ...areaInfo },
        success: res => {
            let { data: { data } = {} } = res;
            callback({ data });
        }
    });
}
[/][# th:if="${fragment == 'save'}"]import { actions, ajax, toast, pageModel } from 'nc-lightapp-mobile';
import { FIELDS, EDITMODE_BROWSE, EMPTY_FN, URLS, AREA } from '../../public/constant';
import { getCardAreaCode, clearCardData, getCardData, fillCardData } from './pub';

export function onSave() {
    let areaInfo = getCardAreaCode();
    if (!pageModel.get(areaInfo.formId).isCheckNow()) return;
    for (let tableId of (areaInfo.tableId || [])) {
        if (!pageModel.get(tableId).validate()) return;
    }
    let saveData = getCardData();
    let tableTypeObj = { [areaInfo.formId]: "form" };
    areaInfo.tableId.forEach(area => { tableTypeObj[area] = 'editTable'; });
    actions.formula.validateToSave(saveData, () => {
        save({
            pageModel, areaInfo, cardData: saveData,
            callback: ({ data }) => {
                pageModel.pageScope.editmode = EDITMODE_BROWSE;
                pageModel.setPageStatus('browse');
                data ? fillCardData({ data }) : clearCardData();
                toast({ type: 'success', content: '保存成功' });
            }
        });
    }, tableTypeObj, 'extcard');
}

function save({ cardData, areaInfo, callback = EMPTY_FN } = {}) {
    ajax({
        url: URLS.saveUrl,
        data: { billCard: cardData, pageCode: pageModel.pageScope.pagecode, ...areaInfo },
        success: res => {
            let { data: { data } = {} } = res;
            callback({ data });
        }
    });
}
[/][# th:if="${fragment == 'back'}"]import { pageTo } from 'nc-lightapp-mobile';
import { LIST_PAGECODE } from '../../public/constant';

export function onBack() {
    pageTo.pushTo(LIST_PAGECODE);
}
[/][# th:if="${fragment == 'cancel'}"]import { promptBox, pageTo, pageModel } from 'nc-lightapp-mobile';
import { FIELDS, EDITMODE_BROWSE, AREA } from '../../public/constant';
import { getCardAreaCode, loadCardData, fillCardData, clearCardData } from './pub';
import { onBack } from './backClick';

export function onCancel() {
    let handleCancel = () => {
        if (pageModel.getPageStatus() == "add") {
            onBack();
            return;
        }
        pageModel.pageScope.editmode = EDITMODE_BROWSE;
        pageModel.setPageStatus(EDITMODE_BROWSE);
        let areaInfo = getCardAreaCode();
        let data = pageModel.get(AREA.FORM_AREA).getData().rows[0].values;
        let billId = data[FIELDS.PRIMARYKEY].value;
        loadCardData({
            billId, areaInfo,
            callback: ({ data }) => data ? fillCardData({ data }) : clearCardData()
        });
    };
    promptBox({
        color: 'warning', title: '取消', content: '是否确认要取消？',
        beSureBtnName: '确定', cancelBtnName: '取消', beSureBtnClick: handleCancel
    });
}
[/][# th:if="${fragment == 'edit'}"]import { ajax, pageModel } from 'nc-lightapp-mobile';
import { FIELDS, EDITMODE_EDIT, URLS, AREA } from '../../public/constant';
import { getCardAreaCode, fillCardData } from './pub';

export function onEdit() {
    let areaInfo = getCardAreaCode();
    let data = pageModel.get(AREA.FORM_AREA).getData().rows[0].values;
    let billId = data[FIELDS.PRIMARYKEY].value;
    ajax({
        url: URLS.loadUrl,
        data: { pageCode: pageModel.pageScope.pagecode, pk: billId, ...areaInfo },
        success: res => {
            let { data: { data } = {} } = res;
            data && fillCardData({ data });
            pageModel.pageScope.editmode = EDITMODE_EDIT;
            pageModel.setPageStatus(EDITMODE_EDIT);
        }
    });
}
[/][# th:if="${fragment == 'delete'}"]import { ajax, toast, promptBox, pageModel } from 'nc-lightapp-mobile';
import { FIELDS, URLS, AREA } from '../../public/constant';

export function onDelete() {
    let handleDelete = () => {
        let data = pageModel.get(AREA.FORM_AREA).getData().rows[0].values;
        let tsMap = { [data[FIELDS.PRIMARYKEY].value]: data.ts.value };
        ajax({
            url: URLS.deleteUrl, data: { tsMap },
            success: () => {
                toast({ type: 'success', content: '删除成功' });
                pageModel.get(AREA.FORM_AREA).clearData();
            }
        });
    };
    promptBox({
        title: '删除', content: '是否确定要删除？',
        beSureBtnName: '确定', cancelBtnName: '取消', beSureBtnClick: handleDelete
    });
}
[/][# th:if="${fragment == 'head'}"]import { ACTIONS } from '../../public/constant';
import { onAdd } from './addClick';
import { onSave } from './saveClick';
import { onDelete } from './deleteClick';
[# th:if="${flow}"]import onCommit from './commitClick';
import onUnCommit from './unCommitClick';
[/]/** 卡片标题/底部按钮分发，与官方 headBtnClick 保持一致。 */
export default function onBtnClickHead(btnCode) {
    switch (btnCode) {
        case ACTIONS.ADD: onAdd(); break;
        case ACTIONS.SAVE: onSave(); break;
        case ACTIONS.DELETE: onDelete(); break;
        [# th:if="${flow}"]case ACTIONS.COMMIT: onCommit(); break;
        case ACTIONS.UNCOMMIT: onUnCommit(); break;
        [/]default: break;
    }
}
[/][# th:if="${fragment == 'refresh'}"]import { getCardAreaCode, loadCardData, fillCardData, clearCardData } from './pub';
import { toast, pageModel } from 'nc-lightapp-mobile';
import { FIELDS } from '../../public/constant';

export function onRefresh() {
    let areaInfo = getCardAreaCode();
    let data = pageModel.get(areaInfo.formId).getData().rows[0].values;
    let billId = data && data[FIELDS.PRIMARYKEY] ? data[FIELDS.PRIMARYKEY].value : null;
    if (!billId) return;
    loadCardData({
        billId, areaInfo,
        callback: res => {
            res ? fillCardData({ data: res }) : clearCardData();
            toast({ type: 'success', content: '刷新成功' });
        }
    });
}
[/][# th:if="${fragment == 'row'}"]import { ACTIONS } from '../../public/constant';
import { pageModel } from 'nc-lightapp-mobile';

/** 子表行按钮分发（官方 rowBtnClick）。 */
export function onBtnClickFormlist(btnCode, params = {}) {
    switch (btnCode) {
        case ACTIONS.DELLINE:
            if (params.moduleId) {
                pageModel.get(params.moduleId).deleteRows([params.index]);
            }
            break;
        default: break;
    }
}
[/][# th:if="${fragment == 'commit' || fragment == 'uncommit'}"]import { onFlow, getCardData } from './pub';
import { toast, pageModel } from 'nc-lightapp-mobile';
import { FLOW_ACTION } from '../../public/constant';

/** [# th:if="${fragment == 'commit'}"]提交[/][# th:if="${fragment == 'uncommit'}"]收回[/]按钮。 */
export default function on[(${fragment == 'commit' ? 'Commit' : 'UnCommit'})]() {
    let data = getCardData().head;
    let values = data && data[pageModel.pageScope.pagecode]
        ? data[pageModel.pageScope.pagecode].rows[0].values : {};
    onFlow({
        data: values,
        actionName: FLOW_ACTION.[(${fragment == 'commit' ? 'SAVE' : 'UNSAVE'})],
        callback: () => toast({ type: 'success', content: '[(${fragment == 'commit' ? '提交成功' : '收回成功'})]' })
    });
}
[/][# th:if="${fragment == 'approveDetail'}"]import { pageTo, pageModel } from 'nc-lightapp-mobile';
import { FIELDS } from '../../public/constant';

/** pluAppr：审批详情。 */
export default function onApproveDetailClick() {
    let data = pageModel.get(pageModel.pageScope.pagecode).getData();
    pageTo.pushTo('approveDetail', { pk: data && data.rows && data.rows[0] ? data.rows[0].values[FIELDS.PRIMARYKEY].value : '' });
}
[/][# th:if="${fragment == 'attachment'}"]import { pageModel } from 'nc-lightapp-mobile';
import { FIELDS } from '../../public/constant';

/** pluAttach：附件入口。 */
export default function onAttachmentClick() {
    let data = pageModel.get(pageModel.pageScope.pagecode).getData();
    let pk = data && data.rows && data.rows[0] ? data.rows[0].values[FIELDS.PRIMARYKEY].value : '';
    pageModel.get('attachment').setData({ billId: pk });
}
[/][# th:if="${fragment == 'billTrack'}"]import { pageModel } from 'nc-lightapp-mobile';

/** pluAppr：单据轨迹。 */
export default function onBillTrackClick() {
    pageModel.get('billTrack').setAttribute('visible', true);
}
[/][# th:if="${fragment == 'pagination'}"]import { pageModel } from 'nc-lightapp-mobile';

/** pluAppr：卡片翻页。 */
export default function onCardPaginationClick(direction) {
    let info = pageModel.pageScope.pageInfo || { pageIndex: 0 };
    info.pageIndex += direction;
}
[/][# th:if="${fragment == 'table'}"]import { pageTo } from 'nc-lightapp-mobile';
import { LIST_PAGECODE } from '../../public/constant';

/** pluAppr/附件：返回列表。 */
export default function onTableClick() {
    pageTo.pushTo(LIST_PAGECODE);
}
[/]
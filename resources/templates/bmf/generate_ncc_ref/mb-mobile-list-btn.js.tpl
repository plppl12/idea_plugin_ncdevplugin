/*[- 官方 mobile/ui/list/btnclick/*.ftl：按 fragment 生成 10 个列表按钮事件文件。 -]*/
[# th:if="${fragment == 'add'}"]import { pageTo } from 'nc-lightapp-mobile';
import { CARD_PAGECODE } from '../../public/constant';

/** 新增按钮：跳转卡片新增态。 */
export default function onAdd() {
    pageTo.pushTo(CARD_PAGECODE, { status: "add" });
}
[/][# th:if="${fragment == 'edit'}"]import { pageTo } from 'nc-lightapp-mobile';
import { CARD_PAGECODE, FIELDS } from '../../public/constant';

/** 修改按钮：携带主键跳转卡片编辑态。 */
export default function onEdit(record = {}) {
    let billId = record[FIELDS.PRIMARYKEY].value;
    pageTo.pushTo(CARD_PAGECODE, { id: billId, status: 'edit' });
}
[/][# th:if="${fragment == 'delete'}"]import { FIELDS, URLS, AREA, EMPTY_FN } from '../../public/constant';
import { toast, ajax, promptBox, pageModel } from 'nc-lightapp-mobile';

export default function onDelete(param = {}) {
    let handleDelete = () => {
        let { values: record, rowid } = param;
        let tsMap = { [record[FIELDS.PRIMARYKEY].value]: record.ts.value };
        deleteFunc({
            tsMap,
            callback: () => {
                pageModel.get(AREA.LIST_TABLE).deleteRows(rowid);
                toast({ type: 'success', content: '删除成功' });
            }
        });
    };
    promptBox({
        title: '删除', content: '是否确定要删除？',
        beSureBtnName: '确定', cancelBtnName: '取消', beSureBtnClick: handleDelete
    });
}

function deleteFunc({ tsMap, callback = EMPTY_FN } = {}) {
    ajax({ url: URLS.deleteUrl, data: { tsMap }, success: () => callback() });
}
[/][# th:if="${fragment == 'head'}"]import { ACTIONS } from '../../public/constant';
import onAdd from './addClick';

/** 列表肩部按钮分发。 */
export default function onBtnClickHead(btnCode) {
    switch (btnCode) {
        case ACTIONS.ADD: onAdd(); break;
        default: break;
    }
}
[/][# th:if="${fragment == 'refresh'}"]import { listTableData, fillListData } from './pub';
import { toast } from 'nc-lightapp-mobile';

export default function onRefresh() {
    listTableData({
        callback: data => fillListData({
            data, callback: () => toast({ type: 'success', content: '刷新成功' })
        })
    });
}
[/][# th:if="${fragment == 'search'}"]import { listTableData, fillListData } from './pub';
import { AREA } from '../../public/constant';
import { toast, pageModel } from 'nc-lightapp-mobile';

function onSearchClick() {
    pageModel.pageScope.pageInfo.pageIndex = 0;
    listTableData({
        callback: data => fillListData({
            data, callback: () => {
                let rowCount = data && data[AREA.LIST_TABLE] ? data[AREA.LIST_TABLE].allpks.length : 0;
                toast({ type: rowCount > 0 ? 'success' : 'info',
                    content: rowCount > 0 ? '查询成功 共 ' + rowCount + ' 条' : '未查询出符合条件的数据' });
            }
        })
    });
}

export default onSearchClick;
[/][# th:if="${fragment == 'table'}"]import { pageTo, pageModel } from 'nc-lightapp-mobile';
import { listTableData, fillListData } from './pub';
import { FIELDS, EDITMODE_BROWSE, CARD_PAGECODE } from '../../public/constant';

export function onRowClickTable({ record }) {
    let billId = record[FIELDS.PRIMARYKEY].value;
    pageTo.pushTo(CARD_PAGECODE, { id: billId, status: EDITMODE_BROWSE });
}

/** 上滑翻页。 */
export function pageInfoChange() {
    let info = pageModel.pageScope.pageInfo;
    if (info && info.pageIndex < info.totalPage) {
        info.pageIndex += 1;
        listTableData({ callback: data => fillListData({ data }) });
    }
}
[/][# th:if="${fragment == 'row'}"]import onEdit from './editClick';
import onDelete from './deleteClick';
[# th:if="${flow}"]import onCommit from './commitClick';
import onUnCommit from './unCommitClick';
[/]import { ACTIONS } from '../../public/constant';

/** 列表行按钮分发。 */
export default function onRowBtnClick(btnCode, params) {
    let record = params.values;
    switch (btnCode) {
        case ACTIONS.EDIT: onEdit(record); break;
        case ACTIONS.DELETE: onDelete(params); break;
        [# th:if="${flow}"]case ACTIONS.COMMIT: onCommit(params); break;
        case ACTIONS.UNCOMMIT: onUnCommit(params); break;
        [/]default: break;
    }
}
[/][# th:if="${fragment == 'commit' || fragment == 'uncommit'}"]import { onFlow, listTableData, fillListData } from './pub';
import { toast } from 'nc-lightapp-mobile';
import { FLOW_ACTION } from '../../public/constant';

/** [# th:if="${fragment == 'commit'}"]提交[/][# th:if="${fragment == 'uncommit'}"]收回[/]按钮。 */
export default function on[(${fragment == 'commit' ? 'Commit' : 'UnCommit'})](param = {}) {
    onFlow({
        record: param.values,
        actionName: FLOW_ACTION.[(${fragment == 'commit' ? 'SAVE' : 'UNSAVE'})],
        callback: () => listTableData({
            callback: data => fillListData({
                data, callback: () => toast({ type: 'success', content: '[(${fragment == 'commit' ? '提交成功' : '收回成功'})]' })
            })
        })
    });
}
[/]
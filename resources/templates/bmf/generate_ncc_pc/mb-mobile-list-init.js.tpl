/*[- 官方 mobile/ui/list/init/index.ftl：模板元数据和按钮显示配置、首次加载查询。
-]*/import { AREA, FIELDS, ACTIONS[# th:if="${flow}"], BILLTYPE[/] } from '../../public/constant';
import { pageModel } from 'nc-lightapp-mobile';
import { listTableData, fillListData } from '../btnClick/pub';

function modifyMeta() {
    let meta = pageModel.meta.getMeta();

    (meta[AREA.SEARCH_AREA] && meta[AREA.SEARCH_AREA].items || []).forEach(item => {
        [# th:if="${hasOrg}"]if (item.attrcode == FIELDS.PK_ORG) {
            item.queryCondition = () => ({});
        }
        [/][# th:if="${flow}"]if (item.attrcode == FIELDS.TRANSTYPEPK) {
            item.queryCondition = () => ({ parentbilltype: BILLTYPE });
        }
        [/]    });

    (meta[AREA.LIST_TABLE] && meta[AREA.LIST_TABLE].items || []).forEach(item => {
        if (item.attrcode && item.attrcode.startsWith('saga')) {
            item.visible = false;
            item.disabled = true;
        }
    });

    // 平台规范：加 TS 字段才能拿到列表页面 TS 字段值
    let items = (meta[AREA.LIST_TABLE] && meta[AREA.LIST_TABLE].items) || [];
    if (!items.some(item => item.attrcode == 'ts')) {
        items.push({ attrcode: "ts", datatype: "34", disabled: true,
            itemtype: "datetimepicker", label: "ts", visible: false });
    }
    pageModel.meta.setMeta(meta);

    let buttons = pageModel.buttons.getButtons();
    (buttons || []).forEach(btn => {
        if (btn.key == ACTIONS.EDIT || btn.key == ACTIONS.DELETE) {
            btn.visible = btn.visible + "@-1"; // 修改/删除仅自由态可见
        }
    });
    pageModel.buttons.setButtons(buttons);
}

function pageReady() {
    let { context = {} } = pageModel.pageScope;
    let { paramMap = {} } = context;
    [# th:if="${hasOrg}"]pageModel.get(AREA.SEARCH_AREA).setData([{
        field: FIELDS.PK_ORG, display: context.org_Name, value: context.pk_org
    }]);
    [/][# th:if="${flow}"]if (paramMap.pk_transtype) {
        pageModel.get(AREA.SEARCH_AREA).setData([{
            field: FIELDS.TRANSTYPEPK, display: paramMap.transtype_name, value: paramMap.pk_transtype
        }]);
    }
    [/]    pageModel.pageScope.pageInfo.pageIndex = 0;
    listTableData({ callback: data => fillListData({ data }) });
}

export { modifyMeta, pageReady };

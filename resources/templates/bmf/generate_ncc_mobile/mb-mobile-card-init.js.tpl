/*[- 官方 mobile/ui/card/init/index.ftl：卡片元数据和页面加载后的数据装载。
-]*/import { onAdd } from '../btnClick/addClick';
import { AREA, FIELDS, SHOWMODE_CARD, ACTIONS[# th:if="${flow}"], BILLTYPE[/] } from '../../public/constant';
import { getCardAreaCode, clearCardData, loadCardData, fillCardData } from '../btnClick/pub';
import { pageModel, pageTo } from 'nc-lightapp-mobile';
import { onBack } from '../btnClick/backClick';
import { onCancel } from '../btnClick/cancelClick';

function modifyMeta() {
    let meta = pageModel.meta.getMeta();
    (meta[AREA.FORM_AREA] && meta[AREA.FORM_AREA].items || []).forEach(item => {
        [# th:if="${hasOrg}"]if (item.attrcode == FIELDS.PK_ORG) {
            item.queryCondition = () => ({});
        }
        [/][# th:if="${flow}"]if (item.attrcode == FIELDS.TRANSTYPEPK) {
            item.queryCondition = () => ({ parentbilltype: BILLTYPE });
        }
        [/]if (item.attrcode && item.attrcode.startsWith('saga')) {
            item.visible = false;
            item.disabled = true;
        }
    });

    let items = (meta[AREA.FORM_AREA] && meta[AREA.FORM_AREA].items) || [];
    if (!items.some(item => item.attrcode == 'ts')) {
        items.push({ attrcode: "ts", datatype: "34", disabled: true,
            itemtype: "datetimepicker", label: "ts", visible: false });
    }
    pageModel.meta.setMeta(meta);

    let buttons = pageModel.buttons.getButtons();
    (buttons || []).forEach(btn => {
        if (btn.key == ACTIONS.EDIT || btn.key == ACTIONS.DELETE) {
            btn.visible = btn.visible + "@-1";
        }
    });
    pageModel.buttons.setButtons(buttons);
}

function pageReady() {
    let pageState = pageTo.getHashParam("status");
    if (pageState == "add" || pageState == "edit") {
        pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackTitle', '取消');
        pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackBeforeEve', () => {
            onCancel(); return true;
        });
    } else {
        pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackTitle', "");
        pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackBeforeEve', () => {
            onBack(); return true;
        });
    }
    if (pageState == "add") {
        onAdd();
        return;
    }
    pageModel.pageScope.showmode = SHOWMODE_CARD;
    pageModel.pageScope.editmode = pageState;
    let area = getCardAreaCode();
    let linkId = pageTo.getHashParam("id");
    loadCardData({
        billId: linkId,
        areaInfo: area,
        callback: ({ data }) => data ? fillCardData({ data }) : clearCardData()
    });
}

export { modifyMeta, pageReady };

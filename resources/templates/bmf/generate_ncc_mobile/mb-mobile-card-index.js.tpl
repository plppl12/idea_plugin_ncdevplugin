/*[- 官方 mobile/ui/card/index.ftl：卡片页入口、表单/子表/底部按钮事件注册。
-]*/import { modifyMeta, pageReady } from './init';
import { onBack } from './btnClick/backClick';
import { onCancel } from './btnClick/cancelClick';
import onBtnClickHead from './btnClick/headBtnClick';
import onBeforeEditForm from './beforeEvent/formBeforeEvent';
import onBeforeEditFormlist from './beforeEvent/subTableBeforeEvent';
import onAfterEditForm from './afterEvent/formAfterEvent';
import onAfterEditFormlist from './afterEvent/subTableAfterEvent';
import { onBtnClickFormlist } from './btnClick/rowBtnClick';
import { AREA, SHOWMODE_CARD } from '../public/constant';
import { pageModel } from 'nc-lightapp-mobile';

/** 卡片页面入口：对应官方 pageInit(config)。 */
export default function pageInit(config = {}) {
    pageModel.pageScope = {
        context: pageModel.getContext(),
        showmode: SHOWMODE_CARD,
        pagecode: pageModel.pageCode || config.pageCode || [(${cardPageCode})],
        appcode: pageModel.appCode || config.appCode || [(${appCode})]
    };

    modifyMeta();

    pageModel.component.setAttribute({
        [AREA.NAVBAR_CARD]: { rightButtonClick: onBtnClickHead },
        [AREA.FORM_AREA]: {
            onBeforeEvent: onBeforeEditForm,
            onAfterEvent: onAfterEditForm
        },
        [# th:if="${hasBodies}"]// 子表区域：官方按 ui.formlist 动态注册
        [# th:each="area : ${bodyAreasList}"][(${area})]: {
            onAfterEvent: onAfterEditFormlist,
            onBeforeEvent: onBeforeEditFormlist,
            onRowButtonClick: onBtnClickFormlist
        },
        [/][/]
        [AREA.BOTTOM_BUTTON]: { onSelect: onBtnClickHead }
        [# th:if="${flow || attachments}"],
        // pluAppr / pluAttach 追加的操作入口
        'approveDetail': { onSelect: () => pageModel.get(AREA.FORM_AREA) },
        'attachment': { onSelect: () => pageModel.get(AREA.FORM_AREA) }
        [/]
    });

    pageModel.on('pageStatusEvent', (preStatus, nextStatus) => {
        if (nextStatus == 'browse') {
            pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackTitle', "");
            pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackBeforeEve', () => {
                onBack(); return true;
            });
        } else {
            pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackTitle', '取消');
            pageModel.get(AREA.NAVBAR_CARD).setAttribute('goBackBeforeEve', () => {
                onCancel(); return true;
            });
        }
    });

    pageModel.didMount = pageReady;
}

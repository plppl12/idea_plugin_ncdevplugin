/*[- 官方 mobile/ui/list/index.ftl：列表页入口、组件事件注册。
-]*/import { modifyMeta, pageReady } from './init';
import onHeadBtnClick from './btnClick/headBtnClick';
import onRefresh from './btnClick/refreshClick';
import onSearchClick from './btnClick/searchClick';
import onRowBtnClick from './btnClick/rowBtnClick';
import { onRowClickTable, pageInfoChange } from './btnClick/tableBtnClick';
import { AREA, FIELDS, EMPTY_FN } from '../public/constant';
import { pageModel } from 'nc-lightapp-mobile';

/** 列表页面入口：对应官方 pageInit(config)，低代码运行时在页面渲染前调用。 */
export default function pageInit(config = {}) {
    pageModel.pageScope = {
        pagecode: pageModel.pageCode || [(${listPageCode})],
        appcode: pageModel.appCode || [(${appCode})],
        context: pageModel.getContext(),
        pageInfo: { pageIndex: 0, pageSize: 100 }
    };

    modifyMeta();

    pageModel.component.setAttribute({
        [AREA.NAVBAR_LIST]: { rightButtonClick: onHeadBtnClick },
        [AREA.SEARCH_AREA]: {
            onFiltrateChange: onSearchClick,
            onMoreItemAfter: ({ moduleId, attrCode, oldValue, newValue, rawValue, itemInfo }) => { }
        },
        [AREA.LIST_TABLE]: {
            onEndReached: pageInfoChange,
            onRefresh: onRefresh,
            clickListRowCallback: onRowClickTable,
            onRowButtonClick: onRowBtnClick,
            statusField: FIELDS.APPROVESTATUS
        }
    });

    pageModel.didMount = pageReady;
}

import { modifyMeta, pageReady } from './init';
import onHeadBtnClick from './btnClick/headBtnClick';
import onRefresh from './btnClick/refreshClick';
import onSearchClick from './btnClick/searchClick';
import onRowBtnClick from './btnClick/rowBtnClick';
import { onRowClickTable, pageInfoChange } from './btnClick/tableBtnClick';
import { AREA, FIELDS, EMPTY_FN } from '../public/constant';
import { pageModel } from 'nc-lightapp-mobile';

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

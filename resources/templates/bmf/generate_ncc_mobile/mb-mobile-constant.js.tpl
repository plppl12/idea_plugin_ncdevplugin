/*[- 官方 mobile/ui/public/constant.ftl 骨架：URLS / ACTIONS / FIELDS / AREA 常量。
-]*/const EMPTY_FN = function () { };

const URLS = {
    listUrl: [(${urlMobileListAction})],
    addUrl: [(${urlMobileAddAction})],
    editUrl: [(${urlMobileEditAction})],
    saveUrl: [(${urlMobileSaveAction})],
    loadUrl: [(${urlMobileLoadAction})],
    deleteUrl: [(${urlMobileDeleteAction})]
    [# th:if="${flow}"], auditUrl: [(${urlPFAction})] // pluAppr 审批流操作（提交/收回）
    [/]
};

const ACTIONS = {
    ADD: 'Add', DELETE: 'Delete', EDIT: 'Edit', REFRESH: 'Refresh', QUERY: 'Query',
    CANCEL: 'Cancel', SAVE: 'Save'[# th:if="${flow}"], COMMIT: 'Commit', UNCOMMIT: 'UnCommit'[/],
    DELLINE: 'DelLine'
};

const FIELDS = {
    PRIMARYKEY: [(${primaryKey})]
    [# th:if="${codeRule}"], CODE: [(${codeField})][/]
    [# th:if="${hasOrg}"], PK_ORG: [(${orgField})][/]
    [# th:if="${flow}"],
    APPROVESTATUS: 'approvestatus',
    BILLTYPE: 'billtype'
    [/]
};

const EDITMODE_ADD = 'add';
const EDITMODE_EDIT = 'edit';
const EDITMODE_BROWSE = 'browse';

const SHOWMODE_LIST = 'list';
const SHOWMODE_CARD = 'card';

const LIST_PAGECODE = [(${listPageCode})];
const CARD_PAGECODE = [(${cardPageCode})];

const AREA = {
    NAVBAR_LIST: 'title',
    NAVBAR_CARD: 'title',
    BOTTOM_BUTTON: 'common',
    SEARCH_AREA: [(${searchArea})],
    LIST_TABLE: [(${tableArea})],
    LIST_TABLE_INNER: [(${tableInnerArea})],
    FORM_AREA: [(${formArea})]
};

[# th:if="${flow}"]// 交易类型（官方 pluAppr 常量）
const BILLTYPE = [(${billType})];
const FLOW_ACTION = { SAVE: 'SAVE', UNSAVE: 'UNSAVE' };
[/]export {
    URLS, ACTIONS, FIELDS, AREA,
    EDITMODE_ADD, EDITMODE_EDIT, EDITMODE_BROWSE,
    SHOWMODE_LIST, SHOWMODE_CARD, LIST_PAGECODE, CARD_PAGECODE, EMPTY_FN
    [# th:if="${flow}"], BILLTYPE, FLOW_ACTION[/]
};

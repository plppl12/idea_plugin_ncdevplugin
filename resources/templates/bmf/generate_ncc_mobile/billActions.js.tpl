/*[- 桌面或移动端共用的单据动作调用，平台模块由生成器提供。
-]*/import { ajax } from '[(${platformModule})]';

const baseUrl = [(${baseUrl})];

// billCard is the result of createExtCardData, with the current form and child areas.
export function saveBill({ pageCode, formId, tableId, billCard }, success, error) {
    ajax({ url: baseUrl + 'SaveBillAction.do', data: { pageCode, formId, tableId, billCard }, success, error });
}

// Use the pk and ts returned by the latest save or query.
function runSavedAction(action, { pk, ts, assign }, success, error) {
    ajax({
        url: baseUrl + action,
        data: { tsMap: { [pk]: ts }, userJson: { assign } },
        success,
        error
    });
}

export function submitBill(input, success, error) {
    runSavedAction('SubmitBillAction.do', input, success, error);
}

export function withdrawBill(input, success, error) {
    runSavedAction('WithdrawBillAction.do', input, success, error);
}

export function approveBill(input, success, error) {
    runSavedAction('ApproveBillAction.do', input, success, error);
}

export function unapproveBill(input, success, error) {
    runSavedAction('UnapproveBillAction.do', input, success, error);
}

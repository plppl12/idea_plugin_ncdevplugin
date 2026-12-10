/*[- 官方 mobile/ui/card/{beforeevent,afterevent}/*.ftl 与 flowextra 的事件装配入口。 -]*/
[# th:if="${fragment == 'formBefore'}"]/** 表单编辑前事件。 */
export default function onBeforeEditForm({ oldValue, moduleId, attrCode }) {
    return true;
}
[/][# th:if="${fragment == 'subBefore'}"]/** 卡片子表编辑前事件。 */
export default function onBeforeEditFormlist({ index, item, key, moduleId, record, value }) {
    return true;
}
[/][# th:if="${fragment == 'formAfter'}"]import { FIELDS } from '../../public/constant';
import { pageModel } from 'nc-lightapp-mobile';

/** 表单编辑后事件。 */
export default function onAfterEditForm({ moduleId, attrCode, newValue }) {
    [# th:if="${flow}"]if (attrCode == FIELDS.TRANSTYPEPK) {
        let transtypecode = newValue && newValue.values && newValue.values.pk_billtypecode || {};
        pageModel.get(moduleId).setItemsValue({ [FIELDS.TRANSTYPE]: transtypecode });
    }
    [/]}
[/][# th:if="${fragment == 'subAfter'}"]/** 卡片子表编辑后事件。 */
export default function onAfterEditFormlist({ moduleId, key, value, changedrows, record, index }) {

}
[/][# th:if="${fragment == 'beforeIndex'}"]import onBeforeEditForm from './formBeforeEvent';
import onBeforeEditFormlist from './subTableBeforeEvent';

/** flowextra：统一导出编辑前事件。 */
export { onBeforeEditForm, onBeforeEditFormlist };
[/][# th:if="${fragment == 'afterIndex'}"]import onAfterEditForm from './formAfterEvent';
import onAfterEditFormlist from './subTableAfterEvent';

/** flowextra：统一导出编辑后事件。 */
export { onAfterEditForm, onAfterEditFormlist };
[/]
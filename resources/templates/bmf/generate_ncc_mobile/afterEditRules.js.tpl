/*[- 前端编辑后规则扩展点，重复发布时保留业务自定义规则。
-]*/// Configure keys as "area.field". Only configured rules run.
export const serverFields = { head: [], body: [], list: [] };
export const localRules = { head: {}, body: {}, list: {} };

export function clearReference(table, area, index, field) {
    table.setValByKeyAndIndex(area, index, field, { value: null, display: null });
}

export function setFieldDisabled(form, area, field, disabled) {
    form.setFormItemsDisabled(area, { [field]: disabled });
}

export function writeTotal(form, area, field, value) {
    form.setFormItemsValue(area, { [field]: { value } });
}

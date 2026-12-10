/*[- 桌面单据编辑后事件适配层，使用表头、首个表体区域及 Action 地址。
-]*/import { ajax, toast } from 'nc-lightapp-front';
import { localRules, serverFields } from './afterEditRules';

const pageCode = [(${pageCode})];
const headArea = [(${headArea})];
const firstBody = [(${firstBody})];
const url = [(${actionUrl})];
const revision = new WeakMap();

export function invalidateAfterEdit(props) {
    const page = props.form || props.editTable;
    if (page) {
        revision.set(page, (revision.get(page) || 0) + 1);
    }
}

export function headAfterEvent(props, area, key, value, oldValue) {
    dispatch('head', props, area, key, value, { oldValue }, () =>
        props.createHeadAfterEventData(pageCode, headArea, firstBody, area, key, value));
}

export function bodyAfterEvent(props, area, key, value, changedRows, index, record) {
    dispatch('body', props, area, key, value, { changedRows, index, record }, () =>
        props.createBodyAfterEventData(pageCode, headArea, area, area, key, changedRows));
}

export function listAfterEvent(props, area, key, value, changedRows, index, record) {
    dispatch('list', props, area, key, value, { changedRows, index, record }, () => ({
        grid: props.editTable.getAllData(area)
    }));
}

function dispatch(kind, props, area, key, value, context, makeData) {
    const page = props.form || props.editTable;
    if (!page) {
        return;
    }
    invalidateAfterEdit(props);
    const token = revision.get(page);
    const rule = localRules[kind][area + '.' + key];
    if (rule) {
        rule({ props, area, key, value, ...context });
    }
    if (!serverFields[kind].includes(area + '.' + key)) {
        return;
    }
    const action = kind[0].toUpperCase() + kind.slice(1) + 'AfterEditAction';
    ajax({
        url: url + action + '.do',
        data: { ...makeData(), pageCode, area, key, value, ...context },
        success: ({ data }) => {
            if (revision.get(page) === token && data) {
                applyChanges(kind, props, data);
            }
        },
        error: error => {
            if (revision.get(page) === token) {
                toast({ color: 'danger', content: error.message || '编辑后事件处理失败' });
            }
        }
    });
}

function applyChanges(kind, props, data) {
    if (data.head && props.form) {
        Object.entries(data.head).forEach(([area, { rows }]) => {
            if (rows && rows[0] && rows[0].values) {
                props.form.setFormItemsValue(area, rows[0].values);
            }
        });
    }
    Object.entries(data.body || data.bodys || {}).forEach(([area, { rows = [] }]) => {
        const table = kind === 'list' ? props.editTable : props.cardTable;
        const current = table.getAllRows(area) || [];
        const indexes = new Map(current.map((row, index) => [(row.data || row).rowid, index]));
        rows.forEach(row => {
            if (row.rowid == null || !indexes.has(row.rowid)) {
                return;
            }
            Object.entries(row.values || {}).forEach(([field, value]) => {
                if (typeof table.setValByKeyAndRowId === 'function') {
                    table.setValByKeyAndRowId(area, row.rowid, field, value);
                } else {
                    table.setValByKeyAndIndex(area, indexes.get(row.rowid), field, value);
                }
            });
        });
    });
}

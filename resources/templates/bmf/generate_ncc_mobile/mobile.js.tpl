/*[- 移动端单据页面，将编辑后处理接入 pageModel 的事件。
-]*/import { ajax, pageModel, toast } from 'nc-lightapp-mobile';
import { localRules, serverFields } from './afterEditRules';

const headArea = [(${headArea})];
const bodyAreas = [(${bodyAreas})];
const url = [(${actionUrl})];
let revision = 0;

export function headAfterEvent(event) {
    dispatch('head', event, event.attrCode, event.newValue, 'HeadAfterEditAction');
}

export function bodyAfterEvent(event) {
    dispatch('body', event, event.key, event.value, 'BodyAfterEditAction');
}

function dispatch(kind, event, key, value, action) {
    const token = ++revision;
    const area = event.moduleId;
    const name = area + '.' + key;
    const rule = localRules[kind][name];
    if (rule) {
        rule({ pageModel, ...event });
    }
    if (!serverFields[kind].includes(name)) {
        return;
    }
    const pageCode = pageModel.pageCode || [(${pageCode})];
    ajax({
        url: url + action + '.do',
        data: {
            pageCode, area, key, value,
            oldValue: event.oldValue, index: event.index, record: event.record,
            changedRows: event.changedrows || event.changedRows,
            card: pageModel.createExtCardData(pageCode, headArea, bodyAreas)
        },
        success: ({ data }) => {
            if (token === revision && data) {
                applyChanges(pageCode, data.data || data);
            }
        },
        error: error => {
            if (token === revision) {
                toast({ color: 'danger', content: error.message || '编辑后事件处理失败' });
            }
        }
    });
}

function applyChanges(pageCode, changes) {
    const current = pageModel.createExtCardData(pageCode, headArea, bodyAreas);
    const form = current.head && current.head[headArea];
    const partial = changes.head && changes.head[headArea];
    if (form && form.rows && form.rows[0] && partial && partial.rows && partial.rows[0]) {
        pageModel.get(headArea).setItemsValue(partial.rows[0].values);
    }
    Object.entries(changes.body || {}).forEach(([area, { rows }]) => {
        const table = current.bodys && current.bodys[area];
        if (!table || !table.rows) {
            return;
        }
        const updates = new Map(rows.filter(row => row.rowid != null).map(row => [row.rowid, row.values]));
        const merged = table.rows.map(row => updates.has(row.rowid)
            ? { ...row, values: { ...row.values, ...updates.get(row.rowid) } }
            : row);
        pageModel.get(area).setData({ ...table, rows: merged });
    });
}

export default function pageInit() {
    revision++;
    const attributes = { [headArea]: { onAfterEvent: headAfterEvent } };
    bodyAreas.forEach(area => {
        attributes[area] = { onAfterEvent: bodyAfterEvent };
    });
    pageModel.component.setAttribute(attributes);
}

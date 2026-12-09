import React from 'react';
import ReactDOM from 'react-dom';
import { ajax, base, createPage, toast } from 'nc-lightapp-front';
import { headAfterEvent, bodyAfterEvent, listAfterEvent, invalidateAfterEdit } from './afterEdit';
/*[# th:if="${spreadsheet}"]*/
import { readWorkbook, downloadWorkbook } from './spreadsheet';
/*[/]*/
/*[# th:if="${approvalFlow}"]*/
import ApprovalTrans from 'uap/common/components/approvalTrans';
import ApproveDetail from 'uap/common/components/ApproveDetail';
/*[/]*/
/*[# th:if="${embeddedReports}"]*/
import { createEmbedGraphic } from 'embedGraphic';
/*[/]*/
/*[# th:if="${attachments}"]*/
import NCUploader from 'uap/common/components/NCUploader';
/*[/]*/
/*[# th:if="${printing}"]*/
import { output, print } from 'nc-lightapp-front';
/*[/]*/
/*[# th:if="${bill}"]*/
import { saveBill, submitBill, withdrawBill, approveBill, unapproveBill } from './billActions';
/*[/]*/

const { NCButton } = base;
const pagecode = [(${pageCode})];
const headArea = [(${headArea})];
const listArea = [(${listArea})];
const bodyAreas = [(${bodyAreas})];
const keyField = [(${keyField})];
const editableGrid = [(${editableGrid})];
const tree = [(${tree})];
const cardOnly = [(${cardOnly})];
const treeId = pagecode + '_tree';
const url = [(${actionUrl})];

function treeNodes(rows) {
    const nodes = new Map(rows.map(({ id, label }) => [
        id, { key: id, refpk: id, title: label == null ? id : String(label), children: [] }
    ]));
    const parents = new Map(rows.map(({ id, parentId }) => [id, parentId]));
    function rootFor(id, parentId) {
        const seen = new Set([id]);
        for (let key = parentId; nodes.has(key); key = parents.get(key)) {
            if (seen.has(key)) {
                return true;
            }
            seen.add(key);
        }
        return !nodes.has(parentId);
    }
    const roots = [];
    rows.forEach(({ id, parentId }) => {
        if (rootFor(id, parentId)) {
            roots.push(nodes.get(id));
        } else {
            nodes.get(parentId).children.push(nodes.get(id));
        }
    });
    return roots;
}

class Bill extends React.Component {
    state = { ready: false, card: cardOnly, editing: false, pk: null, ts: null, treePk: null, showAttachments: false };
    listRequest = 0;
    cardRequest = 0;
/*[# th:if="${listDetails}"]*/
    detailRequest = 0;
/*[/]*/

    componentDidMount() {
        this.props.createUIDom({ pagecode }, data => {
            if (data.template) {
/*[# th:if="${businessFlow}"]*/
                if (!editableGrid) {
                    this.configureBusinessTypeReference(data.template, headArea, () => {
                        const field = [(${transactionTypeField})];
                        return field && this.props.form.getFormItemsValue(headArea, field);
                    });
                }
/*[/]*/
                this.props.meta.setMeta(data.template);
            }
/*[# th:if="${registerButtons}"]*/
            this.setState({ allowedButtons: new Set((data.button || []).map(button => button.key || button.btncode)) });
/*[/]*/
            this.setState({ ready: true }, () => {
                if (tree) {
                    this.loadTree();
                }
                if (!cardOnly) {
                    this.loadList();
                }
            });
        });
    }

/*[# th:if="${businessFlow}"]*/
    configureBusinessTypeReference(template, area, transactionType) {
        const items = template[area] && template[area].items || [];
        const businessType = items.find(item => item.attrcode === [(${businessTypeField})]);
        if (businessType) {
            businessType.queryCondition = () => {
                const value = transactionType();
                return {
                    billtype: [(${billType})],
                    transtype: value && value.value || '',
                    GridRefActionExt: 'nccloud.web.codeplatform.framework.action.base.sqlbuilder.BusitypeSqlBuilder'
                };
            };
        }
    }

    beforeBusinessTypeEdit = (props, area, item, index, value, record) => {
        if (item.attrcode === [(${businessTypeField})]) {
            const template = props.meta.getMeta();
            const field = [(${transactionTypeField})];
            this.configureBusinessTypeReference(template, area, () => record && record.values && record.values[field]);
            props.meta.setMeta(template);
        }
        return true;
    };
/*[/]*/

    request = (action, data, success) => ajax({
        url: url + action + '.do',
        data: { pageCode: pagecode, ...data },
        success: response => success(response.data),
        error: error => toast({ color: 'danger', content: error.message || '处理失败' })
    });

    loadTree = () => {
        this.request('LoadPcTreeAction', {}, data => {
            this.props.syncTree.setSyncTreeData(treeId, treeNodes(data || []));
        });
    };

    loadList = () => {
        invalidateAfterEdit(this.props);
        const revision = ++this.listRequest;
/*[# th:if="${listDetails}"]*/
        this.detailRequest++;
        this.setState({ listDetails: null });
/*[/]*/
        this.request('ListPcBillAction', {
            tableId: [listArea], treeNodePk: this.state.treePk, pageInfo: { pageIndex: 0, pageSize: 100 }
        }, result => {
            if (revision !== this.listRequest) {
                return;
            }
            const data = result && result.data;
            const grid = data && (data[listArea] || (data.grid && data.grid[listArea]));
            if (editableGrid) {
                this.props.editTable.setTableData(listArea, grid || { rows: [] });
            } else {
                this.props.table.setAllTableData(listArea, grid || { rows: [] });
            }
        });
    };

    selectNode = pk => {
        if (this.state.editing) {
            return;
        }
        if (cardOnly) {
            this.loadCard(pk);
        } else {
            this.setState({ treePk: pk }, this.loadList);
        }
    };

    loadCard = pk => {
        if (this.state.editing || !pk) {
            return;
        }
        invalidateAfterEdit(this.props);
        const revision = ++this.cardRequest;
        this.request('LoadPcBillAction', { pk, formId: headArea, tableId: bodyAreas }, result => {
            if (revision === this.cardRequest && !this.state.editing && result && result.data) {
                this.setState({ card: true, pk }, () => this.fillCard(result.data));
            }
        });
    };

    fillCard = card => {
        if (!card || !card.head || !card.head[headArea]) {
            return;
        }
        const { form, cardTable } = this.props;
        form.setAllFormValue(card.head);
        bodyAreas.forEach(area => cardTable.setTableData(area, (card.bodys || card.body || {})[area] || { rows: [] }));
        const first = (card.head[headArea].rows || [])[0];
        this.setState({ pk: this.cell(first, keyField), ts: this.cell(first, 'ts') });
    };

    cell = (row, key) => {
        const record = row && (row.data || row);
        const values = record && (record.values || record.value || record);
        const cell = values && values[key];
        return cell && cell.value;
    };

/*[# th:if="${listDetails}"]*/
    loadListDetails = () => {
        const revision = ++this.detailRequest;
        const selected = this.props.table.getCheckedRows(listArea) || [];
        this.setState({ listDetails: null });
        if (selected.length !== 1) {
            return;
        }
        const pk = this.cell(selected[0], keyField);
        if (!pk) {
            return;
        }
        this.request('LoadPcBillAction', { pk, formId: headArea, tableId: bodyAreas }, result => {
            if (revision === this.detailRequest && !this.state.card && result && result.data) {
                this.setState({ listDetails: result.data.bodys || result.data.body || {} });
            }
        });
    };

    renderListDetails() {
        const { listDetails, activeDetail = bodyAreas[0] } = this.state;
        if (!listDetails) {
            return null;
        }
        const metadata = this.props.meta.getMeta();
        const area = metadata[activeDetail];
        const items = area && area.items ? area.items.filter(item => item.visible !== false && item.attrcode) : [];
        const rows = listDetails[activeDetail] ? listDetails[activeDetail].rows || [] : [];
        return <section aria-label="子表明细" style={{ overflowX: 'auto' }}>
            {bodyAreas.length > 1 && <select aria-label="子表" value={activeDetail}
                onChange={event => this.setState({ activeDetail: event.target.value })}>
                {bodyAreas.map(code => <option key={code} value={code}>
                    {(metadata[code] && metadata[code].name) || code}
                </option>)}
            </select>}
            {rows.length && items.length ? <table>
                <thead><tr>{items.map(item => <th key={item.attrcode}>{item.label}</th>)}</tr></thead>
                <tbody>{rows.map((row, index) => <tr key={row.rowid || index}>
                    {items.map(item => {
                        const cell = row.values && row.values[item.attrcode];
                        const value = cell && (cell.display == null ? cell.value : cell.display);
                        return <td key={item.attrcode}>{value == null ? '' : String(value)}</td>;
                    })}
                </tr>)}</tbody>
            </table> : <p>没有子表明细</p>}
        </section>;
    }
/*[/]*/

    setEdit = editing => {
        this.setState({ editing }, () => {
            const status = editing ? 'edit' : 'browse';
            this.props.form.setFormStatus(headArea, status);
            bodyAreas.forEach(area => this.props.cardTable.setStatus(area, status));
        });
    };

    showList = () => {
        this.cardRequest++;
        invalidateAfterEdit(this.props);
        this.setState({ card: false, editing: false, pk: null, ts: null, showAttachments: false }, this.loadList);
    };

/*[# th:if="${archiveStatus}"]*/
    changeArchiveStatus = enable => {
        const { card, pk, ts } = this.state;
        const { table, editTable } = this.props;
        const selected = card ? [] : (editableGrid ? editTable : table).getCheckedRows(listArea) || [];
        const row = selected.length === 1 ? selected[0].data || selected[0] : null;
        const archivePk = card ? pk : this.cell(row, keyField);
        const timestamp = card ? ts : this.cell(row, 'ts');
        if (!archivePk || !timestamp) {
            toast({ color: 'warning', content: '请选择一条已保存的档案' });
            return;
        }
        this.request(enable ? 'EnableArchiveAction' : 'DisableArchiveAction', { pk: archivePk, ts: timestamp }, () => {
            if (this.state.card && this.state.pk === archivePk) {
                this.loadCard(archivePk);
            } else if (!this.state.card && !this.state.editing) {
                this.loadList();
            }
            if (tree) {
                this.loadTree();
            }
        });
    };
/*[/]*/

/*[# th:if="${printing}"]*/
    printSelected = asFile => {
        const { pk, card } = this.state;
        const { table, editTable } = this.props;
        const rows = card ? [] : editableGrid ? editTable.getCheckedRows(listArea) : table.getCheckedRows(listArea);
        const oids = pk ? [pk] : (rows || []).map(row => this.cell(row.data || row, keyField)).filter(Boolean);
        if (!oids.length) {
            toast({ color: 'warning', content: '请选择要打印或输出的已保存记录' });
            return;
        }
        const endpoint = url + 'PrintBillAction.do';
        const data = { funcode: [(${appCode})], nodekey: [(${appCode})], oids };
        if (asFile) {
            output({ url: endpoint, data: { ...data, outputType: 'output' } });
        } else {
            print('pdf', endpoint, data);
        }
    };
/*[/]*/

/*[# th:if="${bill}"]*/
    add = () => {
        invalidateAfterEdit(this.props);
        if (editableGrid) {
            this.setState({ editing: true }, () => {
                this.props.editTable.setStatus(listArea, 'edit');
                this.props.editTable.addRow(listArea);
            });
            return;
        }
        this.cardRequest++;
        this.setState({ card: true, pk: null, ts: null }, () => {
            this.props.form.EmptyAllFormValue(headArea);
            bodyAreas.forEach(area => this.props.cardTable.setTableData(area, { rows: [] }));
            this.setEdit(true);
        });
    };

    save = () => {
        const formId = editableGrid ? null : headArea;
        const tableId = editableGrid ? [listArea] : bodyAreas;
        const billCard = this.props.createExtCardData(pagecode, formId, tableId);
        if (editableGrid) {
            const grid = (billCard.bodys || {})[listArea];
            const changed = grid && grid.rows.filter(row => [1, 2, '1', '2'].includes(row.status));
            if (!changed || changed.length !== 1) {
                toast({ color: 'warning', content: '每次保存一行新增或修改的数据' });
                return;
            }
            grid.rows = changed;
        }
        saveBill({ pageCode: pagecode, formId, tableId, billCard }, response => {
            if (editableGrid) {
                this.props.editTable.setStatus(listArea, 'browse');
                this.setState({ editing: false }, this.loadList);
            } else {
                this.fillCard(response.data && response.data.data);
                this.setEdit(false);
            }
            if (tree) {
                this.loadTree();
            }
        }, error => toast({ color: 'danger', content: error.message || '保存失败' }));
    };

    cancel = () => {
        invalidateAfterEdit(this.props);
        if (editableGrid) {
            this.props.editTable.setStatus(listArea, 'browse');
            this.setState({ editing: false }, this.loadList);
            return;
        }
        const pk = this.state.pk;
        this.setEdit(false);
        if (pk) {
            this.loadCard(pk);
        } else if (!cardOnly) {
            this.showList();
        } else {
            this.props.form.EmptyAllFormValue(headArea);
            bodyAreas.forEach(area => this.props.cardTable.setTableData(area, { rows: [] }));
        }
    };

    flow = (operation, input = { pk: this.state.pk, ts: this.state.ts }) => {
        operation(input, response => {
            const result = response.data;
            if (result && (result.workflow === 'approveflow' || result.workflow === 'workflow')) {
/*[# th:if="${approvalFlow}"]*/
                this.setState({ assignment: { operation, input, data: result } });
/*[/]*/
/*[# th:unless="${approvalFlow}"]*/
                toast({ color: 'warning', content: '本次流程需要指派，请启用审批流详情和指派' });
/*[/]*/
                return;
            }
            if (this.state.pk === input.pk) {
                this.loadCard(input.pk);
            }
        }, error => toast({ color: 'danger', content: error.message || '单据动作执行失败' }));
    };
/*[/]*/

/*[# th:if="${embeddedReports}"]*/
    renderWithReport(content) {
        const { props, state } = this;
        const area = state.card ? 'card_embed' : 'list_embed';
        const layout = typeof props.getCompPropFromLayout === 'function' && props.getCompPropFromLayout(area);
        if (state.editing || !layout || !layout.embedConfig || !layout.embedConfig.length) {
            return content;
        }
        return <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 3fr) minmax(260px, 2fr)', gap: 12 }}>
            <div>{content}</div>
            <aside aria-label="嵌入式分析">
                {createEmbedGraphic.call(this, { moduleId: area, billType: state.card ? 'card' : 'grid' })}
            </aside>
        </div>;
    }
/*[/]*/

/*[# th:if="${spreadsheet}"]*/
    importWorkbook = event => {
        const file = event.target.files[0];
        event.target.value = '';
        if (file) {
            readWorkbook(file, content => this.exchangeWorkbook('import', content),
                content => toast({ color: 'warning', content }));
        }
    };

    exchangeWorkbook = (operation, content) => {
        if (this.state.spreadsheetBusy) {
            return;
        }
        const { table, editTable } = this.props;
        const { pk, card } = this.state;
        const rows = operation === 'export' && !card ? (editableGrid ? editTable : table).getCheckedRows(listArea) || [] : [];
        const pks = card && pk ? [pk] : rows.map(row => this.cell(row, keyField)).filter(Boolean);
        if (operation === 'export' && !pks.length) {
            toast({ color: 'warning', content: '请选择已保存的记录' });
            return;
        }
        this.setState({ spreadsheetBusy: true });
        ajax({
            url: url + 'BillSpreadsheetAction.do',
            data: { operation, content, pks },
            success: ({ data }) => {
                this.setState({ spreadsheetBusy: false });
                if (operation === 'import') {
                    const errors = Object.entries(data.errors || {});
                    const message = '成功 ' + data.success + ' 条，失败 ' + errors.length + ' 条';
                    toast({ color: errors.length ? 'warning' : 'success', content: errors.length
                        ? message + '。' + errors.map(([key, cause]) => '单据序号 ' + key + '：' + cause).join('；') : message });
                    if (!this.state.card) {
                        this.loadList();
                    }
                    if (tree) {
                        this.loadTree();
                    }
                } else {
                    downloadWorkbook(data, pagecode + (operation === 'template' ? '_导入模板' : '_导出'));
                }
            },
            error: error => {
                this.setState({ spreadsheetBusy: false });
                toast({ color: 'danger', content: error.message || 'Excel 操作失败' });
            }
        });
    };
/*[/]*/

    renderToolbar() {
        const { card, editing, pk, ts } = this.state;
        const can = code => /*[# th:if="${registerButtons}"]*/this.state.allowedButtons.has(code)/*[/]*/
            /*[# th:unless="${registerButtons}"]*/true/*[/]*/;
        return <div style={{ display: 'flex', gap: 8, marginBottom: 12 }}>
            {!card && !editing && <NCButton onClick={this.loadList}>刷新</NCButton>}
            {card && !cardOnly && !editing && <NCButton onClick={this.showList}>返回列表</NCButton>}
            /*[# th:if="${attachments}"]*/
            {card && pk && !editing && can('Attachment') && <NCButton onClick={() => this.setState({ showAttachments: true })}>附件</NCButton>}
            /*[/]*/
            /*[# th:if="${printing}"]*/
            {!editing && can('Print') && <NCButton onClick={() => this.printSelected(false)}>打印</NCButton>}
            {!editing && can('Output') && <NCButton onClick={() => this.printSelected(true)}>输出</NCButton>}
            /*[/]*/
            /*[# th:if="${archiveStatus}"]*/
            {!editing && can('Enable') && <NCButton onClick={() => this.changeArchiveStatus(true)}>启用</NCButton>}
            {!editing && can('Disable') && <NCButton onClick={() => this.changeArchiveStatus(false)}>停用</NCButton>}
            /*[/]*/
            /*[# th:if="${spreadsheet}"]*/
            {!editing && can('Import') && <React.Fragment>
                <NCButton disabled={this.state.spreadsheetBusy} onClick={() => this.spreadsheetInput.click()}>Excel 导入</NCButton>
                <NCButton disabled={this.state.spreadsheetBusy} onClick={() => this.exchangeWorkbook('template')}>下载模板</NCButton>
            </React.Fragment>}
            {!editing && can('Export') && <NCButton disabled={this.state.spreadsheetBusy}
                onClick={() => this.exchangeWorkbook('export')}>Excel 导出</NCButton>}
            /*[/]*/
            /*[# th:if="${bill}"]*/
            {!editing && can('Add') && <NCButton onClick={this.add}>新增</NCButton>}
            {editableGrid && !editing && can('Edit') && <NCButton onClick={() => {
                this.props.editTable.setStatus(listArea, 'edit');
                this.setState({ editing: true });
            }}>修改</NCButton>}
            {card && !editing && pk && can('Edit') && <NCButton onClick={() => this.setEdit(true)}>修改</NCButton>}
            {editing && can('Save') && <NCButton onClick={this.save}>保存</NCButton>}
            {editing && <NCButton onClick={this.cancel}>取消</NCButton>}
            {card && !editing && pk && ts && <React.Fragment>
                {can('Commit') && <NCButton onClick={() => this.flow(submitBill)}>提交</NCButton>}
                {can('UnCommit') && <NCButton onClick={() => this.flow(withdrawBill)}>收回</NCButton>}
                {can('Approve') && <NCButton onClick={() => this.flow(approveBill)}>审核</NCButton>}
                {can('UnApprove') && <NCButton onClick={() => this.flow(unapproveBill)}>弃审</NCButton>}
                /*[# th:if="${approvalFlow}"]*/
                {can('ApproveDetail') && <NCButton onClick={() => this.setState({ approveDetail: true })}>审批详情</NCButton>}
                /*[/]*/
            </React.Fragment>}
            /*[/]*/
        </div>;
    }

    renderContent() {
        const { props } = this;
        if (editableGrid) {
            return props.editTable.createEditTable(listArea, {
                /*[# th:if="${archiveStatus or printing or spreadsheet}"]*/showCheck: true,/*[/]*/
                /*[# th:if="${businessFlow}"]*/onBeforeEvent: this.beforeBusinessTypeEdit,/*[/]*/
                onAfterEvent: listAfterEvent
            });
        }
        if (!this.state.card) {
/*[# th:if="${listDetails}"]*/
            return <React.Fragment>
                {props.table.createSimpleTable(listArea, {
                    showCheck: true,
                    selectedChange: this.loadListDetails,
                    onRowDoubleClick: record => this.loadCard(this.cell(record, keyField))
                })}
                {this.renderListDetails()}
            </React.Fragment>;
/*[/]*/
/*[# th:unless="${listDetails}"]*/
            return props.table.createSimpleTable(listArea, {
                /*[# th:if="${archiveStatus or printing or spreadsheet}"]*/showCheck: true,/*[/]*/
                onRowDoubleClick: (record) => this.loadCard(this.cell(record, keyField))
            });
/*[/]*/
        }
        return <div>
            {props.form.createForm(headArea, { onAfterEvent: headAfterEvent })}
            {bodyAreas.map(area => <div key={area}>
                {props.cardTable.createCardTable(area, { onAfterEvent: bodyAfterEvent })}
            </div>)}
        </div>;
    }

    render() {
        if (!this.state.ready) {
            return null;
        }
        const content = this.renderContent();
/*[# th:if="${approvalFlow}"]*/
        const { assignment, approveDetail, pk } = this.state;
/*[/]*/
        return <section style={{ padding: 12 }}>
            {this.renderToolbar()}
            /*[# th:if="${spreadsheet}"]*/
            <input type="file" accept=".xlsx" hidden ref={element => { this.spreadsheetInput = element; }}
                onChange={this.importWorkbook} />
            /*[/]*/
            {tree ? <div style={{ display: 'grid', gridTemplateColumns: 'minmax(180px, 24%) 1fr', gap: 12 }}>
                <aside>{this.props.syncTree.createSyncTree({ treeId, onSelectEve: this.selectNode })}</aside>
                <main>{/*[# th:if="${embeddedReports}"]*/this.renderWithReport(content)/*[/]*/
                    /*[# th:unless="${embeddedReports}"]*/content/*[/]*/}</main>
            </div> : /*[# th:if="${embeddedReports}"]*/this.renderWithReport(content)/*[/]*/
                /*[# th:unless="${embeddedReports}"]*/content/*[/]*/}
            /*[# th:if="${approvalFlow}"]*/
            {assignment && <ApprovalTrans title="指派" data={assignment.data} display={true}
                getResult={assign => this.setState({ assignment: null }, () =>
                    this.flow(assignment.operation, { ...assignment.input, assign }))}
                cancel={() => this.setState({ assignment: null })} />}
            {approveDetail && pk && <ApproveDetail show={true} billid={pk} billtype={[(${billType})]}
                close={() => this.setState({ approveDetail: false })} />}
            /*[/]*/
            /*[# th:if="${attachments}"]*/
            {this.state.showAttachments && this.state.pk && <NCUploader
                billId={this.state.pk}
                billcode={this.state.pk}
                pk_billtypecode={[(${billType})]}
                onHide={() => this.setState({ showAttachments: false })} />}
            /*[/]*/
        </section>;
    }
}

const Page = createPage({
    billinfo: editableGrid
        ? { billtype: 'grid', pagecode, bodycode: headArea }
        : { billtype: 'card', pagecode, headcode: headArea, bodycode: bodyAreas }
})(Bill);
ReactDOM.render(<Page />, document.querySelector('#app'));

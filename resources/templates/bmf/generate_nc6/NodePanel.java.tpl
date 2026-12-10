/*[- NC65 Swing 节点面板。主子表添加明细监听，并按元数据循环生成子表代码。
-]*/package [(${packageName})];

import nc.bs.framework.common.NCLocator;
import nc.funcnode.ui.AbstractFunclet;
import nc.ui.pub.bill.BillCardPanel;
import nc.ui.pub.bill.BillListPanel;
import nc.ui.pub.beans.UIDialog;
import nc.ui.uif2.factory.UIF2BeanFactory;
import nc.ui.querytemplate.QueryConditionDLG;
import nc.vo.querytemplate.TemplateInfo;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;

public class NodePanel extends AbstractFunclet {
    private static final long serialVersionUID = 1L;
    private final BillListPanel list = new BillListPanel();
    private final JButton queryButton = new JButton("查询");
    private final JButton editButton = new JButton("编辑");
    private final java.util.Map<String, [(${resultType})]> billsById = new java.util.LinkedHashMap<>();
    private String billTemplateId;
    private NodeEditHandlers editHandlers;
    private TemplateInfo template;
    private [(${scheme})] lastScheme;
    private final JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
[# th:if="${tree}"]    private final javax.swing.JTree tree = new javax.swing.JTree();
[/][# th:if="${paging}"]    private [(${resultType})][] pageRows;
    private int page;
    private static final int PAGE_SIZE = 50;
[/]

    @Override
    public void init() {
        setLayout(new BorderLayout());
        UIF2BeanFactory factory = new UIF2BeanFactory();
        factory.loadBeanConfig(getParameter("BeanConfigFilePath"));
        billTemplateId = (String) factory.getBean("billTemplateId");
        editHandlers = (NodeEditHandlers) factory.getBean("editHandlers");
        list.loadTemplet(billTemplateId);
        list.setEnabled(false);
        template = (TemplateInfo) factory.getBean("queryTemplate");
        add(list, BorderLayout.CENTER);
        queryButton.addActionListener(event -> query());
        editButton.addActionListener(event -> showEditPreview(false, false));
        actions.add(queryButton);
        actions.add(editButton);
[# th:if="${maintain}"]        addButton(actions, "新增", () -> showEditPreview(true, false));
        addButton(actions, "删除", this::deleteSelected);
[# th:if="${copy}"]        addButton(actions, "复制", () -> showEditPreview(false, true));
[/][/][# th:if="${tree}"]        installTree();
[/][# th:if="${paging}"]        addButton(actions, "上一页", () -> changePage(-1));
        addButton(actions, "下一页", () -> changePage(1));
[/][# th:if="${print}"]        addButton(actions, "打印预览", this::previewPrint);
        addButton(actions, "打印列表", () -> {
            try {
                list.getHeadTable().print();
            } catch (java.awt.print.PrinterException error) {
                showQueryError(error);
            }
        });
[/][# th:if="${related}"]        addButton(actions, "按主键联查", this::lookupByPrimaryKey);
[# th:if="${linkFlow}"]        addButton(actions, "关联单据", this::showLinkedBills);
[/]
[/][# th:if="${maintain and workflow}"]        addButton(actions, "提交", () -> runWorkflow("START"));
        addButton(actions, "收回", () -> runWorkflow("RECALL"));
        addButton(actions, "审批", () -> runWorkflow("APPROVE"));
        addButton(actions, "弃审", () -> runWorkflow("UNAPPROVE"));
[/]
        add(actions, BorderLayout.NORTH);
[# th:if="${aggregate}"]        list.getHeadTable().getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) showDetails();
        });
[/]    }

    private void query() {
        try {
            template.setFunNode(getFuncCode());
            QueryConditionDLG dialog = new QueryConditionDLG(this, template);
            if (dialog.showModal() != UIDialog.ID_OK) return;
            [(${scheme})] scheme = dialog.getQueryScheme();
            if (scheme == null) return;
            load(scheme);
        } catch (Exception error) {
            showQueryError(error);
        }
    }

    private void load([(${scheme})] scheme) {
        lastScheme = scheme;
        queryButton.setEnabled(false);
        new SwingWorker<[(${resultType})][], Void>() {
                @Override
                protected [(${resultType})][] doInBackground() throws Exception {
                    return service().[(${queryMethod})](scheme);
                }
                @Override
                protected void done() {
                    try {
                        [(${resultType})][] values = get();
[# th:if="${paging}"]                        pageRows = values;
                        page = 0;
                        changePage(0);
[/][# th:unless="${paging}"]                        display(values);
[/]                    } catch (Exception error) {
                        showQueryError(error.getCause() == null ? error : error.getCause());
                    } finally {
                        queryButton.setEnabled(true);
                    }
                }
        }.execute();
    }

    private [(${service})] service() {
        return NCLocator.getInstance().lookup([(${service})].class);
    }

[# th:if="${paging}"]    private void changePage(int delta) {
        if (pageRows == null) {
            return;
        }
        int maxPage = Math.max(0, (pageRows.length - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(maxPage, page + delta));
        int start = page * PAGE_SIZE;
        display(java.util.Arrays.copyOfRange(pageRows, start, Math.min(start + PAGE_SIZE, pageRows.length)));
    }

[/]    private void display([(${resultType})][] values) {
        [(${head})][] heads = new [(${head})][values.length];
        billsById.clear();
        for (int index = 0; index < values.length; index++) {
            heads[index] = values[index][# th:if="${aggregate}"].getParentVO()[/];
            billsById.put(heads[index].getPrimaryKey(), values[index]);
        }
        list.setHeaderValueVO(heads);
[# th:if="${aggregate}"]        showDetails();
[/][# th:if="${tree}"]        refreshTree(heads);
[/]    }

    private void showQueryError(Throwable error) {
        JOptionPane.showMessageDialog(this, error.toString(), "查询失败", JOptionPane.ERROR_MESSAGE);
    }

    private [(${resultType})] selectedBill() {
        int row = list.getHeadTable().getSelectedRow();
        Object key = row < 0 ? null : list.getHeadBillModel().getValueAt(row, [(${keyName})]);
        return key == null ? null : billsById.get(key.toString());
    }

    private void showEditPreview(boolean create, boolean duplicate) {
        [(${resultType})] selected = selectedBill();
        if (!create && selected == null) {
            JOptionPane.showMessageDialog(this, "请先选择一条记录");
            return;
        }
        try {
            BillCardPanel card = new BillCardPanel();
            card.loadTemplet(billTemplateId);
            if (!create) {
                loadCard(card, selected);
            }
[# th:if="${maintain}"]            if (create && ![(${billDate})].isEmpty()) {
                [(${head})] defaults = new [(${head})]();
                defaults.setAttributeValue([(${billDate})], new nc.vo.pub.lang.UFDate());
                card.getBillData().setHeaderValueVO(defaults);
            }
[/]            editHandlers.bind(card);
            card.setEnabled(true);
            card.setPreferredSize(new Dimension(880, 540));
[# th:if="${maintain}"]            JPanel content = new JPanel(new BorderLayout());
            content.add(card, BorderLayout.CENTER);
[# th:if="${rowActions and aggregate}"]            content.add(rowActions(card), BorderLayout.SOUTH);
[/]            if (JOptionPane.showConfirmDialog(this, content, "维护记录", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                card.stopEditing();
                [(${resultType})] edited = readCard(card, selected, create || duplicate);
                persist(() -> service().[(${saveMethod})](edited));
            }
[/][# th:unless="${maintain}"]            JOptionPane.showOptionDialog(this, card, "编辑预览", JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, new Object[]{"关闭"}, "关闭");
[/]        } catch (RuntimeException error) {
            JOptionPane.showMessageDialog(this, error.toString(), "打开卡片失败", JOptionPane.ERROR_MESSAGE);
        }
    }


    private void loadCard(BillCardPanel card, [(${resultType})] selected) {
        card.getBillData().setHeaderValueVO(selected[# th:if="${aggregate}"].getParentVO()[/]);
[# th:each="child : ${children}"]        card.getBillData().setBodyValueVO([(${child.name})], selected.[(${child.accessor})]().toArray(new [(${child.type})][0]));
[/]    }
[# th:if="${print}"]
    private void previewPrint() {
        [(${resultType})] selected = selectedBill();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "请选择要打印的记录");
            return;
        }
        try {
            BillCardPanel card = new BillCardPanel();
            card.loadTemplet(billTemplateId);
            loadCard(card, selected);
            nc.ui.pub.print.PrintEntry entry = new nc.ui.pub.print.PrintEntry(
                    this, new nc.ui.pubapp.pub.print.AppPrintDataSource(card));
            entry.setTemplateID([(${printId})]);
            entry.preview();
        } catch (RuntimeException error) {
            showQueryError(error);
        }
    }
[/][# th:if="${linkFlow}"]
    private void showLinkedBills() {
        [(${resultType})] selected = selectedBill();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "请选择要联查的记录");
            return;
        }
        [(${head})] head = [# th:if="${aggregate}"]selected.getParentVO()[/][# th:unless="${aggregate}"]selected[/];
        try {
            nc.ui.trade.billgraph.billflow.view.BillLinkFlowDlg dialog =
                    new nc.ui.trade.billgraph.billflow.view.BillLinkFlowDlg(this);
            dialog.setBillFinderClassname("nc.impl.pubapp.linkquery.BillTypeSetBillFinder");
            dialog.setBillGraphListener(new nc.ui.trade.billgraph.billflow.control.DefaultBillGraphListener());
            dialog.setBillType([(${billType})]);
            dialog.setBillID(head.getPrimaryKey());
            dialog.setBillNO([(${billNumberField})].isEmpty() ? head.getPrimaryKey()
                    : java.util.Objects.toString(head.getAttributeValue([(${billNumberField})]), head.getPrimaryKey()));
            dialog.setNodeCode(getFuncCode());
            dialog.showModal();
        } catch (RuntimeException error) {
            showQueryError(error);
        }
    }
[/][# th:if="${related}"]
    private void lookupByPrimaryKey() {
        String key = JOptionPane.showInputDialog(this, "记录主键");
        if (key == null || key.trim().isEmpty()) {
            return;
        }
        new SwingWorker<[(${resultType})], Void>() {
            @Override
            protected [(${resultType})] doInBackground() throws Exception {
                return service().findByPrimaryKey(key.trim());
            }

            @Override
            protected void done() {
                try {
                    BillCardPanel card = new BillCardPanel();
                    card.loadTemplet(billTemplateId);
                    loadCard(card, get());
                    card.setEnabled(false);
                    card.setPreferredSize(new Dimension(880, 540));
                    JOptionPane.showMessageDialog(NodePanel.this, card, "联查结果", JOptionPane.PLAIN_MESSAGE);
                } catch (Exception error) {
                    showQueryError(error.getCause() == null ? error : error.getCause());
                }
            }
        }.execute();
    }
[/][# th:if="${maintain}"]    private [(${resultType})] readCard(BillCardPanel card, [(${resultType})] selected, boolean newRecord) {
        [(${head})] edited = new [(${head})]();
        card.getBillData().getHeaderValueVO(edited);
        [(${head})] head = new [(${head})]();
        if (!newRecord) {
            copyValues([# th:if="${aggregate}"] selected.getParentVO()[/][# th:unless="${aggregate}"] selected[/], head, false, [(${keyName})]);
        }
        for (String field : new String[]{[# th:each="field : ${editableHead}"][(${field})][# th:if="${!fieldStat.last}"], [/][/]}) {
            head.setAttributeValue(field, edited.getAttributeValue(field));
        }
        if (newRecord && ![(${billDate})].isEmpty()) {
            head.setAttributeValue([(${billDate})], edited.getAttributeValue([(${billDate})]));
        }
        head.setStatus(newRecord ? nc.vo.pub.VOStatus.NEW : nc.vo.pub.VOStatus.UPDATED);
[# th:if="${aggregate}"]        [(${resultType})] bill = new [(${resultType})]();
        bill.setParentVO(head);
        java.util.List<nc.vo.pub.CircularlyAccessibleValueObject> children = new java.util.ArrayList<>();
[# th:each="child : ${children}"]        nc.vo.pub.CircularlyAccessibleValueObject[] rows[(${child.index})] =
                newRecord ? card.getBillData().getBodyValueVOs([(${child.name})], [(${child.quotedType})])
                        : card.getBillData().getBodyValueChangeVOs([(${child.name})], [(${child.quotedType})]);
        if (rows[(${child.index})] != null) {
            for (nc.vo.pub.CircularlyAccessibleValueObject row : rows[(${child.index})]) {
                if (newRecord) {
                    if (row.getStatus() == nc.vo.pub.VOStatus.DELETED) {
                        continue;
                    }
                    [(${child.type})] child = new [(${child.type})]();
                    copyValues(row, child, true, [(${child.key})]);
[# th:if="${child.containsHeadKey}"]                    child.setAttributeValue([(${keyName})], null);
[/]
                    child.setStatus(nc.vo.pub.VOStatus.NEW);
                    children.add(child);
                } else {
                    children.add(row);
                }
            }
        }
[/]        bill.setChildrenVO(children.toArray(new nc.vo.pub.CircularlyAccessibleValueObject[0]));
        return bill;
[/][# th:unless="${aggregate}"]        return head;
[/]    }
[/]
[# th:if="${aggregate}"]
    private void showDetails() {
        [(${resultType})] bill = selectedBill();
[# th:each="child : ${children}"]        list.setBodyValueVO([(${child.name})], bill == null ? new [(${child.type})][0] : bill.[(${child.accessor})]().toArray(new [(${child.type})][0]));
[/]    }
[/][# th:if="${maintain}"]
    private void deleteSelected() {
        [(${resultType})] selected = selectedBill();
        if (selected == null || JOptionPane.showConfirmDialog(this, "删除当前记录？", "确认",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        String key = [# th:if="${aggregate}"]selected.getParentVO().getPrimaryKey()[/][# th:unless="${aggregate}"]selected.getPrimaryKey()[/];
        persist(() -> {
            service().[(${deleteMethod})](key);
            return null;
        });
    }

    private void persist(java.util.concurrent.Callable<?> operation) {
        if (!actions.isEnabled()) {
            return;
        }
        setActionsEnabled(false);
        new SwingWorker<Object, Void>() {
            @Override
            protected Object doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                setActionsEnabled(true);
                try {
                    get();
                    if (lastScheme != null) {
                        load(lastScheme);
                    }
                } catch (Exception error) {
                    showQueryError(error.getCause() == null ? error : error.getCause());
                }
            }
        }.execute();
    }

    private void setActionsEnabled(boolean enabled) {
        actions.setEnabled(enabled);
        for (java.awt.Component button : actions.getComponents()) {
            button.setEnabled(enabled);
        }
    }

    private static void copyValues(nc.vo.pub.CircularlyAccessibleValueObject source,
                                   nc.vo.pub.CircularlyAccessibleValueObject target, boolean newRecord, String pk) {
        for (String field : source.getAttributeNames()) {
            if (newRecord && java.util.Arrays.asList(pk, "ts", "dr", "billstatus", "vbillstatus", "fstatusflag",
                    "vbillcode", "billno", "creator", "creationtime", "modifier", "modifiedtime", "approver",
                    "approvetime").contains(field)) {
                continue;
            }
            target.setAttributeValue(field, source.getAttributeValue(field));
        }
    }
[/][# th:if="${maintain and rowActions and aggregate}"]
    private JPanel rowActions(BillCardPanel card) {
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
[# th:if="${addRow}"]        addButton(controls, "增行", () -> card.addLine(card.getCurrentBodyTableCode()));
[/][# th:if="${insertRow}"]        addButton(controls, "插行", () -> card.insertLine(card.getCurrentBodyTableCode()));
[/][# th:if="${deleteRow}"]        addButton(controls, "删行", () -> card.delLine(card.getCurrentBodyTableCode()));
[/][# th:if="${copyRow}"]        addButton(controls, "复制行", () -> card.copyLine(card.getCurrentBodyTableCode()));
[/][# th:if="${pasteRow}"]        addButton(controls, "粘贴行", () -> card.pasteLine(card.getCurrentBodyTableCode()));
[/]        return controls;
    }
[/][# th:if="${maintain or workflow or tree or paging or print or related}"]
    private static void addButton(JPanel container, String name, Runnable operation) {
        JButton button = new JButton(name);
        button.addActionListener(event -> operation.run());
        container.add(button);
    }
[/][# th:if="${maintain and workflow}"]
    private void runWorkflow(String code) {
        [(${resultType})] selected = selectedBill();
        if (selected == null) {
            return;
        }
        String key = [# th:if="${aggregate}"]selected.getParentVO().getPrimaryKey()[/][# th:unless="${aggregate}"]selected.getPrimaryKey()[/];
        persist(() -> {
            service().[(${workflowMethod})](code, key);
            return null;
        });
    }
[/][# th:if="${tree}"]
    private void installTree() {
        tree.setRootVisible(false);
        tree.addTreeSelectionListener(event -> {
            Object node = tree.getLastSelectedPathComponent();
            if (!(node instanceof javax.swing.tree.DefaultMutableTreeNode)) {
                return;
            }
            Object record = ((javax.swing.tree.DefaultMutableTreeNode) node).getUserObject();
            if (record instanceof TreeRecord) {
                int row = 0;
                for (String key : billsById.keySet()) {
                    if (key.equals(((TreeRecord) record).key)) {
                        list.getHeadTable().getSelectionModel().setSelectionInterval(row, row);
                        break;
                    }
                    row++;
                }
            }
        });
        add(new javax.swing.JScrollPane(tree), BorderLayout.WEST);
        addButton(actions, "打开卡片", () -> showEditPreview(false, false));
    }

    private void refreshTree([(${head})][] rows) {
        javax.swing.tree.DefaultMutableTreeNode root = new javax.swing.tree.DefaultMutableTreeNode("节点");
        java.util.Map<String, javax.swing.tree.DefaultMutableTreeNode> nodes = new java.util.LinkedHashMap<>();
        java.util.Map<String, String> parents = new java.util.HashMap<>();
        for ([(${head})] row : rows) {
            String key = row.getPrimaryKey();
            String label = java.util.Objects.toString(row.getAttributeValue([(${treeLabel})]), key);
            nodes.put(key, new javax.swing.tree.DefaultMutableTreeNode(new TreeRecord(key, label)));
            parents.put(key, java.util.Objects.toString(row.getAttributeValue([(${parentField})]), ""));
        }
        nodes.forEach((key, child) -> {
            String parent = parents.get(key);
            java.util.Set<String> visited = new java.util.HashSet<>();
            String ancestor = parent;
            while (nodes.containsKey(ancestor) && visited.add(ancestor) && !key.equals(ancestor)) {
                ancestor = parents.get(ancestor);
            }
            if (nodes.containsKey(parent) && !nodes.containsKey(ancestor)) {
                nodes.get(parent).add(child);
            } else {
                root.add(child);
            }
        });
        tree.setModel(new javax.swing.tree.DefaultTreeModel(root));
    }

    private static final class TreeRecord {
        final String key;
        final String label;

        TreeRecord(String key, String label) {
            this.key = key;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
[/]}

package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.SearchTextField;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.treeStructure.treetable.ListTreeTableModelOnColumns;
import com.intellij.ui.treeStructure.treetable.TreeTable;
import com.intellij.ui.treeStructure.treetable.TreeTableModel;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Searchable hierarchical reference picker rendered as a three-column TreeTable. */
public final class SearchTreePickerDialog extends DialogWrapper {
    private final Project project;
    private final String title;
    private final List<PickerItem> source;
    private final boolean multi;
    private final SearchTextField search;
    private final JBLabel status;
    private final JButton reload;
    private final Timer searchDelay;
    private final ListTreeTableModelOnColumns model;
    private final TreeTable table;
    private List<PickerItem> visible;
    private List<PickerItem> selected;

    /** Creates a picker over a generic parentKey-linked item list. */
    public SearchTreePickerDialog(Project project, String title, List<PickerItem> items, boolean multi) {
        super(project);
        this.project = project;
        this.title = title == null ? "选择" : title;
        this.source = SearchPickers.fromTreeItems(items);
        this.multi = multi;
        this.visible = this.source;
        this.selected = Collections.emptyList();
        // Swing 组件一律在构造器内创建，避免 UI 初始化器在 JRebel 重载时抛错。
        this.search = new SearchTextField(false);
        this.status = new JBLabel();
        this.reload = new JButton("重新加载");
        this.searchDelay = new Timer(130, event -> filter());
        this.model = new ListTreeTableModelOnColumns(new Node(null), columns());
        this.table = new TreeTable(model);
        searchDelay.setRepeats(false);
        setTitle(this.title);
        setOKButtonText("选择");
        setCancelButtonText("取消");
        init();
        getOKAction().setEnabled(false);
        filter();
    }

    @Override
    protected JComponent createCenterPanel() {
        search.getTextEditor().getEmptyText().setText("搜索编码、名称或位置");
        search.getTextEditor().addActionListener(event -> {
            searchDelay.stop();
            filter();
            TreePath first = firstNodePath();
            if (first != null) {
                table.getTree().setSelectionPath(first);
                table.requestFocusInWindow();
            }
        });
        search.addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                if (!isDisposed()) {
                    searchDelay.restart();
                }
            }
        });
        reload.addActionListener(event -> {
            if (!isDisposed()) {
                filter();
            }
        });
        reload.setEnabled(false);
        reload.setToolTipText("静态数据源无需重新加载");

        table.setRootVisible(false);
        table.getTree().setShowsRootHandles(true);
        table.getTree().getSelectionModel().setSelectionMode(multi
                ? TreeSelectionModel.DISCONTIGUOUS_TREE_SELECTION
                : TreeSelectionModel.SINGLE_TREE_SELECTION);
        table.getTree().addTreeSelectionListener(event -> {
            if (!isDisposed()) {
                getOKAction().setEnabled(!getSelectedItems().isEmpty());
            }
        });
        table.getEmptyText().setText("没有匹配记录");
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        int[] widths = {140, 230, 300};
        for (int index = 0; index < widths.length; index++) {
            table.getColumnModel().getColumn(index).setPreferredWidth(JBUI.scale(widths[index]));
        }
        // 双击任意列均确认选择；树的展开折叠仍由编码列的 handle 完成。
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1 && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0 && !getSelectedItems().isEmpty()) {
                    doOKAction();
                }
            }
        });

        JPanel top = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        top.add(search, BorderLayout.CENTER);
        top.add(reload, BorderLayout.EAST);
        JPanel content = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        content.setPreferredSize(JBUI.size(700, 400));
        content.add(top, BorderLayout.NORTH);
        content.add(new JBScrollPane(table), BorderLayout.CENTER);
        content.add(status, BorderLayout.SOUTH);
        return content;
    }

    @NotNull
    @Override
    public JComponent getPreferredFocusedComponent() {
        return search.getTextEditor();
    }

    /** Returns the selected items; callers normally write back item.key(). */
    public List<PickerItem> getSelectedItems() {
        List<PickerItem> result = new ArrayList<>();
        TreePath[] paths = table.getTree().getSelectionPaths();
        if (paths != null) {
            for (TreePath path : paths) {
                Object last = path.getLastPathComponent();
                if (last instanceof Node && ((Node) last).item() != null) {
                    result.add(((Node) last).item());
                }
            }
        }
        // TreeTable 在非树列上点击时，以表格行为准补齐选中项。
        if (result.isEmpty()) {
            for (int row : table.getSelectedRows()) {
                TreePath path = table.getTree().getPathForRow(row);
                if (path != null && path.getLastPathComponent() instanceof Node) {
                    PickerItem item = ((Node) path.getLastPathComponent()).item();
                    if (item != null) {
                        result.add(item);
                    }
                }
            }
        }
        return result;
    }

    private void filter() {
        if (isDisposed()) {
            return;
        }
        table.getTree().clearSelection();
        visible = SearchPickers.filterTree(source, search.getText());
        Node root = new Node(null);
        Map<String, Node> nodes = new LinkedHashMap<>();
        for (PickerItem item : visible) {
            nodes.put(item.key(), new Node(item));
        }
        for (PickerItem item : visible) {
            Node parent = item.parentKey() == null ? null : nodes.get(item.parentKey());
            Node node = nodes.get(item.key());
            (parent == null ? root : parent).add(node);
        }
        model.setRoot(root);
        table.getTree().setShowsRootHandles(true);
        table.getTree().expandPath(new TreePath(root.getPath()));
        // 过滤结果已含命中项的祖先链，展开全部可见节点即可保证命中路径可见。
        for (Node node : nodes.values()) {
            table.getTree().expandPath(new TreePath(node.getPath()));
        }
        status.setText(visible.isEmpty() ? "没有匹配记录" : visible.size() + " 条记录");
        getOKAction().setEnabled(false);
    }

    private TreePath firstNodePath() {
        Node root = (Node) model.getRoot();
        if (root == null || root.getChildCount() == 0) {
            return null;
        }
        return new TreePath(((Node) root.getChildAt(0)).getPath());
    }

    @Override
    public void doOKAction() {
        List<PickerItem> picked = getSelectedItems();
        selected = picked.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(picked));
        super.doOKAction();
    }

    /** Returns the confirmed selection, or an empty list when cancelled. */
    public List<PickerItem> selection() {
        return selected;
    }

    @Override
    public void dispose() {
        searchDelay.stop();
        super.dispose();
    }

    /** 第一列返回 TreeTableModel.class，IDEA 才会用带展开折叠 handle 的树渲染器绘制它。 */
    @SuppressWarnings("rawtypes")
    private static ColumnInfo[] columns() {
        return new ColumnInfo[]{
                column("编码", node -> node.item() == null ? "" : node.item().key(), TreeTableModel.class),
                column("名称", node -> node.item() == null ? "" : node.item().label(), String.class),
                column("位置", node -> node.item() == null ? "" : node.item().detail(), String.class)};
    }

    private static ColumnInfo<Node, String> column(String name, Function<Node, String> value, Class<?> type) {
        return new ColumnInfo<Node, String>(name) {
            @Override
            public String valueOf(Node node) {
                return value.apply(node);
            }

            @Override
            public Class<?> getColumnClass() {
                return type;
            }
        };
    }

    /** userObject 保存编码供树列直接显示，PickerItem 由 item() 返回供回写使用。 */
    static final class Node extends DefaultMutableTreeNode {
        private final PickerItem item;

        Node(PickerItem item) {
            super(item == null ? "root" : item.key());
            this.item = item;
        }

        PickerItem item() {
            return item;
        }
    }
}

package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.bpf.model.BpfNode;
import com.air.nc5dev.editor.bpf.model.BpfNodeFactory;
import com.air.nc5dev.editor.bpf.model.BpfNodeKind;
import com.air.nc5dev.editor.bpf.model.BpfOpInterface;
import com.air.nc5dev.editor.bpf.model.BpfOperation;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Operation, parameter and implementation editors backed by the current BPF draft. */
final class BpfInterfaceView extends JPanel {
    private final JTabbedPane tabs = new JTabbedPane();
    private final Grid methods;
    private final Grid parameters;
    private final Grid implementations;
    private boolean refreshing;

    BpfInterfaceView(Consumer<BpfNode> select, Edit edit, Consumer<BpfNode> addMethod,
                     Consumer<BpfNode> addParameter, Consumer<BpfNode> addImplementation,
                     Consumer<BpfNode> remove, BiConsumer<BpfNode, Boolean> move) {
        super(new BorderLayout());
        methods = new Grid(select, edit, List.of(
                column("名称", "name"), column("显示名称", "displayName"), column("类型样式", "dataTypeStyle"),
                column("返回类型", "dataType"), flag("返回聚合VO", "isAggVOReturn"),
                column("自定义类", "defclassname"), column("可见性", "visibility"),
                column("事务", "transKind"), flag("业务操作", "isBusiOperation"),
                column("描述", "description"), column("扩展标识", "tag"),
                column("异常", "methodException"), column("resid", "resid")));
        parameters = new Grid(select, edit, List.of(
                column("名称", "name"), column("显示名称", "displayName"), column("参数类型", "dataType"),
                flag("聚合VO", "isAggVO"), column("自定义类", "paramdefclassname"),
                column("类型样式", "dataTypeStyle"), column("描述", "description"),
                column("扩展标识", "tag"), column("resid", "resid")));
        implementations = new Grid(select, edit, List.of(
                column("名称", "name"), column("显示名称", "displayName"), column("实现类", "fullClassName"),
                column("类型", "type"), column("标识", "tag"), column("描述", "description")));
        methods.button("添加", () -> addMethod.accept(methods.owner));
        methods.button("删除", () -> remove.accept(methods.selected()));
        parameters.button("添加", () -> addParameter.accept(parameters.owner));
        parameters.button("删除", () -> remove.accept(parameters.selected()));
        parameters.button("上移", () -> move.accept(parameters.selected(), true));
        parameters.button("下移", () -> move.accept(parameters.selected(), false));
        implementations.button("添加", () -> addImplementation.accept(implementations.owner));
        implementations.button("删除", () -> remove.accept(implementations.selected()));

        JBSplitter operations = new JBSplitter(false, 0.62f);
        operations.setFirstComponent(methods.panel("方法定义"));
        operations.setSecondComponent(parameters.panel("参数定义"));
        tabs.addTab("操作", operations);
        tabs.addTab("操作接口实现类", implementations.panel("实现类定义"));
        add(tabs, BorderLayout.CENTER);
    }

    void showSelection(BpfNode node) {
        refreshing = true;
        try {
            BpfOpInterface owner = (BpfOpInterface) ancestor(node, BpfNodeKind.OPINTERFACE);
            BpfOperation method = (BpfOperation) ancestor(node, BpfNodeKind.OPERATION);
            methods.show(owner, owner == null ? List.of() : owner.operations(), method);
            parameters.show(method, method == null ? List.of() : method.parameters(), node);
            implementations.show(owner, owner == null ? List.of() : owner.implementations(), node);
            if (node.kind() == BpfNodeKind.IMPLEMENTATION) {
                tabs.setSelectedIndex(1);
            } else if (method != null) {
                tabs.setSelectedIndex(0);
            }
        } finally {
            refreshing = false;
        }
    }

    boolean isEditing() {
        return methods.table.isEditing() || parameters.table.isEditing() || implementations.table.isEditing();
    }

    boolean commitCell() {
        return methods.commitCell() && parameters.commitCell() && implementations.commitCell();
    }

    private static BpfNode ancestor(BpfNode node, BpfNodeKind kind) {
        for (var element = node.element(); element != null; element = element.getParent()) {
            BpfNode candidate = BpfNodeFactory.wrap(element);
            if (candidate.kind() == kind) {
                return candidate;
            }
        }
        return null;
    }

    private static Column column(String label, String key) {
        return new Column(label, key, false);
    }

    private static Column flag(String label, String key) {
        return new Column(label, key, true);
    }

    private static final class Column {
        final String label;
        final String key;
        final boolean flag;

        Column(String label, String key, boolean flag) {
            this.label = label;
            this.key = key;
            this.flag = flag;
        }
    }

    @FunctionalInterface
    interface Edit {
        void change(BpfNode node, String key, String value);
    }

    private final class Grid extends AbstractTableModel {
        private final JBTable table = new JBTable(this);
        private final JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
        private final List<Column> columns;
        private final Edit edit;
        private List<? extends BpfNode> rows = List.of();
        private BpfNode owner;

        Grid(Consumer<BpfNode> select, Edit edit, List<Column> columns) {
            this.columns = columns;
            this.edit = edit;
            table.createDefaultColumnsFromModel();
            table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
            table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            table.setFillsViewportHeight(true);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.getSelectionModel().addListSelectionListener(event -> {
                BpfNode node = selected();
                if (!refreshing && !event.getValueIsAdjusting() && node != null) {
                    select.accept(node);
                }
            });
        }

        JPanel panel(String title) {
            JPanel panel = new JPanel(new BorderLayout());
            toolbar.add(new JLabel(title), 0);
            table.getEmptyText().setText("请选择操作接口或方法");
            panel.add(toolbar, BorderLayout.NORTH);
            panel.add(new JBScrollPane(table), BorderLayout.CENTER);
            return panel;
        }

        void button(String label, Runnable action) {
            JButton button = new JButton(label);
            button.addActionListener(event -> {
                if (commitCell()) {
                    action.run();
                }
            });
            toolbar.add(button);
        }

        boolean commitCell() {
            return !table.isEditing() || table.getCellEditor().stopCellEditing();
        }

        BpfNode selected() {
            int row = table.getSelectedRow();
            return row >= 0 && row < rows.size() ? rows.get(table.convertRowIndexToModel(row)) : null;
        }

        void show(BpfNode context, List<? extends BpfNode> items, BpfNode selected) {
            owner = context;
            rows = items;
            fireTableDataChanged();
            if (selected != null) {
                for (int index = 0; index < rows.size(); index++) {
                    if (rows.get(index).element() == selected.element()) {
                        table.setRowSelectionInterval(index, index);
                        break;
                    }
                }
            }
        }

        @Override public int getRowCount() { return rows == null ? 0 : rows.size(); }
        @Override public int getColumnCount() { return columns == null ? 0 : columns.size(); }
        @Override public String getColumnName(int column) { return columns.get(column).label; }
        @Override public Class<?> getColumnClass(int column) { return columns.get(column).flag ? Boolean.class : String.class; }
        @Override public boolean isCellEditable(int row, int column) { return true; }

        @Override
        public Object getValueAt(int row, int column) {
            Column field = columns.get(column);
            String value = rows.get(row).attr(field.key);
            return field.flag ? Boolean.parseBoolean(value) : value;
        }

        @Override
        public void setValueAt(Object value, int row, int column) {
            edit.change(rows.get(row), columns.get(column).key, String.valueOf(value));
        }
    }
}

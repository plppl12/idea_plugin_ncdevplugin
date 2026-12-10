package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.bpf.model.BpfNode;
import com.air.nc5dev.editor.bpf.model.BpfNodeFactory;
import com.air.nc5dev.editor.bpf.model.BpfNodeKind;
import com.air.nc5dev.editor.bpf.model.BpfOpInterface;
import com.air.nc5dev.editor.bpf.model.BpfOperation;
import com.air.nc5dev.editor.common.PickerItem;
import com.air.nc5dev.editor.common.SearchTreePickerDialog;
import com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellEditor;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Operation, parameter and implementation editors backed by the current BPF draft. */
final class BpfInterfaceView extends JPanel {
    // Swing 组件一律在构造器内创建，避免 JRebel 重载时 UI 初始化器抛错。
    private final JTabbedPane tabs;
    private final Grid methods;
    private final Grid parameters;
    private final Grid implementations;
    private final JBSplitter operations;
    private final Project project;
    private final Supplier<List<PickerItem>> businessOperations;
    private final BusinessOperationLinks links;
    private boolean refreshing;
    private boolean applyingLayout;

    BpfInterfaceView(Project project, Consumer<BpfNode> select, Edit edit, Consumer<BpfNode> addMethod,
                     Consumer<BpfNode> addParameter, Consumer<BpfNode> addImplementation,
                     Consumer<BpfNode> remove, BiConsumer<BpfNode, Boolean> move,
                     Supplier<List<PickerItem>> businessOperations, BusinessOperationLinks links) {
        super(new BorderLayout());
        this.tabs = new JTabbedPane();
        this.project = project;
        this.businessOperations = businessOperations == null ? () -> List.<PickerItem>of() : businessOperations;
        this.links = links == null ? (method, picked, add) -> {
        } : links;
        methods = new Grid(project, select, edit, List.of(
                text("名称", "name"), text("显示名称", "displayName"), enumCol("类型样式", "dataTypeStyle", "dataTypeStyle"),
                typeRef("返回类型", "dataType"), flag("返回聚合VO", "isAggVOReturn"),
                text("自定义类名", "defclassname"), enumCol("可见性", "visibility", "visibility"),
                enumCol("事务", "transKind", "transKind"),
                flag("业务操作", "isBusiOperation"),
                text("描述", "description"), text("扩展标签", "tag"),
                text("异常", "methodException"), text("resid", "resid")));
        parameters = new Grid(project, select, edit, List.of(
                text("名称", "name"), text("显示名称", "displayName"),
                typeRef("参数类型", "dataType"),
                flag("聚合VO", "isAggVO"), text("自定义类名", "paramdefclassname"),
                enumCol("类型样式", "dataTypeStyle", "dataTypeStyle"), text("描述", "description"),
                text("扩展标签", "tag"),
                enumCol("日志类型", "paramTypeForLog", "paramTypeForLog"), text("resid", "resid")));
        implementations = new Grid(project, select, edit, List.of(
                text("名称", "name"), text("显示名称", "displayName"),
                ref("实现类", "fullClassName", BpfCellEditors.RefKind.JAVA_CLASS),
                enumCol("类型", "type", "implType"), text("标识", "tag"), text("描述", "description")));
        methods.button("添加", () -> addMethod.accept(methods.owner));
        methods.button("删除", () -> remove.accept(methods.selected()));
        methods.button("关联业务操作…", () -> editBusinessOperations(true));
        methods.button("取消关联…", () -> editBusinessOperations(false));
        methods.button("全选业务操作", () -> applyAllBusinessOperations(true));
        methods.button("全不选业务操作", () -> applyAllBusinessOperations(false));
        parameters.button("添加", () -> addParameter.accept(parameters.owner));
        parameters.button("删除", () -> remove.accept(parameters.selected()));
        parameters.button("上移", () -> move.accept(parameters.selected(), true));
        parameters.button("下移", () -> move.accept(parameters.selected(), false));
        implementations.button("添加", () -> addImplementation.accept(implementations.owner));
        implementations.button("删除", () -> remove.accept(implementations.selected()));

        operations = new JBSplitter(false, BpfWorkspace.DEFAULT_OPERATIONS_PROPORTION);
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

    /** 供 BpfWorkspace 恢复记忆比例；应用期间抑制 proportion 回写。 */
    void setProportions(float proportion) {
        if (!Float.isFinite(proportion) || proportion <= 0f || proportion >= 1f) {
            return;
        }
        applyingLayout = true;
        try {
            operations.setProportion(proportion);
        } finally {
            applyingLayout = false;
        }
    }

    /** 一键自适应布局：方法/参数表复位到默认比例。 */
    void resetLayout() {
        setProportions(BpfWorkspace.DEFAULT_OPERATIONS_PROPORTION);
    }

    /** 监听 JBSplitter 真实触发的 "proportion" 属性，用于持久化用户拖拽比例。 */
    void installProportionListener(Consumer<Float> listener) {
        operations.addPropertyChangeListener("proportion", event -> {
            if (applyingLayout) {
                return;
            }
            float current = operations.getProportion();
            if (Float.isFinite(current) && current > 0f && current <= 1f) {
                listener.accept(current);
            }
        });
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

    private static Column text(String label, String key) {
        return new Column(label, key, Kind.TEXT, null, null);
    }

    private static Column flag(String label, String key) {
        return new Column(label, key, Kind.BOOL, null, null);
    }

    /** optionsKey 指向 BpfWorkspace.OPTIONS 的唯一常量源，不在本类复制数组。 */
    private static Column enumCol(String label, String key, String optionsKey) {
        return new Column(label, key, Kind.ENUM, optionsKey, null);
    }

    private static Column ref(String label, String key, BpfCellEditors.RefKind refKind) {
        return new Column(label, key, Kind.REF, null, refKind);
    }

    private static Column typeRef(String label, String key) {
        return new Column(label, key, Kind.TYPE, null, null);
    }

    private static Column readonly(String label, String key) {
        return new Column(label, key, Kind.READONLY, null, null);
    }

    private enum Kind { TEXT, BOOL, ENUM, REF, TYPE, READONLY }

    private static final class Column {
        final String label;
        final String key;
        final Kind kind;
        final String optionsKey;
        final BpfCellEditors.RefKind refKind;

        Column(String label, String key, Kind kind, String optionsKey, BpfCellEditors.RefKind refKind) {
            this.label = label;
            this.key = key;
            this.kind = kind;
            this.optionsKey = optionsKey;
            this.refKind = refKind;
        }
    }

    @FunctionalInterface
    interface Edit {
        void change(BpfNode node, String key, String value);
    }

    /** 业务操作关联写回：由 BpfWorkspace 负责增删 refoperation 并发布草稿。 */
    @FunctionalInterface
    interface BusinessOperationLinks {
        void apply(BpfNode method, List<PickerItem> picked, boolean add);
    }

    /** 以当前方法为父节点组织树形多选，支持新增/取消关联业务操作。 */
    private void editBusinessOperations(boolean add) {
        BpfNode method = methods.selected();
        if (!(method instanceof BpfOperation)) {
            Messages.showInfoMessage(project, "请先在方法表中选择方法。",
                    add ? "关联业务操作" : "取消关联业务操作");
            return;
        }
        List<PickerItem> source = new ArrayList<>();
        source.add(new PickerItem(method.id(), "方法 · " + method.attr("name"), "当前方法"));
        for (PickerItem item : businessOperations.get()) {
            if (item == null || item.key().equals(method.id())) {
                continue;
            }
            source.add(new PickerItem(item.key(), item.label(), item.detail(), method.id()));
        }
        SearchTreePickerDialog dialog = new SearchTreePickerDialog(project,
                add ? "关联业务操作" : "取消关联业务操作", source, true);
        if (!dialog.showAndGet()) {
            return;
        }
        Set<String> keys = new LinkedHashSet<>();
        for (PickerItem item : dialog.selection()) {
            if (!method.id().equals(item.key()) && !item.key().isBlank()) {
                keys.add(item.key());
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        List<PickerItem> picked = new ArrayList<>();
        for (PickerItem item : businessOperations.get()) {
            if (keys.contains(item.key())) {
                picked.add(item);
            }
        }
        links.apply(method, picked, add);
    }

    /** 全选/全不选直接把当前工程内全部业务操作交给模型层增删。 */
    private void applyAllBusinessOperations(boolean add) {
        BpfNode method = methods.selected();
        if (!(method instanceof BpfOperation)) {
            Messages.showInfoMessage(project, "请先在方法表中选择方法。",
                    add ? "全选业务操作" : "全不选业务操作");
            return;
        }
        links.apply(method, businessOperations.get(), add);
    }

    private final class Grid extends AbstractTableModel {
        private final JBTable table;
        private final JPanel toolbar;
        private final List<Column> columns;
        private final Edit edit;
        private final Project project;
        private List<? extends BpfNode> rows = List.of();
        private BpfNode owner;

        Grid(Project project, Consumer<BpfNode> select, Edit edit, List<Column> columns) {
            // 创建顺序与原先的字段初始化器一致：先建 Swing 组件，再绑定模型字段。
            this.table = new JBTable(this) {
                @Override
                public TableCellEditor getCellEditor(int row, int column) {
                    return editorAt(row, column);
                }
            };
            this.toolbar = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
            this.project = project;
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
        @Override public Class<?> getColumnClass(int column) {
            return columns.get(column).kind == Kind.BOOL ? Boolean.class : String.class;
        }
        @Override public boolean isCellEditable(int row, int column) {
            return row >= 0 && row < rows.size() && columns.get(column).kind != Kind.READONLY;
        }

        /** 按列类型创建编辑器，供 JBTable.getCellEditor 调用。 */
        private TableCellEditor editorAt(int row, int column) {
            Column field = columns.get(column);
            switch (field.kind) {
                case BOOL:
                    return new DefaultCellEditor(new JCheckBox());
                case ENUM: {
                    String[] options = BpfWorkspace.options(field.optionsKey);
                    if (options == null) {
                        options = new String[0];
                    }
                    ComboBox<String> box = new ComboBox<>(options);
                    String current = BpfWorkspace.optionDisplay(field.optionsKey,
                            String.valueOf(getValueAt(row, column)));
                    if (Arrays.stream(options).noneMatch(current::equals)) {
                        // 未知历史值追加到末尾，展示保留，用户不主动选择就不会被规范化改写。
                        box.addItem(current);
                    }
                    return new DefaultCellEditor(box);
                }
                case REF:
                    return new BpfCellEditors.ReferenceCellEditor(project, field.refKind);
                case TYPE:
                    return new BpfCellEditors.TypeCellEditor(project);
                default:
                    // TEXT 沿用 JTable 默认文本编辑器；READONLY 列不会被请求编辑器。
                    return new DefaultCellEditor(new JTextField());
            }
        }

        @Override
        public Object getValueAt(int row, int column) {
            Column field = columns.get(column);
            String value = rows.get(row).attr(field.key);
            if (field.kind == Kind.BOOL) {
                return Boolean.parseBoolean(value);
            }
            if (field.kind == Kind.ENUM) {
                return BpfWorkspace.optionDisplay(field.optionsKey, value);
            }
            if (field.kind == Kind.TYPE) {
                // 单元格存的是官方 dataType 编码，显示时反查成可读类型名；工程实体/未知值原样显示。
                PropertyDataTypeEnum type = PropertyDataTypeEnum.ofType(value);
                if (type != null) {
                    return type.typeDisplayName;
                }
                PropertyDataTypeEnum byName = PropertyDataTypeEnum.agest(value, null);
                if (byName != null) {
                    return byName.typeDisplayName;
                }
            }
            return value;
        }

        @Override
        public void setValueAt(Object value, int row, int column) {
            BpfNode node = rows.get(row);
            Column field = columns.get(column);
            String next = String.valueOf(value);
            if (field.kind == Kind.ENUM) {
                next = BpfWorkspace.optionValue(field.optionsKey, next);
                if (BpfWorkspace.sameOptionValue(field.optionsKey, node.attr(field.key), next)) {
                    return;
                }
            }
            if ((field.kind == Kind.REF || field.kind == Kind.TYPE)
                    && next.equals(node.attr(field.key))) {
                // 未主动改动参照值时保留原始历史值（含空格/大小写）。
                return;
            }
            edit.change(node, field.key, next);
        }
    }
}

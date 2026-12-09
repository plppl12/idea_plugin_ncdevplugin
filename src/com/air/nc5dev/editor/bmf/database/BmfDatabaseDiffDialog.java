package com.air.nc5dev.editor.bmf.database;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.SearchTextField;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import com.air.nc5dev.util.PinyinSearchUtil;
import org.dom4j.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.event.DocumentEvent;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 数据库字段级差异：勾选要覆盖的项后写回草稿；新增项沿用原「合并新增」逻辑，删除类只提示。
 */
public final class BmfDatabaseDiffDialog extends DialogWrapper {
    private final List<BmfDatabaseDiff.Change> changes;
    private final Model model = new Model();
    private final JBCheckBox mergeAdditions;
    private final BiConsumer<Element, Element> locate;
    private Consumer<BmfDatabaseDiffDialog> onApply = dialog -> { };
    // 空集表示全部差异类型都参与对比和写回；勾掉的差异类型只放进这里。
    private final Set<String> disabledKinds = new HashSet<>();
    private final SearchTextField search = new SearchTextField(false);
    private TableRowSorter<Model> sorter;

    private BmfDatabaseDiffDialog(Project project, List<BmfDatabaseDiff.Change> changes, boolean canMergeAdditions,
                                  BiConsumer<Element, Element> locate) {
        super(project);
        setModal(false);
        this.changes = changes;
        this.locate = locate;
        int additions = (int) changes.stream().filter(change -> change.addition()).count();
        mergeAdditions = new JBCheckBox("同时合并数据库新增项（" + additions + " 项，沿用现有合并逻辑）",
                canMergeAdditions && additions > 0);
        mergeAdditions.setEnabled(canMergeAdditions && additions > 0);
        setTitle("数据库字段差异");
        setOKButtonText("应用选中项");
        setCancelButtonText("关闭");
        init();
    }

    public static void open(Project project, List<BmfDatabaseDiff.Change> changes, boolean canMergeAdditions,
                     BiConsumer<Element, Element> locate, Consumer<BmfDatabaseDiffDialog> onApply) {
        BmfDatabaseDiffDialog dialog = new BmfDatabaseDiffDialog(project, changes, canMergeAdditions, locate);
        if (onApply != null) dialog.onApply = onApply;
        dialog.show();
    }

    @Override
    protected JComponent createCenterPanel() {
        long applicable = changes.stream().filter(BmfDatabaseDiff.Change::applicable).count();
        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        JPanel head = new JPanel(new BorderLayout(0, JBUI.scale(4)));
        head.add(new JBLabel("共 " + changes.size() + " 项差异 · 可覆盖 " + applicable
                + " 项（右键可全选/反选/全不选，双击定位）"), BorderLayout.NORTH);

        // 差异类型复选框按 kind 去重，默认全勾；复选框单独一行，搜索框与合并新增项放在其下方的独立一行。
        JPanel filters = new JPanel();
        filters.setLayout(new BoxLayout(filters, BoxLayout.Y_AXIS));

        JPanel kindsPanel = new JPanel(new WrapLayout(JBUI.scale(6), JBUI.scale(2)));
        kindsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        kindsPanel.add(new JBLabel("差异类型:"));
        LinkedHashSet<String> kinds = new LinkedHashSet<>();
        for (BmfDatabaseDiff.Change change : changes) kinds.add(change.kind);
        for (String kind : kinds) {
            JBCheckBox box = new JBCheckBox(kind, true);
            box.addActionListener(event -> {
                if (box.isSelected()) disabledKinds.remove(kind);
                else disabledKinds.add(kind);
                applyFilter();
                model.fireTableDataChanged();
            });
            kindsPanel.add(box);
        }

        search.getTextEditor().getEmptyText().setText("搜索差异 / 对象 / 成员 / 值 / 对象编码（支持拼音）");
        search.addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                applyFilter();
            }
        });
        // 高度沿用 search 默认 preferred height，避免写死高度破坏 IDEA L&F。
        Dimension searchSize = search.getPreferredSize();
        search.setPreferredSize(new Dimension(JBUI.scale(360), searchSize.height));
        JPanel optionsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, JBUI.scale(6), JBUI.scale(2)));
        optionsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        optionsPanel.add(search);
        optionsPanel.add(mergeAdditions);

        filters.add(kindsPanel);
        filters.add(optionsPanel);
        head.add(filters, BorderLayout.CENTER);
        panel.add(head, BorderLayout.NORTH);

        JBTable table = new JBTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JBTable.AUTO_RESIZE_OFF);
        sorter = new TableRowSorter<>(model);
        sorter.setSortsOnUpdates(true);
        // 默认按差异类型(列1) → 对象(列3) → 对象编码(列2)升序；模型列索引与新表头一致。
        sorter.setSortKeys(Arrays.asList(new RowSorter.SortKey(1, SortOrder.ASCENDING),
                new RowSorter.SortKey(3, SortOrder.ASCENDING),
                new RowSorter.SortKey(2, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);
        applyFilter();
        int[] widths = {70, 130, 160, 200, 180, 240, 240};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(JBUI.scale(widths[column]));
        }
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() < 2) return;
                int row = table.rowAtPoint(event.getPoint());
                if (row < 0) return;
                BmfDatabaseDiff.Change change = changes.get(table.convertRowIndexToModel(row));
                if (locate != null) locate.accept(change.node, change.field);
            }

            @Override
            public void mousePressed(MouseEvent event) {
                popup(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                popup(event);
            }

            private void popup(MouseEvent event) {
                if (!event.isPopupTrigger()) return;
                JPopupMenu menu = new JPopupMenu();
                add(menu, "全选", true);
                add(menu, "反选", false);
                add(menu, "全不选", false);
                menu.show(table, event.getX(), event.getY());
            }

            private void add(JPopupMenu menu, String label, boolean select) {
                JMenuItem item = new JMenuItem(label);
                item.addActionListener(event -> {
                    for (BmfDatabaseDiff.Change change : changes) {
                        if (!change.applicable()) continue;
                        if (select) change.selected = true;
                        else if ("反选".equals(label)) change.selected = !change.selected;
                        else change.selected = false;
                    }
                    model.fireTableDataChanged();
                });
                menu.add(item);
            }
        });
        panel.add(new JBScrollPane(table), BorderLayout.CENTER);
        panel.setPreferredSize(JBUI.size(1080, 560));
        return panel;
    }

    /**
     * 复选框和搜索框共用同一个 RowFilter：先排除勾掉的差异类型，再按所有文本列匹配关键字。
     */
    private void applyFilter() {
        if (sorter == null) return;
        String query = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        sorter.setRowFilter(new RowFilter<Model, Integer>() {
            @Override
            public boolean include(Entry<? extends Model, ? extends Integer> entry) {
                Object kind = entry.getValue(1);
                if (kind != null && disabledKinds.contains(kind.toString())) return false;
                if (query.isEmpty()) return true;
                // 模型列 1..6：差异、对象编码、对象、成员、本地值、数据库值；用现成工具支持中文/全拼/首字母。
                for (int column = 1; column < 7; column++) {
                    Object value = entry.getValue(column);
                    if (value != null && PinyinSearchUtil.searchable(String.valueOf(value)).contains(query)) return true;
                }
                return false;
            }
        });
    }

    @Override
    protected void doOKAction() {
        super.doOKAction();
        if (getExitCode() == OK_EXIT_CODE) onApply.accept(this);
    }

    public boolean mergeAdditions() {
        return mergeAdditions.isSelected();
    }

    public List<BmfDatabaseDiff.Change> selected() {
        if (disabledKinds.isEmpty()) return BmfDatabaseDiff.selected(changes);
        // RowFilter 只影响显示；写回必须在这里再按 disabledKinds 过滤一次。
        List<BmfDatabaseDiff.Change> visible = new ArrayList<>();
        for (BmfDatabaseDiff.Change change : changes) {
            if (!disabledKinds.contains(change.kind)) visible.add(change);
        }
        return BmfDatabaseDiff.selected(visible);
    }

    @Nullable
    @Override
    public JComponent getPreferredFocusedComponent() {
        return getButton(getCancelAction());
    }

    private final class Model extends AbstractTableModel {
        private final String[] headers = {"覆盖", "差异", "对象编码", "对象", "成员", "本地值", "数据库值"};

        @Override
        public int getRowCount() {
            return changes.size();
        }

        @Override
        public int getColumnCount() {
            return headers.length;
        }

        @Override
        public String getColumnName(int column) {
            return headers[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == 0 ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return column == 0 && changes.get(row).applicable();
        }

        @Override
        public Object getValueAt(int row, int column) {
            BmfDatabaseDiff.Change change = changes.get(row);
            switch (column) {
                case 0:
                    return change.applicable() ? change.selected : null;
                case 1:
                    return change.kind;
                case 2:
                    return change.objectCode;
                case 3:
                    return change.object;
                case 4:
                    return change.member;
                case 5:
                    return change.localValue;
                default:
                    return change.remoteValue;
            }
        }

        @Override
        public void setValueAt(Object value, int row, int column) {
            if (column != 0) return;
            BmfDatabaseDiff.Change change = changes.get(row);
            if (!change.applicable()) return;
            change.selected = Boolean.TRUE.equals(value);
            fireTableCellUpdated(row, column);
        }
    }

    /** 自动换行流式布局：差异类型较多时折行，避免工具栏被裁切。 */
    private static final class WrapLayout extends FlowLayout {
        private Dimension cached;
        private int cachedWidth = -1;

        private WrapLayout(int hgap, int vgap) {
            super(FlowLayout.LEFT, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            int width = target.getWidth();
            if (cached == null || width != cachedWidth) {
                cached = layoutSize(target, true);
                cachedWidth = width;
            }
            return new Dimension(cached);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            return layoutSize(target, false);
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getWidth();
                if (targetWidth <= 0) targetWidth = Integer.MAX_VALUE;
                int hgap = getHgap();
                int vgap = getVgap();
                Insets insets = target.getInsets();
                int maxWidth = targetWidth - insets.left - insets.right - hgap * 2;
                Dimension size = new Dimension(0, 0);
                int rowWidth = 0;
                int rowHeight = 0;
                for (int i = 0; i < target.getComponentCount(); i++) {
                    Component component = target.getComponent(i);
                    if (!component.isVisible()) continue;
                    Dimension dimension = preferred ? component.getPreferredSize() : component.getMinimumSize();
                    if (rowWidth > 0 && rowWidth + dimension.width > maxWidth) {
                        size.width = Math.max(size.width, rowWidth);
                        size.height += rowHeight + vgap;
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth > 0) rowWidth += hgap;
                    rowWidth += dimension.width;
                    rowHeight = Math.max(rowHeight, dimension.height);
                }
                size.width = Math.max(size.width, rowWidth) + insets.left + insets.right + hgap * 2;
                size.height += rowHeight + insets.top + insets.bottom + vgap;
                return size;
            }
        }
    }
}

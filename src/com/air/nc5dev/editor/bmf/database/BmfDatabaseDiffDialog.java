package com.air.nc5dev.editor.bmf.database;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import org.dom4j.Element;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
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
        head.add(mergeAdditions, BorderLayout.CENTER);
        panel.add(head, BorderLayout.NORTH);
        JBTable table = new JBTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JBTable.AUTO_RESIZE_OFF);
        int[] widths = {70, 130, 200, 180, 240, 240};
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

    @Override
    protected void doOKAction() {
        super.doOKAction();
        if (getExitCode() == OK_EXIT_CODE) onApply.accept(this);
    }

    public boolean mergeAdditions() {
        return mergeAdditions.isSelected();
    }

    public List<BmfDatabaseDiff.Change> selected() {
        return BmfDatabaseDiff.selected(changes);
    }

    @Nullable
    @Override
    public JComponent getPreferredFocusedComponent() {
        return getButton(getCancelAction());
    }

    private final class Model extends AbstractTableModel {
        private final String[] headers = {"覆盖", "差异", "对象", "成员", "本地值", "数据库值"};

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
                    return change.object;
                case 3:
                    return change.member;
                case 4:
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
}

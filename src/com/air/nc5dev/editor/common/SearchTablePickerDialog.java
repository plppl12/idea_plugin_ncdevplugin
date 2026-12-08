package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.SearchTextField;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Searchable flat reference picker with the same shell as BmfLcdpReferencePicker. */
public final class SearchTablePickerDialog extends DialogWrapper {
    private static final String[] COLUMNS = {"编码", "名称", "位置"};

    private final Project project;
    private final String title;
    private final List<PickerItem> source;
    private final boolean multi;
    private final SearchTextField search;
    private final JBLabel status;
    private final JButton reload;
    private final Timer searchDelay;
    private final AbstractTableModel rows;
    private final JBTable table;
    private List<PickerItem> visible;
    private List<PickerItem> selected;

    /** Creates a picker over a generic static item list. */
    public SearchTablePickerDialog(Project project, String title, List<PickerItem> items, boolean multi) {
        super(project);
        this.project = project;
        this.title = title == null ? "选择" : title;
        this.source = SearchPickers.fromItems(items);
        this.multi = multi;
        this.visible = this.source;
        this.selected = Collections.emptyList();
        this.search = new SearchTextField(false);
        this.status = new JBLabel();
        this.reload = new JButton("重新加载");
        this.searchDelay = new Timer(130, event -> filter());
        this.rows = new TableRows();
        this.table = new JBTable(rows);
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
            if (table.getRowCount() > 0) {
                table.setRowSelectionInterval(0, 0);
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
        JPanel top = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        top.add(search, BorderLayout.CENTER);
        top.add(reload, BorderLayout.EAST);
        table.setSelectionMode(multi
                ? ListSelectionModel.MULTIPLE_INTERVAL_SELECTION
                : ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(140);
        table.getColumnModel().getColumn(1).setPreferredWidth(230);
        table.getColumnModel().getColumn(2).setPreferredWidth(300);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !isDisposed()) {
                getOKAction().setEnabled(!getSelectedItems().isEmpty());
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1 && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0 && !getSelectedItems().isEmpty()) {
                    doOKAction();
                }
            }
        });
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

    /** Returns the currently selected items; callers normally write back item.key(). */
    public List<PickerItem> getSelectedItems() {
        int[] rows = table.getSelectedRows();
        List<PickerItem> result = new ArrayList<>();
        for (int row : rows) {
            int modelRow = table.convertRowIndexToModel(row);
            if (modelRow >= 0 && modelRow < visible.size()) {
                result.add(visible.get(modelRow));
            }
        }
        return result;
    }

    private void filter() {
        if (isDisposed()) {
            return;
        }
        table.clearSelection();
        visible = SearchPickers.filterTable(source, search.getText());
        rows.fireTableDataChanged();
        status.setText(visible.isEmpty() ? "没有匹配记录" : visible.size() + " 条记录");
        getOKAction().setEnabled(false);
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

    private final class TableRows extends AbstractTableModel {
        @Override
        public int getRowCount() {
            return visible.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return String.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            PickerItem item = visible.get(row);
            if (column == 0) {
                return item.key();
            }
            if (column == 1) {
                return item.label();
            }
            return item.detail();
        }
    }
}

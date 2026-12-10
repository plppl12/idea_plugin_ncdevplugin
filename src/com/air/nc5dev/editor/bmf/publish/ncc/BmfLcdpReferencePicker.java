package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.SearchTextField;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

public final class BmfLcdpReferencePicker extends DialogWrapper {
    private static final String[] COLUMNS = {"编码", "名称", "位置", "实体"};
    private final Project project;
    private final NCDataSourceVO source;
    private final BmfLcdpReferences.Kind kind;
    private final String component;
    private final SearchTextField search = new SearchTextField(false);
    private final JBLabel status = new JBLabel();
    private final JButton reload = new JButton("重新加载");
    private final Timer searchDelay = new Timer(130, event -> filter());
    private List<BmfLcdpReferences.Choice> choices = List.of();
    private List<BmfLcdpReferences.Choice> visible = List.of();
    private final AbstractTableModel rows = new AbstractTableModel() {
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
            var choice = visible.get(row);
            if (column == 0) {
                return choice.code;
            }
            if (column == 1) {
                return choice.name;
            }
            return choice.path.isEmpty() || choice.path.equals(choice.name) ? choice.scope : choice.path;
        }
    };
    private final JBTable table = new JBTable(rows);

    BmfLcdpReferencePicker(Project project, NCDataSourceVO source, BmfLcdpReferences.Kind kind, String component,
                           String title) {
        super(project);
        this.project = project;
        this.source = source;
        this.kind = kind;
        this.component = component;
        searchDelay.setRepeats(false);
        setTitle(title);
        setOKButtonText("选择");
        init();
        getOKAction().setEnabled(false);
        javax.swing.SwingUtilities.invokeLater(() -> {
            if (!isDisposed()) {
                load();
            }
        });
    }

    @Override
    protected JComponent createCenterPanel() {
        search.getTextEditor().getEmptyText().setText("搜索编码、名称、上级路径或主键");
        search.getTextEditor().addActionListener(event -> {
            if (reload.isEnabled()) {
                searchDelay.stop();
                filter();
                if (table.getRowCount() > 0) {
                    table.setRowSelectionInterval(0, 0);
                    table.requestFocusInWindow();
                }
            }
        });
        search.addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                if (reload.isEnabled()) {
                    searchDelay.restart();
                }
            }
        });
        reload.addActionListener(event -> load());
        JPanel top = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        top.add(search, BorderLayout.CENTER);
        top.add(reload, BorderLayout.EAST);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(140);
        table.getColumnModel().getColumn(1).setPreferredWidth(230);
        table.getColumnModel().getColumn(2).setPreferredWidth(100);
        //  table.getColumnModel().getColumn(3).setPreferredWidth(300);
        table.getSelectionModel().addListSelectionListener(event -> getOKAction().setEnabled(selection() != null));
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1 && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0 && selection() != null) {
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

    @Override
    public JComponent getPreferredFocusedComponent() {
        return search.getTextEditor();
    }

    BmfLcdpReferences.Choice selection() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }
        int modelRow = table.convertRowIndexToModel(row);
        return modelRow < visible.size() ? visible.get(modelRow) : null;
    }

    private void load() {
        searchDelay.stop();
        choices = List.of();
        filter();
        reload.setEnabled(false);
        status.setText("正在读取 " + source.getDataSourceName() + "…");
        new Task.Backgroundable(project, getTitle(), false) {
            private List<BmfLcdpReferences.Choice> loaded;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(source)) {
                    loaded = BmfLcdpReferences.load(connection, kind, component);
                } catch (java.sql.SQLException error) {
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                if (!isDisposed()) {
                    choices = loaded;
                    reload.setEnabled(true);
                    filter();
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                if (!isDisposed()) {
                    reload.setEnabled(true);
                    status.setText("读取参照失败 · " + error.getMessage());
                }
            }
        }.queue();
    }

    private void filter() {
        table.clearSelection();
        visible = BmfLcdpReferences.search(choices, search.getText());
        rows.fireTableDataChanged();
        status.setText(visible.isEmpty() ? "没有匹配记录" : visible.size() + " 条记录");
    }

    public static final class Field extends JPanel {
        private final TextFieldWithBrowseButton input = new TextFieldWithBrowseButton();
        private final JButton clear = new JButton("清空");
        private String value = "";
        private String hint = "";

        Field() {
            super(new BorderLayout(JBUI.scale(4), 0));
            input.getTextField().setColumns(24);
            input.getTextField().setEditable(false);
            clear.setEnabled(false);
            add(input, BorderLayout.CENTER);
            add(clear, BorderLayout.EAST);
        }

        void bind(Runnable browse, Runnable cleared) {
            input.addActionListener(event -> browse.run());
            clear.addActionListener(event -> {
                setText("");
                cleared.run();
            });
        }

        String getText() {
            return value;
        }

        void setText(String value) {
            setValue(value, value);
        }

        void setValue(String value, String label) {
            this.value = value == null ? "" : value;
            input.setText(label == null || label.isBlank() ? this.value : label);
            // 回填参照时保留格式提示，避免当前值把录入格式覆盖掉。
            input.setToolTipText(hint.isBlank() ? input.getText()
                    : hint + (input.getText().isBlank() ? "" : "（当前：" + input.getText() + "）"));
            clear.setEnabled(input.isEnabled() && !this.value.isBlank());
        }

        void setReferenceEnabled(boolean enabled) {
            input.setEnabled(enabled);
            clear.setEnabled(enabled && !value.isBlank());
        }

        /** 参照字段由外层面板承接悬浮提示，内部文本框同步设置，避免被自身提示覆盖。 */
        void setReferenceTooltip(String tip) {
            this.hint = tip == null ? "" : tip;
            input.setToolTipText(hint.isBlank() ? input.getText()
                    : hint + (input.getText().isBlank() ? "" : "（当前：" + input.getText() + "）"));
            setToolTipText(hint);
        }
    }
}

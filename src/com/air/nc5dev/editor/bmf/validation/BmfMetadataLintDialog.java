package com.air.nc5dev.editor.bmf.validation;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import org.dom4j.Element;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JPanel;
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
 * 元数据体检结果：按级别列出问题，双击定位到画板对象，"一键修复"处理可自动修复项。
 */
public final class BmfMetadataLintDialog extends DialogWrapper {
    private final List<BmfMetadataLint.Issue> issues;
    private final BiConsumer<Element, Element> locate;
    private final Consumer<List<BmfMetadataLint.Issue>> fix;
    private final TableModel model = new TableModel();

    private BmfMetadataLintDialog(Project project, List<BmfMetadataLint.Issue> issues,
                                  BiConsumer<Element, Element> locate,
                                  Consumer<List<BmfMetadataLint.Issue>> fix) {
        super(project);
        setModal(false);
        this.issues = issues;
        this.locate = locate;
        this.fix = fix;
        setTitle("元数据体检");
        setOKButtonText("修复可自动修复项（" + fixable().size() + "）");
        setCancelButtonText("关闭");
        getOKAction().setEnabled(!fixable().isEmpty());
        init();
    }

    public static void open(Project project, List<BmfMetadataLint.Issue> issues, BiConsumer<Element, Element> locate,
                     Consumer<List<BmfMetadataLint.Issue>> fix) {
        new BmfMetadataLintDialog(project, issues, locate, fix).show();
    }

    private List<BmfMetadataLint.Issue> fixable() {
        List<BmfMetadataLint.Issue> result = new ArrayList<>();
        for (BmfMetadataLint.Issue issue : issues) {
            if (issue.fixable()) result.add(issue);
        }
        return result;
    }

    @Override
    protected JComponent createCenterPanel() {
        long errors = issues.stream().filter(issue -> issue.severity == BmfMetadataLint.Severity.ERROR).count();
        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        panel.add(new JBLabel("共 " + issues.size() + " 项 · 错误 " + errors + " · 建议 " + (issues.size() - errors)
                + " · 可自动修复 " + fixable().size() + "（双击一行定位到画板）"), BorderLayout.NORTH);
        JBTable table = new JBTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JBTable.AUTO_RESIZE_OFF);
        table.getColumnModel().getColumn(0).setPreferredWidth(JBUI.scale(60));
        table.getColumnModel().getColumn(1).setPreferredWidth(JBUI.scale(220));
        table.getColumnModel().getColumn(2).setPreferredWidth(JBUI.scale(360));
        table.getColumnModel().getColumn(3).setPreferredWidth(JBUI.scale(260));
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() < 2) return;
                int row = table.rowAtPoint(event.getPoint());
                if (row < 0) return;
                BmfMetadataLint.Issue issue = issues.get(table.convertRowIndexToModel(row));
                if (locate != null) locate.accept(issue.node, issue.field);
            }
        });
        JBScrollPane scroll = new JBScrollPane(table);
        panel.add(scroll, BorderLayout.CENTER);
        panel.setPreferredSize(JBUI.size(980, 560));
        if (issues.isEmpty()) {
            panel.removeAll();
            panel.add(new JBLabel("没有发现建表/Java 生成相关的问题。"), BorderLayout.CENTER);
        }
        return panel;
    }

    @Override
    protected void doOKAction() {
        List<BmfMetadataLint.Issue> fixes = fixable();
        if (fixes.isEmpty() || fix == null) {
            super.doOKAction();
            return;
        }
        fix.accept(fixes);
        super.doOKAction();
    }

    @Nullable
    @Override
    public JComponent getPreferredFocusedComponent() {
        return getButton(getCancelAction());
    }

    private final class TableModel extends AbstractTableModel {
        private final String[] headers = {"级别", "对象", "问题", "建议"};

        @Override
        public int getRowCount() {
            return issues.size();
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
        public Object getValueAt(int row, int column) {
            BmfMetadataLint.Issue issue = issues.get(row);
            switch (column) {
                case 0:
                    return issue.severity.label + (issue.fixable() ? " · 可修复" : "");
                case 1:
                    return issue.object;
                case 2:
                    return issue.message;
                default:
                    return issue.hint;
            }
        }
    }
}

package com.air.nc5dev.editor.bmf.ddl;

import com.air.nc5dev.ui.DialogForm;
import com.air.nc5dev.ui.TemporaryDatabaseDialog;
import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.editor.common.SwingDefaults;
import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.editor.database.DatabaseTargetPicker;
import com.air.nc5dev.util.jdbc.ConnectionUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextArea;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 执行建表/升级前的确认框：选择脚本方言与数据源，并决定已存在的表是否走增量升级。 <br>
 * 方言可在这里直接切，切换后重建计划并执行对应方言的 SQL，六种主流数据库都支持直连执行。
 */
public final class BmfDdlDialog extends DialogWrapper {
    // 主题缺少 Swing UI 委托时先补齐，避免字段初始化器里的下拉框构造期抛 Error。
    static {
        SwingDefaults.install();
    }

    private final Project project;
    /** 按方言重建建表计划；为空表示只能执行当前方言。 */
    private final Function<BmfDdlDialect, BmfDdlPlan> planner;
    private final List<NCDataSourceVO> sources;
    private final JButton selector = new JButton();
    private final JBLabel target = new JBLabel();
    private final ComboBox<BmfDdlDialect> dialects = new ComboBox<>(BmfDdlDialect.values());
    private final JBTextArea tables = new JBTextArea();
    private final JBLabel hint = new JBLabel();
    private final JBCheckBox upgrade = new JBCheckBox("已存在的表执行增量升级（ADD / MODIFY，不删列）", true);
    private BmfDdlPlan plan;
    private NCDataSourceVO source;
    /** 代码里同步下拉选项时置位，避免触发重复重建。 */
    private boolean syncing;

    private BmfDdlDialog(Project project, BmfDdlPlan plan, Function<BmfDdlDialect, BmfDdlPlan> planner) {
        super(project);
        this.project = project;
        this.plan = plan;
        this.planner = planner;
        sources = NCPropXmlUtil.readDataSources(project);
        int index = NCPropXmlUtil.getDefaultDataSourceIndex(project, sources);
        select(index < 0 ? null : sources.get(index), false);
        dialects.setSelectedItem(plan.dialect());
        setTitle("确认执行 " + plan.dialect().label() + " 建表语句");
        setOKButtonText("确认执行");
        setCancelButtonText("取消");
        getOKAction().putValue(DEFAULT_ACTION, Boolean.FALSE);
        getCancelAction().putValue(DEFAULT_ACTION, Boolean.TRUE);
        init();
    }

    /**
     * 打开执行确认框。planner 用于在执行框里切换方言时重建计划；传 null 则只执行当前方言。
     */
    public static void open(Project project, BmfDdlPlan plan, Function<BmfDdlDialect, BmfDdlPlan> planner, Action action) {
        BmfDdlDialog confirmation;
        try {
            confirmation = new BmfDdlDialog(project, plan, planner);
        } catch (RuntimeException error) {
            notice(project, error.getMessage(), "读取数据源失败");
            return;
        }
        if (!confirmation.showAndGet()) return;
        BmfDdlPlan executePlan = confirmation.plan;
        NCDataSourceVO source = confirmation.source;
        boolean upgradeExisting = confirmation.upgrade.isSelected();
        action.setEnabled(false);
        new Task.Backgroundable(project, "执行 " + executePlan.dialect().label() + " 建表语句", true) {
            private final List<String> created = new ArrayList<>();
            private final List<String> upgraded = new ArrayList<>();

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = DatabaseTargetPicker.dialect(source) == null
                        ? ConnectionUtil.getConn(source) : DatabaseConnections.connect(source)) {
                    executePlan.execute(connection, indicator, created, upgraded, upgradeExisting);
                } catch (ProcessCanceledException canceled) {
                    throw canceled;
                } catch (Exception error) {
                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                List<String> lines = new ArrayList<>();
                if (!created.isEmpty()) lines.add("已创建 " + created.size() + " 张表：" + String.join("、", created));
                if (!upgraded.isEmpty()) lines.add("已升级 " + upgraded.size() + " 张表：\n" + String.join("\n", upgraded));
                notice(project, lines.isEmpty() ? "没有需要执行的变更" : String.join("\n\n", lines),
                        "建表完成（" + executePlan.dialect().label() + "）");
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                LogUtil.error("执行建表语句失败", error);
                notice(project, error.getMessage() + doneMessage(), "建表失败");
            }

            @Override
            public void onCancel() {
                notice(project, "已停止后续建表语句" + doneMessage(), "建表取消");
            }

            @Override
            public void onFinished() {
                action.setEnabled(true);
            }

            /** 失败/取消时说明已经落库的部分（DDL 通常隐式提交，无法回滚）。 */
            private String doneMessage() {
                List<String> lines = new ArrayList<>();
                if (!created.isEmpty()) lines.add("已创建（会保留）：" + String.join("、", created));
                if (!upgraded.isEmpty()) lines.add("已升级（会保留）：" + String.join("、", upgraded));
                return lines.isEmpty() ? "\n没有已确认的变更" : "\n" + String.join("\n", lines);
            }
        }.queue();
    }

    @Override
    protected JComponent createCenterPanel() {
        // 选择明确的数据源后才确认执行。 Confirm against an explicit configured or temporary source.
        selector.addActionListener(event -> {
            JPopupMenu menu = new JPopupMenu();
            for (NCDataSourceVO option : sources) {
                JMenuItem item = new JMenuItem(caption(option));
                item.addActionListener(chosen -> select(option));
                menu.add(item);
            }
            if (sources.isEmpty()) {
                JMenuItem empty = new JMenuItem("没有已配置的数据源");
                empty.setEnabled(false);
                menu.add(empty);
            }
            menu.show(selector, 0, selector.getHeight());
        });
        dialects.addActionListener(event -> switchDialect());
        dialects.setEnabled(planner != null);

        DialogForm form = new DialogForm();
        form.addField("脚本方言", dialects);
        form.addField("数据源", selector, TemporaryDatabaseDialog.button(project, this::select));
        form.addField("连接目标", target);
        tables.setText(plan.tableNames());
        tables.setLineWrap(true);
        tables.setEditable(false);
        form.addStackedField("待建/待升级表", DialogForm.scroll(tables));
        form.addRow(upgrade);
        updateHint();
        form.addRow(hint);
        return form;
    }

    /** 切换方言：重建计划并刷新标题、表清单和执行提示。 */
    private void switchDialect() {
        if (syncing) return;
        BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
        if (dialect == null || planner == null || dialect == plan.dialect()) return;
        try {
            plan = planner.apply(dialect);
            tables.setText(plan.tableNames());
            setTitle("确认执行 " + dialect.label() + " 建表语句");
            updateHint();
        } catch (RuntimeException error) {
            notice(project, "无法按 " + dialect.label() + " 生成建表语句：\n" + error.getMessage(), "方言切换失败");
            syncing = true;
            dialects.setSelectedItem(plan.dialect());
            syncing = false;
        }
    }

    private void updateHint() {
        hint.setText("将按 " + plan.dialect().label() + " 语法执行；DDL 会隐式提交，已有表只有勾选增量升级时才会修改，且不会删除多出的列。");
    }

    @Override
    protected ValidationInfo doValidate() {
        if (source == null || source.getDatabaseUrl() == null || source.getDatabaseUrl().isBlank()) {
            return new ValidationInfo("请选择或录入数据源", selector);
        }
        BmfDdlDialect actual = BmfDdlDialect.detect(source.getDatabaseUrl());
        if (actual != null && actual != plan.dialect()) {
            return new ValidationInfo("该数据源是 " + actual.label() + "，当前脚本方言是 " + plan.dialect().label()
                    + "；把上面的「脚本方言」切到 " + actual.label() + " 即可执行", dialects);
        }
        return null;
    }

    @Override
    public JComponent getPreferredFocusedComponent() {
        return getButton(getCancelAction());
    }

    private void select(NCDataSourceVO selection) {
        select(selection, true);
    }

    /**
     * 选中数据源。用户主动选择时（alignDialect）顺带把方言对齐到该库，避免忘记切换；
     * 打开弹框时的默认数据源不对齐，保留用户在预览框里选的方言。
     */
    private void select(NCDataSourceVO selection, boolean alignDialect) {
        source = selection;
        selector.setText(caption(selection));
        String url = selection == null ? "" : selection.getDatabaseUrl();
        int host = url == null ? -1 : url.lastIndexOf('@');
        if (host < 0) target.setText(url == null || url.isBlank() ? "—" : url);
        else target.setText(url.substring(host + 1).split("\\?", 2)[0]);
        BmfDdlDialect actual = BmfDdlDialect.detect(url);
        if (alignDialect && actual != null && actual != plan.dialect() && planner != null) {
            syncing = true;
            dialects.setSelectedItem(actual);
            syncing = false;
            try {
                plan = planner.apply(actual);
                tables.setText(plan.tableNames());
                setTitle("确认执行 " + actual.label() + " 建表语句");
                updateHint();
            } catch (RuntimeException error) {
                syncing = true;
                dialects.setSelectedItem(plan.dialect());
                syncing = false;
            }
        }
    }

    private static String caption(NCDataSourceVO source) {
        return source == null ? "选择数据源…" : source.getDataSourceName() + " / " + source.getUser();
    }

    /** 非模态提示框：替代模态 Messages.showErrorDialog/showInfoMessage，不阻断流程。 */
    private static void notice(Project project, String message, String title) {
        DialogWrapper dialog = new DialogWrapper(project) {
            {
                setModal(false);
                setTitle(title);
                setOKButtonText("确定");
                init();
            }

            @Override
            protected JComponent createCenterPanel() {
                JPanel panel = new JPanel(new java.awt.BorderLayout(0, JBUI.scale(6)));
                JBTextArea area = new JBTextArea(message == null ? "" : message);
                area.setEditable(false);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                panel.add(new JScrollPane(area), java.awt.BorderLayout.CENTER);
                return panel;
            }

            @Override
            protected Action[] createActions() {
                return new Action[]{getOKAction()};
            }
        };
        dialog.show();
    }
}

package com.air.nc5dev.editor.bmf.publish.metadata;

import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;

import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.editor.common.SwingDefaults;
import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.editor.database.DatabaseTargetPicker;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * 展示同一份可执行计划，复制或取消都不会触发写入。
 * Present one exact write plan. Copy and cancel never execute it.
 */
public final class BmfDatabaseOperationDialog extends DialogWrapper {
    // 主题缺少 Swing UI 委托时先补齐，避免字段初始化器里的下拉框构造期抛 Error。
    static {
        SwingDefaults.install();
    }

    private static final String MDP_PATH = "nc.bmf.official.mdp.eclipse";
    private final NCDataSourceVO source;
    private final BmfOfficialOperations.Prepared prepared;
    private final String target;
    private final ComboBox<BmfDdlDialect> dialects = new ComboBox<>(BmfDdlDialect.values());
    private final JBTextArea sql = new JBTextArea();

    private BmfDatabaseOperationDialog(Project project, BmfOfficialOperations.Operation operation,
                                       NCDataSourceVO source, BmfOfficialOperations.Prepared prepared, String target) {
        super(project);
        this.source = source;
        this.prepared = prepared;
        this.target = target;
        dialects.setSelectedItem(BmfDdlDialect.from(prepared.dialect));
        setTitle(title("确认" + operation.label, target));
        setOKButtonText("直接执行");
        setCancelButtonText("取消");
        getOKAction().putValue(DEFAULT_ACTION, Boolean.FALSE);
        getCancelAction().putValue(DEFAULT_ACTION, Boolean.TRUE);
        init();
    }

    public static String targetLabel(String displayName, String name, String fileName) {
        if (displayName.isBlank()) return name.isBlank() ? fileName : name;
        return name.isBlank() ? displayName : displayName + " " + name;
    }

    private static String title(String action, String target) {
        return action + ": " + target;
    }

    public static void open(Project project, VirtualFile file, BmfOfficialOperations.Operation operation, String target,
                     BooleanSupplier active, BooleanSupplier unsaved, BiConsumer<String, String> completed) {
        String previewErrorTitle = title(operation.label + "预览失败", target);
        try {
            if (rejectUnsaved(project, file, operation, target, unsaved)) return;
            DatabaseTargetPicker databases = new DatabaseTargetPicker(project);
            if (databases.getItemCount() == 0) {
                notice(project, "请先在 NC HOME 配置中设置支持的数据库数据源", previewErrorTitle);
                return;
            }
            DialogWrapper selection = new DialogWrapper(project) {
                {
                    setTitle(title("选择发布目标", target));
                    setOKButtonText("生成预览");
                    init();
                }

                @Override
                protected JComponent createCenterPanel() {
                    return com.intellij.util.ui.FormBuilder.createFormBuilder()
                            .addLabeledComponent("数据库数据源", databases).getPanel();
                }

                @Override
                protected com.intellij.openapi.ui.ValidationInfo doValidate() {
                    return databases.source() == null ? new com.intellij.openapi.ui.ValidationInfo(
                            "请选择用于发布的数据源", databases) : null;
                }
            };
            if (!selection.showAndGet()) return;
            NCDataSourceVO source = databases.source();
            Path eclipse = vendorDirectory(project);
            if (eclipse == null || rejectUnsaved(project, file, operation, target, unsaved)) return;
            byte[] saved = file.contentsToByteArray();
            new Task.Backgroundable(project, title("只读预览 · " + operation.label, target), true) {
                private BmfOfficialOperations.Prepared prepared;

                @Override
                public void run(@NotNull ProgressIndicator indicator) {
                    try (var connection = DatabaseConnections.connect(source)) {
                        prepared = new BmfOfficialOperations().prepare(connection, eclipse, file.getName(), saved,
                                operation, indicator);
                    } catch (ProcessCanceledException canceled) {
                        throw canceled;
                    } catch (Exception | LinkageError error) {
                        throw new IllegalStateException(detail(error), error);
                    }
                }

                @Override
                public void onSuccess() {
                    String savedTarget = targetLabel(prepared.displayName, prepared.code, file.getName());
                    if (active.getAsBoolean() && !rejectUnsaved(project, file, operation, savedTarget, unsaved)
                            && new BmfDatabaseOperationDialog(project, operation, source, prepared, savedTarget).showAndGet()
                            && !rejectUnsaved(project, file, operation, savedTarget, unsaved)) {
                        execute(project, file, saved, source, prepared, operation, savedTarget, active, completed);
                    }
                }

                @Override
                public void onThrowable(@NotNull Throwable error) {
                    report(project, previewErrorTitle, error);
                }
            }.queue();
        } catch (Exception error) {
            report(project, previewErrorTitle, error);
        }
    }

    public static void publishBusinessModel(Project project, VirtualFile file, String target, BooleanSupplier active,
                                            BooleanSupplier unsaved, BiConsumer<String, String> completed) {
        open(project, file, BmfOfficialOperations.Operation.PUBLISH, target, active, unsaved, completed);
    }

    @Override
    protected com.intellij.openapi.ui.ValidationInfo doValidate() {
        if (dialects.getSelectedItem() == BmfDdlDialect.from(prepared.dialect)) return null;
        return new com.intellij.openapi.ui.ValidationInfo("直接执行时请选择目标数据库的方言 · " + prepared.dialect,
                dialects);
    }

    private static Path vendorDirectory(Project project) {
        PropertiesComponent properties = PropertiesComponent.getInstance(project);
        Path directory = Path.of(properties.getValue(MDP_PATH, BmfOfficialOperations.VENDOR_HOME));
        if (Files.isDirectory(directory.resolve("dropins/Yonyou/plugins"))) return directory;
        final var descriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor();
        descriptor.setTitle("选择 YonBuilder 的 Eclipse 目录");
        VirtualFile chosen = FileChooser.chooseFile(descriptor, project, null);
        if (chosen == null) return null;
        properties.setValue(MDP_PATH, chosen.getPath());
        return chosen.toNioPath();
    }

    private static void execute(Project project, VirtualFile file, byte[] saved, NCDataSourceVO source,
                                BmfOfficialOperations.Prepared prepared, BmfOfficialOperations.Operation operation,
                                String target, BooleanSupplier active, BiConsumer<String, String> completed) {
        new Task.Backgroundable(project, title(operation.label, target), true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    if (!file.isValid() || !Arrays.equals(saved, file.contentsToByteArray())) {
                        throw new IllegalStateException("本地元数据文件已在确认期间变化，请重新预览");
                    }
                    try (var connection = DatabaseConnections.connect(source)) {
                        prepared.execute(connection, indicator);
                    }
                } catch (ProcessCanceledException canceled) {
                    throw canceled;
                } catch (Exception error) {
                    throw new IllegalStateException(detail(error), error);
                }
            }

            @Override
            public void onSuccess() {
                String result = (operation == BmfOfficialOperations.Operation.DELETE ? "删除完成" : "发布完成") + " · " + target;
                LogUtil.tryInfo(result + " · " + prepared.plan.size() + " 条语句");
                if (active.getAsBoolean()) completed.accept(result, target);
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                report(project, title(operation.label + "失败", target), error);
            }
        }.queue();
    }

    private static boolean rejectUnsaved(Project project, VirtualFile file, BmfOfficialOperations.Operation operation,
                                         String target, BooleanSupplier unsaved) {
        if (operation == BmfOfficialOperations.Operation.DELETE) return false;
        // 画板、联动 XML 和普通文本编辑器的未保存内容都不能发布。
        // Block publication for unsaved canvas, linked XML and plain editor changes.
        FileDocumentManager manager = FileDocumentManager.getInstance();
        var text = manager.getCachedDocument(file);
        if (!unsaved.getAsBoolean() && (text == null || !manager.isDocumentUnsaved(text))) return false;
        notice(project, file.getExtension().toUpperCase(java.util.Locale.ROOT)
                + " 有未保存的修改，请先按 Ctrl+S 保存，再发布元数据。", title(operation.label, target));
        return true;
    }

    /** 非模态提示框：替代模态 Messages.showWarningDialog/showErrorDialog，不阻断流程。 */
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
                JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(6)));
                JBTextArea area = new JBTextArea(message == null ? "" : message);
                area.setEditable(false);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                panel.add(new JBScrollPane(area), BorderLayout.CENTER);
                return panel;
            }

            @Override
            protected Action[] createActions() {
                return new Action[]{getOKAction()};
            }
        };
        dialog.show();
    }

    private static String detail(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) current = current.getCause();
        return Objects.toString(current.getMessage(), current.getClass().getSimpleName());
    }

    private static void report(Project project, String title, Throwable error) {
        LogUtil.error(title, error);
        notice(project, detail(error), title);
    }

    @Override
    protected Action[] createActions() {
        return new Action[]{getOKAction(), new AbstractAction("复制完整 SQL 脚本") {
            @Override
            public void actionPerformed(ActionEvent event) {
                CopyPasteManager.getInstance().setContents(new StringSelection(sql.getText()));
                close(CANCEL_EXIT_CODE);
                LogUtil.tryInfo("已复制元数据 SQL · " + prepared.plan.size() + " 条语句");
            }
        }, getCancelAction()};
    }

    @Override
    public JComponent getPreferredFocusedComponent() {
        return getButton(getCancelAction());
    }

    @Override
    protected JComponent createCenterPanel() {
        JPanel view = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        String databaseVersions = prepared.snapshot.stream().map(row -> Objects.toString(row.get(0), "未知"))
                .distinct().collect(Collectors.joining("、"));
        JPanel head = new JPanel(new BorderLayout(0, JBUI.scale(6)));
        head.add(new JBLabel("数据源 " + source.getDataSourceName() + " / " + source.getUser() + "   ·   组件 "
                + target + "  (" + prepared.id + ")   ·   文件版本 " + prepared.version
                + "   ·   数据库版本 " + (databaseVersions.isEmpty() ? "未发布" : databaseVersions)), BorderLayout.NORTH);
        JPanel picker = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        picker.add(new JBLabel("脚本方言"), BorderLayout.WEST);
        picker.add(dialects, BorderLayout.CENTER);
        head.add(picker, BorderLayout.SOUTH);
        view.add(head, BorderLayout.NORTH);

        sql.setRows(22);
        sql.setColumns(100);
        sql.setEditable(false);
        dialects.addActionListener(event -> refreshScript());
        refreshScript();
        view.add(new JBScrollPane(sql), BorderLayout.CENTER);
        view.add(new JBLabel("共 " + prepared.plan.size() + " 条写入语句，源自已保存的 BMF。"), BorderLayout.SOUTH);
        return view;
    }

    /** 方言切换后重绘脚本；语句本身是同一份 DML。 */
    private void refreshScript() {
        BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
        sql.setText(prepared.script(dialect));
        sql.setCaretPosition(0);
    }
}

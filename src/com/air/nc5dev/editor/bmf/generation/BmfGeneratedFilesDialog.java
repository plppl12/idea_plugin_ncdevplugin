package com.air.nc5dev.editor.bmf.generation;

import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialog;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlPlan;
import com.air.nc5dev.editor.common.SwingDefaults;

import com.air.nc5dev.util.FilePickUtil;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.util.ui.JBUI;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 生成物预览：Java 源码多文件（可切 Lombok/生成范围），或按方言生成的建表脚本（可切方言、导出、直接执行）。
 */
public final class BmfGeneratedFilesDialog extends DialogWrapper {
    // 主题缺少 Swing UI 委托时先补齐，避免字段初始化器里的下拉框构造期抛 Error。
    static {
        SwingDefaults.install();
    }

    /** Java 源码生成选项。 */
    public static final class Options {
        public final boolean lombok;
        public final boolean all;

        Options(boolean lombok, boolean all) {
            this.lombok = lombok;
            this.all = all;
        }
    }

    private final Project project;
    /** 元数据文件：决定「生成文件」写到哪个模块的 src/public。 */
    private final VirtualFile metadata;
    private Map<String, String> files = new LinkedHashMap<>();
    /** 非空表示这是建表脚本预览：按方言即时重建计划。 */
    private final Function<BmfDdlDialect, BmfDdlPlan> plans;
    /** 非空表示这是 Java 源码预览：按选项即时重建源码。 */
    private final Function<Options, Map<String, String>> sources;
    private final String baseName;
    private final boolean hasCurrent;
    private final ComboBox<BmfDdlDialect> dialects = new ComboBox<>(BmfDdlDialect.values());
    private final ComboBox<String> scopes = new ComboBox<>();
    private final JBCheckBox lombok = new JBCheckBox("使用 Lombok（@Getter/@Setter，不生成 get/set 方法）");
    private final JComboBox<String> names = new JComboBox<>();
    private final JBTextArea preview = new JBTextArea();
    private BmfDdlPlan plan;

    /** Java 源码预览。hasCurrent=true 时「生成范围」默认当前选中，否则只有「全部」。 */
    public BmfGeneratedFilesDialog(Project project, String title, Function<Options, Map<String, String>> sources,
                            boolean hasCurrent, String currentLabel, VirtualFile metadata) {
        super(project);
        setModal(false);
        this.project = project;
        this.plans = null;
        this.sources = sources;
        this.baseName = null;
        this.hasCurrent = hasCurrent;
        this.metadata = metadata;
        if (hasCurrent) scopes.addItem("当前选中：" + currentLabel);
        scopes.addItem("全部");
        setTitle(title);
        setOKButtonText("导出生成文件…");
        setCancelButtonText("关闭");
        init();
        refreshJava();
    }

    /** 建表脚本预览。 */
    public BmfGeneratedFilesDialog(Project project, String baseName, Function<BmfDdlDialect, BmfDdlPlan> plans) {
        super(project);
        setModal(false);
        this.project = project;
        this.plans = plans;
        this.sources = null;
        this.baseName = baseName;
        this.hasCurrent = false;
        this.metadata = null;
        setTitle("生成建表语句");
        setOKButtonText("导出脚本…");
        setCancelButtonText("关闭");
        init();
        refreshDdl();
    }

    @Override
    protected Action[] createActions() {
        if (plans == null) return super.createActions();
        // 建表预览添加单独的执行入口，仍保留原有导出和复制。
        // Add an execution action to DDL previews while keeping export and clipboard actions available.
        Action execute = new AbstractAction("直接执行") {
            @Override
            public void actionPerformed(ActionEvent event) {
                // 执行框里也能切方言：切换后按新方言重建计划并执行对应 SQL。
                if (plan != null) BmfDdlDialog.open(project, plan, plans, this);
            }
        };
        return new Action[]{getOKAction(), execute, getCancelAction()};
    }

    @Override
    protected JComponent createCenterPanel() {
        preview.setFont(new Font(Font.MONOSPACED, Font.PLAIN, JBUI.scale(13)));
        preview.setEditable(false);
        if (plans == null) names.addActionListener(event -> showCurrentFile());
        if (plans != null) dialects.addActionListener(event -> refreshDdl());
        if (sources != null) {
            scopes.addActionListener(event -> refreshJava());
            lombok.addActionListener(event -> refreshJava());
        }
        JButton copy = new JButton("复制当前内容");
        copy.addActionListener(event -> CopyPasteManager.getInstance().setContents(new StringSelection(preview.getText())));
        JButton generate = new JButton("生成文件");
        generate.setToolTipText("把全部生成文件直接写入元数据所在模块的 src/public，已存在同名文件时提示是否覆盖");
        generate.addActionListener(event -> writeToModule());

        JPanel fileRow = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        if (plans != null) {
            JPanel picker = new JPanel(new BorderLayout(JBUI.scale(6), 0));
            picker.add(new JBLabel("目标数据库"), BorderLayout.WEST);
            picker.add(dialects, BorderLayout.CENTER);
            fileRow.add(picker, BorderLayout.CENTER);
        } else {
            fileRow.add(new JBLabel("预览文件"), BorderLayout.WEST);
            fileRow.add(names, BorderLayout.CENTER);
        }
        JPanel actions = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        if (sources != null) actions.add(generate, BorderLayout.WEST);
        actions.add(copy, BorderLayout.EAST);
        fileRow.add(actions, BorderLayout.EAST);

        JPanel top = new JPanel(new BorderLayout(0, JBUI.scale(6)));
        top.add(fileRow, BorderLayout.NORTH);
        if (sources != null) {
            JPanel options = new JPanel(new GridLayout(0, 1, 0, JBUI.scale(4)));
            JPanel scopeRow = new JPanel(new BorderLayout(JBUI.scale(6), 0));
            scopeRow.add(new JBLabel("生成范围"), BorderLayout.WEST);
            scopeRow.add(scopes, BorderLayout.CENTER);
            options.add(scopeRow);
            options.add(lombok);
            top.add(options, BorderLayout.CENTER);
        }

        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JBScrollPane(preview), BorderLayout.CENTER);
        panel.setPreferredSize(JBUI.size(900, 580));
        return panel;
    }

    /** 方言切换后重建计划；建模错误直接显示在预览区，不弹错误框打断操作。 */
    private void refreshDdl() {
        BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
        try {
            plan = plans.apply(dialect == null ? BmfDdlDialect.ORACLE : dialect);
            preview.setText(plan.script());
        } catch (RuntimeException error) {
            plan = null;
            preview.setText("无法生成建表语句：\n" + error.getMessage());
        }
        preview.setCaretPosition(0);
    }

    /** Lombok/生成范围切换后重建 Java 源码。 */
    private void refreshJava() {
        if (sources == null) return;
        boolean all = !hasCurrent || scopes.getSelectedIndex() == scopes.getItemCount() - 1;
        try {
            files = sources.apply(new Options(lombok.isSelected(), all));
            rebuildNames();
            showCurrentFile();
        } catch (RuntimeException error) {
            files = new LinkedHashMap<>();
            names.removeAllItems();
            preview.setText("无法生成 Java 代码：\n" + error.getMessage());
            preview.setCaretPosition(0);
        }
    }

    /** 文件列表随生成范围变化，尽量保留当前选中的文件。 */
    private void rebuildNames() {
        String previous = (String) names.getSelectedItem();
        names.removeAllItems();
        for (String name : files.keySet()) names.addItem(name);
        if (previous != null && files.containsKey(previous)) names.setSelectedItem(previous);
    }

    /** 非模态提示框：替代模态 Messages.showErrorDialog，不阻断流程。 */
    private void notice(String message, String title) {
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

    private void showCurrentFile() {
        if (plans != null) return;
        String name = currentFileName();
        preview.setText(name == null ? "" : files.getOrDefault(name, ""));
        preview.setCaretPosition(0);
    }

    private String currentFileName() {
        if (plans != null) return null;
        Object selected = names.getSelectedItem();
        if (selected != null) return (String) selected;
        return files.keySet().stream().findFirst().orElse(null);
    }

    /** 建表脚本的导出文件名：组件名_方言.sql。 */
    private String ddlFileName() {
        String name = baseName == null ? "" : baseName.replaceAll("[^A-Za-z0-9_-]", "_");
        if (name.isBlank()) name = "metadata";
        BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
        return name + "_" + (dialect == null ? "oracle" : dialect.fileSuffix()) + ".sql";
    }

    @Override
    protected void doOKAction() {
        if (plans != null) {
            exportDdl();
            return;
        }
        exportSources();
    }

    /**
     * 直接写入元数据所在模块的 src/public，不弹目录选择框。
     * 已存在同名文件时先确认：覆盖全部、只写新文件，或取消。
     */
    private void writeToModule() {
        if (files.isEmpty()) {
            notice("当前没有可生成的源码，先修正建模错误。", "生成 Java 文件失败");
            return;
        }
        Path root = BmfJavaOutput.modulePublicDir(project, metadata);
        if (root == null) {
            notice("无法确定元数据所在模块的根目录，请改用「导出生成文件…」手工选择目标目录。", "生成 Java 文件失败");
            return;
        }
        List<String> existing = BmfJavaOutput.existing(root, files);
        boolean overwrite = false;
        if (!existing.isEmpty()) {
            int preview = Math.min(8, existing.size());
            String detail = String.join("\n", existing.subList(0, preview));
            if (existing.size() > preview) detail += "\n… 共 " + existing.size() + " 个同名文件";
            int choice = Messages.showYesNoCancelDialog(getContentPane(),
                    "目标目录已存在同名文件：\n" + root + "\n\n" + detail
                            + "\n\n「覆盖」用新生成的源码替换这些文件；「跳过」只写入不存在的文件。",
                    "是否覆盖已存在的 Java 文件", "覆盖", "跳过", "取消", Messages.getWarningIcon());
            if (choice == Messages.CANCEL) return;
            overwrite = choice == Messages.YES;
        }
        try {
            BmfJavaOutput.Result result = BmfJavaOutput.write(root, files, overwrite);
            notice(summary(result), "生成 Java 文件");
        } catch (BmfJavaOutput.WriteFailure error) {
            notice(error.getMessage(), "生成 Java 文件失败");
        }
    }

    private String summary(BmfJavaOutput.Result result) {
        StringBuilder message = new StringBuilder("已生成 ").append(result.written.size())
                .append(" 个 Java 文件到：\n").append(result.root);
        if (!result.skipped.isEmpty()) {
            message.append("\n\n跳过已存在文件 ").append(result.skipped.size()).append(" 个：\n")
                    .append(String.join("\n", result.skipped));
        }
        return message.append("\n\nIDEA 已刷新该目录，可直接打开编辑。").toString();
    }

    private void exportSources() {
        if (files.isEmpty()) {
            notice("当前没有可导出的源码，先修正建模错误。", "生成文件导出失败");
            return;
        }
        Path root = FilePickUtil.chooseDirectory(getContentPane(), "选择生成文件的目录",
                project.getBasePath() == null ? null : new java.io.File(project.getBasePath()));
        if (root == null) return;
        try {
            // 先检查所有目标，再用 CREATE_NEW 写出，保护同名源文件和 SQL。
            // Preflight all paths and use CREATE_NEW so existing sources and SQL files are preserved.
            for (String path : files.keySet()) {
                Path target = root.resolve(path).normalize();
                if (!target.startsWith(root) || Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    throw new IllegalArgumentException("目标文件已存在或路径无效：" + target);
                }
            }
            for (Map.Entry<String, String> entry : files.entrySet()) {
                Path target = root.resolve(entry.getKey());
                Files.createDirectories(target.getParent());
                Files.writeString(target, entry.getValue(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            }
            super.doOKAction();
        } catch (Exception error) {
            notice(error.getMessage(), "生成文件导出失败");
        }
    }

    private void exportDdl() {
        if (plan == null) {
            notice("当前建模存在错误，先修正后再导出。", "生成文件导出失败");
            return;
        }
        String fileName = ddlFileName();
        Path root = FilePickUtil.chooseDirectory(getContentPane(), "选择脚本导出目录",
                project.getBasePath() == null ? null : new java.io.File(project.getBasePath()));
        if (root == null) return;
        Path target = root.resolve(fileName).normalize();
        try {
            if (!target.startsWith(root) || Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalArgumentException("目标文件已存在或路径无效：" + target);
            }
            Files.writeString(target, preview.getText(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            super.doOKAction();
        } catch (Exception error) {
            notice(error.getMessage(), "生成文件导出失败");
        }
    }
}

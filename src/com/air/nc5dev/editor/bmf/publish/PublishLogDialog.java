package com.air.nc5dev.editor.bmf.publish;

import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.DiffManager;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.fileTypes.FileTypeManager;
import com.intellij.openapi.fileTypes.PlainTextFileType;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Action;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.ListCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 发布窗口（非模态，带页签）。
 *
 * <p>第一个页签固定为「发布步骤」：上方逐条列出发布的完整子步骤，完成打钩 ✓、失败打叉 ✗、
 * 进行中用圆圈标记；下方是带时间戳的发布日志明细。</p>
 *
 * <p>其余页签是原本独立预览窗里的「文件 / 注册 SQL / 删除 SQL」等预览内容，用 IDEA 原生
 * 只读编辑器展示（行号、查找、复制、软换行、语法高亮、滚动一应俱全）。四个发布入口全程
 * 只弹这一个窗口。</p>
 *
 * <p>发布期间禁止关闭（点 X、点按钮、ESC 都拦下），发布结束调用 {@link #finish(String)} 解锁。</p>
 */
public final class PublishLogDialog extends DialogWrapper {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
    private static final String STEP_TAB = "发布步骤";
    private static final Dimension PREFERRED = JBUI.size(920, 560);

    private final Project project;
    private final String baseTitle;
    private final JTabbedPane tabs = new JTabbedPane();

    // 第一个页签：步骤清单 + 日志明细
    private final DefaultListModel<Step> stepModel = new DefaultListModel<>();
    private final JBList<Step> stepList = new JBList<>(stepModel);
    private final JBTextArea area = new JBTextArea(10, 88);

    /** 本窗口创建的原生编辑器，窗口关闭时统一释放。 */
    private final List<Editor> editors = new ArrayList<>();

    private volatile boolean running;

    public PublishLogDialog(@NotNull Project project, String title) {
        super(project, false);
        this.project = project;
        this.baseTitle = title;
        setModal(false);
        setTitle(title);
        setOKButtonText("关闭");
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        stepList.setCellRenderer(new StepRenderer());
        init();
    }

    // ---------------- 发布步骤清单 ----------------

    /** 步骤状态。 */
    public enum StepStatus { WAIT, RUNNING, DONE, FAILED }

    /** 一个发布子步骤。 */
    public static final class Step {
        private final String name;
        private volatile StepStatus status = StepStatus.WAIT;
        private volatile String detail = "";

        public Step(String name) {
            this.name = name;
        }

        public String name() {
            return name;
        }

        public StepStatus status() {
            return status;
        }

        public String detail() {
            return detail;
        }
    }

    private static final class StepRenderer implements ListCellRenderer<Step> {
        private final JLabel label = new JLabel();

        @Override
        public Component getListCellRendererComponent(JList<? extends Step> list, Step value, int index,
                                                      boolean selected, boolean focus) {
            if (value == null) {
                label.setText("");
                label.setIcon(null);
                return label;
            }
            Icon icon;
            switch (value.status) {
                case DONE:
                    icon = AllIcons.Actions.Checked;
                    break;
                case FAILED:
                    icon = AllIcons.General.Error;
                    break;
                case RUNNING:
                    icon = AllIcons.Process.Step_1;
                    break;
                default:
                    icon = AllIcons.Actions.Forward;
            }
            label.setIcon(icon);
            String text = value.name;
            if (value.detail != null && !value.detail.isEmpty()) {
                text = text + " · " + value.detail;
            }
            label.setText(text);
            label.setOpaque(true);
            label.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            label.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            return label;
        }
    }

    /** 初始化步骤清单（按顺序逐条列出）。可从后台线程调用。 */
    public void initSteps(List<String> names) {
        List<String> copy = names == null ? List.of() : new ArrayList<>(names);
        Runnable write = () -> {
            stepModel.clear();
            for (String name : copy) {
                stepModel.addElement(new Step(name));
            }
        };
        invoke(write);
    }

    /** 声明某个步骤完成：打钩 ✓。 */
    public void stepDone(String name) {
        updateStep(name, StepStatus.DONE, null);
    }

    /** 声明某个步骤失败：打叉 ✗，可附失败原因。 */
    public void stepFailed(String name, String detail) {
        updateStep(name, StepStatus.FAILED, detail);
    }

    /** 声明某个步骤正在进行：转圈标记。 */
    public void stepRunning(String name) {
        updateStep(name, StepStatus.RUNNING, null);
    }

    /** 给步骤补充一行详情（不改动状态）。 */
    public void stepDetail(String name, String detail) {
        updateStep(name, null, detail);
    }

    private void updateStep(String name, StepStatus status, String detail) {
        Runnable write = () -> {
            for (int i = 0; i < stepModel.size(); i++) {
                Step step = stepModel.get(i);
                if (!step.name.equals(name)) continue;
                if (status != null) step.status = status;
                if (detail != null) step.detail = detail;
                // 触发重绘。
                stepModel.set(i, step);
                return;
            }
        };
        invoke(write);
    }

    // ---------------- 生命周期 / 日志 ----------------

    /** 进入发布中：禁止关闭窗口。 */
    public void start(String heading) {
        running = true;
        append(heading);
        append("———— 开始 " + LocalTime.now().format(TIME) + " ————");
    }

    /** 追加一行带时间戳的状态文本，可从后台线程安全调用。 */
    public void append(String text) {
        if (text == null || text.isEmpty()) return;
        String line = "[" + LocalTime.now().format(TIME) + "] " + text;
        Runnable write = () -> {
            area.append(line + "\n");
            area.setCaretPosition(area.getDocument().getLength());
        };
        invoke(write);
    }

    /** 发布结束：解锁关闭，并输出结论。 */
    public void finish(String result) {
        running = false;
        append(result);
        append("———— 结束 " + LocalTime.now().format(TIME) + " ————");
    }

    /** 发布成功结束：标题栏追加「发布成功完成!」。 */
    public void finishSuccess(String result) {
        finish(result);
        setTitle(baseTitle + " · 发布成功完成!");
    }

    /** 发布失败结束：标题栏追加「发布失败!」，并把当前进行中的步骤标为失败。 */
    public void finishFailure(String result) {
        running = false;
        Runnable write = () -> {
            for (int i = 0; i < stepModel.size(); i++) {
                Step step = stepModel.get(i);
                if (step.status == StepStatus.RUNNING || step.status == StepStatus.WAIT) {
                    step.status = StepStatus.FAILED;
                    stepModel.set(i, step);
                }
            }
        };
        invoke(write);
        append(result);
        append("———— 结束 " + LocalTime.now().format(TIME) + " ————");
        setTitle(baseTitle + " · 发布失败!");
    }

    /** 发布期间拦截 OK/关闭按钮，发布结束后正常关闭。 */
    @Override
    protected void doOKAction() {
        if (running) return;
        super.doOKAction();
    }

    /** 发布期间拦截 ESC / 取消，发布结束后正常关闭。 */
    @Override
    public void doCancelAction() {
        if (running) return;
        super.doCancelAction();
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        // 第一个页签：上步骤清单、下日志明细。固定分栏比例，避免内容撑大窗口。
        JBScrollPane stepScroll = new JBScrollPane(stepList);
        stepScroll.setPreferredSize(JBUI.size(900, 220));
        JBScrollPane logScroll = new JBScrollPane(area);
        logScroll.setPreferredSize(JBUI.size(900, 300));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, stepScroll, logScroll);
        split.setResizeWeight(0.42);
        tabs.addTab(STEP_TAB, split);
        tabs.setPreferredSize(PREFERRED);
        return tabs;
    }

    @Override
    protected Action[] createActions() {
        return new Action[]{getOKAction()};
    }

    /** 供调用方判断是否仍在发布。 */
    public boolean isRunning() {
        return running;
    }

    /** 显示窗口（非模态）。 */
    public void showLog() {
        show();
    }

    /** 窗口关闭时释放本窗口创建的原生编辑器，避免内存泄漏。 */
    @Override
    public void dispose() {
        for (Editor editor : editors) {
            try {
                EditorFactory.getInstance().releaseEditor(editor);
            } catch (Throwable ignored) {
                // 项目已关闭等极端情况，忽略释放异常。
            }
        }
        editors.clear();
        super.dispose();
    }

    // ---------------- 预览页签：IDEA 原生编辑器 ----------------

    /** 建一个只读原生编辑器组件（行号/查找/复制/软换行/滚动）。必须在 EDT 调用。 */
    private JComponent viewer(String content, FileType fileType) {
        Document document = EditorFactory.getInstance().createDocument(content == null ? "" : content);
        FileType type = fileType == null ? PlainTextFileType.INSTANCE : fileType;
        Editor editor = EditorFactory.getInstance().createEditor(document, project, type, true);
        editor.getSettings().setUseSoftWraps(true);
        editor.getSettings().setLineNumbersShown(true);
        editors.add(editor);
        return editor.getComponent();
    }

    /** 根据文件名选文件类型：SQL 走 SQL 高亮，其余纯文本。 */
    private static FileType fileTypeOf(String name) {
        if (name == null) return PlainTextFileType.INSTANCE;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("sql")) {
            FileType sql = FileTypeManager.getInstance().getFileTypeByExtension("sql");
            if (sql != null) return sql;
        }
        if (lower.endsWith(".java")) return FileTypeManager.getInstance().getFileTypeByExtension("java");
        return PlainTextFileType.INSTANCE;
    }

    /**
     * 加一个原生编辑器文本页签（对应原预览窗的「文件」「注册 SQL」「删除 SQL」页签）。
     * 同名页签会先移除，避免重发时重复堆叠。可从后台线程调用。
     */
    public void addTextTab(String title, String content) {
        Runnable write = () -> {
            addTab(title, viewer(content, fileTypeOf(title)));
        };
        invoke(write);
    }

    /**
     * 加一个文件浏览页签：左侧生成文件路径，右侧 IDEA 原生编辑器展示内容，可比较磁盘现有文件。
     * 对应原 NCC 预览窗的文件列表 + 内容 + 「比较已有文件」。可从后台线程调用。
     */
    public void addFileBrowserTab(String title, Map<String, String> files, Path root) {
        Runnable write = () -> {
            JBList<String> paths = new JBList<>(files.keySet());
            paths.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
            JButton diff = new JButton("比较已有文件");
            diff.setEnabled(false);

            JPanel contentHolder = new JPanel(new BorderLayout());
            final String[] current = {null};
            paths.addListSelectionListener(event -> {
                String selected = paths.getSelectedValue();
                if (selected == null || selected.equals(current[0])) return;
                current[0] = selected;
                contentHolder.removeAll();
                contentHolder.add(viewer(files.get(selected), fileTypeOf(selected)), BorderLayout.CENTER);
                contentHolder.revalidate();
                contentHolder.repaint();
                // 脚本目录按本次时间戳生成，磁盘上没有旧文件可比。
                diff.setEnabled(!selected.startsWith("script/") && Files.isRegularFile(resolve(root, selected)));
            });
            diff.addActionListener(event -> {
                String selected = paths.getSelectedValue();
                try {
                    DiffContentFactory factory = DiffContentFactory.getInstance();
                    DiffManager.getInstance().showDiff(project, new SimpleDiffRequest(selected,
                            factory.create(Files.readString(resolve(root, selected), StandardCharsets.UTF_8)),
                            factory.create(files.get(selected)), "现有文件", "生成预览"));
                } catch (Exception error) {
                    append("读取现有文件失败 · " + error.getMessage());
                }
            });
            if (!files.isEmpty()) {
                paths.setSelectedIndex(0);
            }
            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JBScrollPane(paths), contentHolder);
            split.setResizeWeight(0.32);
            JPanel panel = new JPanel(new BorderLayout(6, 6));
            panel.add(split, BorderLayout.CENTER);
            JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            controls.add(diff);
            panel.add(controls, BorderLayout.SOUTH);
            panel.setPreferredSize(PREFERRED);
            addTab(title, panel);
        };
        invoke(write);
    }

    private static Path resolve(Path root, String name) {
        return root.resolve(name);
    }

    /** 统一加页签：同名先删，始终停在日志页；Swing 组件只在 EDT 里改。 */
    private void addTab(String title, JComponent component) {
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (STEP_TAB.equals(tabs.getTitleAt(i))) continue;
            if (title.equals(tabs.getTitleAt(i))) {
                tabs.removeTabAt(i);
                break;
            }
        }
        tabs.addTab(title, component);
        // 每次加页签都强制固定窗口首选尺寸，防止原生编辑器/长文本撑大窗口。
        tabs.setPreferredSize(PREFERRED);
        tabs.setSelectedIndex(0);
    }

    private static void invoke(Runnable write) {
        if (ApplicationManager.getApplication().isDispatchThread()) write.run();
        else ApplicationManager.getApplication().invokeLater(write);
    }

    /**
     * 把失败明细（完整异常链 + JDBC 诊断）以多行文本追加到日志窗。
     * 发布阶段的错误统一走这里，不再另弹独立堆栈框。
     */
    public void appendFailure(String phase, Throwable error) {
        StringWriter stack = new StringWriter();
        error.printStackTrace(new PrintWriter(stack));
        StringBuilder details = new StringBuilder(phase + " · 失败明细");
        details.append('\n').append(stack.toString().stripTrailing());
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException) {
                SQLException sql = (SQLException) cause;
                details.append("\nJDBC 错误码 · ").append(sql.getErrorCode()).append(" · SQLState ")
                        .append(sql.getSQLState());
            }
        }
        appendMultiline(details.toString());
    }

    /** 追加一段多行文本：首行带时间戳，后续行保留原始缩进，便于阅读堆栈。 */
    public void appendMultiline(String text) {
        if (text == null || text.isEmpty()) return;
        String stamp = "[" + LocalTime.now().format(TIME) + "] ";
        String[] lines = text.split("\\R", -1);
        StringBuilder block = new StringBuilder(lines.length == 0 ? "" : stamp + lines[0]);
        for (int i = 1; i < lines.length; i++) {
            block.append('\n').append(lines[i]);
        }
        String value = block.toString();
        Runnable write = () -> {
            area.append(value + "\n");
            area.setCaretPosition(area.getDocument().getLength());
        };
        invoke(write);
    }
}

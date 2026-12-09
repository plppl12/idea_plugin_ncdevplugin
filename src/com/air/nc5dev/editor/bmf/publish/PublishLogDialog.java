package com.air.nc5dev.editor.bmf.publish;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Action;
import javax.swing.JComponent;
import java.awt.BorderLayout;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 发布进度日志窗口（非模态）。
 *
 * <p>发布开始后弹出，持续追加当前阶段/状态文本；发布期间禁止关闭（点 X、点按钮、ESC 都拦下），
 * 避免误关后看不到进度。发布结束调用 {@link #finish(String)} 解锁，用户可随时关闭。</p>
 *
 * <p>原来的进度条由 Task.Backgroundable 负责，这里只补一块可读的实时文本，不替代进度条。</p>
 */
public final class PublishLogDialog extends DialogWrapper {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

    private final JBTextArea area = new JBTextArea(22, 88);
    private volatile boolean running;

    public PublishLogDialog(@NotNull Project project, String title) {
        super(project, false);
        setModal(false);
        setTitle(title);
        setOKButtonText("关闭");
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        init();
    }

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
        if (ApplicationManager.getApplication().isDispatchThread()) write.run();
        else ApplicationManager.getApplication().invokeLater(write);
    }

    /** 发布结束：解锁关闭，并输出结论。 */
    public void finish(String result) {
        running = false;
        append(result);
        append("———— 结束 " + LocalTime.now().format(TIME) + " ————");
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
        JBScrollPane scroll = new JBScrollPane(area);
        scroll.setPreferredSize(JBUI.size(900, 480));
        return scroll;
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
}

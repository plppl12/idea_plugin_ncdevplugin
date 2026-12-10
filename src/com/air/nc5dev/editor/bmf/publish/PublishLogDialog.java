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
import com.intellij.ui.JBColor;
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
import javax.swing.JProgressBar;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.ListCellRenderer;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.BorderFactory;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Stroke;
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
    private final ProgressPanel progress = new ProgressPanel();
    private final StatusChip statusChip = new StatusChip();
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
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, JBUI.scale(12)));
        area.setMargin(new Insets(JBUI.scale(6), JBUI.scale(8), JBUI.scale(6), JBUI.scale(8)));
        stepList.setCellRenderer(new StepRenderer());
        stepList.setFixedCellHeight(JBUI.scale(44));
        stepList.setFocusable(false);
        statusChip.update("准备中", chipColor(StepStatus.WAIT));
        init();
    }

    // ---------------- 发布步骤清单 ----------------

    /** 步骤状态：等待 / 进行中 / 完成 / 失败 / 已跳过。 */
    public enum StepStatus { WAIT, RUNNING, DONE, FAILED, SKIPPED }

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

    /** 时间线步骤行：左侧状态圆点 + 连接线，中间名称/详情，右侧状态文字。 */
    private static final class StepRenderer extends JPanel implements ListCellRenderer<Step> {
        private final TimelineIcon timeline = new TimelineIcon();
        private final JLabel nameLabel = new JLabel();
        private final JLabel detailLabel = new JLabel();
        private final JLabel statusLabel = new JLabel();

        private StepRenderer() {
            super(new BorderLayout(JBUI.scale(10), 0));
            setOpaque(true);
            nameLabel.setFont(nameLabel.getFont().deriveFont(Font.BOLD, JBUI.scale(12f)));
            detailLabel.setFont(detailLabel.getFont().deriveFont(JBUI.scale(11f)));
            statusLabel.setFont(statusLabel.getFont().deriveFont(JBUI.scale(11f)));
            nameLabel.setOpaque(false);
            detailLabel.setOpaque(false);
            statusLabel.setOpaque(false);
            JPanel text = new JPanel(new BorderLayout(0, JBUI.scale(2)));
            text.setOpaque(false);
            text.add(nameLabel, BorderLayout.NORTH);
            text.add(detailLabel, BorderLayout.SOUTH);
            add(timeline, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
            add(statusLabel, BorderLayout.EAST);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, lineColor()),
                    JBUI.Borders.empty(4, 8, 4, 10)));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Step> list, Step value, int index,
                                                      boolean selected, boolean focus) {
            if (value == null) return this;
            Color background = selected ? list.getSelectionBackground() : list.getBackground();
            setBackground(background != null ? background : UIManagerColor.panel());
            Color foreground = selected ? list.getSelectionForeground() : list.getForeground();
            nameLabel.setForeground(foreground != null ? foreground : UIManagerColor.foreground());
            detailLabel.setForeground(mutedColor());
            statusLabel.setForeground(statusColor(value.status));
            nameLabel.setText(String.format(Locale.ROOT, "%02d   %s", index + 1, value.name));
            detailLabel.setText(value.detail == null || value.detail.isEmpty() ? " " : value.detail);
            statusLabel.setText(labelOf(value.status));
            timeline.configure(value.status, index == list.getModel().getSize() - 1);
            return this;
        }
    }

    /** 时间线左侧：状态圆点 + 向下的淡色连接线。 */
    private static final class TimelineIcon extends JPanel {
        private StepStatus status = StepStatus.WAIT;
        private boolean last = false;

        private TimelineIcon() {
            setOpaque(false);
            setPreferredSize(JBUI.size(24, 36));
        }

        private void configure(StepStatus status, boolean last) {
            if (this.status == status && this.last == last) return;
            this.status = status;
            this.last = last;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            int centerX = getWidth() / 2;
            int centerY = getHeight() / 2;
            if (!last) {
                graphics.setColor(lineColor());
                graphics.drawLine(centerX, centerY + JBUI.scale(11), centerX, getHeight() - JBUI.scale(2));
            }
            Icon icon = new StatusIcon(status);
            icon.paintIcon(this, graphics, centerX - icon.getIconWidth() / 2,
                    centerY - icon.getIconHeight() / 2);
        }
    }

    /** 自绘状态图标，避免不同 IDEA 版本图标风格不一致。 */
    private static final class StatusIcon implements Icon {
        private final StepStatus status;
        private final int size = JBUI.scale(18);

        private StatusIcon(StepStatus status) {
            this.status = status;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color color = statusColor(status);
                if (status == StepStatus.WAIT) {
                    g.setColor(color);
                    g.setStroke(new BasicStroke(JBUI.scale(2f)));
                    g.drawOval(x + 1, y + 1, size - 2, size - 2);
                    g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 90));
                    g.fillOval(x + size / 2 - 2, y + size / 2 - 2, 4, 4);
                    return;
                }
                g.setColor(color);
                g.fillOval(x, y, size, size);
                g.setColor(Color.WHITE);
                Stroke stroke = new BasicStroke(JBUI.scale(2f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
                g.setStroke(stroke);
                int s = size;
                switch (status) {
                    case DONE:
                        g.drawLine(x + s / 4, y + s / 2, x + s * 2 / 5, y + s * 3 / 5);
                        g.drawLine(x + s * 2 / 5, y + s * 3 / 5, x + s * 3 / 4, y + s / 4);
                        break;
                    case FAILED:
                        g.drawLine(x + s / 3, y + s / 3, x + s * 2 / 3, y + s * 2 / 3);
                        g.drawLine(x + s * 2 / 3, y + s / 3, x + s / 3, y + s * 2 / 3);
                        break;
                    case SKIPPED:
                        g.drawLine(x + s / 4, y + s / 2, x + s * 3 / 4, y + s / 2);
                        break;
                    case RUNNING:
                    default:
                        g.drawArc(x + s / 5, y + s / 5, s * 3 / 5, s * 3 / 5, 80, 260);
                        break;
                }
            } finally {
                g.dispose();
            }
        }
    }

    /** 顶部卡片式进度条，主题自适应，等待时显示流动高光。 */
    private static final class ProgressPanel extends JComponent {
        private int value;
        private int maximum = 1;
        private String text = "";
        private boolean indeterminate;
        private final javax.swing.Timer animator = new javax.swing.Timer(70, event -> repaint());

        private ProgressPanel() {
            setOpaque(false);
            setPreferredSize(JBUI.size(10, 22));
        }

        private void update(int value, int maximum, String text, boolean indeterminate) {
            this.value = value;
            this.maximum = Math.max(maximum, 1);
            this.text = text == null ? "" : text;
            setIndeterminate(indeterminate);
            repaint();
        }

        private void setIndeterminate(boolean indeterminate) {
            if (this.indeterminate == indeterminate) return;
            this.indeterminate = indeterminate;
            if (indeterminate) animator.start();
            else animator.stop();
        }

        private void stop() {
            animator.stop();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            int width = getWidth();
            int height = getHeight();
            if (width <= 2 || height <= 2) return;
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int pad = 1;
                int w = width - pad * 2;
                int h = height - pad * 2;
                int arc = h;
                g.setColor(new JBColor(new Color(0xE9ECF1), new Color(0x3C4149)));
                g.fillRoundRect(pad, pad, w, h, arc, arc);
                g.setColor(new JBColor(new Color(0xD0D5DD), new Color(0x515861)));
                g.drawRoundRect(pad, pad, w, h, arc, arc);

                int fillX = pad;
                int fillW;
                if (indeterminate) {
                    fillW = Math.max(JBUI.scale(70), w / 3);
                    long phase = System.currentTimeMillis() / 7;
                    fillX = pad + (int) (phase % (w + fillW)) - fillW;
                } else {
                    double ratio = Math.max(0d, Math.min(1d, (double) value / maximum));
                    fillW = (int) (w * ratio);
                }
                if (fillW > 0) {
                    g.setPaint(new java.awt.GradientPaint(fillX, pad, statusColor(StepStatus.RUNNING),
                            fillX + fillW, pad, statusColor(StepStatus.DONE)));
                    g.fillRoundRect(fillX, pad, fillW, h, arc, arc);
                }
                g.setColor(new JBColor(new Color(0x303030), new Color(0xD6DAE0)));
                FontMetrics metrics = g.getFontMetrics();
                int textWidth = metrics.stringWidth(text);
                g.drawString(text, (width - textWidth) / 2, (height + metrics.getAscent() - metrics.getDescent()) / 2);
            } finally {
                g.dispose();
            }
        }
    }

    /** 右上角状态徽标。 */
    private static final class StatusChip extends JLabel {
        private Color color = statusColor(StepStatus.WAIT);

        private StatusChip() {
            setHorizontalAlignment(SwingConstants.CENTER);
            setOpaque(false);
            setPreferredSize(JBUI.size(88, 24));
            setFont(getFont().deriveFont(Font.BOLD, JBUI.scale(11f)));
        }

        private void update(String text, Color color) {
            this.color = color == null ? statusColor(StepStatus.WAIT) : color;
            setText(text);
            setForeground(this.color);
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int h = getHeight() - 1;
                int w = getWidth() - 1;
                g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 28));
                g.fillRoundRect(0, 0, w, h, h, h);
                g.setColor(color);
                g.drawRoundRect(0, 0, w, h, h, h);
            } finally {
                g.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    /** 只用来取主题色，避免各处重复 UIManager 查找。 */
    private static final class UIManagerColor {
        private static Color panel() {
            Color color = UIManager.getColor("Panel.background");
            return color == null ? Color.DARK_GRAY : color;
        }

        private static Color foreground() {
            Color color = UIManager.getColor("Label.foreground");
            return color == null ? Color.LIGHT_GRAY : color;
        }
    }

    private static Color statusColor(StepStatus status) {
        switch (status) {
            case DONE:
                return new JBColor(new Color(0x2E7D32), new Color(0x81C784));
            case FAILED:
                return new JBColor(new Color(0xC62828), new Color(0xEF5350));
            case RUNNING:
                return new JBColor(new Color(0x1565C0), new Color(0x64B5F6));
            case SKIPPED:
                return new JBColor(new Color(0x7B6F66), new Color(0xA1887F));
            case WAIT:
            default:
                return new JBColor(new Color(0xA0A5AC), new Color(0x7A828C));
        }
    }

    private static Color chipColor(StepStatus status) {
        return statusColor(status);
    }

    private static Color mutedColor() {
        return new JBColor(new Color(0x6B7078), new Color(0x9AA0A6));
    }

    private static Color lineColor() {
        return new JBColor(new Color(0xE4E7EC), new Color(0x4B515A));
    }

    private static String labelOf(StepStatus status) {
        switch (status) {
            case DONE:
                return "已完成";
            case FAILED:
                return "失败";
            case RUNNING:
                return "进行中";
            case SKIPPED:
                return "已跳过";
            case WAIT:
            default:
                return "等待";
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
            refreshProgress();
        };
        invoke(write);
    }

    /** 声明某个步骤完成：打钩 ✓。 */
    public void stepDone(String name) {
        updateStep(name, StepStatus.DONE, null);
    }

    /** 声明某个步骤完成并附带说明；说明里含「跳过」时按已跳过渲染。 */
    public void stepDone(String name, String detail) {
        StepStatus status = detail != null && detail.contains("跳过") ? StepStatus.SKIPPED : StepStatus.DONE;
        updateStep(name, status, detail);
    }

    /** 显式声明某个步骤已跳过。 */
    public void stepSkipped(String name, String detail) {
        updateStep(name, StepStatus.SKIPPED, detail);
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
                // 调用方在跳过之后常会再调用一次 stepDone(name)，这里保留「已跳过」语义。
                boolean keepSkipped = status == StepStatus.DONE && step.status == StepStatus.SKIPPED
                        && (detail == null || detail.isEmpty());
                if (status != null && !keepSkipped) step.status = status;
                if (detail != null) step.detail = detail;
                // 触发重绘并刷新整体进度。
                stepModel.set(i, step);
                refreshProgress();
                return;
            }
        };
        invoke(write);
    }

    /** 根据步骤状态刷新卡片进度、状态徽标和步骤计数。 */
    private void refreshProgress() {
        int total = stepModel.size();
        int finished = 0;
        boolean failed = false;
        for (int i = 0; i < total; i++) {
            StepStatus status = stepModel.get(i).status;
            if (status == StepStatus.DONE || status == StepStatus.FAILED || status == StepStatus.SKIPPED) finished++;
            if (status == StepStatus.FAILED) failed = true;
        }
        progress.update(finished, total, finished + " / " + total + " 步完成",
                running && finished == 0 && total > 0);
        String chipText;
        StepStatus chipStatus;
        if (running) {
            chipText = "进行中";
            chipStatus = StepStatus.RUNNING;
        } else if (failed) {
            chipText = "失败";
            chipStatus = StepStatus.FAILED;
        } else if (total > 0 && finished == total) {
            chipText = "完成";
            chipStatus = StepStatus.DONE;
        } else {
            chipText = "准备中";
            chipStatus = StepStatus.WAIT;
        }
        statusChip.update(chipText, chipColor(chipStatus));
    }

    // ---------------- 生命周期 / 日志 ----------------

    /** 进入发布中：禁止关闭窗口。 */
    public void start(String heading) {
        running = true;
        invoke(this::refreshProgress);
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

    /** 任务结束：解锁关闭，并输出结论。 */
    public void finish(String result) {
        running = false;
        invoke(this::refreshProgress);
        append(result);
        append("———— 结束 " + LocalTime.now().format(TIME) + " ————");
    }

    /** 发布成功结束：标题栏追加「发布成功完成!」。 */
    public void finishSuccess(String result) {
        finishSuccess(result, "发布成功完成!");
    }

    /** 通用成功结束：调用方可自定义标题后缀（如「导出成功完成!」）。 */
    public void finishSuccess(String result, String titleSuffix) {
        finish(result);
        setTitle(baseTitle + " · " + titleSuffix);
    }

    /** 发布失败结束：标题栏追加「发布失败!」，并把当前进行中的步骤标为失败。 */
    public void finishFailure(String result) {
        finishFailure(result, "发布失败!");
    }

    /** 通用失败结束：调用方可自定义标题后缀（如「导出失败!」）。 */
    public void finishFailure(String result, String titleSuffix) {
        running = false;
        Runnable write = () -> {
            for (int i = 0; i < stepModel.size(); i++) {
                Step step = stepModel.get(i);
                if (step.status == StepStatus.RUNNING || step.status == StepStatus.WAIT) {
                    step.status = StepStatus.FAILED;
                    stepModel.set(i, step);
                }
            }
            refreshProgress();
        };
        invoke(write);
        append(result);
        append("———— 结束 " + LocalTime.now().format(TIME) + " ————");
        setTitle(baseTitle + " · " + titleSuffix);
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
        // 第一个页签：卡片式进度头 + 时间线步骤 + IDEA 控制台风格日志区。
        JPanel header = new JPanel(new BorderLayout(0, JBUI.scale(6)));
        header.setBorder(JBUI.Borders.empty(10, 12, 8, 12));
        JLabel heading = new JLabel("执行步骤");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, JBUI.scale(13f)));
        JPanel headingRow = new JPanel(new BorderLayout());
        headingRow.add(heading, BorderLayout.WEST);
        headingRow.add(statusChip, BorderLayout.EAST);
        header.add(headingRow, BorderLayout.NORTH);
        progress.setPreferredSize(JBUI.size(10, 18));
        header.add(progress, BorderLayout.CENTER);

        JBScrollPane stepScroll = new JBScrollPane(stepList);
        stepScroll.setBorder(JBUI.Borders.empty());
        stepScroll.setPreferredSize(JBUI.size(900, 210));
        JPanel stepPanel = new JPanel(new BorderLayout());
        stepPanel.add(header, BorderLayout.NORTH);
        stepPanel.add(stepScroll, BorderLayout.CENTER);

        JLabel logHeading = new JLabel("  执行日志");
        logHeading.setFont(logHeading.getFont().deriveFont(Font.BOLD, JBUI.scale(11f)));
        logHeading.setBorder(JBUI.Borders.empty(4, 8));
        JPanel logHeader = new JPanel(new BorderLayout());
        logHeader.add(logHeading, BorderLayout.WEST);
        logHeader.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, lineColor()));

        JBScrollPane logScroll = new JBScrollPane(area);
        logScroll.setBorder(JBUI.Borders.empty(6, 8, 8, 8));
        logScroll.setPreferredSize(JBUI.size(900, 250));
        JPanel logPanel = new JPanel(new BorderLayout());
        logPanel.add(logHeader, BorderLayout.NORTH);
        logPanel.add(logScroll, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, stepPanel, logPanel);
        split.setResizeWeight(0.46);
        split.setDividerSize(JBUI.scale(6));
        split.setBorder(JBUI.Borders.empty());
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
        progress.stop();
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

package com.air.nc5dev.ui.rename;

import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.air.nc5dev.util.NcHomeClassRenames;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ContentEntry;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.SourceFolder;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;

/**
 * 「根据源码重命名 HOME 中 class 文件」/「回滚」的文件清单界面。 <br>
 * 打开窗口就扫描出文件列表，每行显示 原文件名、变更后文件名、路径，勾选哪行就只处理哪行。 <br>
 * 重命名与回滚两个入口共用。
 *
 * @author 唐粟 Email:209308343@qq.com
 */
public class NcHomeClassRenameOptionsDialog extends DialogWrapper {
    private final Project project;
    private final boolean restore;

    /**
     * 全部待处理文件
     */
    private final List<NcHomeClassRenames.Item> items = new ArrayList<>();
    /**
     * 与 items 一一对应的勾选状态（过滤器隐藏行时也不会丢）
     */
    private final List<Boolean> checked = new ArrayList<>();
    /**
     * 当前表格里显示的行 -> items 下标
     */
    private final List<Integer> visibleIndexes = new ArrayList<>();

    private final DefaultTableModel model;
    private final JBTable table;
    private final JLabel status = new JLabel("正在扫描 NC HOME，请稍候...");
    private final JBCheckBox checkClient = new JBCheckBox("client", true);
    private final JBCheckBox checkPublic = new JBCheckBox("public", true);
    private final JBCheckBox checkPrivate = new JBCheckBox("private", true);

    private boolean filled;

    public NcHomeClassRenameOptionsDialog(Project project, boolean restore) {
        super(project);
        this.project = null == project ? ProjectUtil.getDefaultProject() : project;
        this.restore = restore;
        setTitle(restore ? "回滚 HOME 文件重命名" : "重命名 HOME 文件");
        setOKButtonText(restore ? "执行回滚" : "执行重命名");
        setCancelButtonText("取消");

        model = new DefaultTableModel(new Object[]{"", "原文件名", "变更后文件名", "路径"}, 0) {
            @Override
            public Class<?> getColumnClass(int column) {
                return column == 0 ? Boolean.class : Object.class;
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JBTable(model) {
            @Override
            public String getToolTipText(MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                if (row < 0 || row >= visibleIndexes.size()) {
                    return null;
                }
                return items.get(visibleIndexes.get(row)).file().toString();
            }
        };
        table.setShowGrid(false);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setPreferredScrollableViewportSize(JBUI.size(980, 420));
        // 让单元格的完整路径提示(tooltip)能生效
        ToolTipManager.sharedInstance().registerComponent(table);
        applyColumnStyles();

        // 勾选列单击即切换，不用双击进编辑
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                toggleIfCheckColumn(e);
            }
        });

        checkClient.addActionListener(e -> rebuild());
        checkPublic.addActionListener(e -> rebuild());
        checkPrivate.addActionListener(e -> rebuild());

        init();

        // 扫描没结束前不允许执行
        getOKAction().setEnabled(false);
        status.setText("正在扫描 NC HOME，请稍候...");
        startScan();
    }

    private void toggleIfCheckColumn(MouseEvent e) {
        if (e.isPopupTrigger() || !SwingUtilities.isLeftMouseButton(e)) {
            return;
        }
        int row = table.rowAtPoint(e.getPoint());
        int column = table.columnAtPoint(e.getPoint());
        if (row < 0 || column != 0 || row >= visibleIndexes.size()) {
            return;
        }
        int idx = visibleIndexes.get(row);
        boolean now = !Boolean.TRUE.equals(checked.get(idx));
        checked.set(idx, now);
        model.setValueAt(now, row, 0);
        updateStatus();
    }

    /**
     * 后台扫描 NC HOME，扫完把结果填进表格。
     */
    private void startScan() {
        if (project == null || project.isDisposed()) {
            status.setText("没有可用的项目，无法扫描。");
            LogUtil.error("没有可用的项目，无法扫描 NC HOME。");
            return;
        }

        File home = ProjectNCConfigUtil.getNCHome(project);
        if (home == null || !home.isDirectory()) {
            status.setText("找不到有效的 NC HOME：" + home);
            LogUtil.error("找不到有效的 NC HOME：" + home);
            return;
        }

        ProgressManager.getInstance().run(new Task.Backgroundable(project
                , restore ? "扫描可回滚文件" : "扫描待重命名文件", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("读取工程源码目录...");

                List<NcHomeClassRenames.Item> found = new ArrayList<>();
                try {
                    Map<Path, String> roots = restore ? new LinkedHashMap<>()
                            : ReadAction.compute(NcHomeClassRenameOptionsDialog.this::sourceRoots);
                    indicator.setText("扫描 NC HOME（最多 " + NcHomeClassRenames.LIMIT + " 个文件）...");
                    found.addAll(NcHomeClassRenames.planItems(home.getCanonicalFile().toPath(), roots,
                            restore, indicator::checkCanceled));
                } catch (ProcessCanceledException pce) {
                    throw pce;
                } catch (IOException ex) {
                    LogUtil.error("扫描 HOME 文件失败：" + ex.getMessage(), ex);
                }

                ApplicationManager.getApplication().invokeLater(() -> fill(found));
            }
        });
    }

    private void fill(List<NcHomeClassRenames.Item> found) {
        if (filled) {
            return;
        }
        filled = true;

        items.addAll(found);
        for (int i = 0; i < items.size(); i++) {
            checked.add(Boolean.TRUE);
        }

        rebuild();
        getOKAction().setEnabled(!items.isEmpty());

        if (items.isEmpty()) {
            status.setText(restore ? "没有可回滚的文件（*.class.idea_plugin_rename）"
                    : "没有需要重命名的文件（工程源码同名 class/java 不在 HOME 或已处理）");
        }
    }

    /**
     * 按当前 client/public/private 过滤条件重建表格
     */
    private void rebuild() {
        syncCheckedFromModel();

        visibleIndexes.clear();
        Vector<Vector<Object>> rows = new Vector<>();

        for (int i = 0; i < items.size(); i++) {
            NcHomeClassRenames.Item item = items.get(i);
            if (!NcHomeClassRenames.segmentAllowed(item.root(), item.file()
                    , checkClient.isSelected(), checkPublic.isSelected(), checkPrivate.isSelected())) {
                continue;
            }
            visibleIndexes.add(i);
            Vector<Object> row = new Vector<>(4);
            row.add(checked.get(i));
            row.add(item.originalName());
            row.add(item.newName());
            row.add(item.directory());
            rows.add(row);
        }

        // 一次性换数据，避免几万行一个个 addRow 卡住界面
        model.setDataVector(rows, new Vector<>(Arrays.asList("", "原文件名", "变更后文件名", "路径")));
        applyColumnStyles();
        autoSizeColumns();
        updateStatus();
    }

    /**
     * setDataVector 会重建列模型，勾选列的宽度和渲染器要重新装一遍
     */
    private void applyColumnStyles() {
        if (table.getColumnModel().getColumnCount() < 1) {
            return;
        }
        TableColumn checkColumn = table.getColumnModel().getColumn(0);
        checkColumn.setMaxWidth(JBUI.scale(40));
        checkColumn.setCellRenderer(new CheckBoxRenderer());
    }

    /**
     * 把表格里当前的勾选状态写回 checked（切换过滤条件/取结果前都要先同步）
     */
    private void syncCheckedFromModel() {
        for (int row = 0; row < model.getRowCount() && row < visibleIndexes.size(); row++) {
            checked.set(visibleIndexes.get(row), Boolean.TRUE.equals(model.getValueAt(row, 0)));
        }
    }

    private void autoSizeColumns() {
        FontMetrics fm = table.getFontMetrics(table.getFont());
        for (int col = 0; col < model.getColumnCount(); col++) {
            int width = fm.stringWidth(String.valueOf(model.getColumnName(col))) + JBUI.scale(30);
            int sample = Math.min(model.getRowCount(), 300);
            for (int row = 0; row < sample; row++) {
                Object value = model.getValueAt(row, col);
                if (value == null) {
                    continue;
                }
                width = Math.max(width, fm.stringWidth(value.toString()) + JBUI.scale(22));
            }
            width = Math.max(width, JBUI.scale(col == 0 ? 40 : 100));
            table.getColumnModel().getColumn(col).setPreferredWidth(Math.min(width, JBUI.scale(900)));
        }
    }

    /**
     * 全选 / 全不选：作用于全部文件（包括被 client/public/private 过滤掉的）
     */
    private void setAll(boolean value) {
        syncCheckedFromModel();
        for (int i = 0; i < checked.size(); i++) {
            checked.set(i, value);
        }
        refreshVisibleValues();
        updateStatus();
    }

    /**
     * 反选：作用于全部文件
     */
    private void invertAll() {
        syncCheckedFromModel();
        for (int i = 0; i < checked.size(); i++) {
            checked.set(i, !Boolean.TRUE.equals(checked.get(i)));
        }
        refreshVisibleValues();
        updateStatus();
    }

    private void refreshVisibleValues() {
        for (int row = 0; row < visibleIndexes.size(); row++) {
            model.setValueAt(checked.get(visibleIndexes.get(row)), row, 0);
        }
    }

    private void updateStatus() {
        int selected = 0;
        for (int i = 0; i < checked.size(); i++) {
            if (Boolean.TRUE.equals(checked.get(i))) {
                selected++;
            }
        }
        status.setText("共 " + items.size() + " 个文件，当前列表 " + visibleIndexes.size()
                + " 个，已勾选 " + selected + " 个（只处理勾选的文件）");
    }

    @NotNull
    @Override
    protected JComponent createCenterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));

        JLabel hint = new JLabel(restore ? "勾选要回滚的文件（默认全部）：" : "勾选要重命名的文件（默认全部）：");
        panel.add(hint, BorderLayout.NORTH);

        panel.add(new JBScrollPane(table), BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, JBUI.scale(6)));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, JBUI.scale(8), 0));
        buttons.add(new JButton(new AbstractAction("全选") {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                setAll(true);
            }
        }));
        buttons.add(new JButton(new AbstractAction("反选") {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                invertAll();
            }
        }));
        buttons.add(new JButton(new AbstractAction("全不选") {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                setAll(false);
            }
        }));

        JPanel flags = new JPanel(new FlowLayout(FlowLayout.LEFT, JBUI.scale(10), 0));
        flags.add(new JLabel("部署层级："));
        flags.add(checkClient);
        flags.add(checkPublic);
        flags.add(checkPrivate);

        JPanel firstLine = new JPanel(new BorderLayout());
        firstLine.add(buttons, BorderLayout.WEST);
        firstLine.add(flags, BorderLayout.CENTER);

        south.add(firstLine, BorderLayout.NORTH);
        south.add(status, BorderLayout.SOUTH);
        panel.add(south, BorderLayout.SOUTH);

        return panel;
    }

    /**
     * 用户勾选的文件；取消勾选的不会被处理。
     */
    public List<NcHomeClassRenames.Item> selectedItems() {
        syncCheckedFromModel();

        List<NcHomeClassRenames.Item> selected = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (Boolean.TRUE.equals(checked.get(i))) {
                selected.add(items.get(i));
            }
        }
        return selected;
    }

    /**
     * 工程里所有源码根目录 -> 包前缀
     */
    private Map<Path, String> sourceRoots() {
        Map<Path, String> roots = new LinkedHashMap<>();
        for (Module module : IdeaProjectGenerateUtil.getProjectModules(project)) {
            for (ContentEntry entry : ModuleRootManager.getInstance(module).getContentEntries()) {
                for (SourceFolder folder : entry.getSourceFolders()) {
                    VirtualFile file = folder.getFile();
                    if (file != null && file.isInLocalFileSystem()) {
                        roots.put(file.toNioPath(), folder.getPackagePrefix());
                    }
                }
            }
        }
        return roots;
    }

    /**
     * 勾选列的渲染器：只读表格里也能显示出正常颜色的复选框
     */
    private static final class CheckBoxRenderer implements TableCellRenderer {
        private final JCheckBox box = new JCheckBox();

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            box.setHorizontalAlignment(SwingConstants.CENTER);
            box.setOpaque(true);
            box.setSelected(Boolean.TRUE.equals(value));
            box.setBackground(isSelected ? t.getSelectionBackground() : t.getBackground());
            return box;
        }
    }
}

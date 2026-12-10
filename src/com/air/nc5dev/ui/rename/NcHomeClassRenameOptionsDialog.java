package com.air.nc5dev.ui.rename;

import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.air.nc5dev.util.NcHomeClassRenames;
import com.air.nc5dev.util.PinyinSearchUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ContentEntry;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.SourceFolder;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.SearchTextField;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Locale;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.util.function.Consumer;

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
    private final SearchTextField search = new SearchTextField();
    private TableRowSorter<DefaultTableModel> sorter;
    private final JLabel status = new JLabel("正在扫描 NC HOME，请稍候...");
    private final JBCheckBox checkClient = new JBCheckBox("client", true);
    private final JBCheckBox checkPublic = new JBCheckBox("public", true);
    private final JBCheckBox checkPrivate = new JBCheckBox("private", true);
    private final JButton buttonRescan = new JButton("重新扫描");

    private final NcHomeClassRenames.ScanStats stats = new NcHomeClassRenames.ScanStats();
    private volatile boolean scanning;
    /** 非模态窗口点「执行」后的回调：由调用方决定如何执行重命名/回滚。 */
    private Consumer<List<NcHomeClassRenames.Item>> onConfirmed;

    public NcHomeClassRenameOptionsDialog(Project project, boolean restore) {
        super(project);
        this.project = null == project ? ProjectUtil.getDefaultProject() : project;
        this.restore = restore;
        setTitle(restore ? "回滚 HOME 文件重命名" : "重命名 HOME 文件");
        setOKButtonText(restore ? "执行回滚" : "执行重命名");
        setCancelButtonText("取消");
        // 重命名与回滚两个入口都用非模态窗口：扫描期间也能切换到 IDE 做别的事。
        setModal(false);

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
                if (row < 0) {
                    return null;
                }
                int modelRow = convertRowIndexToModel(row);
                if (modelRow < 0 || modelRow >= visibleIndexes.size()) {
                    return null;
                }
                return items.get(visibleIndexes.get(modelRow)).file().toString();
            }
        };
        table.setShowGrid(false);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setPreferredScrollableViewportSize(JBUI.size(980, 420));
        table.getEmptyText().setText("没有匹配的文件");
        // 排序 + 搜索共用 TableRowSorter：点击表头排序，搜索框按拼音过滤显示行。
        sorter = new TableRowSorter<>(model);
        sorter.setSortsOnUpdates(true);
        table.setRowSorter(sorter);
        // 让单元格的完整路径提示(tooltip)能生效
        ToolTipManager.sharedInstance().registerComponent(table);
        applyColumnStyles();

        search.getTextEditor().getEmptyText().setText("搜索原文件名 / 变更后文件名 / 路径（支持中文、全拼、拼音首字母）");
        search.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applyFilter();
            }
        });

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

        buttonRescan.setToolTipText("重新读取工程源码与 NC HOME，刷新待处理文件清单");
        buttonRescan.addActionListener(e -> startScan());

        // 扫描没结束前不允许执行
        startScan();
    }

    /** 设置点「执行重命名/执行回滚」后的处理逻辑（非模态窗口不能用 showAndGet 的返回值）。 */
    public void setOnConfirmed(Consumer<List<NcHomeClassRenames.Item>> onConfirmed) {
        this.onConfirmed = onConfirmed;
    }

    @Override
    protected void doOKAction() {
        // 关窗前先把勾选结果取出来，DialogWrapper 关闭后组件状态就不可靠了。
        List<NcHomeClassRenames.Item> selected = selectedItems();
        super.doOKAction();
        if (onConfirmed != null) {
            onConfirmed.accept(selected);
        }
    }

    private void toggleIfCheckColumn(MouseEvent e) {
        if (e.isPopupTrigger() || !SwingUtilities.isLeftMouseButton(e)) {
            return;
        }
        int row = table.rowAtPoint(e.getPoint());
        int column = table.columnAtPoint(e.getPoint());
        if (row < 0 || column != 0) {
            return;
        }
        int modelRow = table.convertRowIndexToModel(row);
        if (modelRow < 0 || modelRow >= visibleIndexes.size()) {
            return;
        }
        int idx = visibleIndexes.get(modelRow);
        boolean now = !Boolean.TRUE.equals(checked.get(idx));
        checked.set(idx, now);
        model.setValueAt(now, modelRow, 0);
        updateStatus();
    }

    /**
     * 后台扫描 NC HOME，扫完把结果填进表格。可重复调用（「重新扫描」按钮）。
     */
    private void startScan() {
        if (scanning) {
            return;
        }
        if (project == null || project.isDisposed()) {
            status.setText("没有可用的项目，无法扫描。");
            LogUtil.error("没有可用的项目，无法扫描 NC HOME。");
            return;
        }

        File home = ProjectNCConfigUtil.getNCHome(project);
        if (home == null || !home.isDirectory()) {
            status.setText("找不到有效的 NC HOME：" + home + "，请先配置 NC HOME。");
            LogUtil.error("找不到有效的 NC HOME：" + home);
            return;
        }

        scanning = true;
        buttonRescan.setEnabled(false);
        getOKAction().setEnabled(false);
        model.setRowCount(0);
        visibleIndexes.clear();
        status.setText("正在扫描 NC HOME，请稍候...");

        final File scanHome = home;
        // 用公共线程池，而不是 Task.Backgroundable：弹窗尚未 show() 时后台任务可能被 IDE 取消/排队，
        // 导致 run() 不执行或回调丢失，界面就永远停在「正在扫描」且按钮灰掉。
        try {
            ApplicationManager.getApplication().executeOnPooledThread(() -> {
                List<NcHomeClassRenames.Item> found = new ArrayList<>();
                String[] error = {null};
                boolean[] canceled = {false};
                try {
                    if (project.isDisposed()) {
                        throw new ProcessCanceledException();
                    }
                    Map<Path, String> roots = restore ? new LinkedHashMap<>()
                            : ReadAction.compute(NcHomeClassRenameOptionsDialog.this::sourceRoots);
                    found.addAll(NcHomeClassRenames.planItems(scanHome.getCanonicalFile().toPath(), roots,
                            restore, () -> {
                                if (project.isDisposed()) throw new ProcessCanceledException();
                            }, stats));
                } catch (ProcessCanceledException pce) {
                    canceled[0] = true;
                } catch (Throwable t) {
                    error[0] = t.toString();
                    LogUtil.error("扫描 NC HOME 文件失败：" + t, t);
                } finally {
                    ApplicationManager.getApplication().invokeLater(() -> {
                        // 非模态窗口可能在扫描期间被关掉，此时只回收状态，不再碰已释放的 UI。
                        if (isDisposed()) {
                            scanning = false;
                            return;
                        }
                        if (!project.isDisposed()) {
                            scanFinished(found, error, canceled[0]);
                        } else {
                            scanning = false;
                            buttonRescan.setEnabled(true);
                            getOKAction().setEnabled(false);
                        }
                    });
                }
            });
        } catch (Throwable t) {
            scanning = false;
            buttonRescan.setEnabled(true);
            status.setText("无法启动扫描任务：" + t + "，请点「重新扫描」重试。");
            LogUtil.error("无法启动 NC HOME 扫描任务：" + t, t);
        }
    }

    /** 扫描结束（EDT）：可重入，清空旧结果后重新填充。 */
    private void scanFinished(List<NcHomeClassRenames.Item> found, String[] error, boolean canceled) {
        if (isDisposed()) {
            scanning = false;
            return;
        }
        scanning = false;
        buttonRescan.setEnabled(true);
        items.clear();
        checked.clear();
        visibleIndexes.clear();

        if (canceled) {
            model.setRowCount(0);
            status.setText("扫描已取消，可点击「重新扫描」重试。");
            return;
        }
        if (error != null && error[0] != null) {
            model.setRowCount(0);
            status.setText("扫描失败：" + error[0] + "，可点击「重新扫描」重试。");
            return;
        }
        fill(found == null ? List.of() : found);
    }

    private void fill(List<NcHomeClassRenames.Item> found) {
        items.addAll(found);
        for (int i = 0; i < items.size(); i++) {
            checked.add(Boolean.TRUE);
        }

        rebuild();
        getOKAction().setEnabled(!items.isEmpty());

        if (items.isEmpty()) {
            status.setText(emptyReason());
        }
    }

    /** 根据扫描统计给出「为什么是 0 个」的可读原因。 */
    private String emptyReason() {
        if (restore) {
            return "没有可回滚的文件：HOME 下未找到 *" + NcHomeClassRenames.SUFFIX
                    + " 备份（可能尚未执行过重命名，或已回滚）。";
        }
        if (stats.sourceRoots == 0) {
            return "没有扫描到任何工程源码目录（source roots）。请检查模块 Sources Root 配置后点「重新扫描」。";
        }
        if (stats.sourceFiles == 0) {
            return "工程源码目录里没有 .java 文件（源码根 " + stats.sourceRoots + " 个）。请点「重新扫描」重试。";
        }
        if (stats.homeCandidates == 0) {
            return "NC HOME 的 modules/hotwebs/external 下没有 class/java 文件。请确认 NC HOME 路径是否正确："
                    + ProjectNCConfigUtil.getNCHome(project) + "。";
        }
        return "工程有 " + stats.sourceFiles + " 个 java、HOME 有 " + stats.homeCandidates
                + " 个 class/java，但包名路径没有匹配项（源码包路径与 HOME/classes 下目录不一致）。";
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
        applyFilter();
        updateStatus();
    }

    /** 搜索框过滤：匹配原文件名 / 变更后文件名 / 路径，支持中文、全拼和拼音首字母。 */
    private void applyFilter() {
        if (sorter == null) {
            return;
        }
        String query = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            sorter.setRowFilter(null);
            return;
        }
        sorter.setRowFilter(new RowFilter<DefaultTableModel, Integer>() {
            @Override
            public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                // 第 0 列是勾选框，不参与搜索；1=原文件名，2=变更后文件名，3=路径。
                for (int column = 1; column < 4; column++) {
                    Object value = entry.getValue(column);
                    if (value != null && PinyinSearchUtil.searchable(String.valueOf(value)).contains(query)) {
                        return true;
                    }
                }
                return false;
            }
        });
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
        // 扫描期间勾选框变化不要覆盖「正在扫描」提示；扫描结束后由 fill/emptyReason 给出最终状态。
        if (scanning) {
            status.setText("正在扫描 NC HOME，请稍候...");
            return;
        }
        int selected = 0;
        for (int i = 0; i < checked.size(); i++) {
            if (Boolean.TRUE.equals(checked.get(i))) {
                selected++;
            }
        }
        status.setText("共 " + items.size() + " 个文件，当前显示 " + table.getRowCount()
                + " 个，已勾选 " + selected + " 个（只处理勾选的文件）");
    }

    @NotNull
    @Override
    protected JComponent createCenterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));

        JPanel head = new JPanel(new BorderLayout(0, JBUI.scale(4)));
        JLabel hint = new JLabel(restore ? "勾选要回滚的文件（默认全部）：" : "勾选要重命名的文件（默认全部）：");
        head.add(hint, BorderLayout.NORTH);
        search.setPreferredSize(JBUI.size(680, 30));
        head.add(search, BorderLayout.CENTER);
        panel.add(head, BorderLayout.NORTH);

        panel.add(new JBScrollPane(table), BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, JBUI.scale(6)));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, JBUI.scale(8), 0));
        buttons.add(buttonRescan);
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
                        String prefix = folder.getPackagePrefix();
                        roots.put(file.toNioPath(), prefix == null ? "" : prefix);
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

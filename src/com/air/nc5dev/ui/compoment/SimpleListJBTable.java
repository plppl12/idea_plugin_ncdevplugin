package com.air.nc5dev.ui.compoment;

import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.ReflectUtil;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.V;
import com.google.common.collect.Lists;
import com.intellij.openapi.ide.CopyPasteManager;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.tangsu.mstsc.ui.BaseSimpleListTable;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableColumn;
import javax.swing.table.TableModel;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

/**
 * <br>
 * <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2023/10/17 0017 14:09
 * @project
 * @Version
 */
public class SimpleListJBTable<T> extends BaseSimpleListTable {
    List<T> rows;
    ArrayList<MsgTableDialogColumnDTO> mcs;

    /**
     * 单元格是否允许编辑（编辑只影响界面显示，不会反写到数据对象），主要为了双击能选中文字方便复制
     */
    private boolean cellsEditable;
    private boolean copyInstalled;

    public static <T> SimpleListJBTable<T> of(List<T> rows) {
        Object row = rows.get(0);
        Class<?> clz = row.getClass();
        Field[] dfs = ReflectUtil.getFields(clz);

        ArrayList<MsgTableDialogColumnDTO> mcs = Lists.newArrayList();
        for (Field df : dfs) {
            MsgTableDialogColumnDTO mc = MsgTableDialogColumnDTO.of(df);
            if (mc == null) {
                continue;
            }

            mcs.add(mc);
        }

        if (mcs.isEmpty()) {
            throw new RuntimeException(
                    "要显示的数据对象中字段没有发现任何 @com.air.nc5dev.ui.compoment.SimpleListColumn 注解");
        }

        mcs.sort((m1, m2) -> m1.getSort() - m2.getSort());

        SimpleListJBTable t = new SimpleListJBTable(new DefaultTableModel(
                mcs.stream().map(MsgTableDialogColumnDTO::getTitle).toArray(), 0));
        t.rows = rows;
        t.mcs = mcs;
        t.setData2UI();

        return t;
    }

    private SimpleListJBTable(TableModel tableModel) {
        super(tableModel);
    }

    /**
     * 让每个单元格都能编辑（双击进入编辑后可选中文字复制），并装上 Ctrl+C / 右键复制。
     * 只改界面，不会修改 rows 里的数据。
     *
     * @param editable true 可编辑
     */
    public void setCellsEditable(boolean editable) {
        this.cellsEditable = editable;
        installCopySupport();
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        if (!cellsEditable || mcs == null || column < 0 || column >= mcs.size()) {
            return false;
        }

        // 隐藏列不参与编辑
        return !mcs.get(column).isHide();
    }

    /**
     * Ctrl+C 复制选中单元格，右键菜单也能复制单元格 / 整行
     */
    private void installCopySupport() {
        if (copyInstalled) {
            return;
        }
        copyInstalled = true;

        getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK), "nc5dev.copyCells");
        getActionMap().put("nc5dev.copyCells", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                copySelectedCells();
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
            }

            private void maybeShowPopup(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                int row = rowAtPoint(e.getPoint());
                int column = columnAtPoint(e.getPoint());
                if (row >= 0 && column >= 0 && !isCellSelected(row, column)) {
                    changeSelection(row, column, false, false);
                }

                JPopupMenu menu = new JPopupMenu();
                JMenuItem cell = new JMenuItem("复制单元格");
                cell.addActionListener(a -> copySelectedCells());
                JMenuItem lines = new JMenuItem("复制选中行");
                lines.addActionListener(a -> copySelectedRows());
                menu.add(cell);
                menu.add(lines);
                menu.show(SimpleListJBTable.this, e.getX(), e.getY());
            }
        });
    }

    private void copySelectedCells() {
        stopCellEditing();
        int[] selectedRows = getSelectedRows();
        int[] selectedColumns = getSelectedColumns();
        if (selectedRows.length == 0 || selectedColumns.length == 0) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (int row : selectedRows) {
            StringBuilder line = new StringBuilder();
            for (int column : selectedColumns) {
                if (line.length() > 0) {
                    line.append('\t');
                }
                line.append(StringUtil.getSafeString(getValueAt(row, column)));
            }
            sb.append(line).append('\n');
        }

        copyToClipboard(sb.toString());
    }

    private void copySelectedRows() {
        stopCellEditing();
        int[] selectedRows = getSelectedRows();
        if (selectedRows.length == 0) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (int row : selectedRows) {
            StringBuilder line = new StringBuilder();
            for (int column = 0; column < getColumnCount(); column++) {
                if (mcs != null && column < mcs.size() && mcs.get(column).isHide()) {
                    continue;
                }
                if (line.length() > 0) {
                    line.append('\t');
                }
                line.append(StringUtil.getSafeString(getValueAt(row, column)));
            }
            sb.append(line).append('\n');
        }

        copyToClipboard(sb.toString());
    }

    private void stopCellEditing() {
        try {
            if (isEditing() && getCellEditor() != null) {
                getCellEditor().stopCellEditing();
            }
        } catch (Throwable ignore) {
        }
    }

    private static void copyToClipboard(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            CopyPasteManager.getInstance().setContents(new StringSelection(text));
        } catch (Throwable e) {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        }
    }

    public String getSelectKey() {
        return "select";
    }

    public List<T> getDatas() {
        return new ArrayList<>(V.get(rows, Lists.newArrayList()));
    }

    public void setDatas(List<T> rows) {
        this.rows = V.get(rows, Lists.newArrayList());

        setData2UI();
    }

    public void setData2UI() {
        DefaultTableModel m = (DefaultTableModel) getModel();
        while (m.getRowCount() > 0) {
            m.removeRow(0);
        }

        if (CollUtil.isEmpty(rows)) {
            return;
        }

        for (T row : rows) {
            Vector v = new Vector();
            for (MsgTableDialogColumnDTO c : mcs) {
                v.add(ReflectUtil.getFieldValue(row, c.getKey()));
            }
            m.addRow(v);
        }

        fitTableColumns();
    }

    @Override
    public void fitTableColumns() {
        JTableHeader header = getTableHeader();
        if (header == null || mcs == null) return;
        int count = Math.min(getColumnCount(), mcs.size());
        for (int col = 0; col < count; col++) {
            TableColumn column = getColumnModel().getColumn(col);
            MsgTableDialogColumnDTO c = mcs.get(col);
            if (c.isHide()) {
                // 隐藏列锁定为 0 宽，TableColumnWidths.fit() 会跳过 max<=min 的列。
                column.setMaxWidth(0);
                column.setMinWidth(0);
                column.setPreferredWidth(0);
                column.setWidth(0);
            } else {
                column.setMaxWidth(Integer.MAX_VALUE);
                if (c.getWidth() != null) column.setPreferredWidth(c.getWidth());
            }
        }
        // 绝不能遗留 resizingColumn，否则 TableColumnWidths.fit() 会整体跳过。
        header.setResizingColumn(null);
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class MsgTableDialogColumnDTO implements Serializable, Cloneable {
        public static MsgTableDialogColumnDTO of(Field f) {
            SimpleListColumn a = f.getAnnotation(SimpleListColumn.class);
            if (a == null) {
                return null;
            }

            MsgTableDialogColumnDTO m = of(a);
            m.setKey(f.getName());
            return m;
        }

        public static MsgTableDialogColumnDTO of(SimpleListColumn a) {
            if (a == null) {
                return null;
            }

            return MsgTableDialogColumnDTO.builder()
                    .title(a.value())
                    .hide(a.hide())
                    .editbale(a.editbale())
                    .sort(a.sort())
                    .type(a.type())
                    .build();
        }

        String key;
        /**
         * @return
         */
        String title;

        /**
         * 隐藏
         *
         * @return
         */
        boolean hide;
        /**
         * 可编辑
         *
         * @return
         */
        boolean editbale;
        /**
         * 列位置， 越小越优先
         *
         * @return
         */
        int sort = 1000;
        /**
         * 列宽度
         */
        Integer width;
        /**
         * 类型
         *
         * @return
         */
        int type;
    }
}

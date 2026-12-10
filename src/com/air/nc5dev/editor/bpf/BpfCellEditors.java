package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.common.PickerItem;
import com.air.nc5dev.editor.common.SearchPickers;
import com.air.nc5dev.editor.common.SearchTablePickerDialog;
import com.air.nc5dev.util.meta.consts.PropertyDataTypeEnum;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.ui.JBUI;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

import javax.swing.*;
import javax.swing.table.TableCellEditor;
import javax.xml.parsers.SAXParserFactory;
import java.awt.*;
import java.io.InputStream;
import java.util.List;
import java.util.*;

/**
 * BPF 表格单元格编辑器：REF 列统一使用可搜索的 Table 参照弹框。
 */
final class BpfCellEditors {
    private static final int MAX_ITEMS = 3000;

    private BpfCellEditors() {
    }

    /**
     * NC 基本类型候选项：只取官方 NC 类型（枚举名 BS0000 开头），不含 BIP 专用扩展类型。
     * 返回枚举集合，由调用方决定展示名与回写编码。
     */
    private static List<PropertyDataTypeEnum> baseTypes() {
        List<PropertyDataTypeEnum> types = new ArrayList<>();
        for (PropertyDataTypeEnum type : PropertyDataTypeEnum.values()) {
            if (type.name().startsWith("BS0000")) {
                types.add(type);
            }
        }
        return types;
    }

    /**
     * 参照数据源种类：NC 元数据类型 / Java 类全名。
     */
    enum RefKind {
        DATA_TYPE("选择类型"),
        JAVA_CLASS("选择 Java 类");

        final String title;

        RefKind(String title) {
            this.title = title;
        }
    }

    /**
     * 文本框 + 浏览按钮的单元格编辑器，回写 PickerItem.key。
     */
    static final class ReferenceCellEditor extends AbstractCellEditor implements TableCellEditor {
        private final Project project;
        private final RefKind kind;
        // Swing 组件一律在构造器内创建，避免 JRebel 重载时 UI 初始化器抛错。
        private final TextFieldWithBrowseButton field;
        private String value = "";

        ReferenceCellEditor(Project project, RefKind refKind) {
            this.project = project;
            this.kind = refKind == null ? RefKind.DATA_TYPE : refKind;
            this.field = new TextFieldWithBrowseButton();
            field.getTextField().setColumns(18);
            // 避免按钮抢焦点触发 JTable 的 terminateEditOnFocusLost 提前结束编辑。
            field.getButton().setFocusable(false);
            field.setToolTipText("点击右侧按钮打开" + kind.title + "对话框");
            field.addActionListener(event -> browse());
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object current, boolean selected,
                                                     int row, int column) {
            value = current == null ? "" : String.valueOf(current);
            field.setText(value);
            field.setToolTipText(value);
            return field;
        }

        @Override
        public Object getCellEditorValue() {
            return value;
        }

        private void browse() {
            SearchTablePickerDialog dialog = new SearchTablePickerDialog(
                    project, kind.title, items(), false);
            if (!dialog.showAndGet()) {
                return;
            }
            List<PickerItem> picked = dialog.selection();
            if (picked.isEmpty()) {
                return;
            }
            PickerItem item = picked.get(0);
            value = item.key();
            field.setText(item.label().isEmpty() ? value : item.label());
            field.setToolTipText(value);
        }

        private List<PickerItem> items() {
            return referenceItems(project, kind);
        }
    }

    /**
     * 复合类型编辑器：可键入/下拉选基本类型的 ComboBox + 打开类型参照弹框的按钮，
     * 对齐官方 TypeSelectCellEditor 的 CCombo + 按钮形态。
     */
    static final class TypeCellEditor extends AbstractCellEditor implements TableCellEditor {
        private final Project project;
        // Swing 组件一律在构造器内创建，避免 JRebel 重载时 UI 初始化器抛错。
        private final ComboBox<PropertyDataTypeEnum> types;
        private final JButton browse;
        private final JPanel panel;
        private String value = "";

        TypeCellEditor(Project project) {
            this.project = project;
            // 直接放入 NC 官方类型枚举；下拉显示可读的类型名（typeDisplayName），回写仍是 dataType 编码。
            this.types = new ComboBox<>(baseTypes().toArray(new PropertyDataTypeEnum[0]));
            this.types.setRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object val, int index,
                                                              boolean isSelected, boolean cellHasFocus) {
                    Component c = super.getListCellRendererComponent(list, val, index, isSelected, cellHasFocus);
                    if (c instanceof JLabel && val instanceof PropertyDataTypeEnum) {
                        ((JLabel) c).setText(((PropertyDataTypeEnum) val).typeDisplayName);
                    }
                    return c;
                }
            });
            this.browse = new JButton("…");
            this.panel = new JPanel(new BorderLayout(JBUI.scale(2), 0));
            types.setEditable(true);
            browse.setFocusable(false);
            browse.setToolTipText("打开类型参照，选择工程内实体/枚举/业务接口");
            // 表格单元格内收窄按钮：去掉默认按钮内边距，固定紧凑尺寸（高 DPI 友好）
            browse.setMargin(JBUI.insets(0, 2, 0, 2));
            Dimension browseSize = JBUI.size(20, 20);
            browse.setPreferredSize(browseSize);
            browse.setMinimumSize(browseSize);
            browse.setMaximumSize(browseSize);
            panel.add(types, BorderLayout.CENTER);
            panel.add(browse, BorderLayout.EAST);
            browse.addActionListener(event -> openReference());
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object current, boolean selected,
                                                     int row, int column) {
            value = current == null ? "" : String.valueOf(current);
            // 单元格里存的是编码或历史显示名，反查回枚举后选中；工程实体/未知值仍按文本展示。
            PropertyDataTypeEnum match = PropertyDataTypeEnum.agest(value, null);
            types.setSelectedItem(match);
            types.getEditor().setItem(match == null ? value : match.typeDisplayName);
            return panel;
        }

        @Override
        public Object getCellEditorValue() {
            Object selected = types.getSelectedItem();
            if (selected instanceof PropertyDataTypeEnum) {
                // 官方 dataType 存的是 BS0000 编码，不是显示名。
                value = ((PropertyDataTypeEnum) selected).dataType;
                return value;
            }
            // 用户手输的文本（可能是显示名或工程实体标识），尽量归一化回官方编码。
            Object editorItem = types.getEditor().getItem();
            if (editorItem == null) {
                editorItem = selected;
            }
            String text = editorItem == null ? "" : String.valueOf(editorItem);
            PropertyDataTypeEnum match = PropertyDataTypeEnum.agest(text, null);
            value = match == null ? text : match.dataType;
            return value;
        }

        private void openReference() {
            SearchTablePickerDialog dialog = new SearchTablePickerDialog(
                    project, RefKind.DATA_TYPE.title, referenceItems(project, RefKind.DATA_TYPE), false);
            if (!dialog.showAndGet()) {
                return;
            }
            List<PickerItem> picked = dialog.selection();
            if (picked.isEmpty()) {
                return;
            }
            value = picked.get(0).key();
            PropertyDataTypeEnum match = PropertyDataTypeEnum.agest(value, null);
            types.setSelectedItem(match);
            types.getEditor().setItem(match == null ? value : match.typeDisplayName);
        }
    }

    /**
     * 统一构造参照候选：基本类型 + 工程 .bmf 元数据，或工程 Java 类。
     */
    private static List<PickerItem> referenceItems(Project project, RefKind kind) {
        Map<String, PickerItem> byKey = new LinkedHashMap<>();
        if (kind == RefKind.JAVA_CLASS) {
            for (PickerItem item : projectClasses(project)) {
                byKey.putIfAbsent(item.key(), item);
            }
        } else {
            for (PropertyDataTypeEnum type : baseTypes()) {
                byKey.putIfAbsent(type.dataType,
                        new PickerItem(type.dataType, type.typeDisplayName, "基本类型 · " + type.dbtype));
            }
            for (PickerItem item : metadataTypes(project)) {
                byKey.putIfAbsent(item.key(), item);
            }
        }
        List<PickerItem> result = new ArrayList<>(byKey.values());
        result.sort(Comparator.comparing(PickerItem::key));
        return SearchPickers.fromItems(result);
    }

    /**
     * 从工程源码根下的 .java 文件推导全限定类名，不依赖 Java 模块的可选加载。
     */
    private static List<PickerItem> projectClasses(Project project) {
        List<VirtualFile> files = new ArrayList<>();
        if (project == null || project.isDisposed()) {
            return Collections.emptyList();
        }
        try {
            ReadAction.run(() -> ProjectFileIndex.getInstance(project).iterateContent(file -> {
                if (!file.isDirectory() && "java".equalsIgnoreCase(file.getExtension())) {
                    files.add(file);
                }
                return true;
            }));
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
        Map<String, PickerItem> byKey = new LinkedHashMap<>();
        for (VirtualFile file : files) {
            if (byKey.size() >= MAX_ITEMS) {
                break;
            }
            try {
                String path = file.getPath();
                VirtualFile root = ReadAction.compute(() ->
                        ProjectFileIndex.getInstance(project).getSourceRootForFile(file));
                String relative = root != null && path.startsWith(root.getPath() + "/")
                        ? path.substring(root.getPath().length() + 1) : path;
                String qualified = relative.replace('\\', '/').replace('/', '.');
                if (qualified.endsWith(".java")) {
                    qualified = qualified.substring(0, qualified.length() - 5);
                }
                if (qualified.isEmpty()) {
                    continue;
                }
                int dot = qualified.lastIndexOf('.');
                String simple = dot < 0 ? qualified : qualified.substring(dot + 1);
                byKey.putIfAbsent(qualified, new PickerItem(qualified, simple, "工程 · " + path));
            } catch (Throwable ignored) {
                // 单个文件定位失败不影响其它候选项。
            }
        }
        return new ArrayList<>(byKey.values());
    }

    /**
     * 读取工程 .bmf 中的实体/枚举/业务接口，作为类型参照候选项。
     */
    private static List<PickerItem> metadataTypes(Project project) {
        List<VirtualFile> files = new ArrayList<>();
        if (project == null || project.isDisposed()) {
            return Collections.emptyList();
        }
        try {
            ReadAction.run(() -> ProjectFileIndex.getInstance(project).iterateContent(file -> {
                if (!file.isDirectory() && "bmf".equalsIgnoreCase(file.getExtension())) {
                    files.add(file);
                }
                return true;
            }));
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
        Map<String, PickerItem> byKey = new LinkedHashMap<>();
        SAXParserFactory factory = SAXParserFactory.newInstance();
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        } catch (Throwable ignored) {
            // 老解析器不支持该特性时仍可读取普通 BMF 文件。
        }
        for (VirtualFile file : files) {
            if (byKey.size() >= MAX_ITEMS) {
                break;
            }
            try (InputStream input = file.getInputStream()) {
                factory.newSAXParser().parse(input, new MetadataHandler(byKey, file.getPath()));
            } catch (Throwable ignored) {
                // 单个 BMF 损坏或无法读取时跳过。
            }
        }
        return new ArrayList<>(byKey.values());
    }

    /**
     * SAX 处理器：只收集 celllist 直接子节点里的实体、枚举和业务接口。
     */
    private static final class MetadataHandler extends DefaultHandler {
        private final Map<String, PickerItem> byKey;
        private final String location;
        private int depth;
        private int cellsAt = -1;

        MetadataHandler(Map<String, PickerItem> byKey, String location) {
            this.byKey = byKey;
            this.location = location;
        }

        @Override
        public void startElement(String uri, String localName, String tag, Attributes attributes) {
            depth++;
            if ("celllist".equalsIgnoreCase(tag)) {
                cellsAt = depth;
                return;
            }
            if (cellsAt < 0 || depth != cellsAt + 1) {
                return;
            }
            String kind;
            switch (tag.toLowerCase(Locale.ROOT)) {
                case "entity":
                    kind = "实体";
                    break;
                case "enumerate":
                    kind = "枚举";
                    break;
                case "busiitf":
                case "busiiterface":
                case "busininterface":
                case "businessinterface":
                    kind = "业务接口";
                    break;
                default:
                    return;
            }
            String id = attributes.getValue("id");
            if (id == null || id.trim().isEmpty()) {
                return;
            }
            String name = attributes.getValue("name");
            String display = attributes.getValue("displayName");
            String label = display != null && !display.trim().isEmpty() ? display.trim()
                    : name != null && !name.trim().isEmpty() ? name.trim() : id.trim();
            byKey.putIfAbsent(id.trim(), new PickerItem(id.trim(), label, location + " · " + kind));
        }

        @Override
        public void endElement(String uri, String localName, String tag) {
            if (cellsAt == depth) {
                cellsAt = -1;
            }
            depth--;
        }
    }
}

package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.bpf.model.*;
import com.air.nc5dev.editor.bpf.util.BpfAttrs;
import com.air.nc5dev.editor.bpf.util.BpfGeometry;
import com.air.nc5dev.editor.common.CanvasSideRail;
import com.air.nc5dev.editor.common.MetadataPublisher;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.JBColor;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.ui.JBUI;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellEditor;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** BPF diagram, outline and property editor with one shared XML draft. */
final class BpfWorkspace implements BpfContracts.Workspace {
    private static final Set<String> BOOLEANS = Set.of("needlog", "remote", "singleton", "isAuthorization",
            "isBusiActivity", "isBusiOperation", "isAggVOReturn", "isAggVO", "preLoad");
    private static final Map<String, String[]> OPTIONS = Map.of(
            "logtype", new String[]{"ADD", "MODIFY", "DELETE", "IGNORE"},
            "transprop", new String[]{"CMT", "NOT_SUPPORT", "NOT_REMOTE"},
            "transKind", new String[]{"NEVER", "REQUIRED", "SUPPORTS", "MANDATORY", "REQUIRES_NEW", "NOT_SUPPORTED"},
            "dataTypeStyle", new String[]{"SINGLE", "ARRAY", "VO", "AGGVO"},
            "visibility", new String[]{"public", "protected", "default", "private"},
            "paramTypeForLog", new String[]{"0", "1", "2", "3", "4", "5", "6", "7"},
            "forBusinessEntity", new String[]{"Y", "N"});
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("name", "编码"), Map.entry("displayName", "显示名称"), Map.entry("version", "版本"),
            Map.entry("description", "描述"), Map.entry("fullClassName", "类名"),
            Map.entry("implClsName", "实现类"), Map.entry("dataType", "数据类型 ID"),
            Map.entry("dataTypeStyle", "类型样式"), Map.entry("namespace", "命名空间"),
            Map.entry("ownModule", "所属模块"), Map.entry("remote", "远程调用"),
            Map.entry("singleton", "单例"), Map.entry("transprop", "事务属性"),
            Map.entry("transKind", "事务传播"), Map.entry("logtype", "日志类型"),
            Map.entry("needlog", "记录日志"), Map.entry("methodException", "方法异常"),
            Map.entry("defclassname", "返回类型类名"), Map.entry("paramdefclassname", "参数类型类名"),
            Map.entry("paramTypeForLog", "日志参数类型"));

    private final Project project;
    private final BpfDocument model;
    private final BpfSession session;
    private final JPanel panel = new JPanel(new BorderLayout());
    private final Tree outline = new Tree();
    private final JLabel status = new JLabel();
    private final Diagram diagram = new Diagram();
    private final JButton zoom = new JButton("100% ▾");
    private final BpfInterfaceView interfaceView = new BpfInterfaceView(this::select, this::editField,
            owner -> addChild(owner, BpfNodeKind.OPERATION), method -> addChild(method, BpfNodeKind.PARAMETER),
            this::addImplementation, this::remove, this::move);
    private final Properties properties = new Properties();
    private final JBTable table = new JBTable(properties) {
        @Override public TableCellEditor getCellEditor(int row, int column) {
            String key = properties.keys.get(convertRowIndexToModel(row));
            String[] options = BOOLEANS.contains(key) ? new String[]{"true", "false"} : OPTIONS.get(key);
            if (column != 1 || options == null) return super.getCellEditor(row, column);
            ComboBox<String> box = new ComboBox<>(options);
            String current = selection.attr(key);
            if (java.util.Arrays.stream(options).noneMatch(current::equals)) box.addItem(current);
            return new DefaultCellEditor(box);
        }
    };
    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private final ArrayDeque<String> undo = new ArrayDeque<>();
    private final ArrayDeque<String> redo = new ArrayDeque<>();
    private final PropertyChangeListener selectionListener = event -> reveal((String) event.getNewValue());
    private BpfXmlSupport.Image image;
    private BpfNode selection;
    private String baseline;
    private String baselineModel;
    private long savedVersion;
    private String appliedXml;
    private boolean selecting;
    private boolean disposed;
    private BpfNodeKind placementTool;
    private BpfRelationKind relationTool;
    private BpfNode relationStart;

    BpfWorkspace(Project project, VirtualFile file, BpfLoadResult result) {
        this.project = project;
        model = new BpfDocument(result.document(), result.sourceImage());
        image = (BpfXmlSupport.Image) result.sourceImage();
        baseline = result.text();
        baselineModel = model.canonical();
        savedVersion = model.component().version();
        session = BpfSession.get(project, file);
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        button(toolbar, "新增业务操作", () -> add(BpfNodeKind.BUSIOPERATION));
        button(toolbar, "新增操作接口", () -> add(BpfNodeKind.OPINTERFACE));
        button(toolbar, "新增方法", () -> add(BpfNodeKind.OPERATION));
        button(toolbar, "新增参数", () -> add(BpfNodeKind.PARAMETER));
        button(toolbar, "关联方法", this::link);
        button(toolbar, "删除", this::remove);
        button(toolbar, "参数上移", () -> move(true));
        button(toolbar, "参数下移", () -> move(false));
        button(toolbar, "撤销", () -> restore(undo, redo));
        button(toolbar, "重做", () -> restore(redo, undo));
        button(toolbar, "复制 BPF 文件…", () -> BpfFileActions.duplicate(project, file));
        zoom.setToolTipText("Ctrl + 滚轮缩放，拖动空白处平移画板");
        zoom.addActionListener(event -> {
            JPopupMenu presets = new JPopupMenu();
            for (int percent : new int[]{25, 50, 75, 100, 125, 150, 200, 300, 500}) {
                JMenuItem item = new JMenuItem(percent + "%");
                item.addActionListener(click -> diagram.setZoom(percent));
                presets.add(item);
            }
            presets.show(zoom, 0, zoom.getHeight());
        });
        toolbar.add(zoom);
        button(toolbar, "发布元数据…", () -> {
            if (!commitCell()) return;
            List<String> errors = validate();
            if (!errors.isEmpty()) {
                Messages.showErrorDialog(project, String.join("\n", errors), "BPF 发布校验");
                return;
            }
            MetadataPublisher.publishBusinessModel(project, file, model.component().label(),
                    () -> !disposed && !project.isDisposed() && file.isValid(), this::isDirty, status::setText);
        });
        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(buildCanvasLayout(), BorderLayout.CENTER);
        panel.add(status, BorderLayout.SOUTH);
        outline.addTreeSelectionListener(event -> {
            if (selecting) return;
            if (!commitCell()) {
                select(selection);
                return;
            }
            Object path = outline.getLastSelectedPathComponent();
            if (path instanceof Item) select(((Item) path).node);
        });
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), "bpf.select");
        panel.getActionMap().put("bpf.select", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                setTool(null, null);
            }
        });
        refresh(model.component());
        session.attach(this, result);
        session.addSelectionListener(selectionListener);
    }

    private JComponent buildCanvasLayout() {
        JPanel canvas = new JPanel(new BorderLayout());
        JBSplitter content = new JBSplitter(false, 0.72f);
        JBSplitter split = new JBSplitter(false, 0.75f);
        JPanel navigation = new JPanel(new BorderLayout());
        JPanel inspector = new JPanel(new BorderLayout());
        JBSplitter main = new JBSplitter(true, 0.65f);
        JPanel modelView = new JPanel(new BorderLayout());
        JPanel palette = buildPalette();
        JPanel tools = new JPanel(new BorderLayout());
        JPanel navigationRail = CanvasSideRail.create("‹", "展开模型对象", () -> {
            canvas.remove(content);
            split.setFirstComponent(content);
            split.setSecondComponent(navigation);
            canvas.add(split, BorderLayout.CENTER);
            canvas.revalidate();
            canvas.repaint();
        });
        JPanel inspectorRail = CanvasSideRail.create("‹", "展开属性", () -> {
            content.setSecondComponent(inspector);
            canvas.revalidate();
            canvas.repaint();
        });
        JPanel modelRail = CanvasSideRail.create("⌃", "展开操作接口模型视图", () ->
                main.setSecondComponent(modelView));
        JPanel paletteRail = CanvasSideRail.create("‹", "展开工具箱", () -> tools.setVisible(true));
        navigation.add(sidebarHeader("模型对象", () -> {
            split.setSecondComponent(null);
            split.setFirstComponent(null);
            canvas.remove(split);
            canvas.add(content, BorderLayout.CENTER);
            navigationRail.setVisible(true);
            canvas.revalidate();
            canvas.repaint();
        }), BorderLayout.NORTH);
        inspector.add(sidebarHeader("属性", () -> {
            content.setSecondComponent(null);
            inspectorRail.setVisible(true);
            canvas.revalidate();
            canvas.repaint();
        }), BorderLayout.NORTH);
        navigation.add(new JBScrollPane(outline), BorderLayout.CENTER);
        inspector.add(new JBScrollPane(table), BorderLayout.CENTER);
        modelView.add(sidebarHeader("模型视图（操作接口）", () -> {
            main.setSecondComponent(null);
            modelRail.setVisible(true);
        }), BorderLayout.NORTH);
        modelView.add(interfaceView, BorderLayout.CENTER);
        JPanel graphPanel = new JPanel(new BorderLayout());
        graphPanel.add(new JBScrollPane(diagram), BorderLayout.CENTER);
        tools.add(sidebarHeader("Palette", () -> {
            tools.setVisible(false);
            paletteRail.setVisible(true);
            setTool(null, null);
        }), BorderLayout.NORTH);
        tools.add(palette, BorderLayout.CENTER);
        graphPanel.add(tools, BorderLayout.EAST);
        main.setFirstComponent(graphPanel);
        main.setSecondComponent(modelView);
        content.setFirstComponent(main);
        content.setSecondComponent(inspector);
        split.setFirstComponent(content);
        split.setSecondComponent(navigation);
        canvas.add(split, BorderLayout.CENTER);
        canvas.add(CanvasSideRail.stack(navigationRail, inspectorRail, modelRail, paletteRail), BorderLayout.EAST);
        return canvas;
    }

    private JPanel buildPalette() {
        JPanel palette = new JPanel();
        palette.setLayout(new BoxLayout(palette, BoxLayout.Y_AXIS));
        button(palette, "选择", () -> setTool(null, null));
        palette.add(new JLabel("业务组件"));
        button(palette, "接口", () -> setTool(BpfNodeKind.OPINTERFACE, null));
        button(palette, "业务操作", () -> setTool(BpfNodeKind.BUSIOPERATION, null));
        button(palette, "业务活动", () -> setTool(BpfNodeKind.ACTIVITY, null));
        button(palette, "注释", () -> setTool(BpfNodeKind.NOTE, null));
        palette.add(new JLabel("关联关系"));
        for (BpfRelationKind kind : BpfRelationKind.values()) {
            button(palette, kind.label, () -> setTool(null, kind));
        }
        return palette;
    }

    private void setTool(BpfNodeKind placement, BpfRelationKind relation) {
        placementTool = placement;
        relationTool = relation;
        relationStart = null;
        diagram.setCursor(Cursor.getPredefinedCursor(placement == null && relation == null
                ? Cursor.DEFAULT_CURSOR : Cursor.CROSSHAIR_CURSOR));
        if (placement != null) {
            status.setText("点击画板空白处放置节点，Esc 退出");
        } else if (relation != null) {
            status.setText("绘制" + relation.label + "：请先选择起点");
        } else {
            updateStatus();
        }
    }

    private JComponent sidebarHeader(String title, Runnable collapse) {
        JPanel header = new JPanel(new BorderLayout());
        JLabel label = new JLabel(title);
        label.setBorder(JBUI.Borders.emptyLeft(6));
        JButton button = new JButton("收起");
        button.setToolTipText("收起" + title);
        button.addActionListener(event -> {
            if (commitCell()) {
                collapse.run();
            }
        });
        header.add(label, BorderLayout.CENTER);
        header.add(button, BorderLayout.EAST);
        return header;
    }

    private static void button(JPanel panel, String text, Runnable run) {
        JButton button = new JButton(text);
        button.addActionListener(event -> run.run());
        panel.add(button);
    }

    private void refresh(BpfNode preferred) {
        Item root = new Item(model.component());
        Map<String, String> methodNames = new HashMap<>();
        for (var owner : model.opInterfaces()) for (var method : model.operations(owner)) {
            methodNames.put(method.id(), owner.attr("name") + "." + method.attr("name"));
        }
        for (var node : model.busiOperations()) {
            Item item = new Item(node);
            root.add(item);
            for (var reference : model.refOperations(node)) {
                item.add(new Item(reference, "关联方法 · " + methodNames.getOrDefault(reference.id(), reference.id())));
            }
        }
        for (var node : model.opInterfaces()) {
            Item item = new Item(node);
            root.add(item);
            for (var method : model.operations(node)) {
                Item child = new Item(method);
                item.add(child);
                for (var parameter : model.parameters(method)) child.add(new Item(parameter));
            }
            for (var implementation : node.implementations()) {
                item.add(new Item(implementation));
            }
        }
        for (BpfNode node : model.diagramNodes()) {
            if (!(node instanceof BpfBusiOperation) && !(node instanceof BpfOpInterface)) {
                root.add(new Item(node));
            }
        }
        for (BpfDependConnection connection : model.connections()) {
            root.add(new Item(connection, BpfRelationKind.of(connection.element().getName()).label));
        }
        selecting = true;
        outline.setModel(new DefaultTreeModel(root));
        selecting = false;
        select(preferred);
        diagram.revalidate();
        updateStatus();
    }

    private void select(BpfNode node) {
        selecting = true;
        selection = node == null ? model.component() : node;
        var items = ((Item) outline.getModel().getRoot()).preorderEnumeration();
        while (items.hasMoreElements()) {
            Item item = (Item) items.nextElement();
            if (item.node.element() != selection.element()) continue;
            TreePath path = new TreePath(item.getPath());
            outline.setSelectionPath(path);
            outline.scrollPathToVisible(path);
            break;
        }
        properties.refresh();
        interfaceView.showSelection(selection);
        diagram.repaint();
        if (selection.kind() != BpfNodeKind.REFOPERATION && !selection.id().isBlank()) {
            session.setSelectedKey("id:" + selection.id());
        }
        selecting = false;
    }

    private void reveal(String key) {
        if (selecting || key == null || !key.startsWith("id:") || isEditing()) return;
        var items = ((Item) outline.getModel().getRoot()).preorderEnumeration();
        while (items.hasMoreElements()) {
            BpfNode node = ((Item) items.nextElement()).node;
            if (node.kind() != BpfNodeKind.REFOPERATION && key.equals("id:" + node.id())) {
                select(node);
                return;
            }
        }
    }

    private void add(BpfNodeKind kind) {
        if (!commitCell()) return;
        if ((kind == BpfNodeKind.OPERATION && !(selection instanceof BpfOpInterface))
                || (kind == BpfNodeKind.PARAMETER && !(selection instanceof BpfOperation))) {
            Messages.showInfoMessage(project, "请先在大纲中选择所属接口或方法。", "新增 BPF 对象");
            return;
        }
        if (kind == BpfNodeKind.OPERATION || kind == BpfNodeKind.PARAMETER) {
            addChild(selection, kind);
            return;
        }
        Point position = new Point(Math.max(24, (int) (diagram.getPreferredSize().width / diagram.scale()) - 12), 24);
        addDiagramNode(kind, position);
    }

    private void addChild(BpfNode owner, BpfNodeKind kind) {
        if (owner == null || !commitCell()) {
            return;
        }
        String name = Messages.showInputDialog(project, "输入对象编码", "新增 BPF 对象", null);
        if (name == null || name.isBlank()) return;
        String before = currentXml();
        BpfNode created = kind == BpfNodeKind.OPERATION ? model.addOperation((BpfOpInterface) owner, name.trim())
                : model.addParameter((BpfOperation) owner, name.trim());
        edited(before, created);
    }

    private void addDiagramNode(BpfNodeKind kind, Point position) {
        boolean note = kind == BpfNodeKind.NOTE;
        String name = Messages.showInputDialog(project, note ? "输入注释内容" : "输入对象编码", "新增 BPF 对象", null);
        if (name == null || name.isBlank()) {
            return;
        }
        String before = currentXml();
        BpfNode created = model.addDiagramNode(kind, name.trim(), position);
        BpfAttrs.set(created.element(), "versionType", "0");
        edited(before, created);
    }

    private void addImplementation(BpfNode owner) {
        if (!(owner instanceof BpfOpInterface) || !commitCell()) {
            return;
        }
        String name = Messages.showInputDialog(project, "输入实现类全名", "新增操作接口实现类", null);
        if (name != null && !name.isBlank()) {
            String before = currentXml();
            edited(before, model.addImplementation((BpfOpInterface) owner, name.trim()));
        }
    }

    private void link() {
        if (!commitCell() || !(selection instanceof BpfBusiOperation)) {
            Messages.showInfoMessage(project, "请先选择业务操作。", "关联接口方法");
            return;
        }
        List<BpfOperation> methods = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (var owner : model.opInterfaces()) for (var method : model.operations(owner)) {
            methods.add(method);
            names.add(owner.attr("name") + "." + method.attr("name") + "  ·  " + method.id());
        }
        if (methods.isEmpty()) return;
        int choice = Messages.showChooseDialog(project, "选择接口方法", "关联接口方法",
                null, names.toArray(new String[0]), names.get(0));
        if (choice < 0) return;
        String before = currentXml();
        String previousModel = model.canonical();
        BpfNode reference = model.link((BpfBusiOperation) selection, methods.get(choice));
        if (!previousModel.equals(model.canonical())) edited(before, reference);
    }

    private void remove() {
        remove(selection);
    }

    private void remove(BpfNode node) {
        if (node == null || !commitCell() || node.kind() == BpfNodeKind.COMPONENT
                || node.kind() == BpfNodeKind.UNKNOWN) {
            return;
        }
        if (Messages.showYesNoDialog(project, "删除「" + node.label() + "」及其下级和关联记录？",
                "删除 BPF 对象", Messages.getWarningIcon()) != Messages.YES) return;
        BpfNode parent = BpfNodeFactory.wrap(node.element().getParent().getParent());
        String before = currentXml();
        if (model.remove(node, true)) {
            edited(before, parent != null && parent.kind() != BpfNodeKind.UNKNOWN ? parent : model.component());
        }
    }

    private void move(boolean up) {
        move(selection, up);
    }

    private void move(BpfNode node, boolean up) {
        if (node == null || !commitCell()) {
            return;
        }
        String before = currentXml();
        if (up ? model.moveUp(node) : model.moveDown(node)) {
            edited(before, node);
        }
    }

    private void editField(BpfNode node, String key, String value) {
        String before = currentXml();
        if (node.setAttr(key, value)) {
            if (node.kind() == BpfNodeKind.NOTE && "displayName".equals(key)) {
                var remark = node.element().element("remark");
                if (remark == null) {
                    remark = node.element().addElement("remark");
                }
                remark.setText(value);
            }
            model.markChanged(node.element(), false);
            edited(before, node);
        }
    }

    private void edited(String before, BpfNode preferred) {
        appliedXml = null;
        undo.push(before);
        if (undo.size() > 40) undo.removeLast();
        redo.clear();
        publish(preferred);
    }

    private void restore(ArrayDeque<String> from, ArrayDeque<String> to) {
        if (!commitCell() || from.isEmpty()) return;
        String before = currentXml();
        appliedXml = from.pop();
        model.restore(appliedXml);
        to.push(before);
        publish(model.component());
    }

    private void publish(BpfNode preferred) {
        refresh(preferred);
        changes.firePropertyChange("modified", null, isDirty());
        session.changed();
    }

    private void updateStatus() {
        status.setText("BPF 版本 " + model.component().version() + (isDirty() ? "  ·  未保存，Ctrl+S 保存" : "  ·  已保存"));
    }

    boolean isDirty() { return !currentXml().equals(baseline); }
    byte[] encode(String candidate) { return image.encode(candidate); }
    public JComponent component() { return panel; }
    public boolean commitCell() {
        return (!table.isEditing() || table.getCellEditor().stopCellEditing()) && interfaceView.commitCell();
    }
    public boolean isEditing() { return table.isEditing() || interfaceView.isEditing(); }
    public String currentXml() {
        if (appliedXml != null) return appliedXml;
        return baselineModel.equals(model.canonical()) ? baseline : image.fit(model.currentXml());
    }
    public String renderCandidate() {
        return BpfXmlSupport.withVersion(currentXml(), Math.addExact(savedVersion, 1));
    }

    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Map<String, String> owners = new HashMap<>();
        checkIdentity(model.component(), ids, errors);
        for (var owner : model.opInterfaces()) {
            checkIdentity(owner, ids, errors);
            for (var method : model.operations(owner)) {
                checkIdentity(method, ids, errors);
                owners.put(method.id(), owner.id());
                if (!owner.id().equals(method.attr("opItfID")) || !owner.id().equals(method.attr("ownerElementID"))) {
                    errors.add(method.label() + "：方法所属接口不一致");
                }
                Set<String> names = new HashSet<>();
                for (var parameter : model.parameters(method)) {
                    if (!method.id().equals(parameter.attr("operationID")) || parameter.attr("name").isBlank()
                            || !names.add(parameter.attr("name"))) errors.add(method.label() + "：参数编码或所属方法无效");
                }
            }
        }
        for (var operation : model.busiOperations()) {
            checkIdentity(operation, ids, errors);
            for (var ref : model.refOperations(operation)) {
                if (!operation.id().equals(ref.ownerElementID()) || !ref.opItfID().equals(owners.get(ref.id()))) {
                    errors.add(operation.label() + "：关联方法或所属接口不存在或不匹配（" + ref.id() + "）");
                }
            }
        }
        return errors;
    }

    private static void checkIdentity(BpfNode node, Set<String> ids, List<String> errors) {
        if (node.id().isBlank() || node.attr("name").isBlank() || !ids.add(node.id())) {
            errors.add(node.kind() + "「" + node.label() + "」：ID 或编码缺失，或 ID 重复");
        }
    }

    public String applyXmlFromView(String xml) {
        if (!commitCell()) return "请先完成当前单元格编辑";
        String before = currentXml();
        try {
            model.restore(xml);
        } catch (IllegalArgumentException error) {
            return error.getMessage();
        }
        appliedXml = xml;
        undo.push(before);
        redo.clear();
        publish(model.component());
        return null;
    }

    public void markSaved(String canonical, byte[] bytes) {
        model.restore(canonical);
        model.markSaved(canonical, bytes);
        try {
            image = new BpfXmlSupport.Image(bytes, image.charset());
        } catch (java.nio.charset.CharacterCodingException impossible) {
            throw new IllegalStateException(impossible);
        }
        baseline = canonical;
        baselineModel = model.canonical();
        savedVersion = model.component().version();
        appliedXml = null;
        undo.clear();
        redo.clear();
        refresh(model.component());
        session.changed();
    }

    public void addChangeListener(PropertyChangeListener listener) { changes.addPropertyChangeListener(listener); }
    public void removeChangeListener(PropertyChangeListener listener) { changes.removePropertyChangeListener(listener); }
    public void dispose() {
        disposed = true;
        session.removeSelectionListener(selectionListener);
        session.detach(this);
    }

    private static final class Item extends DefaultMutableTreeNode {
        final BpfNode node;
        private String title;
        Item(BpfNode node) { this.node = node; }
        Item(BpfNode node, String title) { this(node); this.title = title; }
        @Override public String toString() {
            if (title != null) return title;
            switch (node.kind()) {
                case BUSIOPERATION: return "业务操作 · " + node.label();
                case OPINTERFACE: return "操作接口 · " + node.label();
                default: return node.label();
            }
        }
    }

    private final class Properties extends AbstractTableModel {
        private final List<String> keys = new ArrayList<>();
        void refresh() {
            keys.clear();
            keys.add("name");
            keys.add("displayName");
            keys.add("description");
            if (selection instanceof BpfOpInterface) keys.addAll(List.of("fullClassName", "implClsName", "remote", "singleton", "transprop"));
            if (selection instanceof BpfBusiOperation) keys.addAll(List.of("fullClassName", "dataType", "needlog", "logtype"));
            if (selection.kind() == BpfNodeKind.ACTIVITY) {
                keys.addAll(List.of("fullClassName", "dataType", "visibility", "isAuthorization", "isService"));
            }
            if (selection instanceof BpfOperation) keys.addAll(List.of("dataType", "defclassname", "methodException", "transKind"));
            if (selection instanceof BpfParameter) keys.addAll(List.of("dataType", "dataTypeStyle", "paramdefclassname", "isAggVO", "paramTypeForLog"));
            if (selection instanceof BpfComponent) keys.addAll(List.of("namespace", "ownModule", "preLoad", "version"));
            for (var attribute : selection.element().attributes()) {
                if (keys.stream().noneMatch(attribute.getName()::equalsIgnoreCase)) keys.add(attribute.getName());
            }
            fireTableDataChanged();
        }
        public int getRowCount() { return keys.size(); }
        public int getColumnCount() { return 2; }
        public String getColumnName(int column) { return column == 0 ? "属性" : "值"; }
        public Object getValueAt(int row, int column) {
            String key = keys.get(row);
            return column == 0 ? LABELS.getOrDefault(key, key) : selection.attr(key);
        }
        public boolean isCellEditable(int row, int column) {
            String key = keys.get(row);
            return column == 1 && !(selection instanceof BpfRefOperation)
                    && selection.kind() != BpfNodeKind.UNKNOWN
                    && !Set.of("id", "version", "versiontype", "componentid", "opitfid", "ownerelementid",
                    "operationid", "sequence", "isbizmodel", "x", "y", "width", "height",
                    "source", "target", "realsource", "realtarget")
                    .contains(key.toLowerCase(java.util.Locale.ROOT));
        }
        public void setValueAt(Object value, int row, int column) {
            editField(selection, keys.get(row), String.valueOf(value));
        }
    }

    private final class Diagram extends JPanel {
        private BpfNode dragged;
        private Point start;
        private Rectangle preview;
        private Point panStart;
        private Point panOrigin;
        private int zoomPercent = 100;

        Diagram() {
            setBackground(JBColor.PanelBackground);
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent event) {
                    if (!SwingUtilities.isLeftMouseButton(event) || !commitCell()) {
                        return;
                    }
                    start = modelPoint(event.getPoint());
                    BpfNode hit = graphNodes().stream().filter(node -> bounds(node).contains(start))
                            .reduce((first, last) -> last).orElse(null);
                    if (placementTool != null || relationTool != null) {
                        useTool(hit, start);
                        return;
                    }
                    dragged = hit;
                    JViewport viewport = viewport();
                    if (dragged == null && viewport != null) {
                        panStart = event.getLocationOnScreen();
                        panOrigin = viewport.getViewPosition();
                        setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                    }
                    select(dragged);
                }
                @Override
                public void mouseDragged(MouseEvent event) {
                    if (panStart != null) {
                        JViewport viewport = viewport();
                        if (viewport != null) {
                            Point screen = event.getLocationOnScreen();
                            moveViewport(viewport, panOrigin.x + panStart.x - screen.x,
                                    panOrigin.y + panStart.y - screen.y);
                        }
                        return;
                    }
                    if (dragged == null) {
                        return;
                    }
                    Point location = modelPoint(event.getPoint());
                    preview = BpfGeometry.of(dragged.element());
                    preview.x = Math.max(0, preview.x + location.x - start.x);
                    preview.y = Math.max(0, preview.y + location.y - start.y);
                    scrollRectToVisible(new Rectangle(event.getX(), event.getY(), 1, 1));
                    repaint();
                }
                @Override
                public void mouseReleased(MouseEvent event) {
                    if (!SwingUtilities.isLeftMouseButton(event)) {
                        return;
                    }
                    if (dragged != null && preview != null) {
                        String before = currentXml();
                        if (BpfGeometry.write(dragged.element(), preview)) {
                            model.markChanged(dragged.element(), false);
                            edited(before, dragged);
                        }
                    }
                    dragged = null;
                    preview = null;
                    panStart = null;
                    panOrigin = null;
                    if (placementTool == null && relationTool == null) {
                        setCursor(Cursor.getDefaultCursor());
                    }
                    repaint();
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
            addMouseWheelListener(event -> {
                if (event.isControlDown()) {
                    setZoom(zoomPercent - event.getWheelRotation(), event.getPoint());
                    event.consume();
                } else if (getParent() instanceof JViewport && getParent().getParent() instanceof JScrollPane) {
                    JScrollPane pane = (JScrollPane) getParent().getParent();
                    pane.dispatchEvent(SwingUtilities.convertMouseEvent(this, event, pane));
                }
            });
        }

        private void useTool(BpfNode hit, Point position) {
            if (placementTool != null) {
                if (hit == null) {
                    BpfNodeKind kind = placementTool;
                    setTool(null, null);
                    addDiagramNode(kind, position);
                }
                return;
            }
            if (hit == null) {
                return;
            }
            if (relationStart == null) {
                relationStart = hit;
                select(hit);
                status.setText("绘制" + relationTool.label + "：请选择终点，Esc 退出");
                return;
            }
            try {
                String before = currentXml();
                var connection = model.connect(relationTool, relationStart, hit);
                setTool(null, null);
                edited(before, connection);
            } catch (IllegalArgumentException error) {
                status.setText(error.getMessage());
            }
        }

        private JViewport viewport() {
            return getParent() instanceof JViewport ? (JViewport) getParent() : null;
        }

        private double scale() {
            return zoomPercent / 100.0;
        }

        private Point modelPoint(Point point) {
            return new Point((int) Math.floor(point.x / scale()), (int) Math.floor(point.y / scale()));
        }

        private void setZoom(int percent) {
            Rectangle visible = getVisibleRect();
            setZoom(percent, new Point((int) visible.getCenterX(), (int) visible.getCenterY()));
        }

        private void setZoom(int percent, Point anchor) {
            int bounded = Math.max(10, Math.min(500, percent));
            if (bounded == zoomPercent || dragged != null || panStart != null) {
                return;
            }
            double ratio = (double) bounded / zoomPercent;
            zoomPercent = bounded;
            zoom.setText(zoomPercent + "% ▾");
            JViewport viewport = viewport();
            if (viewport != null) {
                Point origin = viewport.getViewPosition();
                viewport.setViewSize(getPreferredSize());
                moveViewport(viewport, origin.x + (int) Math.round(anchor.x * (ratio - 1)),
                        origin.y + (int) Math.round(anchor.y * (ratio - 1)));
            }
            revalidate();
            repaint();
        }

        private void moveViewport(JViewport viewport, int x, int y) {
            Dimension view = viewport.getViewSize();
            Dimension extent = viewport.getExtentSize();
            viewport.setViewPosition(new Point(Math.max(0, Math.min(x, view.width - extent.width)),
                    Math.max(0, Math.min(y, view.height - extent.height))));
        }

        private List<BpfNode> graphNodes() {
            return model.diagramNodes();
        }
        private Rectangle bounds(BpfNode node) {
            return dragged != null && node.element() == dragged.element() && preview != null
                    ? preview : BpfGeometry.of(node.element());
        }
        @Override public Dimension getPreferredSize() {
            int width = 160, height = 160;
            for (BpfNode node : graphNodes()) {
                Rectangle box = bounds(node);
                width = Math.max(width, box.x + box.width + 36);
                height = Math.max(height, box.y + box.height + 36);
            }
            return new Dimension((int) Math.ceil(width * scale()), (int) Math.ceil(height * scale()));
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.scale(scale(), scale());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Map<String, Rectangle> positions = new HashMap<>();
            List<BpfNode> nodes = graphNodes();
            for (BpfNode node : nodes) positions.put(node.id(), bounds(node));
            g.setColor(JBColor.GRAY);
            for (var source : model.busiOperations()) for (var ref : model.refOperations(source)) {
                drawEdge(g, positions.get(source.id()), positions.get(ref.opItfID()));
            }
            for (var connection : model.connections()) {
                drawEdge(g, positions.get(connection.source()), positions.get(connection.target()));
            }
            for (BpfNode node : nodes) {
                Rectangle box = bounds(node);
                g.setColor(JBColor.PanelBackground);
                g.fillRoundRect(box.x, box.y, box.width, box.height, 10, 10);
                g.setColor(selection != null && node.element() == selection.element() ? JBColor.BLUE : JBColor.GRAY);
                g.drawRoundRect(box.x, box.y, box.width, box.height, 10, 10);
                Shape clip = g.getClip();
                g.clipRect(box.x + 4, box.y, Math.max(0, box.width - 8), box.height);
                g.setColor(JBColor.foreground());
                g.drawString(nodeTitle(node), box.x + 6, box.y + 20);
                g.drawString(node.label(), box.x + 6, box.y + 41);
                g.setClip(clip);
            }
            g.dispose();
        }

        private String nodeTitle(BpfNode node) {
            switch (node.kind()) {
                case OPINTERFACE:
                    return "操作接口";
                case BUSIOPERATION:
                    return "业务操作";
                case ACTIVITY:
                    return "业务活动";
                case NOTE:
                    return "注释";
                default:
                    return "外部引用";
            }
        }
        private void drawEdge(Graphics2D g, Rectangle from, Rectangle to) {
            if (from == null || to == null) return;
            g.drawLine((int) from.getCenterX(), (int) from.getCenterY(), (int) to.getCenterX(), (int) to.getCenterY());
        }
    }
}

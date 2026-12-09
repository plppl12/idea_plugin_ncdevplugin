package com.air.nc5dev.editor.bmf.publish.nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.common.PickerField;
import com.air.nc5dev.editor.common.PickerItem;
import com.air.nc5dev.editor.common.SearchTablePickerDialog;
import com.air.nc5dev.editor.common.SearchTreePickerDialog;
import com.air.nc5dev.editor.common.SwingDefaults;
import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.editor.database.DatabaseTargetPicker;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.*;
import java.util.function.Supplier;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

public final class BmfSwingPublishDialog extends DialogWrapper {
    // 主题缺少 Swing UI 委托时先补齐，避免字段初始化器里的下拉框构造期抛 Error。
    static {
        SwingDefaults.install();
    }

    private static final String TITLE = "Swing前端模式(NC65模式)";

    private final Project project;
    private final ComboBox<BmfSwingNodePlan.Kind> kind = new ComboBox<>(BmfSwingNodePlan.Kind.values());
    // 纯文本字段保持 JBTextField；参照字段改为 PickerField，控件统一在构造函数体内 new（JRebel 约束）。
    private final JBTextField name = new JBTextField(24);
    private final JBTextField basePackage = new JBTextField(24);
    private final JBTextField output = new JBTextField(24);
    private final PickerField code;
    private final PickerField module;
    private final PickerField moduleCode;
    private final PickerField parentFunction;
    private final PickerField organization;
    private final PickerField menuCode;
    private final PickerField menuParent;
    private final PickerField moduleTree;
    private final JBCheckBox register = new JBCheckBox("发布时执行注册 SQL", true);
    private final JBCheckBox replace = new JBCheckBox("重发时替换同主键注册记录及同路径文件");
    private final JBCheckBox backup = new JBCheckBox("执行 SQL 前备份受影响表");
    private final DatabaseTargetPicker dataSource;
    private final ComboBox<BmfDdlDialect> dialects = new ComboBox<>(BmfDdlDialect.values());
    private final Map<String, JBTextField> textFields;
    private final Map<String, PickerField> pickerFields = new LinkedHashMap<>();
    /** 参照字段的显示名缓存；PickerField 只暴露 key，回填与偏好需要独立记录 label。 */
    private final Map<String, String> pickerLabels = new LinkedHashMap<>();
    private final Map<String, String> defaultPickerKey = new LinkedHashMap<>();
    private final Map<String, String> defaultPickerLabel = new LinkedHashMap<>();
    private final Map<String, JBTextField> extraFields = new LinkedHashMap<>();
    private final Map<String, JBCheckBox> features = new LinkedHashMap<>();
    private final Map<String, String> defaultText = new LinkedHashMap<>();
    private final BmfSwingNodePlan.Kind defaultKind;
    private final NCDataSourceVO defaultDataSource;
    private final String preferencePrefix;
    private final String component;
    private final String entity;

    private BmfSwingPublishDialog(Project project, VirtualFile file, BmfCanvasDocument model) {
        super(project);
        this.project = project;
        preferencePrefix = "nc.bmf.swing.publish." + file.getUrl() + ".";
        var main = model.mainEntity();
        component = BmfCanvasDocument.label(model.root());
        entity = BmfCanvasDocument.label(main);

        // 新增的参照 PickerField 一律在构造函数体内创建，避免 UI 初始化器在 JRebel 重载时抛错。
        code = new PickerField(project, "功能编码", List.of(), PickerField.Mode.TABLE);
        module = new PickerField(project, "模块", List.of(), PickerField.Mode.TABLE);
        moduleCode = new PickerField(project, "模块编码", List.of(), PickerField.Mode.TREE);
        parentFunction = new PickerField(project, "上级功能", List.of(), PickerField.Mode.TABLE);
        organization = new PickerField(project, "组织类型", List.of(), PickerField.Mode.TABLE);
        menuCode = new PickerField(project, "菜单编码", List.of(), PickerField.Mode.TREE);
        menuParent = new PickerField(project, "上级菜单", List.of(), PickerField.Mode.TREE);
        moduleTree = new PickerField(project, "模块树（辅助回填）", List.of(), PickerField.Mode.TREE);
        pickerFields.put("code", code);
        pickerFields.put("module", module);
        pickerFields.put("moduleCode", moduleCode);
        pickerFields.put("parentFunction", parentFunction);
        pickerFields.put("organization", organization);
        pickerFields.put("menuCode", menuCode);
        pickerFields.put("menuParent", menuParent);
        pickerFields.put("moduleTree", moduleTree);
        textFields = Map.of("name", name, "basePackage", basePackage, "output", output);

        name.setText(entity);
        String ownModule = attr(model.root(), "ownModule");
        setPicker("module", ownModule, ownModule);
        String namespace = attr(model.root(), "namespace");
        if (!namespace.isBlank())
            basePackage.setText("nc." + namespace + "." + attr(main, "name").toLowerCase(Locale.ROOT));
        output.setText(project.getBasePath() == null ? file.getParent().getPath() : project.getBasePath());
        boolean masterDetail =
                model.relations().stream().anyMatch(link -> "AggregationRelation".equalsIgnoreCase(link.getName())
                        && attr(main, "id").equals(attr(link, "source")));
        defaultKind = masterDetail ? BmfSwingNodePlan.Kind.MASTER_DETAIL : BmfSwingNodePlan.Kind.SINGLE_BILL;
        dataSource = new DatabaseTargetPicker(project);
        defaultDataSource = dataSource.source();
        // 文件夹按钮改为按需加载：后台执行 SQL，EDT 打开常驻搜索框的 Table/Tree 参照。
        bindLookup(code, BmfSwingLookupSources.functionCode());
        bindLookup(module, BmfSwingLookupSources.module());
        bindLookup(moduleCode, BmfSwingLookupSources.moduleCode());
        bindLookup(parentFunction, BmfSwingLookupSources.parentFunction());
        bindLookup(organization, BmfSwingLookupSources.organization());
        bindLookup(menuCode, BmfSwingLookupSources.menuCode());
        bindLookup(menuParent, BmfSwingLookupSources.menuParent());
        bindLookup(moduleTree, BmfSwingLookupSources.moduleTree());
        for (String key : List.of("menuName", "menuDescription", "functionDescription", "helpName",
                "billType", "billName", "billDate", "businessComponent", "billTemplate",
                "queryCode", "queryName", "printCode", "printName", "clientPackage", "servicePackage",
                "implementationPackage", "interface", "implementation", "queryMethod", "saveMethod", "deleteMethod",
                "workflowMethod",
                "parentField", "treeLabel",
                "language", "functionResource", "menuResource", "functionTranslation", "menuTranslation",
                "billNumberRule")) {
            extraFields.put(key, new JBTextField(24));
        }
        extraFields.get("parentField").setText("pid");
        extraFields.get("treeLabel").setText("name");
        extraFields.get("language").setText("sim");
        addFeature("maintain", "新增、修改、删除与保存", true);
        addFeature("copy", "复制单据", true);
        addFeature("rowActions", "生成表体行操作", true);
        addFeature("addRow", "表体增行", true);
        addFeature("insertRow", "表体插行", true);
        addFeature("deleteRow", "表体删行", true);
        addFeature("copyRow", "表体复制行", true);
        addFeature("pasteRow", "表体粘贴行", true);
        addFeature("paging", "列表分页", false);
        addFeature("print", "打印列表及登记打印模板", false);
        addFeature("workflow", "提交、收回、审批和弃审", false);
        addFeature("related", "根据主键联查", false);
        addFeature("bpf", "生成 BPF", true);
        addFeature("design", "生成节点和服务设计资源", true);
        addFeature("billRegistration", "注册单据类型", false);
        // NC6 官方包路径默认值（反编译 BeanXmlLoader / FunNodeFileFactory / ContextParser / PageInfoSetUtil）：
        // moduleName = 元数据根 ownModule（英文简名，如 ffw，不是 dap_dapsystem 的模块编码）；
        // entityName = 元数据根 name 首字母大写。moduleName 与 nameSpace(namespace) 在官方是两个不同字段，
        // 因此这里不套用 basePackage 的 namespace 推断。
        String moduleName = attr(model.root(), "ownModule").trim();
        String entityNameRaw = attr(model.root(), "name").trim();
        if (!moduleName.isEmpty()) {
            String moduleLower = moduleName.toLowerCase(Locale.ROOT);
            extraFields.get("servicePackage").setText("nc.itf." + moduleLower);
            extraFields.get("implementationPackage").setText("nc.impl." + moduleLower);
            if (!entityNameRaw.isEmpty()) {
                String entityLower = entityNameRaw.toLowerCase(Locale.ROOT);
                String entityName = entityNameRaw.substring(0, 1).toUpperCase(Locale.ROOT) + entityNameRaw.substring(1);
                extraFields.get("clientPackage").setText("nc.ui." + moduleLower + "." + entityLower);
                if (extraFields.get("interface").getText().isBlank())
                    extraFields.get("interface").setText("I" + entityName + "Maintain");
                if (extraFields.get("implementation").getText().isBlank())
                    extraFields.get("implementation").setText(entityName + "MaintainImpl");
            }
        }
        // 必须在默认值 setText 之后收集，Preferences 有上次录入值时仍优先用上次的值。
        extraFields.forEach((key, field) -> defaultText.put(key, field.getText()));
        textFields.forEach((key, field) -> defaultText.put(key, field.getText()));
        pickerFields.forEach((key, field) -> {
            defaultPickerKey.put(key, field.getKey());
            defaultPickerLabel.put(key, pickerLabels.getOrDefault(key, field.getKey()));
        });
        restorePreferences();
        register.addActionListener(event -> backup.setEnabled(register.isSelected()));
        dataSource.addActionListener(event -> alignDialect());
        setTitle(TITLE);
        setOKButtonText("执行发布");
        setCancelButtonText("取消");
        init();
    }

    private void addFeature(String key, String label, boolean selected) {
        var box = new JBCheckBox(label, selected);
        box.putClientProperty("defaultSelected", selected);
        features.put(key, box);
    }

    private void restorePreferences() {
        PropertiesComponent settings = PropertiesComponent.getInstance(project);
        textFields.forEach((key, field) -> field.setText(settings.getValue(preferencePrefix + key,
                defaultText.get(key))));
        extraFields.forEach((key, field) -> field.setText(settings.getValue(preferencePrefix + key,
                defaultText.get(key))));
        // 参照字段用 setValue 回填 key + label，保证界面显示名称、回写仍是编码/主键。
        pickerFields.forEach((key, field) -> setPicker(key,
                settings.getValue(preferencePrefix + key, defaultPickerKey.get(key)),
                settings.getValue(preferencePrefix + key + ".label", defaultPickerLabel.get(key))));
        features.forEach((key, box) -> box.setSelected(
                settings.getBoolean(preferencePrefix + key, Boolean.TRUE.equals(box.getClientProperty(
                        "defaultSelected")))));
        String savedKind = settings.getValue(preferencePrefix + "kind", defaultKind.name());
        kind.setSelectedItem(defaultKind);
        for (BmfSwingNodePlan.Kind candidate : BmfSwingNodePlan.Kind.values()) {
            if (candidate.name().equals(savedKind)) {
                kind.setSelectedItem(candidate);
                break;
            }
        }
        String savedSource = settings.getValue(preferencePrefix + "dataSource");
        dataSource.setSelectedItem(savedSource == null ? defaultDataSource : null);
        if (savedSource != null) {
            for (int index = 0; index < dataSource.getItemCount(); index++) {
                NCDataSourceVO candidate = dataSource.getItemAt(index);
                if (savedSource.equals(sourceKey(candidate))) {
                    dataSource.setSelectedIndex(index);
                    break;
                }
            }
        }
        register.setSelected(settings.getBoolean(preferencePrefix + "register", true));
        backup.setSelected(settings.getBoolean(preferencePrefix + "backup", false));
        backup.setEnabled(register.isSelected());
        alignDialect();
        String savedDialect = settings.getValue(preferencePrefix + "dialect");
        for (BmfDdlDialect dialect : BmfDdlDialect.values()) {
            if (dialect.name().equals(savedDialect)) {
                dialects.setSelectedItem(dialect);
                break;
            }
        }
    }

    private void alignDialect() {
        BmfDdlDialect detected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
        dialects.setSelectedItem(detected == null ? BmfDdlDialect.preferred(project) : detected);
    }

    private void savePreferences() {
        PropertiesComponent settings = PropertiesComponent.getInstance(project);
        textFields.forEach((key, field) -> settings.setValue(preferencePrefix + key, field.getText(),
                defaultText.get(key)));
        extraFields.forEach((key, field) -> settings.setValue(preferencePrefix + key, field.getText(),
                defaultText.get(key)));
        pickerFields.forEach((key, field) -> {
            String savedKey = field.getKey();
            settings.setValue(preferencePrefix + key, savedKey, defaultPickerKey.get(key));
            // 清空按钮绕过 setPicker，key 为空时同步清掉显示名，避免下次回填旧文本。
            settings.setValue(preferencePrefix + key + ".label", savedKey.isEmpty() ? "" : pickerLabels.get(key),
                    defaultPickerLabel.get(key));
        });
        features.forEach((key, box) -> settings.setValue(preferencePrefix + key, box.isSelected(),
                Boolean.TRUE.equals(box.getClientProperty("defaultSelected"))));
        BmfSwingNodePlan.Kind selected = (BmfSwingNodePlan.Kind) kind.getSelectedItem();
        settings.setValue(preferencePrefix + "kind", selected.name(), defaultKind.name());
        settings.setValue(preferencePrefix + "register", register.isSelected(), true);
        settings.setValue(preferencePrefix + "backup", backup.isSelected(), false);
        settings.setValue(preferencePrefix + "dataSource", sourceKey((NCDataSourceVO) dataSource.getSelectedItem()),
                sourceKey(defaultDataSource));
        BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
        BmfDdlDialect detected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
        settings.setValue(preferencePrefix + "dialect", dialect.name(),
                (detected == null ? BmfDdlDialect.preferred(project) : detected).name());
    }

    @Override
    protected Action[] createLeftSideActions() {
        return new Action[]{new AbstractAction("重置默认") {
            @Override
            public void actionPerformed(ActionEvent event) {
                textFields.forEach((key, field) -> field.setText(defaultText.get(key)));
                extraFields.forEach((key, field) -> field.setText(defaultText.get(key)));
                pickerFields.forEach((key, field) -> setPicker(key, defaultPickerKey.get(key),
                        defaultPickerLabel.get(key)));
                features.values().forEach(box -> box.setSelected(Boolean.TRUE.equals(box.getClientProperty(
                        "defaultSelected"))));
                kind.setSelectedItem(defaultKind);
                dataSource.setSelectedItem(defaultDataSource);
                alignDialect();
                register.setSelected(true);
                backup.setSelected(false);
                replace.setSelected(false);
                backup.setEnabled(true);
                setErrorText(null);
                savePreferences();
            }
        }};
    }

    @Override
    protected JComponent createCenterPanel() {
        JButton browse = new JButton("选择…");
        browse.addActionListener(event -> {
            var descriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor();
            descriptor.setTitle("选择 Swing 节点输出目录");
            VirtualFile selected = FileChooser.chooseFile(descriptor, project, null);
            if (selected != null) output.setText(selected.getPath());
        });
        JPanel directory = new JPanel(new BorderLayout(6, 0));
        directory.add(output, BorderLayout.CENTER);
        directory.add(browse, BorderLayout.EAST);
        JComponent general = FormBuilder.createFormBuilder()
                .addLabeledComponent("当前组件", new com.intellij.ui.components.JBLabel(component))
                .addLabeledComponent("主实体", new com.intellij.ui.components.JBLabel(entity))
                .addLabeledComponent("节点类型", kind)
                .addLabeledComponent("功能编码", code)
                .addLabeledComponent("功能名称", name)
                .addLabeledComponent("模块名", module)
                .addLabeledComponent("模块编码", moduleCode)
                .addLabeledComponent("上级功能", parentFunction)
                .addLabeledComponent("组织类型", organization)
                .addLabeledComponent("菜单编码（可选）", menuCode)
                .addLabeledComponent("上级菜单", menuParent)
                .addLabeledComponent("模块树（辅助回填）", moduleTree)
                .addLabeledComponent("Java 基础包名", basePackage)
                .addLabeledComponent("输出目录", directory)
                .addComponent(register)
                .addComponent(backup)
                .addComponent(replace)
                .getPanel();
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("节点和数据库", new JBScrollPane(general));
        tabs.addTab("单据与模板", optionPage("菜单名称", "menuName", "菜单描述", "menuDescription",
                "功能描述", "functionDescription", "帮助名称", "helpName", "单据类型", "billType", "单据类型名称", "billName",
                "业务组件", "businessComponent", "单据日期字段", "billDate", "单据模板类型", "billTemplate",
                "查询模板编码", "queryCode", "查询模板名称", "queryName", "打印模板编码", "printCode",
                "打印模板名称", "printName", "树父字段", "parentField", "树显示字段", "treeLabel",
                "单据号规则编码", "billNumberRule"));
        tabs.addTab("代码名称与多语", optionPage("客户端包", "clientPackage", "接口包", "servicePackage",
                "实现包", "implementationPackage", "接口类名", "interface", "实现类名", "implementation",
                "查询方法名", "queryMethod", "保存方法名", "saveMethod", "删除方法名", "deleteMethod",
                "流程方法名", "workflowMethod", "资源语言（逗号分隔）", "language", "功能资源 ID", "functionResource",
                "菜单资源 ID", "menuResource", "功能翻译（语言=名称，分号分隔）", "functionTranslation",
                "菜单翻译（语言=名称，分号分隔）", "menuTranslation"));
        FormBuilder actions = FormBuilder.createFormBuilder();
        features.values().forEach(actions::addComponent);
        JButton importPlanning = new JButton("从 Excel 规划导入…");
        importPlanning.addActionListener(event -> importPlanning());
        actions.addComponent(importPlanning);
        tabs.addTab("功能与资源", new JBScrollPane(actions.getPanel()));
        tabs.setPreferredSize(new Dimension(740, 570));
        // 数据源和方言置顶：参照查询依赖数据源，让用户打开弹框第一眼就能先选数据源。
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.add(FormBuilder.createFormBuilder()
                .addLabeledComponent("数据库数据源", dataSource)
                .addLabeledComponent("数据库方言", dialects)
                .getPanel(), BorderLayout.NORTH);
        content.add(tabs, BorderLayout.CENTER);
        return content;
    }

    private JComponent optionPage(String... labelsAndKeys) {
        FormBuilder builder = FormBuilder.createFormBuilder();
        for (int index = 0; index < labelsAndKeys.length; index += 2) {
            builder.addLabeledComponent(labelsAndKeys[index], extraFields.get(labelsAndKeys[index + 1]));
        }
        return new JBScrollPane(builder.getPanel());
    }

    /**
     * PickerField 以静态 items 构造，这里把其文件夹按钮改绑到按需加载逻辑：
     * 点击后才执行 SQL，避免在对话框构造期访问数据库。
     */
    private void bindLookup(PickerField field, BmfSwingLookupSources.Source source) {
        for (Component component : field.getComponents()) {
            if (component instanceof TextFieldWithBrowseButton) {
                JButton browseButton = ((TextFieldWithBrowseButton) component).getButton();
                for (ActionListener listener : browseButton.getActionListeners()) {
                    browseButton.removeActionListener(listener);
                }
                browseButton.addActionListener(event -> openLookup(field, source));
                return;
            }
        }
    }

    /** 后台读取参照数据，回到 EDT 打开顶部带常驻搜索框的 Table/Tree 弹框。 */
    private void openLookup(PickerField field, BmfSwingLookupSources.Source source) {
        NCDataSourceVO lookupSource = dataSource.source();
        if (lookupSource == null) {
            setErrorText("请选择查询所用的数据源", dataSource);
            return;
        }
        setErrorText(null);
        new Task.Backgroundable(project, "读取" + source.title(), true) {
            private final List<PickerItem> items = new ArrayList<>();

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = DatabaseConnections.connect(lookupSource)) {
                    items.addAll(BmfSwingLookupSources.load(connection, source, "", indicator));
                } catch (SQLException | ClassNotFoundException error) {
                    throw new IllegalStateException("读取" + source.title() + "失败", error);
                }
            }

            @Override
            public void onSuccess() {
                if (!isShowing()) {
                    return;
                }
                // 标题常驻提示 200 条上限，避免结果静默截断。
                String title = "选择" + source.title() + "（最多 200 条 · 未找到请缩短关键词重试）";
                PickerItem picked = null;
                if (source.shape() == BmfSwingLookupSources.Shape.TREE) {
                    SearchTreePickerDialog dialog = new SearchTreePickerDialog(project, title, items, false);
                    if (dialog.showAndGet() && !dialog.selection().isEmpty()) {
                        picked = dialog.selection().get(0);
                    }
                } else {
                    SearchTablePickerDialog dialog = new SearchTablePickerDialog(project, title, items, false);
                    if (dialog.showAndGet() && !dialog.selection().isEmpty()) {
                        picked = dialog.selection().get(0);
                    }
                }
                if (picked == null) {
                    return;
                }
                if (BmfSwingLookupSources.isPlaceholder(picked)) {
                    // 占位祖先仅用于撑起层级，不作为最终值写回，避免把“上级分组”当编码/主键。
                    setErrorText("上级分组仅用于展开层级，请选择具体记录", dataSource);
                    return;
                }
                if (field == moduleTree) {
                    // NC6 模块树是辅助入口：选中模块后回填模块编码（moduleid）与模块名（systypename）。
                    setPicker("moduleCode", picked.key(), picked.label());
                    setPicker("module", picked.key(), picked.label());
                    return;
                }
                for (Map.Entry<String, PickerField> entry : pickerFields.entrySet()) {
                    if (entry.getValue() == field) {
                        setPicker(entry.getKey(), picked.key(), picked.label());
                        return;
                    }
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                report(project, "读取" + source.title() + "失败", error, lookupSource);
            }
        }.queue();
    }

    /** 统一写入参照字段的 key 与显示名，并同步显示名缓存。 */
    private void setPicker(String key, String value, String label) {
        PickerField field = pickerFields.get(key);
        if (field == null) {
            return;
        }
        String shown = label == null || label.trim().isEmpty() ? value : label;
        field.setValue(value, shown);
        pickerLabels.put(key, shown == null ? "" : shown);
    }

    private void importPlanning() {
        var descriptor = FileChooserDescriptorFactory.createSingleFileDescriptor();
        descriptor.setTitle("选择功能和菜单规划 Excel");
        VirtualFile file = FileChooser.chooseFile(descriptor, project, null);
        if (file == null) {
            return;
        }
        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.File(file.getPath()))) {
            List<Map<String, String>> rows = BmfSwingPlanningSheet.read(workbook);
            String[] labels = rows.stream().map(row -> row.get("code") + "  " + row.getOrDefault("name", ""))
                    .toArray(String[]::new);
            int selected = com.intellij.openapi.ui.Messages.showChooseDialog(project, "选择要导入的功能",
                    "Excel 功能规划", null, labels, labels[0]);
            if (selected >= 0) {
                rows.get(selected).forEach((key, value) -> {
                    if (value.isBlank()) {
                        return;
                    }
                    if (pickerFields.containsKey(key)) {
                        setPicker(key, value, value);
                        return;
                    }
                    JBTextField field = textFields.getOrDefault(key, extraFields.get(key));
                    if (field != null) {
                        field.setText(value);
                    }
                });
            }
        } catch (Exception error) {
            report(project, "导入规划失败", error, null);
        }

    }

    @Override
    protected void doOKAction() {
        try {
            int re = Messages.showYesNoDialog("您是否确定立即执行发布和生成?", "询问", Messages.getQuestionIcon());
            if (re != Messages.OK) {
                return;
            }

            request();
            if (output.getText().isBlank()) throw new IllegalArgumentException("请选择输出目录");
            Path.of(output.getText().trim());
            if (register.isSelected() && dataSource.getSelectedItem() == null) {
                setErrorText(dataSource.getItemCount() == 0 ? "请在 NC HOME 中配置受支持的数据源"
                        : "请选择用于发布的数据源", dataSource.getItemCount() == 0 ? register : dataSource);
                return;
            }
            BmfDdlDialect detected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
            if (register.isSelected() && dialects.getSelectedItem() != detected) {
                setErrorText("执行注册 SQL 时，方言须与数据源一致 · " + detected, dialects);
                return;
            }
            super.doOKAction();
        } catch (IllegalArgumentException error) {
            setErrorText(error.getMessage());
        }
    }

    private BmfSwingNodePlan.Request request() {
        return new BmfSwingNodePlan.Request((BmfSwingNodePlan.Kind) kind.getSelectedItem(), key(code),
                name.getText().trim(), key(module), key(moduleCode), key(parentFunction), key(organization),
                key(menuCode), key(menuParent), basePackage.getText().trim(), publishOptions());
    }

    /** 参照字段回写稳定键（编码或主键），而非界面显示名。 */
    private static String key(PickerField field) {
        return field.getKey().trim();
    }

    public static void open(Project project, VirtualFile file, String snapshot, Supplier<String> current) {
        try {
            SwingDefaults.install();
            BmfSwingPublishDialog form = new BmfSwingPublishDialog(project, file, BmfCanvasDocument.read(snapshot));
            boolean previewRequested = form.showAndGet();
            form.savePreferences();
            if (!previewRequested) return;
            BmfSwingNodePlan.Request request = form.request();
            Path output = Path.of(form.output.getText().trim()).toAbsolutePath().normalize();
            NCDataSourceVO selected = (NCDataSourceVO) form.dataSource.getSelectedItem();
            BmfDdlDialect dialect = (BmfDdlDialect) form.dialects.getSelectedItem();
            prepare(project, file, snapshot, current, request, output, dialect, form.register.isSelected() ?
                            selected : null,
                    form.register.isSelected() && form.backup.isSelected(), form.replace.isSelected());
        } catch (VirtualMachineError | ThreadDeath fatal) {
            throw fatal;
        } catch (Throwable error) {
            report(project, "打开失败", error instanceof Exception ? (Exception) error : new IllegalStateException(error)
                    , null);
        }
    }

    private BmfSwingPublishOptions publishOptions() {
        Map<String, String> values = new LinkedHashMap<>();
        extraFields.forEach((key, field) -> values.put(key, field.getText().trim()));
        var selected = new LinkedHashSet<String>();
        features.forEach((key, box) -> {
            if (box.isSelected()) {
                selected.add(key);
            }
        });
        return new BmfSwingPublishOptions(values, selected);
    }

    private static void prepare(Project project, VirtualFile file, String snapshot, Supplier<String> current,
                                BmfSwingNodePlan.Request request, Path output, BmfDdlDialect dialect,
                                NCDataSourceVO source, boolean backup, boolean replace) {
        new Task.Backgroundable(project, TITLE + " · 生成预览", true) {
            private BmfSwingNodePlan plan;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    plan = BmfSwingNodePlan.prepare(BmfCanvasDocument.read(snapshot), request, dialect);
                    BmfSwingNodePublish.verifyFiles(plan, output.toRealPath(), replace);
                    if (source != null) {
                        indicator.setText2("校验目标数据库 · " + dialect);
                        try (var connection = DatabaseConnections.connect(source)) {
                            BmfSwingNodePublish.verifyDatabase(connection, plan, indicator, replace);
                        }
                    }
                } catch (ProcessCanceledException canceled) {
                    throw canceled;
                } catch (Exception error) {
                    throw new IllegalStateException("准备发布预览失败", error);
                }
            }

            @Override
            public void onSuccess() {
                String target = source == null ? (dialect == null ? "仅输出文件" : "仅输出文件 · " + dialect)
                        : DatabaseTargetPicker.label(source);
                if (project.isDisposed() || !file.isValid()) return;
                if (!preview(project, plan, output, target, source != null, backup, replace).showAndGet()) return;
                if (!file.isValid() || !snapshot.equals(current.get())) {
                    report(project, "预览已过期", new IllegalStateException("BMF 已修改，请重新预览"), null);
                    return;
                }
                execute(project, plan, output, source, backup, replace);
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                report(project, "预览失败", error, source);
            }
        }.queue();
    }

    private static String sourceKey(NCDataSourceVO source) {
        if (source == null) return null;
        String identity = source.getDataSourceName() + "\n" + source.getUser() + "\n" + source.getDatabaseUrl();
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static DialogWrapper preview(Project project, BmfSwingNodePlan plan, Path output, String target,
                                         boolean register, boolean backup, boolean replace) {
        return new DialogWrapper(project) {
            {
                setTitle(TITLE);
                setOKButtonText(register ? "确认发布" : "生成文件");
                setCancelButtonText("取消");
                getOKAction().putValue(DEFAULT_ACTION, Boolean.FALSE);
                getCancelAction().putValue(DEFAULT_ACTION, Boolean.TRUE);
                init();
            }

            @Override
            protected JComponent createCenterPanel() {
                JTabbedPane tabs = new JTabbedPane();
                tabs.addTab("文件", scroll("节点 · " + plan.request.kind + "（查询及编辑预览）\n目标 · " + target
                        + (backup ? "\n执行 SQL 前备份受影响表" : "")
                        + (replace ? "\n重发时替换同主键注册记录和同路径文件" : "") + "\n目录 · " + output + "\n\n" + String.join("\n",
                        plan.files.keySet())));
                tabs.addTab("注册 SQL",
                        scroll(plan.files.get(BmfSwingNodePlan.scriptPath(plan.request, "register.sql"))));
                tabs.addTab("删除 SQL（仅生成）", scroll(plan.files.get(BmfSwingNodePlan.scriptPath(plan.request, "delete" +
                        ".sql"))));
                tabs.setPreferredSize(new Dimension(840, 530));
                return tabs;
            }
        };
    }

    private static void execute(Project project, BmfSwingNodePlan plan, Path output, NCDataSourceVO source,
                                boolean backup, boolean replace) {
        new Task.Backgroundable(project, TITLE + " · " + (source == null ? "生成文件" : "发布"), true) {
            private volatile boolean applied;
            private final List<String> backups = new ArrayList<>();

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = source == null ? null : DatabaseConnections.connect(source)) {
                    BmfSwingNodePublish.apply(plan, output, connection, backup, replace, backups, indicator);
                    applied = true;
                } catch (ProcessCanceledException canceled) {
                    throw canceled;
                } catch (Exception error) {
                    throw new IllegalStateException("处理节点 " + plan.request.code + " 失败" + backupSummary(), error);
                }
            }

            @Override
            public void onSuccess() {
                refresh();
                showDetails(project, source == null ? "文件已生成" : "节点注册完成",
                        output + "\n\n" + String.join("\n", plan.files.keySet()) + backupSummary());
            }

            @Override
            public void onCancel() {
                if (applied) onSuccess();
                else {
                    refresh();
                    if (!backups.isEmpty()) {
                        showDetails(project, "发布已取消", backupSummary());
                    }
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                refresh();
                report(project, "执行失败", error, source);
            }

            private String backupSummary() {
                return backups.isEmpty() ? "" : "\n已创建备份表：" + String.join("、", backups);
            }

            private void refresh() {
                VirtualFileManager.getInstance().asyncRefresh(null);
            }
        }.queue();
    }

    private static void report(Project project, String phase, Throwable error, NCDataSourceVO source) {
        StringWriter stack = new StringWriter();
        error.printStackTrace(new PrintWriter(stack));
        StringBuilder details = new StringBuilder(stack.toString());
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException) {
                SQLException sql = (SQLException) cause;
                details.append("\nJDBC 错误码 · ").append(sql.getErrorCode()).append(" · SQLState ")
                        .append(sql.getSQLState());
            }
        }
        String message = details.toString();
        if (source != null) {
            String url = source.getDatabaseUrl();
            if (url != null && !url.isEmpty()) message = message.replace(url, DatabaseTargetPicker.label(source));
            String password = source.getPassword();
            if (password != null && !password.isEmpty()) message = message.replace(password, "[已隐藏]");
        }
        com.intellij.openapi.diagnostic.Logger.getInstance(BmfSwingPublishDialog.class).warn(phase + "\n" + message);
        showDetails(project, phase, message);
    }

    private static void showDetails(Project project, String phase, String message) {
        if (project.isDisposed()) return;
        new DialogWrapper(project) {
            {
                setTitle(TITLE + " · " + phase);
                setModal(false);
                setOKButtonText("关闭");
                init();
            }

            @Override
            protected JComponent createCenterPanel() {
                JPanel content = new JPanel(new BorderLayout(0, 6));
                JBScrollPane text = scroll(message);
                text.setPreferredSize(new Dimension(760, 400));
                content.add(text, BorderLayout.CENTER);
                JButton copy = new JButton("复制明细");
                copy.addActionListener(event -> CopyPasteManager.getInstance().setContents(new StringSelection(message)));
                content.add(copy, BorderLayout.SOUTH);
                return content;
            }

            @Override
            protected javax.swing.Action[] createActions() {
                return new javax.swing.Action[]{getOKAction()};
            }
        }.show();
    }

    private static JBScrollPane scroll(String text) {
        JBTextArea area = new JBTextArea(text);
        area.setEditable(false);
        area.setCaretPosition(0);
        return new JBScrollPane(area);
    }
}

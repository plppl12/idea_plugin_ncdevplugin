package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.publish.LoggingProgressIndicator;
import com.air.nc5dev.editor.bmf.publish.PublishLogDialog;
import com.air.nc5dev.editor.common.*;
import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.editor.database.DatabaseTableBackup;
import com.air.nc5dev.editor.database.DatabaseTargetPicker;
import com.air.nc5dev.util.idea.LogUtil;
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
import com.intellij.ui.components.*;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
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
    // 备份表名 = 原表名 + 本后缀 + _序号；默认显示本次时间戳后缀，可手工改。
    private final JBTextField backupSuffix = new JBTextField(DatabaseTableBackup.defaultSuffix(), 22);
    private final DatabaseTargetPicker dataSource;
    private final ComboBox<BmfDdlDialect> dialects = new ComboBox<>(BmfDdlDialect.values());
    private final Map<String, JBTextField> textFields;
    private final Map<String, PickerField> pickerFields = new LinkedHashMap<>();
    /**
     * 参照字段的显示名缓存；PickerField 只暴露 key，回填与偏好需要独立记录 label。
     */
    private final Map<String, String> pickerLabels = new LinkedHashMap<>();
    private final Map<String, String> defaultPickerKey = new LinkedHashMap<>();
    private final Map<String, String> defaultPickerLabel = new LinkedHashMap<>();
    private final Map<String, JBTextField> extraFields = new LinkedHashMap<>();
    /** 单据日期字段：主实体日期/日期时间字段下拉，可编辑以兼容历史里的自定义值。 */
    private final ComboBox<String> billDateField = new ComboBox<>();
    private final Map<String, JBCheckBox> features = new LinkedHashMap<>();
    private final Map<String, String> defaultText = new LinkedHashMap<>();
    /** 派生默认值：第一页功能编码/名称变化时，只刷新仍处于旧默认值的字段。 */
    private final Map<String, String> derivedDefaults = new LinkedHashMap<>();
    private String lastDerivedCode = null;
    private String lastDerivedName = null;
    private final BmfSwingNodePlan.Kind defaultKind;
    private final NCDataSourceVO defaultDataSource;
    private final String preferencePrefix;
    private final String component;
    private final String entity;
    /**
     * 项目 base 路径的 .idea 下读取到的本地发布历史，最新一条在最前。
     */
    private final List<BmfSwingPublishHistory.History> history;

    /** 发布期间的主表单锁：为 true 时禁止关闭，避免报错后需重新填写全部选项。 */
    private volatile boolean publishing;
    /** 发布期间的实时日志窗口（非模态）。 */
    private PublishLogDialog logDialog;
    private final VirtualFile file;
    private final String snapshotForPublish;
    private final Supplier<String> snapshotSupplier;

    private BmfSwingPublishDialog(Project project, VirtualFile file, BmfCanvasDocument model, String snapshot,
                                  Supplier<String> snapshotSupplier) {
        super(project);
        setModal(false);
        this.file = file;
        this.snapshotForPublish = snapshot;
        this.snapshotSupplier = snapshotSupplier;
        this.project = project;
        preferencePrefix = "nc.bmf.swing.publish." + file.getUrl() + ".";
        var main = model.mainEntity();
        component = BmfCanvasDocument.label(model.root());
        entity = BmfCanvasDocument.label(main);

        // 新增的参照 PickerField 一律在构造函数体内创建，避免 UI 初始化器在 JRebel 重载时抛错。
        // 编码字段：既可从参照选择（选中后框内就是编码），也可直接手工输入编码并原样回写。
        code = new PickerField(project, "功能编码", List.of(), PickerField.Mode.TABLE, true);
        module = new PickerField(project, "模块", List.of(), PickerField.Mode.TABLE);
        moduleCode = new PickerField(project, "模块编码", List.of(), PickerField.Mode.TREE);
        parentFunction = new PickerField(project, "上级功能", List.of(), PickerField.Mode.TABLE, true);
        organization = new PickerField(project, "组织类型", List.of(), PickerField.Mode.TABLE);
        menuCode = new PickerField(project, "菜单编码", List.of(), PickerField.Mode.TREE, true);
        menuParent = new PickerField(project, "上级菜单", List.of(), PickerField.Mode.TREE, true);
        moduleTree = new PickerField(project, "模块树（辅助回填）", List.of(), PickerField.Mode.TREE, true);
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
        // 单据日期字段单独做成主实体日期字段下拉，不放进纯文本 extraFields。
        for (String field : dateFieldItems(model, main)) {
            billDateField.addItem(field);
        }
        billDateField.setEditable(true);
        for (String key : List.of("menuName", "menuDescription", "functionDescription", "helpName",
                "billType", "billName", "businessComponent", "billTemplate",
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
        // 单据与模板页默认值：名称类取主实体中文显示名，编码类取功能编码；均与官方向导一致。
        String display = entity.isBlank() ? attr(main, "name").trim() : entity;
        // 单据日期字段默认选主实体第一个日期类型字段（用户可改/清空）。
        if (billDateField.getItemCount() > 0) {
            setBillDate(billDateField.getItemAt(0));
            derivedDefaults.put("billDate", selectedBillDate());
        }
        applyDerivedValues(display, code.getKey().trim());
        lastDerivedName = display;
        lastDerivedCode = code.getKey().trim();
        // 第一页功能编码/名称改动后联动派生字段；只覆盖仍处于旧默认值的字段，用户手工改过的不动。
        name.getDocument().addDocumentListener(simpleDocumentListener(event -> {
            String current = name.getText().trim();
            applyDerivedValues(current, code.getKey().trim());
            lastDerivedName = current;
            lastDerivedCode = code.getKey().trim();
        }));
        code.addTextChangeListener(simpleDocumentListener(event -> {
            String current = code.getKey().trim();
            applyDerivedValues(name.getText().trim(), current);
            lastDerivedCode = current;
            lastDerivedName = name.getText().trim();
        }));
        // 名称对齐 NC65 官方「功能设置」向导，key 与默认勾选保持不变（生成逻辑按 key 判断）。
        addFeature("maintain", "增删改", true);
        addFeature("copy", "复制", true);
        addFeature("rowActions", "行号功能", true);
        addFeature("addRow", "添加行操作", true);
        addFeature("insertRow", "插入行操作", true);
        addFeature("deleteRow", "删除行操作", true);
        addFeature("copyRow", "复制行操作", true);
        addFeature("pasteRow", "粘贴行操作", true);
        addFeature("paging", "是否需要分页", false);
        addFeature("print", "打印", false);
        addFeature("workflow", "是否需要提交、收回、审批、弃审", false);
        addFeature("related", "单据联查", false);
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
        defaultText.put("billDate", selectedBillDate());
        textFields.forEach((key, field) -> defaultText.put(key, field.getText()));
        pickerFields.forEach((key, field) -> {
            defaultPickerKey.put(key, field.getKey());
            defaultPickerLabel.put(key, pickerLabels.getOrDefault(key, field.getKey()));
        });
        restorePreferences();
        history = readHistory();
        // 默认载入最后一次本地发布的填写；没有历史时保留偏好恢复的结果。
        if (!history.isEmpty()) {
            restore(history.get(0).properties);
        } else {
            // 偏好恢复了功能编码/名称但派生字段从未保存过时，补一次联动带出默认值。
            applyDerivedValues(name.getText().trim(), code.getKey().trim());
        }
        resyncDerivedBaseline();
        register.addActionListener(event -> {
            backup.setEnabled(register.isSelected());
            backupSuffix.setEnabled(register.isSelected() && backup.isSelected());
        });
        backup.addActionListener(event -> backupSuffix.setEnabled(register.isSelected() && backup.isSelected()));
        backupSuffix.setEnabled(register.isSelected() && backup.isSelected());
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

    /**
     * 主实体中日期/日期时间类型的字段名（显示中文 displayName，回写字段名）。
     * 覆盖 NC65 的 UFDate/UFDateTime/UFLiteralDate 与 BIP 的 date/dateTime/timestamp 等。
     */
    private static List<String> dateFieldItems(BmfCanvasDocument model, org.dom4j.Element main) {
        List<String> result = new ArrayList<>();
        Set<String> dateTypes = Set.of(
                "BS000010000100001033", "BS000010000100001034", "BS000010000100001036",
                "BS000010000100001037", "BS000010000100001038", "BS000010000100001039",
                "date", "date_MDD", "dateTime", "timestamp", "dateTime_Timestamp");
        for (org.dom4j.Element field : model.items(main)) {
            String type = attr(field, "dataType").trim();
            boolean date = dateTypes.contains(type)
                    || type.toLowerCase(Locale.ROOT).contains("date")
                    || type.toLowerCase(Locale.ROOT).contains("time");
            if (date && !attr(field, "name").isBlank()) result.add(attr(field, "name").trim());
        }
        return result;
    }

    /** 把第一页的中文名/功能编码派生到单据与模板页；只覆盖仍等于上次派生值的字段。 */
    private void applyDerivedValues(String displayName, String functionCode) {
        putDerived("menuName", displayName);
        putDerived("menuDescription", displayName);
        putDerived("functionDescription", displayName);
        putDerived("helpName", displayName);
        putDerived("billName", displayName);
        putDerived("queryName", displayName);
        putDerived("printName", displayName);
        putDerived("billType", functionCode);
        putDerived("billTemplate", functionCode);
        putDerived("queryCode", functionCode);
        putDerived("printCode", functionCode);
        putDerived("billNumberRule", functionCode);
    }

    private void putDerived(String key, String value) {
        JBTextField field = extraFields.get(key);
        if (field == null) return;
        String next = value == null ? "" : value.trim();
        String last = derivedDefaults.get(key);
        // 首次填充（last==null）或字段仍是上次派生值才覆盖；用户手工改过则保留。
        if (last == null || field.getText().trim().equals(last)) {
            field.setText(next);
            derivedDefaults.put(key, next);
        }
    }

    /** 偏好/历史回填后，把派生字段的当前值作为联动新基准，避免后续联动误覆盖用户已保存的值。 */
    private void resyncDerivedBaseline() {
        for (String key : List.of("menuName", "menuDescription", "functionDescription", "helpName",
                "billName", "queryName", "printName", "billType", "billTemplate", "queryCode",
                "printCode", "billNumberRule")) {
            JBTextField field = extraFields.get(key);
            if (field != null) derivedDefaults.put(key, field.getText().trim());
        }
        derivedDefaults.put("billDate", selectedBillDate());
        lastDerivedName = name.getText().trim();
        lastDerivedCode = code.getKey().trim();
    }

    private static DocumentListener simpleDocumentListener(java.util.function.Consumer<DocumentEvent> onChange) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { onChange.accept(event); }
            @Override public void removeUpdate(DocumentEvent event) { onChange.accept(event); }
            @Override public void changedUpdate(DocumentEvent event) { onChange.accept(event); }
        };
    }

    private void restorePreferences() {
        PropertiesComponent settings = PropertiesComponent.getInstance(project);
        textFields.forEach((key, field) -> field.setText(settings.getValue(preferencePrefix + key,
                defaultText.get(key))));
        extraFields.forEach((key, field) -> field.setText(settings.getValue(preferencePrefix + key,
                defaultText.get(key))));
        setBillDate(settings.getValue(preferencePrefix + "billDate", defaultText.get("billDate")));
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
        backupSuffix.setText(DatabaseTableBackup.freshSuffix(settings.getValue(preferencePrefix + "backupSuffix")));
        backupSuffix.setEnabled(register.isSelected() && backup.isSelected());
        alignDialect();
        String savedDialect = settings.getValue(preferencePrefix + "dialect");
        for (BmfDdlDialect value : BmfDdlDialect.values()) {
            if (value.name().equals(savedDialect)) {
                dialects.setSelectedItem(value);
                break;
            }
        }
    }

    /**
     * 历史文件所在的项目根目录；base path 为空时退化到 BMF 文件所在目录，保证单文件模块也能用。
     */
    private Path projectBase() {
        String base = project.getBasePath();
        if (base == null || base.isBlank()) {
            return Path.of(file.getParent().getPath()).toAbsolutePath().normalize();
        }
        return Path.of(base).toAbsolutePath().normalize();
    }

    /**
     * 读取项目 .idea 下固定 JSON 里的全部本地发布历史。
     */
    private List<BmfSwingPublishHistory.History> readHistory() {
        try {
            return BmfSwingPublishHistory.history(projectBase());
        } catch (RuntimeException invalid) {
            return List.of();
        }
    }

    /**
     * 从一条历史记录回填整张表单（字段缺失则保留当前值，兼容旧格式历史）。
     */
    private void restore(Properties saved) {
        textFields.forEach((key, field) -> {
            String value = saved.getProperty(key);
            if (value != null) field.setText(value);
        });
        extraFields.forEach((key, field) -> {
            String value = saved.getProperty(key);
            if (value != null) field.setText(value);
        });
        String savedBillDate = saved.getProperty("billDate");
        if (savedBillDate != null) setBillDate(savedBillDate);
        // 参照字段回填 key + label，显示名与回写值分离。
        pickerFields.forEach((key, field) -> {
            String value = saved.getProperty(key);
            if (value != null) setPicker(key, value, saved.getProperty(key + ".label"));
        });
        features.forEach((key, box) -> {
            String value = saved.getProperty(key);
            if (value != null) box.setSelected(Boolean.parseBoolean(value));
        });
        String savedKind = saved.getProperty("kind");
        if (savedKind != null) {
            for (BmfSwingNodePlan.Kind candidate : BmfSwingNodePlan.Kind.values()) {
                if (candidate.name().equals(savedKind)) {
                    kind.setSelectedItem(candidate);
                    break;
                }
            }
        }
        String savedSource = saved.getProperty("dataSource");
        if (savedSource != null) {
            if (savedSource.isEmpty()) {
                dataSource.setSelectedItem(null);
            } else {
                for (int index = 0; index < dataSource.getItemCount(); index++) {
                    NCDataSourceVO candidate = dataSource.getItemAt(index);
                    if (savedSource.equals(sourceKey(candidate))) {
                        dataSource.setSelectedIndex(index);
                        break;
                    }
                }
            }
        }
        String registerValue = saved.getProperty("register");
        if (registerValue != null) register.setSelected(Boolean.parseBoolean(registerValue));
        String backupValue = saved.getProperty("backup");
        if (backupValue != null) backup.setSelected(Boolean.parseBoolean(backupValue));
        String backupSuffixValue = saved.getProperty("backupSuffix");
        if (backupSuffixValue != null) backupSuffix.setText(backupSuffixValue);
        String replaceValue = saved.getProperty("replace");
        if (replaceValue != null) replace.setSelected(Boolean.parseBoolean(replaceValue));
        backup.setEnabled(register.isSelected());
        backupSuffix.setEnabled(register.isSelected() && backup.isSelected());
        String savedDialect = saved.getProperty("dialect");
        if (savedDialect != null) {
            for (BmfDdlDialect value : BmfDdlDialect.values()) {
                if (value.name().equals(savedDialect)) {
                    dialects.setSelectedItem(value);
                    break;
                }
            }
        }
    }

    /**
     * 把当前表单完整状态快照成 Properties，供本地历史保存。
     */
    private Properties snapshot() {
        Properties saved = new Properties();
        saved.setProperty("component", component);
        saved.setProperty("kind", ((BmfSwingNodePlan.Kind) kind.getSelectedItem()).name());
        textFields.forEach((key, field) -> saved.setProperty(key, field.getText()));
        extraFields.forEach((key, field) -> saved.setProperty(key, field.getText()));
        saved.setProperty("billDate", selectedBillDate());
        pickerFields.forEach((key, field) -> {
            saved.setProperty(key, field.getKey());
            saved.setProperty(key + ".label", pickerLabels.getOrDefault(key, ""));
        });
        features.forEach((key, box) -> saved.setProperty(key, Boolean.toString(box.isSelected())));
        saved.setProperty("register", Boolean.toString(register.isSelected()));
        saved.setProperty("backup", Boolean.toString(backup.isSelected()));
        saved.setProperty("backupSuffix", backupSuffix.getText().trim());
        saved.setProperty("replace", Boolean.toString(replace.isSelected()));
        String source = sourceKey((NCDataSourceVO) dataSource.getSelectedItem());
        saved.setProperty("dataSource", source == null ? "" : source);
        BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
        saved.setProperty("dialect", dialect == null ? BmfDdlDialect.preferred(project).name() : dialect.name());
        return saved;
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
        settings.setValue(preferencePrefix + "billDate", selectedBillDate(), defaultText.get("billDate"));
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
        settings.setValue(preferencePrefix + "backupSuffix", backupSuffix.getText().trim(),
                DatabaseTableBackup.defaultSuffix());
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
                setBillDate(defaultText.get("billDate"));
                pickerFields.forEach((key, field) -> setPicker(key, defaultPickerKey.get(key),
                        defaultPickerLabel.get(key)));
                features.values().forEach(box -> box.setSelected(Boolean.TRUE.equals(box.getClientProperty(
                        "defaultSelected"))));
                kind.setSelectedItem(defaultKind);
                dataSource.setSelectedItem(defaultDataSource);
                alignDialect();
                register.setSelected(true);
                backup.setSelected(false);
                backupSuffix.setText(DatabaseTableBackup.defaultSuffix());
                replace.setSelected(false);
                backup.setEnabled(true);
                backupSuffix.setEnabled(false);
                setErrorText(null);
                savePreferences();
                saveHistory();
            }
        }};
    }

    /**
     * 把当前表单写入本地历史；失败只记录日志，不影响发布/重置。
     */
    private void saveHistory() {
        try {
            BmfSwingPublishHistory.save(projectBase(), snapshot());
        } catch (Exception ignored) {
            // 历史写失败不应阻断发布；产物写入本身仍会报错。
        }
    }

    /** 必填项在 label 上直接写明，录入格式放到控件的悬浮提示。 */
    private static String required(String label) {
        return label + "（必填）";
    }

    private void installFieldHints() {
        code.setHint("功能编码（funcode）：必填，字母数字或下划线，注册时校验重复");
        name.setToolTipText("功能名称：必填");
        module.setHint("模块名：必填，字母开头，只允许字母数字下划线");
        moduleCode.setHint("模块编码（own_module）：必填，字母数字或下划线");
        parentFunction.setHint("上级功能（parent_id）：必填，从 NC6 功能参照选择");
        organization.setHint("组织类型（orgtypecode）：必填，从组织类型参照选择");
        menuCode.setHint("菜单编码（menuitemcode）：必填，注册时校验重复");
        menuParent.setHint("上级菜单仅用于导航；NC6 的 sm_menuitemreg 没有父键列");
        moduleTree.setHint("模块树仅用于辅助回填，不作为发布必填项");
        basePackage.setToolTipText("Java 基础包名：必填，合法 Java 包名");
        output.setToolTipText("SQL、源码与元数据统一输出目录：必填");
        JBTextField menuNameField = extraFields.get("menuName");
        if (menuNameField != null) {
            menuNameField.setToolTipText("菜单名称：必填");
        }
    }

    @Override
    protected JComponent createCenterPanel() {
        installFieldHints();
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
        JPanel backupRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        backupRow.setOpaque(false);
        backupRow.add(backup);
        backupRow.add(new JLabel("备份表名后缀："));
        backupRow.add(backupSuffix);
        JComponent general = FormBuilder.createFormBuilder()
                .addLabeledComponent("当前组件", new com.intellij.ui.components.JBLabel(component))
                .addLabeledComponent("主实体", new com.intellij.ui.components.JBLabel(entity))
                .addLabeledComponent("节点类型", kind)
                .addLabeledComponent(required("功能编码"), code)
                .addLabeledComponent(required("功能名称"), name)
                .addLabeledComponent(required("模块名"), module)
                .addLabeledComponent(required("模块编码"), moduleCode)
                .addLabeledComponent(required("上级功能"), parentFunction)
                .addLabeledComponent(required("组织类型"), organization)
                .addLabeledComponent(required("菜单编码"), menuCode)
                .addLabeledComponent("上级菜单（辅助）", menuParent)
                .addLabeledComponent("模块树（辅助回填）", moduleTree)
                .addLabeledComponent(required("Java 基础包名"), basePackage)
                .addLabeledComponent(required("输出目录"), directory)
                .addComponent(register)
                .addComponent(backupRow)
                .addComponent(replace)
                .getPanel();
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("节点和数据库", new JBScrollPane(general));
        tabs.addTab("单据与模板", optionPage(required("菜单名称"), "menuName", "菜单描述", "menuDescription",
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
        tabs.addTab("本地发布记录", historyPanel());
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

    /**
     * 本地发布记录页：列出全部历史，选中一条点按钮即可回填整张表单。
     */
    private JComponent historyPanel() {
        String[] columns = {"发布时间", "功能编码", "功能名称", "菜单编码", "菜单名称"};
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        for (BmfSwingPublishHistory.History record : history) {
            model.addRow(new Object[]{record.stamp, record.code(), record.name(),
                    record.menuCode(), record.menuName()});
        }
        JTable records = new JTable(model);
        records.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        // 关闭列排序，保证表格行序与 history 索引一一对应，选中行可直接映射回原记录。
        records.setAutoCreateRowSorter(false);
        JButton load = new JButton("载入所选记录");
        load.setEnabled(false);
        records.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                load.setEnabled(records.getSelectedRow() >= 0);
            }
        });
        load.addActionListener(event -> {
            int row = records.getSelectedRow();
            if (row >= 0 && row < history.size()) {
                restore(history.get(row).properties);
                setErrorText(null);
            }
        });
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.add(new JBScrollPane(records), BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(new com.intellij.ui.components.JBLabel("共 " + history.size() + " 条 · 默认打开载入最新一条"));
        actions.add(load);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private JComponent optionPage(String... labelsAndKeys) {
        FormBuilder builder = FormBuilder.createFormBuilder();
        for (int index = 0; index < labelsAndKeys.length; index += 2) {
            String key = labelsAndKeys[index + 1];
            JComponent field = "billDate".equals(key) ? billDateField : extraFields.get(key);
            builder.addLabeledComponent(labelsAndKeys[index], field);
        }
        return new JBScrollPane(builder.getPanel());
    }

    /** 单据日期字段当前值：可编辑下拉，用户手工输入的值同样保留。 */
    private String selectedBillDate() {
        Object selected = billDateField.getEditor() == null ? billDateField.getSelectedItem()
                : billDateField.getEditor().getItem();
        return selected == null ? "" : selected.toString().trim();
    }

    private void setBillDate(String value) {
        String next = value == null ? "" : value.trim();
        if (billDateField.getEditor() != null) {
            billDateField.getEditor().setItem(next);
        } else {
            billDateField.setSelectedItem(next);
        }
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

    /**
     * 后台读取参照数据，回到 EDT 打开顶部带常驻搜索框的 Table/Tree 弹框。
     */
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
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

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

    /**
     * 统一写入参照字段的 key 与显示名，并同步显示名缓存。
     */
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
        if (publishing) return;
        try {
            int re = Messages.showYesNoDialog("您是否确定立即执行发布和生成?", "询问", Messages.getQuestionIcon());
            if (re != Messages.OK) {
                return;
            }

            BmfSwingNodePlan.Request request = request();
            // 官方 UAP 功能菜单向导：上级节点、组织类型、菜单编码与菜单名称均为必填。
            if (request.parentFunction.isBlank()) {
                setErrorText("请选择上级功能节点编码（必填）", parentFunction);
                return;
            }
            if (request.organizationType.isBlank()) {
                setErrorText("请选择组织类型（必填）", organization);
                return;
            }
            if (request.menuCode.isBlank()) {
                setErrorText("请填写菜单编码（必填，注册时校验重复）", menuCode);
                return;
            }
            JBTextField menuNameField = extraFields.get("menuName");
            if (menuNameField == null || menuNameField.getText().isBlank()) {
                setErrorText("请填写菜单名称（必填）", menuNameField == null ? name : menuNameField);
                return;
            }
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
            // 非模态：不关闭主表单（super.doOKAction），直接进入发布流程。
            // 发布期间锁住主表单，报错后表单还在，用户改完可再次点「执行发布」。
            startPublish();
        } catch (IllegalArgumentException error) {
            setErrorText(error.getMessage());
        }
    }

    /** 从主表单当前填写启动发布：留快照、弹日志窗、生成预览并执行。 */
    private void startPublish() {
        try {
            savePreferences();
            BmfSwingNodePlan.Request request = request();
            Path outputDir = Path.of(output.getText().trim()).toAbsolutePath().normalize();
            saveHistory();
            NCDataSourceVO selected = (NCDataSourceVO) dataSource.getSelectedItem();
            BmfDdlDialect dialect = (BmfDdlDialect) dialects.getSelectedItem();
            publishing = true;
            logDialog = new PublishLogDialog(project, TITLE + " · 发布日志");
            logDialog.start("节点 " + request.code + " · " + request.kind + " · " + dialect);
            boolean willRegister = register.isSelected() && selected != null;
            logDialog.initSteps(nc6Steps(willRegister, willRegister && backup.isSelected()));
            logDialog.stepDone("记录本地发布历史");
            logDialog.showLog();
            prepare(project, file, snapshotForPublish, () -> snapshotSupplier.get(), request, outputDir, dialect,
                    register.isSelected() ? selected : null,
                    register.isSelected() && backup.isSelected(), replace.isSelected(),
                    backupSuffix.getText().trim(), () -> unlock(), logDialog);
        } catch (Throwable error) {
            publishing = false;
            if (logDialog != null) logDialog.finishFailure("启动失败 · " + error.getMessage());
            report(project, "发布启动失败", error instanceof Exception ? (Exception) error
                    : new IllegalStateException(error), null, logDialog);
        }
    }

    /** NC6 发布的完整子步骤，按是否注册/备份动态增减。 */
    private static List<String> nc6Steps(boolean register, boolean backup) {
        List<String> steps = new ArrayList<>();
        steps.add("记录本地发布历史");
        steps.add("校验节点配置与文件");
        if (register) {
            steps.add("校验目标数据库注册项");
        }
        steps.add("生成文件与 SQL 预览");
        steps.add("校验 BMF 快照");
        steps.add(register ? "写入文件并执行注册 SQL" : "写入文件");
        if (backup) {
            steps.add("备份受影响表");
        }
        return steps;
    }

    /** 发布结束：解锁主表单，允许关闭或再次编辑重发。 */
    private void unlock() {
        publishing = false;
    }

    /** 发布期间拦截 ESC / 取消按钮，发布结束后恢复。 */
    @Override
    public void doCancelAction() {
        if (publishing) return;
        super.doCancelAction();
    }

    private BmfSwingNodePlan.Request request() {
        return new BmfSwingNodePlan.Request((BmfSwingNodePlan.Kind) kind.getSelectedItem(), key(code),
                name.getText().trim(), key(module), key(moduleCode), key(parentFunction), key(organization),
                key(menuCode), key(menuParent), basePackage.getText().trim(), publishOptions());
    }

    /**
     * 参照字段回写稳定键（编码或主键），而非界面显示名。
     */
    private static String key(PickerField field) {
        return field.getKey().trim();
    }

    public static void open(Project project, VirtualFile file, String snapshot, Supplier<String> current) {
        try {
            SwingDefaults.install();
            // 非模态：表单保持打开，点「执行发布」后在 doOKAction 里走 startPublish。
            BmfSwingPublishDialog form = new BmfSwingPublishDialog(project, file,
                    BmfCanvasDocument.read(snapshot), snapshot, current);
            form.show();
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
        values.put("billDate", selectedBillDate());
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
                                NCDataSourceVO source, boolean backup, boolean replace, String backupSuffix,
                                Runnable unlock, PublishLogDialog logDialog) {
        new Task.Backgroundable(project, TITLE + " · 生成预览", true) {
            private BmfSwingNodePlan plan;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    logDialog.append("生成预览 · 校验节点配置");
                    logDialog.stepRunning("校验节点配置与文件");
                    ProgressIndicator logged = new LoggingProgressIndicator(indicator, logDialog);
                    plan = BmfSwingNodePlan.prepare(BmfCanvasDocument.read(snapshot), request, dialect);
                    BmfSwingNodePublish.verifyFiles(plan, output.toRealPath(), replace);
                    logDialog.stepDone("校验节点配置与文件");
                    if (source != null) {
                        logDialog.stepRunning("校验目标数据库注册项");
                        logged.setText2("校验目标数据库 · " + dialect);
                        try (var connection = DatabaseConnections.connect(source)) {
                            BmfSwingNodePublish.verifyDatabase(connection, plan, logged, replace);
                        }
                        logDialog.stepDone("校验目标数据库注册项");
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
                if (project.isDisposed() || !file.isValid()) {
                    unlock.run();
                    logDialog.finish("已取消（项目或文件已关闭）");
                    return;
                }
                // 预览页签直接加入日志窗口，不再弹第二个确认框；主表单点发布时已确认过。
                logDialog.append("预览已生成 · 文件 / 注册 SQL / 删除 SQL 见本窗口页签");
                addPreviewTabs(logDialog, plan, output, target, backup, replace, backupSuffix);
                logDialog.stepDone("生成文件与 SQL 预览");
                if (!file.isValid() || !snapshot.equals(current.get())) {
                    unlock.run();
                    logDialog.stepFailed("校验 BMF 快照", "BMF 已修改");
                    logDialog.finishFailure("预览已过期 · 主表单已解锁，可修改后重试");
                    report(project, "预览已过期", new IllegalStateException("BMF 已修改，请重新预览"), null, logDialog);
                    return;
                }
                logDialog.stepDone("校验 BMF 快照");
                execute(project, plan, output, source, backup, replace, backupSuffix, unlock, logDialog);
            }

            @Override
            public void onCancel() {
                unlock.run();
                logDialog.finish("已取消生成预览");
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                unlock.run();
                logDialog.finishFailure("预览失败 · 主表单已解锁，可修改后重试");
                report(project, "预览失败", error, source, logDialog);
            }
        }.queue();
    }

    private static String sourceKey(NCDataSourceVO source) {
        if (source == null) return null;
        String identity = source.getDataSourceName() + "\n" + source.getUser() + "\n" + source.getDatabaseUrl();
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** 把原独立预览窗的「文件 / 注册 SQL / 删除 SQL」页签加入日志窗口。 */
    private static void addPreviewTabs(PublishLogDialog log, BmfSwingNodePlan plan, Path output, String target,
                                       boolean backup, boolean replace, String backupSuffix) {
        String head = "节点 · " + plan.request.kind + "（查询及编辑预览）\n目标 · " + target
                + (backup ? "\n执行 SQL 前备份受影响表 · 表名后缀 " + (backupSuffix == null || backupSuffix.isEmpty()
                ? DatabaseTableBackup.defaultSuffix() : backupSuffix) : "")
                + (replace ? "\n重发时替换同主键注册记录和同路径文件" : "") + "\n目录 · " + output + "\n\n";
        log.addTextTab("文件", head + String.join("\n", plan.files.keySet()));
        log.addTextTab("注册 SQL", plan.files.get(BmfSwingNodePlan.scriptPath(plan.request, "register.sql")));
        log.addTextTab("删除 SQL（仅生成）", plan.files.get(BmfSwingNodePlan.scriptPath(plan.request, "delete.sql")));
    }

    private static void execute(Project project, BmfSwingNodePlan plan, Path output, NCDataSourceVO source,
                                boolean backup, boolean replace, String backupSuffix,
                                Runnable unlock, PublishLogDialog logDialog) {
        new Task.Backgroundable(project, TITLE + " · " + (source == null ? "生成文件" : "发布"), true) {
            private volatile boolean applied;
            private final List<String> backups = new ArrayList<>();

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = source == null ? null : DatabaseConnections.connect(source)) {
                    logDialog.append(source == null ? "开始生成文件" : "开始执行发布 SQL");
                    logDialog.stepRunning(source == null ? "写入文件" : "写入文件并执行注册 SQL");
                    ProgressIndicator logged = new LoggingProgressIndicator(indicator, logDialog);
                    BmfSwingNodePublish.apply(plan, output, connection, backup, replace, backups, logged,
                            backupSuffix);
                    logDialog.stepDone(source == null ? "写入文件" : "写入文件并执行注册 SQL");
                    if (backup) {
                        logDialog.stepDone("备份受影响表");
                    }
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
                unlock.run();
                String done = (source == null ? "文件已生成" : "节点注册完成") + backupSummary();
                logDialog.append(done);
                logDialog.appendMultiline((source == null ? "文件已生成" : "节点注册完成")
                        + " · " + output + backupSummary());
                logDialog.finishSuccess("发布完成 · 主表单已解锁，可关闭或再次发布");
            }

            @Override
            public void onCancel() {
                if (applied) onSuccess();
                else {
                    refresh();
                    unlock.run();
                    logDialog.finish("发布已取消");
                    if (!backups.isEmpty()) {
                        logDialog.appendMultiline("发布已取消" + backupSummary());
                    }
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                refresh();
                unlock.run();
                logDialog.append("执行失败 · " + error.getMessage());
                logDialog.stepFailed(source == null ? "写入文件" : "写入文件并执行注册 SQL",
                        error.getMessage());
                logDialog.finishFailure("执行失败 · 主表单已解锁，可修改后重试");
                report(project, "执行失败", error, source, logDialog);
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
        report(project, phase, error, source, null);
    }

    /**
     * 发布阶段的失败写进日志窗，不再另弹堆栈框；非发布阶段的读取/打开失败仍弹明细框。
     */
    private static void report(Project project, String phase, Throwable error, NCDataSourceVO source,
                               PublishLogDialog log) {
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
        if (log == null) {
            showDetails(project, phase, message);
            return;
        }
        // 堆栈里的 JDBC URL / 密码必须先脱敏再写入日志窗。
        log.appendMultiline("——— " + phase + " · 失败明细 ———\n" + message.stripTrailing());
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

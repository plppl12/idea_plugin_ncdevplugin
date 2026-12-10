package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;
import com.air.nc5dev.editor.bmf.generation.BmfJavaOutput;
import com.air.nc5dev.editor.bmf.publish.LoggingProgressIndicator;
import com.air.nc5dev.editor.bmf.publish.PublishLogDialog;
import com.air.nc5dev.editor.common.PickerItem;
import com.air.nc5dev.editor.common.SearchTablePickerDialog;
import com.air.nc5dev.editor.common.SearchTreePickerDialog;
import com.air.nc5dev.editor.common.SwingDefaults;
import com.air.nc5dev.editor.database.DatabaseTableBackup;
import com.air.nc5dev.editor.database.DatabaseTargetPicker;
import com.air.nc5dev.enums.NcVersionEnum;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.ui.components.*;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

public final class BmfLcdpDialog extends DialogWrapper {
    // 主题缺少 Swing UI 委托时先补齐，避免字段初始化器里的下拉框构造期抛 Error。
    static {
        SwingDefaults.install();
    }

    private final Project project;
    private final BmfLcdpPlan.Kind kind;
    private final ComboBox<BmfLcdpPlan.Layout> layout;
    private final JBTextField module = new JBTextField(24);
    private final JBTextField code = new JBTextField(24);
    private final JBTextField name = new JBTextField(24);
    private final JBTextField javaPackage = new JBTextField(24);
    private final JBTextField moduleCode = new JBTextField(24);
    private final BmfLcdpReferencePicker.Field appCategory = new BmfLcdpReferencePicker.Field();
    private final ComboBox<BmfLcdpReferences.Choice> orgType = new ComboBox<>();
    private final BmfLcdpReferencePicker.Field menuParent = new BmfLcdpReferencePicker.Field();
    private final JBTextField menuCode = new JBTextField(24);
    private final JBTextField menuName = new JBTextField(24);
    private final ComboBox<BmfLcdpPlan.FunctionType> functionType = new ComboBox<>(BmfLcdpPlan.FunctionType.values());
    private final JBCheckBox attachments = new JBCheckBox("附件管理");
    private final JBCheckBox printing = new JBCheckBox("打印输出");
    private final JBCheckBox listDetails = new JBCheckBox("列表页显示子表明细");
    private final JBCheckBox embeddedReports = new JBCheckBox("支持嵌入式分析报表");
    private final JBCheckBox billFeature = new JBCheckBox("单据特性");
    private final JBCheckBox approvalFlow = new JBCheckBox("审批流");
    private final JBCheckBox spreadsheet = new JBCheckBox("导入导出");
    private final JBCheckBox archiveFeature = new JBCheckBox("档案特性");
    private final JBCheckBox archiveStatus = new JBCheckBox("支持档案启用和停用");
    private final JBCheckBox codeRule = new JBCheckBox("编码规则");
    private final BmfLcdpReferencePicker.Field userDefCategory = new BmfLcdpReferencePicker.Field();
    private final JBCheckBox userDefFeature = new JBCheckBox("自定义项");
    private final JBCheckBox openApi = new JBCheckBox("OpenAPI");
    private final JBCheckBox businessFlow = new JBCheckBox("业务流");
    // 官方 HOME 中原本灰色的 6 个特性，按 lcdp_codecreater 的 builder 入参接入。
    private final JBCheckBox fetchBill = new JBCheckBox("拉单");
    private final JBCheckBox outExchange = new JBCheckBox("外部交换平台");
    private final JBCheckBox controlScope = new JBCheckBox("管控范围");
    private final JBCheckBox sharedWorkflow = new JBCheckBox("工作流（共享财务）");
    private final JBCheckBox mobileEmbed = new JBCheckBox("移动应用");
    private final JBCheckBox fiPlatform = new JBCheckBox("会计平台");
    private final JBTextField fetchSources = new JBTextField(22);
    private final JBTextField controlMode = new JBTextField("", 6);
    private final JBTextField mobileClass = new JBTextField(18);
    private final JBTextField mobileCode = new JBTextField(18);
    private final JBTextField mobileName = new JBTextField(18);
    private final ComboBox<String> archiveReference = new ComboBox<>(new String[]{"不生成", "表型", "树型", "树表型"});
    private static final BmfLcdpPlan.Layout[] ARCHIVE_TYPES = {null, BmfLcdpPlan.Layout.GRID,
            BmfLcdpPlan.Layout.TREE_CARD, BmfLcdpPlan.Layout.TREE_GRID};
    private final JBTextField billType = new JBTextField(24);
    private final ComboBox<String> refCode = new ComboBox<>();
    private final ComboBox<String> refName = new ComboBox<>();
    private final ComboBox<String> refParent = new ComboBox<>();
    private final JBCheckBox front = new JBCheckBox("前端源码", true);
    private final JBCheckBox backend = new JBCheckBox("后端源码与 Action 配置", true);
    private final JBCheckBox vo = new JBCheckBox("VO", true);
    private final JBCheckBox metadata = new JBCheckBox("BMF");
    private final JBCheckBox ddl = new JBCheckBox("建表 SQL", true);
    private final JBCheckBox execute = new JBCheckBox("直接执行 SQL", true);
    private final JBCheckBox backup = new JBCheckBox("执行 SQL 前备份受影响表", true);
    // 原发布预览窗里的两个选项，预览窗取消后移到主表单，保证只弹一个日志窗。
    // 默认与原预览窗一致（不勾选），避免重发时误覆盖已有文件。
    private final JBCheckBox overwrite = new JBCheckBox("覆盖已有生成文件");
    private final JBCheckBox clearRegistration = new JBCheckBox("先删除本次生成器管理的同主键注册记录");
    // 新增：已存在节点是否直接覆盖，默认不勾选；勾选后目标库已有同编码应用不再报错。
    private final JBCheckBox overwriteExisting = new JBCheckBox("已存在节点是否直接覆盖");
    // 备份表名 = 原表名 + 本后缀 + _序号；默认显示本次时间戳后缀，可手工改。
    private final JBTextField backupSuffix = new JBTextField(DatabaseTableBackup.defaultSuffix(), 22);
    private final ComboBox<BmfDdlDialect> dialect = new ComboBox<>(BmfDdlDialect.values());
    private final DatabaseTargetPicker dataSource;
    /**
     * SQL、源码、元数据统一输出目录；默认模块根目录，可手工录入或用按钮选择。
     */
    private final JBTextField output = new JBTextField(24);
    private final DefaultListModel<BmfLcdpPublish.History> historyModel = new DefaultListModel<>();
    private final String label;
    private final String component;
    private List<BmfLcdpPublish.History> history;
    private final String snapshot;
    private int orgTypeRequest;
    private BmfLcdpPlan plan;
    /**
     * 发布期间锁主表单，禁止关闭，报错后可原地修改重试。
     */
    private volatile boolean publishing;
    private PublishLogDialog logDialog;
    private final VirtualFile file;
    private final Path root;
    private final Path frontend;
    private final Supplier<String> snapshotSupplier;
    /**
     * 参数录入项与特性的映射：字段常驻显示，只按勾选状态切换可编辑性。
     */
    private final List<FeatureControl> featureControls = new ArrayList<>();

    private BmfLcdpDialog(Project project, VirtualFile file, BmfLcdpPlan.Kind kind, String snapshot, Path root,
                          Path frontend, Supplier<String> current) throws Exception {
        super(project);
        setModal(false);
        this.project = project;
        this.file = file;
        this.kind = kind;
        this.snapshot = snapshot;
        this.root = root;
        this.frontend = frontend;
        this.snapshotSupplier = current;
        var preferences = com.intellij.ide.util.PropertiesComponent.getInstance(project);
        String backupKey = "nc.bmf.lcdp.backup." + kind.name();
        String backupSuffixKey = "nc.bmf.lcdp.backupSuffix." + kind.name();
        backup.setSelected(preferences.getBoolean(backupKey, false));
        backupSuffix.setText(DatabaseTableBackup.freshSuffix(preferences.getValue(backupSuffixKey)));
        execute.addActionListener(event -> {
            backup.setEnabled(execute.isSelected());
            backupSuffix.setEnabled(execute.isSelected() && backup.isSelected());
        });
        backup.addActionListener(event -> {
            preferences.setValue(backupKey, backup.isSelected(), false);
            backupSuffix.setEnabled(execute.isSelected() && backup.isSelected());
        });
        backupSuffix.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                saveSuffix();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                saveSuffix();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                saveSuffix();
            }

            private void saveSuffix() {
                preferences.setValue(backupSuffixKey, backupSuffix.getText().trim());
            }
        });
        backupSuffix.setEnabled(execute.isSelected() && backup.isSelected());
        dataSource = new DatabaseTargetPicker(project);
        BmfDdlDialect detected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
        dialect.setSelectedItem(detected == null ? BmfDdlDialect.preferred(project) : detected);
        var model = BmfCanvasDocument.read(snapshot);
        component = attr(model.root(), "id");
        String outputKey = "nc.bmf.lcdp.output." + kind.name();
        String savedOutput = preferences.getValue(outputKey);
        output.setText(savedOutput == null || savedOutput.isBlank() ? root.toString() : savedOutput);
        output.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                outputChanged();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                outputChanged();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                outputChanged();
            }

            private void outputChanged() {
                preferences.setValue(outputKey, output.getText().trim());
                reloadHistory();
            }
        });
        reloadHistory();
        var head = model.mainEntity();
        label = BmfCanvasDocument.label(model.root());
        module.setText(attr(model.root(), "ownModule"));
        name.setText(BmfCanvasDocument.label(head));
        code.setText(attr(head, "name"));
        if (module.getText().matches("[A-Za-z][A-Za-z0-9_]*") && code.getText().matches("[A-Za-z][A-Za-z0-9_]*")) {
            javaPackage.setText("nccloud.web." + module.getText().toLowerCase(Locale.ROOT) + "."
                    + code.getText().toLowerCase(Locale.ROOT));
        }
        List<String> attributes = new ArrayList<>();
        attributes.add("");
        model.items(head).stream().filter(field -> !attr(field, "fieldName").isBlank())
                .filter(field -> !BmfCanvasCodeGeneration.isLogical(field)).map(field -> attr(field, "name"))
                .filter(attribute -> !attribute.isBlank()).distinct().forEach(attributes::add);
        for (String attribute : attributes) {
            refCode.addItem(attribute);
            refName.addItem(attribute);
            refParent.addItem(attribute);
        }
        refCode.setSelectedItem(attributes.contains("code") ? "code" : "");
        refName.setSelectedItem(attributes.contains("name") ? "name" : "");
        refParent.setSelectedItem(attributes.contains("pid") ? "pid" : "");
        moduleCode.setEditable(true);
        BmfLcdpPlan.Layout[] layouts;
        switch (kind) {
            case DESKTOP:
                layouts = BmfLcdpPlan.Layout.values();
                break;
            case MOBILE:
                layouts = new BmfLcdpPlan.Layout[]{BmfLcdpPlan.Layout.MASTER_DETAIL};
                break;
            case REFERENCE:
                layouts = new BmfLcdpPlan.Layout[]{BmfLcdpPlan.Layout.GRID, BmfLcdpPlan.Layout.TREE_CARD,
                        BmfLcdpPlan.Layout.TREE_GRID};
                break;
            default:
                throw new IllegalArgumentException("未知代码定制类型：" + kind);
        }
        layout = new ComboBox<>(layouts);
        if (kind == BmfLcdpPlan.Kind.REFERENCE) {
            layout.setRenderer((list, value, index, selected, focused) -> {
                String title = value == BmfLcdpPlan.Layout.TREE_CARD ? "树型"
                        : value == BmfLcdpPlan.Layout.TREE_GRID ? "树表型" : "表型";
                JBLabel item = new JBLabel(title);
                if (selected) {
                    item.setOpaque(true);
                    item.setBackground(list.getSelectionBackground());
                    item.setForeground(list.getSelectionForeground());
                }
                return item;
            });
        }
        setTitle(kind.toString());
        setOKButtonText("执行发布");
        installFieldHints();
        bindReferences();
        billFeature.addItemListener(event -> {
            if (!billFeature.isSelected()) {
                approvalFlow.setSelected(false);
                codeRule.setSelected(false);
                openApi.setSelected(false);
            }
        });
        for (JBCheckBox option : List.of(approvalFlow, codeRule, openApi)) {
            option.addItemListener(event -> {
                if (option.isSelected()) {
                    billFeature.setSelected(true);
                }
            });
        }
        businessFlow.addItemListener(event -> {
            if (businessFlow.isSelected()) {
                approvalFlow.setSelected(true);
            }
        });
        approvalFlow.addItemListener(event -> {
            if (!approvalFlow.isSelected()) {
                businessFlow.setSelected(false);
            }
        });
        // 参数项常驻显示，勾选特性后才可编辑；旧的 enable/disable 监听器由 FeatureControl 统一接管。
        for (JBCheckBox gate : List.of(billFeature, archiveFeature, userDefFeature,
                fetchBill, controlScope, mobileEmbed)) {
            gate.addItemListener(event -> applyFeatureControls());
        }
        init();
        applyFeatureControls();
        if (kind == BmfLcdpPlan.Kind.DESKTOP || kind == BmfLcdpPlan.Kind.MOBILE) {
            javax.swing.SwingUtilities.invokeLater(() -> {
                if (!isDisposed()) {
                    refreshOrganizationTypes();
                }
            });
        }
        dataSource.addActionListener(event -> {
            BmfDdlDialect selected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
            if (selected != null) {
                dialect.setSelectedItem(selected);
            }
            if (kind == BmfLcdpPlan.Kind.DESKTOP || kind == BmfLcdpPlan.Kind.MOBILE) {
                refreshOrganizationTypes();
            }
        });
    }

    /**
     * 必填项直接在 label 文本体现；录入格式统一放到悬浮提示。
     */
    private static String required(String label) {
        return label + "（必填）";
    }

    /**
     * 官方控件 remarker / reg / maxLength 对应的界面提示。FeatureControl 会把这里的文案
     * 当作 baseTip，未勾选特性时再追加“勾选后可编辑”，保证格式与必填说明始终可见。
     */
    private void installFieldHints() {
        module.setToolTipText("模块名：" + BmfLcdpPlan.APP_CODE_RULE);
        code.setToolTipText("应用编码 / 参照编码：" + BmfLcdpPlan.APP_CODE_RULE);
        name.setToolTipText("应用名称 / 参照名称必填；参照名称官方最长 20 位");
        javaPackage.setToolTipText("Java 包名：nccloud.web 开头的合法包名，例如 nccloud.web.demo");
        moduleCode.setToolTipText("应用注册模块编码：字母数字或下划线，最长 20 位");
        appCategory.setReferenceTooltip("应用分类（appclass）：从应用分类参照中选择");
        orgType.setToolTipText("组织类型：从当前数据源读取的组织类型中选择");
        functionType.setToolTipText("功能点类型：从官方功能点类型中选择");
        menuParent.setReferenceTooltip("上级菜单项（pmenucode）：从菜单参照中选择");
        menuCode.setToolTipText("菜单项编码：" + BmfLcdpPlan.MENU_CODE_RULE);
        menuName.setToolTipText("菜单项名称：必填");
        billType.setToolTipText("单据类型编码：" + BmfLcdpPlan.BILL_TYPE_RULE);
        refCode.setToolTipText("编码属性：从主实体字段中选择");
        refName.setToolTipText("名称属性：从主实体字段中选择");
        refParent.setToolTipText("上级属性：树型参照时从主实体字段中选择");
        archiveReference.setToolTipText("档案参照类型必选：表型 gridRef / 树型 treeRef / 树表型 gridTreeRef");
        archiveStatus.setToolTipText("支持档案启用和停用（supDocEnable），不替代档案参照类型");
        userDefCategory.setReferenceTooltip("用户定义属性组分类：" + BmfLcdpPlan.USER_DEF_RULE);
        fetchSources.setToolTipText("拉单来源单据类型：" + BmfLcdpPlan.FETCH_SOURCES_RULE);
        controlMode.setToolTipText("管控范围管理模式：" + BmfLcdpPlan.CONTROL_MODE_RULE);
        mobileClass.setToolTipText("移动应用分类：" + BmfLcdpPlan.MOBILE_RULE);
        mobileCode.setToolTipText("移动应用编码：" + BmfLcdpPlan.MOBILE_RULE);
        mobileName.setToolTipText("移动应用名称：" + BmfLcdpPlan.MOBILE_RULE);
        output.setToolTipText("SQL、源码与元数据统一输出目录");
        overwriteExisting.setToolTipText(
                "<html>默认不勾选：目标库已有同编码应用时报错中断。<br/>"
                        + "勾选后：已有同编码应用不再报错，按业务编码先删除再注册。</html>");
        clearRegistration.setToolTipText("勾选后发布时先按业务编码删除本次生成的注册记录，再执行注册 SQL");
    }

    @Override
    protected JComponent createCenterPanel() {
        JTabbedPane tabs = new JTabbedPane();
        FormBuilder source = FormBuilder.createFormBuilder()
                .addLabeledComponent("元数据", new JBLabel(label))
                .addLabeledComponent("目标版本", new JBLabel(targetVersion(project)));
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            JButton existing = new JButton("从已发布应用新增…");
            existing.addActionListener(event -> loadPublishedApplication(existing, tabs));
            source.addComponent(existing);
        }
        tabs.addTab("元数据配置", source.getPanel());
        FormBuilder base = FormBuilder.createFormBuilder();
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            base.addLabeledComponent(required("应用分类"), appCategory)
                    .addLabeledComponent(required("应用注册模块"), moduleCode)
                    .addLabeledComponent(required("应用编码"), code)
                    .addLabeledComponent(required("应用名称"), name)
                    .addLabeledComponent(required("组织类型"), orgType)
                    .addLabeledComponent(required("功能点类型"), functionType)
                    .addLabeledComponent(required("上级菜单项"), menuParent)
                    .addLabeledComponent(required("菜单项编码"), menuCode)
                    .addLabeledComponent(required("菜单项名称"), menuName);
        } else if (kind == BmfLcdpPlan.Kind.MOBILE) {
            // 官方移动代码定制同样要求 appcode/appname/appclass/orgtypecode/funtype，无菜单字段。
            // MobileCreatorQueryServiceImpl 还把 billtypecode 作为必填控件加入 BillFlowPluginBuilder。
            base.addLabeledComponent(required("应用分类"), appCategory)
                    .addLabeledComponent(required("应用注册模块"), moduleCode)
                    .addLabeledComponent(required("模块名"), module)
                    .addLabeledComponent(required("应用编码"), code)
                    .addLabeledComponent(required("应用名称"), name)
                    .addLabeledComponent(required("Java 包名"), javaPackage)
                    .addLabeledComponent(required("组织类型"), orgType)
                    .addLabeledComponent(required("功能点类型"), functionType)
                    .addLabeledComponent("单据类型编码（必填）", billType);
        } else {
            base.addLabeledComponent(required("模块名"), module)
                    .addLabeledComponent(required("编码"), code)
                    .addLabeledComponent(required("名称"), name)
                    .addLabeledComponent(required("Java 包名"), javaPackage);
        }
        tabs.addTab("基础配置", base.getPanel());
        FormBuilder page = FormBuilder.createFormBuilder().addLabeledComponent("类型", layout);
        if (kind == BmfLcdpPlan.Kind.REFERENCE || kind == BmfLcdpPlan.Kind.DESKTOP) {
            page.addLabeledComponent("编码属性", refCode)
                    .addLabeledComponent("名称属性", refName)
                    .addLabeledComponent("上级属性（树型）", refParent);
        }
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            page.addLabeledComponent("插件选择", createFeatureSelection(), true);
        }
        tabs.addTab("页面配置", page.getPanel());
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            FormBuilder parameters = FormBuilder.createFormBuilder()
                    .addLabeledComponent("单据类型编码（勾选单据特性后必填）", featureField(billType, billFeature))
                    .addComponent(listDetails).addComponent(embeddedReports)
                    .addLabeledComponent("档案参照（勾选档案特性后必选）", featureField(archiveReference, archiveFeature))
                    .addComponent(featureField(archiveStatus, archiveFeature))
                    .addLabeledComponent("用户定义属性组分类（勾选自定义项后必填）",
                            featureField(userDefCategory, userDefFeature))
                    .addLabeledComponent("拉单来源单据类型（勾选拉单后必填）", featureField(fetchSources, fetchBill))
                    .addLabeledComponent("管控范围管理模式（勾选管控范围后必选）", featureField(controlMode, controlScope))
                    .addLabeledComponent("移动应用分类（勾选移动应用后必选）", featureField(mobileClass, mobileEmbed))
                    .addLabeledComponent("移动应用编码（勾选移动应用后必填）", featureField(mobileCode, mobileEmbed))
                    .addLabeledComponent("移动应用名称（勾选移动应用后必填）", featureField(mobileName, mobileEmbed));
            tabs.addTab("参数配置", parameters.getPanel());
        }
        JPanel backupRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        backupRow.setOpaque(false);
        backupRow.add(backup);
        backupRow.add(new JLabel("备份表名后缀："));
        backupRow.add(backupSuffix);
        JButton browse = new JButton("选择…");
        browse.addActionListener(event -> {
            var descriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor();
            descriptor.setTitle("选择代码定制输出目录");
            VirtualFile selected = FileChooser.chooseFile(descriptor, project, null);
            if (selected != null) {
                output.setText(selected.getPath());
                reloadHistory();
            }
        });
        JPanel outputRow = new JPanel(new BorderLayout(6, 0));
        outputRow.setOpaque(false);
        outputRow.add(output, BorderLayout.CENTER);
        outputRow.add(browse, BorderLayout.EAST);
        tabs.addTab("下载范围", FormBuilder.createFormBuilder()
                .addLabeledComponent(required("输出目录（SQL / 代码 / 元数据）"), outputRow)
                .addComponent(front).addComponent(backend).addComponent(vo).addComponent(metadata).addComponent(ddl)
                .addLabeledComponent("数据库方言", dialect)
                .addComponent(execute).addComponent(backupRow)
                .addComponent(overwrite).addComponent(clearRegistration).addComponent(overwriteExisting).getPanel());
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            tabs.addTab("其他配置项", FormBuilder.createFormBuilder()
                    .addLabeledComponent("模块目录", module)
                    .addLabeledComponent("Java 包名", javaPackage).getPanel());
        }

        JBList<BmfLcdpPublish.History> records = new JBList<>(historyModel);
        records.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        JButton load = new JButton("载入所选记录");
        load.setEnabled(false);
        records.addListSelectionListener(event -> load.setEnabled(records.getSelectedValue() != null));
        load.addActionListener(event -> {
            var selected = records.getSelectedValue();
            if (selected != null) {
                restore(selected.settings());
                dialect.setSelectedItem(selected.dialect());
                tabs.setSelectedIndex(1);
            }
        });
        JPanel list = new JPanel(new BorderLayout());
        list.add(new JBScrollPane(records), BorderLayout.CENTER);
        list.add(load, BorderLayout.SOUTH);
        tabs.addTab("本地发布记录", list);
        tabs.addTab("官方发布记录", officialHistoryPanel());
        tabs.setPreferredSize(new Dimension(720, 405));
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.add(FormBuilder.createFormBuilder().addLabeledComponent("项目数据源", dataSource).getPanel(),
                BorderLayout.NORTH);
        content.add(tabs, BorderLayout.CENTER);
        return content;
    }

    private JPanel createFeatureSelection() {
        String prompt = "将鼠标移到插件上查看说明。灰色选项尚未接入生成。";
        JTextArea description = new JTextArea(prompt, 3, 1);
        description.setEditable(false);
        description.setFocusable(false);
        description.setOpaque(false);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setFont(UIManager.getFont("Label.font"));
        description.setForeground(UIManager.getColor("Label.foreground"));

        JPanel options = new JPanel(new GridLayout(0, 3, JBUI.scale(8), JBUI.scale(4)));
        addFeature(options, attachments, "支持附件的上传、下载、移动、修改、删除和分组管理。上传大小由系统参数设置，默认为 10 MB，最大为 50 MB。", description,
                prompt);
        addFeature(options, printing, "支持数据打印，生成默认简易打印模板，开发者可以根据实际需求修改打印模板样式。", description, prompt);
        addFeature(options, spreadsheet, "支持数据导入和导出，可生成导入导出配置。", description, prompt);
        addFeature(options, billFeature, "提供单据必备的属性和特征，例如交易类型。", description, prompt);
        addFeature(options, archiveFeature, "提供档案必备的属性和特征，可配置生成的参照类型以及档案启用和停用。", description, prompt);
        addFeature(options, codeRule, "支持按照编码规则生成单据编码。", description, prompt);
        addFeature(options, approvalFlow, "支持按照设定的审批流程进行审批业务。", description, prompt);
        addFeature(options, fetchBill, "支持从来源单据生成当前应用的单据，需要配置来源单据类型与主 AggVO 映射。", description, prompt);
        addFeature(options, openApi, "支持通过开放 API 调用应用，包括单据查询和维护。", description, prompt);
        addFeature(options, outExchange, "支持通过外部交换平台调用应用，需要单据类型并注册 PfxxPlugin。", description, prompt);
        addFeature(options, userDefFeature, "将元数据中的自定义项注册到系统，实施人员可按需修改模板中的自定义项。", description, prompt);
        addFeature(options, controlScope, "同时生成全局、集团、组织三个节点，并与当前节点共用前端和后端代码。需要 IBDObject 映射及 BDMODE/URC 标签。",
                description, prompt);
        addFeature(options, sharedWorkflow, "按共享中心的方式，支持按照设定的工作流程处理业务，依赖审批流与单据特性。", description, prompt);
        addFeature(options, mobileEmbed, "根据 Web 应用生成移动代码，并带上移动端支持的已选特性，例如单据、审批流和附件管理。", description,
                prompt);
        addFeature(options, fiPlatform, "生成应用节点对接会计平台的代码和脚本，依赖审批流与单据特性。", description, prompt);
        addFeature(options, businessFlow, "支持按照设定的业务流程进行业务流转，需要审批流、已注册的单据类型和业务类型参照映射。", description, prompt);

        // 官方依赖：拉单/外部交换依赖单据特性；共享财务工作流/会计平台/移动应用依赖审批流+单据特性。
        for (JBCheckBox feature : List.of(fetchBill, outExchange)) {
            feature.addItemListener(event -> {
                if (feature.isSelected()) billFeature.setSelected(true);
            });
        }
        for (JBCheckBox feature : List.of(sharedWorkflow, fiPlatform, mobileEmbed)) {
            feature.addItemListener(event -> {
                if (feature.isSelected()) {
                    billFeature.setSelected(true);
                    approvalFlow.setSelected(true);
                }
            });
        }
        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        panel.add(options, BorderLayout.NORTH);
        panel.add(description, BorderLayout.CENTER);
        return panel;
    }

    /**
     * 参数录入项常驻显示，只按特性勾选状态切换可编辑性。
     * 外层容器承接悬浮提示，避免部分外观下禁用组件不派发 tooltip 事件。
     */
    private JComponent featureField(JComponent field, JBCheckBox... gates) {
        JPanel holder = new JPanel(new BorderLayout(0, 0));
        holder.setOpaque(false);
        holder.add(field, BorderLayout.CENTER);
        featureControls.add(new FeatureControl(field, holder, gates));
        return holder;
    }

    private void applyFeatureControls() {
        featureControls.forEach(FeatureControl::apply);
    }

    /**
     * 特性→录入项映射，行为对标官方 allBuilder.controls，但不隐藏字段，只切换可编辑状态。
     */
    private static final class FeatureControl {
        private final JComponent field;
        private final JComponent hover;
        private final List<JBCheckBox> gates;
        private final String baseTip;
        private final Color baseBackground;

        FeatureControl(JComponent field, JComponent hover, JBCheckBox... gates) {
            this.field = field;
            this.hover = hover;
            this.gates = List.of(gates);
            this.baseTip = field.getToolTipText();
            this.baseBackground = field.getBackground();
        }

        void apply() {
            boolean unlocked = gates.stream().allMatch(JBCheckBox::isSelected);
            // 官方录入格式提示常驻；锁定态再追加解锁条件，不能只显示“勾选后才可编辑”。
            String tip = unlocked ? baseTip
                    : (baseTip == null || baseTip.isBlank() ? "" : baseTip + "；") + "勾选「" + gateNames() + "」后才可编辑";
            hover.setToolTipText(tip);
            if (field instanceof BmfLcdpReferencePicker.Field) {
                BmfLcdpReferencePicker.Field reference = (BmfLcdpReferencePicker.Field) field;
                reference.setReferenceEnabled(unlocked);
                reference.setReferenceTooltip(tip);
            } else if (field instanceof javax.swing.text.JTextComponent) {
                javax.swing.text.JTextComponent text = (javax.swing.text.JTextComponent) field;
                text.setEditable(unlocked);
                text.setToolTipText(tip);
                // 保持组件 enabled，禁用态仅用背景色提示，保证悬浮说明仍然可见。
                Color locked = UIManager.getColor("TextField.disabledBackground");
                text.setBackground(unlocked ? baseBackground
                        : locked == null ? UIManager.getColor("Panel.background") : locked);
            } else {
                field.setEnabled(unlocked);
                field.setToolTipText(tip);
            }
        }

        private String gateNames() {
            StringBuilder names = new StringBuilder();
            for (JBCheckBox gate : gates) {
                if (names.length() > 0) {
                    names.append("、");
                }
                names.append(gate.getText());
            }
            return names.toString();
        }
    }

    private static JBCheckBox unavailableFeature(String name) {
        JBCheckBox option = new JBCheckBox(name);
        option.setEnabled(false);
        return option;
    }

    private static void addFeature(JPanel options, JBCheckBox option, String help,
                                   JTextArea description, String prompt) {
        String status = option.isEnabled() ? "" : " 此选项尚未接入 IDEA 插件的代码和 SQL 生成。";
        String message = option.getText() + "插件：" + help + status;
        String tooltip = "<html><body style='width: 280px'>" + message + "</body></html>";
        JPanel item = new JPanel(new BorderLayout());
        item.add(option, BorderLayout.CENTER);
        option.getAccessibleContext().setAccessibleDescription(message);
        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                description.setText(message);
            }

            @Override
            public void mouseExited(MouseEvent event) {
                description.setText(prompt);
            }
        };
        option.setToolTipText(tooltip);
        option.addMouseListener(hover);
        if (!option.isEnabled()) {
            // Some look and feels route hover over disabled controls to their parent.
            item.setToolTipText(tooltip);
            item.addMouseListener(hover);
        }
        options.add(item);
    }

    private void loadPublishedApplication(JButton action, JTabbedPane tabs) {
        NCDataSourceVO selected = dataSource.source();
        if (selected == null) {
            Messages.showErrorDialog(project, "请先选择项目数据源", "读取已发布应用");
            return;
        }
        var selectedApp = chooseReference(BmfLcdpReferences.Kind.PUBLISHED_APP, "从已发布应用新增");
        if (selectedApp == null) {
            return;
        }
        String sourceCode = selectedApp.value;
        action.setEnabled(false);
        new Task.Backgroundable(project, "读取已发布应用", false) {
            private BmfLcdpPublish.PublishedApplication application;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(selected)) {
                    application = BmfLcdpPublish.publishedApplication(connection, component, selectedApp.getKey());
                } catch (java.sql.SQLException error) {
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                String nextCode = sourceCode.matches("[A-Za-z0-9_]{1,45}") ? sourceCode + "_IDEA" : "";
                code.setText(nextCode);
                name.setText(application.name + "（副本）");
                moduleCode.setText(application.moduleCode);
                appCategory.setText(application.category);
                selectOrganizationType(application.orgType);
                functionType.setSelectedItem(application.functionType);
                menuParent.setText(nvl(application.menuParent));
                menuCode.setText(nvl(application.menuCode));
                menuName.setText(nvl(application.menuName));
                if (!nextCode.isBlank() && module.getText().matches("[A-Za-z][A-Za-z0-9_]*")) {
                    javaPackage.setText("nccloud.web." + module.getText().toLowerCase(Locale.ROOT)
                            + ".app_" + nextCode.toLowerCase(Locale.ROOT));
                }
                tabs.setSelectedIndex(1);
                action.setEnabled(true);
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                action.setEnabled(true);
                Messages.showErrorDialog(project, error.getMessage(), "读取已发布应用失败");
            }

            @Override
            public void onCancel() {
                action.setEnabled(true);
            }
        }.queue();
    }

    private void bindReferences() {
        // 官方 DESKTOP 用 pc 应用分类树，MOBILE 用 queryCondition={type:'mobile'} 的移动分类树。
        BmfLcdpReferences.Kind categoryKind = kind == BmfLcdpPlan.Kind.MOBILE
                ? BmfLcdpReferences.Kind.MOBILE_APP_CATEGORY : BmfLcdpReferences.Kind.APP_CATEGORY;
        appCategory.bind(() -> applyReference(categoryKind, "选择应用分类", appCategory,
                choice -> {
                    // 分组节点没有注册模块，不能覆盖已填好的模块编码；正常末级节点仍照原逻辑回填。
                    if (!choice.scope.isEmpty()) {
                        moduleCode.setText(choice.scope);
                    }
                }, choice -> {
                    // dap_dapsystem 顶/二级是分组节点，官方参照中 isleaf=N，不能写回 appclass。
                    if (choice.group) {
                        Messages.showInfoMessage(project, "该节点是上级模块分组，请选择其下的具体应用分类", "选择应用分类");
                        return false;
                    }
                    if (choice.scope.isEmpty() && moduleCode.getText().isBlank()) {
                        Messages.showInfoMessage(project, "该分类未绑定模块，请先选择其下有模块的应用分类", "选择应用分类");
                        return false;
                    }
                    return true;
                }), () -> moduleCode.setText(""));
        menuParent.bind(() -> applyReference(BmfLcdpReferences.Kind.PARENT_MENU, "选择上级菜单项", menuParent,
                choice -> {
                }), () -> {
        });
        userDefCategory.bind(() -> applyReference(BmfLcdpReferences.Kind.USER_DEF_CATEGORY, "选择用户定义属性组分类",
                userDefCategory, choice -> {
                }), () -> {
        });
    }

    private void applyReference(BmfLcdpReferences.Kind type, String title, BmfLcdpReferencePicker.Field field,
                                Consumer<BmfLcdpReferences.Choice> selected) {
        applyReference(type, title, field, selected, choice -> true);
    }

    /**
     * 带选中校验的参照应用：校验不通过时字段保持原值，不触发写入回调。
     */
    private void applyReference(BmfLcdpReferences.Kind type, String title, BmfLcdpReferencePicker.Field field,
                                Consumer<BmfLcdpReferences.Choice> selected,
                                Predicate<BmfLcdpReferences.Choice> accepted) {
        var choice = chooseReference(type, title);
        if (choice != null && accepted.test(choice)) {
            field.setValue(choice.value, choice.label());
            selected.accept(choice);
        }
    }

    /**
     * 参照统一入口：树形分类/菜单与平表分类改用通用可搜索弹框，已发布应用仍走原参照弹框。
     * 通用弹框只认识 PickerItem，这里通过 itemKey 反查回 Choice，保证写回字段的仍是原有编码。
     */
    private BmfLcdpReferences.Choice chooseReference(BmfLcdpReferences.Kind type, String title) {
        NCDataSourceVO source = dataSource.source();
        if (source == null) {
            Messages.showErrorDialog(project, "请先选择项目数据源", title);
            return null;
        }
        // 「从已发布应用新增」保持原有弹框与行为，一个字都不动。
        if (type == BmfLcdpReferences.Kind.PUBLISHED_APP) {
            var picker = new BmfLcdpReferencePicker(project, source, type, component, title);
            return picker.showAndGet() ? picker.selection() : null;
        }
        List<BmfLcdpReferences.Choice> choices = loadChoices(source, type, title);
        if (choices == null) {
            return null;
        }
        Map<String, BmfLcdpReferences.Choice> byItemKey = new LinkedHashMap<>();
        boolean tree = type == BmfLcdpReferences.Kind.APP_CATEGORY
                || type == BmfLcdpReferences.Kind.MOBILE_APP_CATEGORY
                || type == BmfLcdpReferences.Kind.PARENT_MENU;
        List<PickerItem> items = tree ? treeItems(choices, byItemKey) : flatItems(choices, byItemKey);
        if (items.isEmpty()) {
            Messages.showInfoMessage(project, "没有可选的参照记录", title);
            return null;
        }
        PickerItem picked = tree ? showTreePicker(title, items) : showTablePicker(title, items);
        if (picked == null) {
            return null;
        }
        BmfLcdpReferences.Choice selected = byItemKey.get(picked.key());
        if (selected == null) {
            // path 还原出的占位祖先节点只用于展开层级，不能作为最终写入值。
            // 真实存在的中间层级节点（如「10 动态建模平台」）有自己的 Choice，仍可正常选中。
            Messages.showInfoMessage(project, "请选择具体的末级节点，上级分组不能作为参照值", title);
            return null;
        }
        return selected;
    }

    /**
     * 在模态进度中读取参照数据，避免 EDT 长时间阻塞且保留原来的错误提示习惯。
     */
    private List<BmfLcdpReferences.Choice> loadChoices(NCDataSourceVO source, BmfLcdpReferences.Kind type,
                                                       String title) {
        List<BmfLcdpReferences.Choice> loaded = new ArrayList<>();
        String[] failure = new String[1];
        Task.Modal task = new Task.Modal(project, title, false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(source)) {
                    loaded.addAll(BmfLcdpReferences.load(connection, type, component));
                } catch (java.sql.SQLException | RuntimeException error) {
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

                    failure[0] = error.getMessage();
                }
            }
        };
        ProgressManager.getInstance().run(task);
        if (failure[0] != null) {
            Messages.showErrorDialog(project, "读取参照失败 · " + failure[0], title);
            return null;
        }
        return loaded;
    }

    private PickerItem showTreePicker(String title, List<PickerItem> items) {
        var dialog = new SearchTreePickerDialog(project, title, items, false);
        if (!dialog.showAndGet()) {
            return null;
        }
        List<PickerItem> selected = dialog.selection();
        return selected.isEmpty() ? null : selected.get(0);
    }

    private PickerItem showTablePicker(String title, List<PickerItem> items) {
        var dialog = new SearchTablePickerDialog(project, title, items, false);
        if (!dialog.showAndGet()) {
            return null;
        }
        List<PickerItem> selected = dialog.selection();
        return selected.isEmpty() ? null : selected.get(0);
    }

    /**
     * 用户定义属性组分类没有层级，直接构造普通表格项。
     */
    private static List<PickerItem> flatItems(List<BmfLcdpReferences.Choice> choices,
                                              Map<String, BmfLcdpReferences.Choice> byItemKey) {
        List<PickerItem> items = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (BmfLcdpReferences.Choice choice : choices) {
            String key = uniqueKey(choice, used);
            byItemKey.put(key, choice);
            String detail = choice.path.isEmpty() ? choice.scope : choice.path;
            items.add(new PickerItem(key, choice.name.isEmpty() ? choice.code : choice.name, detail));
        }
        return items;
    }

    /**
     * 依据 BmfLcdpReferences.withPaths 生成的 path（" / " 分隔的根到当前节点名称链）还原父子关系。
     * 祖先记录存在时直接复用其真实节点；缺失时补占位节点保住层级，占位 key 不会写回字段。
     */
    private static List<PickerItem> treeItems(List<BmfLcdpReferences.Choice> choices,
                                              Map<String, BmfLcdpReferences.Choice> byItemKey) {
        Set<String> used = new HashSet<>();
        Map<BmfLcdpReferences.Choice, String> itemKeys = new LinkedHashMap<>();
        for (BmfLcdpReferences.Choice choice : choices) {
            String key = uniqueKey(choice, used);
            itemKeys.put(choice, key);
            byItemKey.put(key, choice);
        }
        Map<String, BmfLcdpReferences.Choice> byPath = new LinkedHashMap<>();
        for (BmfLcdpReferences.Choice choice : choices) {
            if (!choice.path.isEmpty()) {
                byPath.putIfAbsent(choice.path, choice);
            }
        }
        Map<String, String> pathKeys = new HashMap<>();
        List<PickerItem> items = new ArrayList<>();
        for (BmfLcdpReferences.Choice choice : choices) {
            String key = itemKeys.get(choice);
            String parentPath = parentPath(choice.path);
            String parentKey = parentPath == null ? null
                    : ensurePath(parentPath, byPath, itemKeys, pathKeys, items);
            // 与官方工具一致显示「编码 + 名称」（沿用 Choice.label() 的 " / " 分隔），
            // 树节点不再只显示名称，避免编码信息丢失。
            items.add(new PickerItem(key, choice.label(),
                    choice.path, key.equals(parentKey) ? null : parentKey));
        }
        return items;
    }

    /**
     * 为 path 前缀找到可挂载的节点：优先真实记录，否则递归补占位祖先。
     */
    private static String ensurePath(String path, Map<String, BmfLcdpReferences.Choice> byPath,
                                     Map<BmfLcdpReferences.Choice, String> itemKeys,
                                     Map<String, String> pathKeys, List<PickerItem> items) {
        String known = pathKeys.get(path);
        if (known != null) {
            return known;
        }
        BmfLcdpReferences.Choice mapped = byPath.get(path);
        if (mapped != null && itemKeys.containsKey(mapped)) {
            String key = itemKeys.get(mapped);
            pathKeys.put(path, key);
            return key;
        }
        String key = "@" + path;
        int suffix = 2;
        while (pathKeys.containsValue(key)) {
            key = "@" + path + "#" + suffix++;
        }
        // 先登记再递归，防止异常 path 造成自引用死循环。
        pathKeys.put(path, key);
        String parentPath = parentPath(path);
        String parentKey = parentPath == null ? null
                : ensurePath(parentPath, byPath, itemKeys, pathKeys, items);
        items.add(new PickerItem(key, lastSegment(path), path, key.equals(parentKey) ? null : parentKey));
        return key;
    }

    /**
     * 业务编码作为 item key，重复编码加序号后缀保证树节点唯一。
     */
    private static String uniqueKey(BmfLcdpReferences.Choice choice, Set<String> used) {
        String base = choice.code.isEmpty() ? choice.value : choice.code;
        String key = base;
        int suffix = 2;
        while (key.isEmpty() || !used.add(key)) {
            key = base + "#" + suffix++;
        }
        return key;
    }

    private static final String PATH_SEPARATOR = " / ";

    private static String parentPath(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        String[] parts = path.split(java.util.regex.Pattern.quote(PATH_SEPARATOR));
        return parts.length <= 1 ? null : String.join(PATH_SEPARATOR, Arrays.copyOf(parts, parts.length - 1));
    }

    private static String lastSegment(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        String[] parts = path.split(java.util.regex.Pattern.quote(PATH_SEPARATOR));
        return parts[parts.length - 1];
    }

    private void refreshOrganizationTypes() {
        NCDataSourceVO source = dataSource.source();
        int revision = ++orgTypeRequest;
        updateOrganizationTypes(List.of());
        orgType.setToolTipText(null);
        if (source == null) {
            return;
        }
        new Task.Backgroundable(project, "读取代码定制组织类型", false) {
            private List<BmfLcdpReferences.Choice> types;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(source)) {
                    types = BmfLcdpReferences.load(connection, BmfLcdpReferences.Kind.ORG_TYPE, component);
                } catch (java.sql.SQLException error) {
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                if (!isDisposed() && revision == orgTypeRequest) {
                    updateOrganizationTypes(types);
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                if (!isDisposed() && revision == orgTypeRequest) {
                    orgType.setToolTipText("读取组织类型失败 · " + error.getMessage());
                }
            }
        }.queue();
    }

    private void updateOrganizationTypes(List<BmfLcdpReferences.Choice> types) {
        String current = organizationType();
        Map<String, BmfLcdpReferences.Choice> byId = new LinkedHashMap<>();
        byId.put("", orgChoice("", "请选择组织类型"));
        byId.put("GLOBLE00000000000000", orgChoice("GLOBLE00000000000000", "全局"));
        byId.put("GROUPORGTYPE00000000", orgChoice("GROUPORGTYPE00000000", "集团"));
        byId.put("BUSINESSUNIT00000000", orgChoice("BUSINESSUNIT00000000", "业务单元"));
        types.forEach(type -> byId.put(type.value, type));
        orgType.setModel(new javax.swing.DefaultComboBoxModel<>(byId.values().toArray(BmfLcdpReferences.Choice[]::new)));
        selectOrganizationType(current);
    }

    private static BmfLcdpReferences.Choice orgChoice(String id, String label) {
        return new BmfLcdpReferences.Choice(id, id, id, label, "", "", "");
    }

    private void selectOrganizationType(String id) {
        String value = id == null ? "" : id.trim();
        for (int index = 0; index < orgType.getItemCount(); index++) {
            if (orgType.getItemAt(index).value.equals(value)) {
                orgType.setSelectedIndex(index);
                return;
            }
        }
        var old = orgChoice(value, value);
        orgType.addItem(old);
        orgType.setSelectedItem(old);
    }

    private String organizationType() {
        var selected = (BmfLcdpReferences.Choice) orgType.getSelectedItem();
        return selected == null ? "" : selected.value;
    }

    private static String fieldName(ComboBox<String> field) {
        return java.util.Objects.toString(field.getSelectedItem(), "");
    }

    /**
     * 官方参照生成器 code 规则：rg{type}_{mainEntity}，type 为 0 表型/1 树型/2 树表型。
     */
    private String referenceCode() {
        BmfLcdpPlan.Layout selected = (BmfLcdpPlan.Layout) layout.getSelectedItem();
        int type = selected == BmfLcdpPlan.Layout.TREE_CARD ? 1
                : selected == BmfLcdpPlan.Layout.TREE_GRID ? 2 : 0;
        String entity = code.getText().trim();
        if (entity.isBlank()) {
            entity = name.getText().trim().replaceAll("[^A-Za-z0-9_]", "");
        }
        String generated = "rg" + type + "_" + entity;
        return generated.matches("[A-Za-z0-9_]{1,50}") ? generated : "";
    }

    private JComponent officialHistoryPanel() {
        JBList<BmfLcdpPublish.OfficialHistory> records = new JBList<>();
        JBLabel status = new JBLabel("查询当前组件在所选数据源中的记录");
        JButton refresh = new JButton("查询");
        JButton loadDetails = new JButton("载入配置");
        JButton showDetails = new JButton("查看配置");
        loadDetails.setEnabled(false);
        showDetails.setEnabled(false);
        records.addListSelectionListener(event -> loadDetails.setEnabled(records.getSelectedValue() != null));
        records.addListSelectionListener(event -> showDetails.setEnabled(records.getSelectedValue() != null));
        loadDetails.addActionListener(event -> {
            var selected = records.getSelectedValue();
            var source = (NCDataSourceVO) records.getClientProperty("historyDataSource");
            if (source != null && selected != null) {
                showOfficialHistoryConfig(source, selected);
            }
        });
        showDetails.addActionListener(event -> {
            var selected = records.getSelectedValue();
            var source = (NCDataSourceVO) records.getClientProperty("historyDataSource");
            if (source != null && selected != null) {
                showOfficialHistoryConfigTxt(source, selected);
            }
        });
        refresh.addActionListener(event -> {
            NCDataSourceVO source = dataSource.source();
            if (source == null) {
                status.setText("请先设置项目数据源");
                return;
            }
            refresh.setEnabled(false);
            status.setText("正在查询 " + source.getDataSourceName());
            new Task.Backgroundable(project, "查询高阶定制历史", false) {
                private List<BmfLcdpPublish.OfficialHistory> result;

                @Override
                public void run(@NotNull ProgressIndicator indicator) {
                    try (var connection = BmfLcdpPublish.connect(source)) {
                        result = BmfLcdpPublish.officialHistory(connection, kind, component);
                    } catch (java.sql.SQLException error) {
                        error.printStackTrace();
                        LogUtil.error(error.toString(), error);

                        throw new IllegalStateException(error.getMessage(), error);
                    }
                }

                @Override
                public void onSuccess() {
                    records.putClientProperty("historyDataSource", source);
                    records.setListData(result.toArray(BmfLcdpPublish.OfficialHistory[]::new));
                    status.setText(result.isEmpty() ? "当前组件没有官方发布记录" : "官方记录 · " + result.size());
                    refresh.setEnabled(true);
                }

                @Override
                public void onThrowable(@NotNull Throwable error) {
                    records.setListData(new BmfLcdpPublish.OfficialHistory[0]);
                    status.setText(error.getMessage());
                    refresh.setEnabled(true);
                }
            }.queue();
        });
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.add(new JBScrollPane(records), BorderLayout.CENTER);
        panel.add(status, BorderLayout.NORTH);
        JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING));
        controls.add(refresh);
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            controls.add(loadDetails);
            controls.add(showDetails);
        }
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private void showOfficialHistoryConfig(NCDataSourceVO source, BmfLcdpPublish.OfficialHistory selected) {
        new Task.Backgroundable(project, "读取 PC 发布配置", false) {
            private String json;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(source)) {
                    json = BmfLcdpPublish.officialDesktopHistoryConfig(connection, component, selected.id);
                } catch (java.sql.SQLException error) {
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                loadConfigyByCtf(json, selected);
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                Messages.showErrorDialog(project, error.getMessage(), "读取 PC 发布配置失败");
            }
        }.queue();
    }

    private void loadConfigyByCtf(String json, BmfLcdpPublish.OfficialHistory selected) {
        try {
            applyOfficialConfig(json);
            Messages.showInfoMessage(project,
                    "已载入官方配置：" + selected.label + "\n请核对基础配置/页面配置后再执行发布。",
                    "载入官方发布配置");
        } catch (RuntimeException error) {
            LogUtil.error(error.toString(), error);
            Messages.showErrorDialog(project, error.getMessage(), "载入官方发布配置失败");
        }
    }

    private void showConfigyByCtf(String json, BmfLcdpPublish.OfficialHistory selected) {
        new DialogWrapper(project) {
            {
                setTitle("官方 PC 发布配置 · " + selected.label);
                init();
            }

            @Override
            protected JComponent createCenterPanel() {
                JBTextArea content = new JBTextArea(22, 80);
                content.setText(json);
                content.setCaretPosition(0);
                content.setEditable(false);
                return new JBScrollPane(content);
            }
        }.show();
    }

    private void showOfficialHistoryConfigTxt(NCDataSourceVO source, BmfLcdpPublish.OfficialHistory selected) {
        new Task.Backgroundable(project, "读取 PC 发布配置", false) {
            private String json;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(source)) {
                    json = BmfLcdpPublish.officialDesktopHistoryConfig(connection, component, selected.id);
                } catch (java.sql.SQLException error) {
                    error.printStackTrace();
                    LogUtil.error(error.toString(), error);

                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                try {
                    showConfigyByCtf(json, selected);
                } catch (RuntimeException error) {
                    LogUtil.error(error.toString(), error);
                    Messages.showErrorDialog(project, error.getMessage(), "载入官方发布配置失败");
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                Messages.showErrorDialog(project, error.getMessage(), "读取 PC 发布配置失败");
            }
        }.queue();
    }

    private static String nvl(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * 官方 JSON 里参照字段既可能是编码字符串，也可能是 {value,display,refpk,...} 对象，统一取编码。
     */
    private static String referenceCode(Object value) {
        if (value == null) return "";
        if (value instanceof com.alibaba.fastjson.JSONObject) {
            String code = firstText((com.alibaba.fastjson.JSONObject) value, "value", "refpk", "refcode", "code");
            return code == null ? "" : code;
        }
        return value.toString().trim();
    }

    private static String firstText(com.alibaba.fastjson.JSONObject object, String... keys) {
        for (String key : keys) {
            Object value = object.get(key);
            if (value != null && !value.toString().trim().isEmpty()) {
                return value.toString().trim();
            }
        }
        return null;
    }

    /**
     * 把官方 cfy_history.history_data 的 JSON 直接回填到发布表单，和"载入所选记录"效果一致。
     * 官方字段分组见 getAllFormData：metadata_area / base_config / page_config / extend 等。
     */
    private void applyOfficialConfig(String json) {
        com.alibaba.fastjson.JSONObject root = com.alibaba.fastjson.JSON.parseObject(json);
        if (root == null) {
            throw new IllegalArgumentException("官方发布配置为空");
        }
        com.alibaba.fastjson.JSONObject base = root.getJSONObject("base_config");
        if (base == null) {
            throw new IllegalArgumentException("官方发布配置缺少 base_config");
        }
        // 应用分类 / 编码 / 名称：官方参照字段取 value，普通字段直接取文本。
        appCategory.setText(referenceCode(base.get("appclass")));
        code.setText(nvl(base.getString("appcode")));
        name.setText(nvl(base.getString("appname")));
        selectOrganizationType(referenceCode(base.get("orgtypecode")));
        Object fun = base.get("funtype");
        String funValue = fun instanceof com.alibaba.fastjson.JSONObject
                ? nvl(((com.alibaba.fastjson.JSONObject) fun).getString("value"))
                : nvl(fun == null ? "" : fun.toString());
        if (!funValue.isEmpty()) {
            try {
                int index = Integer.parseInt(funValue);
                BmfLcdpPlan.FunctionType[] values = BmfLcdpPlan.FunctionType.values();
                if (index >= 0 && index < values.length) {
                    functionType.setSelectedItem(values[index]);
                }
            } catch (NumberFormatException ignored) {
                // 非数字功能点类型保留当前选择
            }
        }
        menuParent.setText(referenceCode(base.get("pmenucode")));
        menuCode.setText(nvl(base.getString("menucode")));
        menuName.setText(nvl(base.getString("menuname")));

        // 页面类型：官方 extend.code / page_config.page_type 都是 uiMasterSlave 这类编码。
        com.alibaba.fastjson.JSONObject extend = root.getJSONObject("extend");
        com.alibaba.fastjson.JSONObject page = root.getJSONObject("page_config");
        String pageType = extend == null ? "" : nvl(extend.getString("code"));
        if (pageType.isEmpty() && page != null) {
            pageType = nvl(page.getString("page_type"));
        }
        BmfLcdpPlan.Layout loaded = officialLayout(pageType);
        if (loaded != null) {
            for (int i = 0; i < layout.getItemCount(); i++) {
                if (layout.getItemAt(i) == loaded) {
                    layout.setSelectedIndex(i);
                    break;
                }
            }
        }

        // 插件参数（pluAppr/pluBusi）里的单据类型编码，回填到参数配置页。
        com.alibaba.fastjson.JSONObject plugin = root.getJSONObject("plugin");
        if (plugin != null) {
            com.alibaba.fastjson.JSONArray params = plugin.getJSONArray("pluginparam");
            if (params != null) {
                for (int i = 0; i < params.size(); i++) {
                    com.alibaba.fastjson.JSONObject item = params.getJSONObject(i);
                    String code = item == null ? "" : nvl(item.getString("plugincode"));
                    if (!("pluAppr".equals(code) || "pluBusi".equals(code))) continue;
                    com.alibaba.fastjson.JSONObject param = item.getJSONObject("param");
                    String bill = param == null ? "" : nvl(param.getString("billtypecode"));
                    if (!bill.isEmpty()) {
                        billType.setText(bill);
                        approvalFlow.setSelected(true);
                        businessFlow.setSelected(true);
                    }
                }
            }
        }
    }

    private static BmfLcdpPlan.Layout officialLayout(String pageType) {
        switch (pageType) {
            case "uiMasterSlave":
                return BmfLcdpPlan.Layout.MASTER_DETAIL;
            case "uiSingleGrid":
                return BmfLcdpPlan.Layout.GRID;
            case "uiTreeGrid":
                return BmfLcdpPlan.Layout.TREE_GRID;
            case "uiTreeCard":
                return BmfLcdpPlan.Layout.TREE_CARD;
            default:
                return null;
        }
    }

    /**
     * 本地历史固定写在项目 base 路径的 .idea 下，与输出目录无关。
     */
    private Path projectBase() {
        String base = project.getBasePath();
        if (base == null || base.isBlank()) {
            return root.toAbsolutePath().normalize();
        }
        return Path.of(base).toAbsolutePath().normalize();
    }

    /**
     * 重新载入项目 .idea/ncc-publish-history.json 中属于当前 kind 与组件的本地发布记录。
     */
    private void reloadHistory() {
        List<BmfLcdpPublish.History> loaded = List.of();
        try {
            loaded = BmfLcdpPublish.history(projectBase(), kind, component);
        } catch (Exception error) {
            com.intellij.openapi.diagnostic.Logger.getInstance(BmfLcdpDialog.class)
                    .warn("读取代码定制本地历史失败", error);
        }
        history = loaded;
        historyModel.clear();
        for (var item : loaded) {
            historyModel.addElement(item);
        }
    }

    private void restore(BmfLcdpPlan.Settings settings) {
        layout.setSelectedItem(settings.layout());
        module.setText(settings.module());
        code.setText(settings.code());
        name.setText(settings.name());
        javaPackage.setText(settings.javaPackage());
        refCode.setSelectedItem(settings.codeField());
        refName.setSelectedItem(settings.nameField());
        refParent.setSelectedItem(settings.parentField());
        moduleCode.setText(settings.moduleCode());
        appCategory.setText(settings.appCategory());
        selectOrganizationType(settings.orgType());
        menuParent.setText(settings.menuParent());
        functionType.setSelectedItem(settings.pc.functionType);
        menuCode.setText(settings.pc.menuCode);
        menuName.setText(settings.pc.menuName);
        attachments.setSelected(settings.pc.attachments);
        printing.setSelected(settings.pc.printing);
        listDetails.setSelected(settings.pc.listDetails);
        embeddedReports.setSelected(settings.pc.embeddedReports);
        billFeature.setSelected(!settings.billType().isBlank());
        approvalFlow.setSelected(settings.pc.approvalFlow);
        businessFlow.setSelected(settings.pc.businessFlow);
        spreadsheet.setSelected(settings.pc.spreadsheet);
        archiveFeature.setSelected(settings.pc.archiveReference != null || settings.pc.archiveStatus);
        archiveReference.setSelectedIndex(java.util.Arrays.asList(ARCHIVE_TYPES).indexOf(settings.pc.archiveReference));
        archiveStatus.setSelected(settings.pc.archiveStatus);
        codeRule.setSelected(settings.pc.codeRule);
        userDefCategory.setText(settings.pc.userDefCategory);
        userDefFeature.setSelected(!settings.pc.userDefCategory.isBlank());
        openApi.setSelected(settings.pc.openApi);
        billType.setText(settings.billType());
        front.setSelected(settings.front());
        backend.setSelected(settings.java());
        vo.setSelected(settings.vo());
        metadata.setSelected(settings.metadata());
        ddl.setSelected(settings.ddl());
        BmfLcdpPlan.Features features = settings.features;
        fetchBill.setSelected(features.fetchBill);
        outExchange.setSelected(features.outExchange);
        controlScope.setSelected(features.controlScope);
        sharedWorkflow.setSelected(features.sharedWorkflow);
        mobileEmbed.setSelected(features.mobileEmbed);
        fiPlatform.setSelected(features.fiPlatform);
        fetchSources.setText(features.fetchSources);
        controlMode.setText(features.controlMode);
        mobileClass.setText(features.mobileClass);
        mobileCode.setText(features.mobileCode);
        mobileName.setText(features.mobileName);
        applyFeatureControls();
    }

    @Override
    protected void doOKAction() {
        try {
            int re = Messages.showYesNoDialog("您是否确定立即执行发布和生成?", "询问", Messages.getQuestionIcon());
            if (re != Messages.OK) {
                return;
            }
            if (kind == BmfLcdpPlan.Kind.REFERENCE) {
                String generated = referenceCode();
                if (!generated.isBlank()) {
                    code.setText(generated);
                }
            }
            if ((kind == BmfLcdpPlan.Kind.DESKTOP || kind == BmfLcdpPlan.Kind.MOBILE)
                    && appCategory.getText().isBlank()) {
                parameterError("请选择应用分类（appclass）", appCategory);
                return;
            }
            if (kind == BmfLcdpPlan.Kind.DESKTOP
                    && (menuParent.getText().isBlank() || menuCode.getText().isBlank()
                    || menuName.getText().isBlank())) {
                parameterError("请填写上级菜单项、菜单项编码和菜单项名称", menuCode);
                return;
            }
            if (kind == BmfLcdpPlan.Kind.DESKTOP
                    && !BmfLcdpPlan.validMenuCode(menuCode.getText().trim())) {
                parameterError("菜单项编码" + BmfLcdpPlan.MENU_CODE_RULE, menuCode);
                return;
            }
            if (kind == BmfLcdpPlan.Kind.MOBILE
                    && (moduleCode.getText().isBlank() || organizationType().isBlank())) {
                parameterError("请填写应用注册模块和组织类型", moduleCode);
                return;
            }

            String selectedBill = kind != BmfLcdpPlan.Kind.DESKTOP || billFeature.isSelected() ?
                    billType.getText().trim() : "";
            if (kind == BmfLcdpPlan.Kind.DESKTOP && billFeature.isSelected()
                    && !BmfLcdpPlan.validBillType(selectedBill)) {
                parameterError("单据类型编码" + BmfLcdpPlan.BILL_TYPE_RULE, billType);
                return;
            }
            if (kind == BmfLcdpPlan.Kind.MOBILE
                    && !selectedBill.matches("[A-Za-z0-9]+")) {
                parameterError("移动代码定制的单据类型编码必填，且只能包含字母或数字", billType);
                return;
            }
            if (userDefFeature.isSelected() && userDefCategory.getText().isBlank()) {
                parameterError("请选择用户定义属性组分类（" + BmfLcdpPlan.USER_DEF_RULE + "）", userDefCategory);
                return;
            }
            // 官方 pluDoc.createRefType 必填，supDocEnable 只是独立开关，不能替代参照类型。
            if (archiveFeature.isSelected() && archiveReference.getSelectedIndex() == 0) {
                parameterError("勾选档案特性后必须选择档案参照类型（表型 / 树型 / 树表型）", archiveReference);
                return;
            }
            // 官方 gridTreeRef 只能用于树表页面类型。
            if (archiveFeature.isSelected() && archiveReference.getSelectedIndex() == 3
                    && layout.getSelectedItem() != BmfLcdpPlan.Layout.TREE_GRID) {
                parameterError("树表型档案参照（gridTreeRef）需要选择树表页面类型", archiveReference);
                return;
            }
            if (fetchBill.isSelected() && !BmfLcdpPlan.validFetchSources(fetchSources.getText().trim())) {
                parameterError("拉单来源" + BmfLcdpPlan.FETCH_SOURCES_RULE, fetchSources);
                return;
            }
            if (controlScope.isSelected() && !BmfLcdpPlan.validControlMode(controlMode.getText().trim())) {
                parameterError("管控范围" + BmfLcdpPlan.CONTROL_MODE_RULE, controlMode);
                return;
            }
            if (mobileEmbed.isSelected() && (mobileClass.getText().isBlank()
                    || !BmfLcdpPlan.validMobileCode(mobileCode.getText().trim())
                    || !BmfLcdpPlan.validMobileCode(mobileName.getText().trim()))) {
                parameterError("内嵌移动应用" + BmfLcdpPlan.MOBILE_RULE, mobileCode);
                return;
            }
            var settings = new BmfLcdpPlan.Settings(kind, (BmfLcdpPlan.Layout) layout.getSelectedItem(),
                    module.getText().trim(), code.getText().trim(), name.getText().trim(), javaPackage.getText().trim(),
                    fieldName(refCode), fieldName(refName), fieldName(refParent), front.isSelected(),
                    backend.isSelected(), vo.isSelected(), metadata.isSelected(), ddl.isSelected(),
                    moduleCode.getText().trim(), appCategory.getText().trim(), organizationType(),
                    menuParent.getText().trim(), selectedBill,
                    new BmfLcdpPlan.PcOptions((BmfLcdpPlan.FunctionType) functionType.getSelectedItem(),
                            menuCode.getText().trim(), menuName.getText().trim(),
                            attachments.isSelected(), printing.isSelected(), listDetails.isSelected(),
                            embeddedReports.isSelected(), approvalFlow.isSelected(),
                            archiveFeature.isSelected() ? ARCHIVE_TYPES[archiveReference.getSelectedIndex()] : null,
                            archiveFeature.isSelected() && archiveStatus.isSelected(), codeRule.isSelected(),
                            userDefFeature.isSelected() ? userDefCategory.getText().trim() : "",
                            openApi.isSelected(), spreadsheet.isSelected(), businessFlow.isSelected()),
                    new BmfLcdpPlan.Features(fetchBill.isSelected(), outExchange.isSelected(),
                            controlScope.isSelected(), sharedWorkflow.isSelected(), mobileEmbed.isSelected(),
                            fiPlatform.isSelected(), fetchSources.getText().trim(), controlMode.getText().trim(),
                            mobileClass.getText().trim(), mobileCode.getText().trim(), mobileName.getText().trim()));
            String home = ProjectNCConfigUtil.getNCHomePath(project);
            BmfLcdpPlan generated = BmfLcdpPlan.prepare(snapshot, settings, (BmfDdlDialect) dialect.getSelectedItem(),
                    BmfLcdpRuntime.usesLegacyActions(home));
            if (settings.pc.businessFlow && settings.front() && !BmfLcdpRuntime.supportsBusinessTypeFilter(home)) {
                throw new IllegalArgumentException("目标 HOME 中找不到业务类型参照所需的 BusitypeSqlBuilder");
            }
            plan = generated;
            // 非模态：不关闭主表单，直接进入发布流程；发布期间锁住，报错可原地重试。
            startPublish();
        } catch (Exception error) {
            setErrorText(error.getMessage());
        }
    }

    /**
     * 从主表单当前配置启动发布：留快照、弹日志窗、确认预览并执行。
     */
    private void startPublish() {
        try {
            BmfLcdpPlan plan = this.plan;
            boolean hasSql = plan.ddl != null || !BmfLcdpPublish.registrationSql(plan).isBlank();
            boolean execute = hasSql && formExecuteSelected();
            NCDataSourceVO source = execute ? dataSource.source() : null;
            if (execute && source == null) {
                parameterError("请配置项目数据源，或取消「直接执行 SQL」", dataSource);
                return;
            }
            if (source != null) {
                BmfDdlDialect actual = BmfDdlDialect.detect(source.getDatabaseUrl());
                if (actual != null && actual != plan.dialect) {
                    parameterError("当前数据源使用 " + actual.label() + "，请调整生成方言", dialect);
                    return;
                }
            }
            boolean backup = execute && formBackupSelected();
            String backupSuffix = backupSuffixText();
            Path outputDir;
            try {
                String path = output.getText().trim();
                if (path.isEmpty()) {
                    throw new IllegalArgumentException("请指定输出目录");
                }
                outputDir = Path.of(path).toAbsolutePath().normalize();
                if (!Files.isDirectory(outputDir)) {
                    throw new IllegalArgumentException("输出目录不存在：" + outputDir);
                }
                outputDir = outputDir.toRealPath();
            } catch (Exception error) {
                parameterError(error.getMessage(), output);
                return;
            }
            publishing = true;
            logDialog = new PublishLogDialog(project, label + " · 发布日志");
            logDialog.start(kind + " · " + (execute ? "发布并执行 SQL" : "生成文件"));
            logDialog.initSteps(lcdpSteps(execute, backup));
            logDialog.showLog();
            logDialog.stepDone("校验发布参数与数据源");
            // 预览内容直接写进日志窗口，按文件 / 建库注册 SQL / 删除 SQL 分三个页签，不再弹第二个确认框。
            Map.Entry<Map<String, String>, Map<String, String>> sql = previewSql(plan);
            logDialog.addFileBrowserTab("文件", previewFiles(plan, outputDir), outputDir);
            logDialog.addFileBrowserTab("建库 / 注册 SQL", sql.getKey(), outputDir);
            logDialog.addFileBrowserTab("删除 SQL", sql.getValue(), outputDir);
            logDialog.stepDone("生成文件与脚本预览");
            logDialog.append("预览已生成 · 文件与 SQL 见本窗口对应页签");
            if (!file.isValid() || !snapshot.equals(snapshotSupplier.get())) {
                publishing = false;
                logDialog.stepFailed("校验 BMF 快照", "BMF 已修改");
                logDialog.finishFailure("预览已过期 · BMF 已修改，主表单已解锁，可修改后重试");
                return;
            }
            logDialog.stepDone("校验 BMF 快照");
            boolean hasUpm = plan.files.keySet().stream().anyMatch(path -> path.startsWith("META-INF/") && path.endsWith(".upm"));
            if (plan.settings.java() && !hasUpm) {
                publishing = false;
                logDialog.stepFailed("校验 UPM 与接口注册", "未生成 UPM，客户端无法 lookup 服务接口");
                logDialog.finishFailure("缺少 UPM · 主表单已解锁，可修复后重试");
                return;
            }
            logDialog.stepDone("校验 UPM 与接口注册");
            logDialog.stepDone("校验目标文件冲突");
            // 勾选「直接执行 SQL」即一律先 delete 再 insert（按业务编码反查真实主键），
            // 另外单独勾选「先删除注册记录」时也同样先 delete。
            // 「已存在节点是否直接覆盖」独立控制校验阶段是否因同编码应用报错。
            boolean clear = execute || clearRegistration.isSelected();
            runPublish(plan, outputDir, source, execute, overwrite.isSelected(), backup, clear, backupSuffix,
                    overwriteExisting.isSelected());
        } catch (Throwable error) {
            publishing = false;
            if (logDialog != null) {
                logDialog.appendFailure(kind + " · 发布启动失败", error);
                logDialog.finishFailure("发布启动失败 · 主表单已解锁，可修改后重试");
            }
            com.intellij.openapi.diagnostic.Logger.getInstance(BmfLcdpDialog.class).warn(kind + " · 发布启动失败", error);
        }
    }

    /**
     * NCC 发布的完整子步骤。
     */
    private static List<String> lcdpSteps(boolean execute, boolean backup) {
        // 对齐官方 HOME「下载源码」触发后的执行链：锁组件/校验 → 生成应用与 SQL →
        // 渲染模板 → 覆盖建库/删除/注册 SQL → 写文件或打 zip → 回写历史 → 刷新。
        List<String> steps = new ArrayList<>();
        steps.add("校验发布参数与数据源");
        steps.add("生成文件与脚本预览");
        steps.add("校验 BMF 快照");
        steps.add("校验 UPM 与接口注册");
        steps.add("校验目标文件冲突");
        if (execute) {
            steps.add("校验发布");
            steps.add("执行建库脚本");
            steps.add("执行删除 SQL");
            steps.add("执行注册 SQL");
        }
        steps.add("写入生成文件");
        if (backup) {
            steps.add("备份受影响表");
        }
        steps.add("回写发布历史");
        steps.add("刷新 IDE 文件索引");
        return steps;
    }

    private boolean formExecuteSelected() {
        return execute.isSelected();
    }

    private boolean formBackupSelected() {
        return backup.isSelected();
    }

    private String backupSuffixText() {
        return backupSuffix.getText().trim();
    }

    private void runPublish(BmfLcdpPlan plan, Path outputDir, NCDataSourceVO source, boolean execute,
                            boolean overwrite, boolean backup, boolean clear, String suffix,
                            boolean overwriteExisting) {
        new Task.Backgroundable(project, kind + " · 发布", true) {
            private Path result;
            private String currentStep;

            private void running(String step) {
                currentStep = step;
                logDialog.stepRunning(step);
            }

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    logDialog.append(execute ? "开始执行发布 SQL" : "开始生成文件");
                    running(execute ? "校验发布" : "写入生成文件");
                    ProgressIndicator logged = new LoggingProgressIndicator(indicator, logDialog);
                    result = BmfLcdpPublish.publishTo(outputDir, projectBase(), plan, source, overwrite, backup,
                            clear, logged, suffix, overwriteExisting);
                    if (execute) {
                        logDialog.stepDone("校验发布");
                        running("执行建库脚本");
                        logDialog.stepDone("执行建库脚本");
                        running("执行删除 SQL");
                        logDialog.stepDone("执行删除 SQL");
                        running("执行注册 SQL");
                        logDialog.stepDone("执行注册 SQL");
                    }
                    running("写入生成文件");
                    logDialog.stepDone("写入生成文件");
                    if (backup) {
                        running("备份受影响表");
                        logDialog.stepDone("备份受影响表");
                    }
                    running("回写发布历史");
                    logDialog.stepDone("回写发布历史");
                    running("刷新 IDE 文件索引");
                } catch (Exception error) {
                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
                VirtualFileManager.getInstance().asyncRefresh(null);
                logDialog.stepDone("刷新 IDE 文件索引");
                publishing = false;
                String done = result + (backup ? " · 已备份受影响表（后缀 " + suffix + "）" : "");
                logDialog.append("生成完成 · " + done);
                logDialog.finishSuccess("发布完成 · 主表单已解锁，可关闭或再次发布");
            }

            @Override
            public void onCancel() {
                publishing = false;
                logDialog.finish("发布已取消");
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                publishing = false;
                logDialog.appendFailure(kind + " · 发布失败", error);
                String failedStep = currentStep != null ? currentStep : (execute ? "校验发布" : "写入生成文件");
                logDialog.stepFailed(failedStep, error.getMessage());
                logDialog.finishFailure("发布失败 · 主表单已解锁，可修改后重试");
                com.intellij.openapi.diagnostic.Logger.getInstance(BmfLcdpDialog.class).warn(kind + " · 发布失败", error);
            }
        }.queue();
    }

    /**
     * 发布期间拦截 ESC / 取消按钮，发布结束后恢复。
     */
    @Override
    public void doCancelAction() {
        if (publishing) return;
        super.doCancelAction();
    }

    private void parameterError(String message, JComponent field) {
        var tabs = (JTabbedPane) javax.swing.SwingUtilities.getAncestorOfClass(JTabbedPane.class, field);
        if (tabs != null) {
            int index = tabs.indexOfTab("参数配置");
            if (index < 0) {
                for (int i = 0; i < tabs.getTabCount(); i++) {
                    if (javax.swing.SwingUtilities.isDescendingFrom(field, tabs.getComponentAt(i))) {
                        index = i;
                        break;
                    }
                }
            }
            if (index >= 0) {
                tabs.setSelectedIndex(index);
            }
        }
        setErrorText(message, field);
    }

    public static boolean supports(Project project) {
        return NcVersionEnum.isNCCOrBIP(ProjectNCConfigUtil.getNCVersion(project));
    }

    private static String targetVersion(Project project) {
        String family = ProjectNCConfigUtil.getNCVersion(project).name();
        String home = ProjectNCConfigUtil.getNCHomePath(project);
        if (home == null || home.isBlank()) {
            return family;
        }
        try {
            Properties version = new Properties();
            try (var in = Files.newInputStream(Path.of(home, "ierp", "bin", "product_version_init.properties"))) {
                version.load(in);
            }
            String productVersion = version.getProperty("product_version", "").trim();
            return productVersion.isEmpty() ? family : family + " " + productVersion;
        } catch (java.io.IOException | IllegalArgumentException unavailable) {
            return family;
        }
    }

    public static void open(Project project, VirtualFile file, BmfLcdpPlan.Kind kind, Supplier<String> current) {
        try {
            if (!supports(project)) {
                throw new IllegalArgumentException("请选择 NCC 或 BIP 项目");
            }
            Path publicDirectory = BmfJavaOutput.modulePublicDir(project, file);
            if (publicDirectory == null) {
                throw new IllegalArgumentException("找不到当前 BMF 所属的 IDEA 模块");
            }
            Path root = publicDirectory.getParent().getParent().toRealPath();
            Path projectRoot = project.getBasePath() == null ? root : Path.of(project.getBasePath());
            Path frontend = Files.isDirectory(projectRoot.resolve("hotwebs/src")) ? projectRoot.toRealPath() : root;
            String snapshot = current.get();
            // 非模态：表单保持打开，点「执行发布」后在 doOKAction 里走 startPublish。
            BmfLcdpDialog form = new BmfLcdpDialog(project, file, kind, snapshot, root, frontend, current);
            form.show();
        } catch (Exception error) {
            Messages.showErrorDialog(project, error.getMessage(), kind.toString());
        }
    }

    /**
     * 汇总原预览窗要展示的文件/脚本内容：磁盘已有扩展文件优先保留，再叠加建表/注册/删除 SQL。
     * 供日志窗口的「文件 / 脚本」页签使用。
     */
    private static Map<String, String> previewFiles(BmfLcdpPlan plan, Path output) {
        Map<String, String> files = new LinkedHashMap<>(plan.files);
        plan.extensions.forEach((path, content) -> {
            Path resolved = output.resolve(path);
            if (Files.isRegularFile(resolved)) {
                try {
                    files.put(path + "（保留已有扩展）",
                            Files.readString(resolved, StandardCharsets.UTF_8));
                } catch (java.io.IOException error) {
                    files.put(path + "（保留已有扩展）", error.getMessage());
                }
            } else {
                files.put(path, content);
            }
        });
        return files;
    }

    /** 拆分官方三类脚本：建库/注册与删除分开展示，便于发布前逐条核对。 */
    private static Map.Entry<Map<String, String>, Map<String, String>> previewSql(BmfLcdpPlan plan) {
        String stamp = BmfLcdpPublish.scriptStamp(plan.generatedAt);
        Map<String, String> register = new LinkedHashMap<>();
        Map<String, String> delete = new LinkedHashMap<>();
        if (plan.ddl != null) {
            register.put("script/" + stamp + "/01-schema.sql", plan.ddl.script());
        }
        String sql = BmfLcdpPublish.registrationSql(plan);
        if (!sql.isBlank()) {
            register.put("script/" + stamp + "/02-register.sql", sql);
            String deleteSql = BmfLcdpPublish.deletionSql(plan);
            if (!deleteSql.isBlank()) {
                delete.put("script/" + stamp + "/03-delete.sql", deleteSql);
            }
        }
        return new java.util.AbstractMap.SimpleImmutableEntry<>(register, delete);
    }
}

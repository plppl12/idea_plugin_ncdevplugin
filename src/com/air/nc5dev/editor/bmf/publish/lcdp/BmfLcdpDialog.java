package com.air.nc5dev.editor.bmf.publish.lcdp;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.generation.BmfJavaOutput;

import com.air.nc5dev.editor.database.DatabaseTargetPicker;
import com.air.nc5dev.enums.NcVersionEnum;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.DiffManager;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.NotNull;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

public final class BmfLcdpDialog extends DialogWrapper {
    private final Project project;
    private final BmfLcdpPlan.Kind kind;
    private final ComboBox<BmfLcdpPlan.Layout> layout;
    private final JBTextField module = new JBTextField(24);
    private final JBTextField code = new JBTextField(24);
    private final JBTextField name = new JBTextField(24);
    private final JBTextField javaPackage = new JBTextField(24);
    private final JBTextField moduleCode = new JBTextField(24);
    private final JBTextField appCategory = new JBTextField(24);
    private final JBTextField orgType = new JBTextField(24);
    private final JBTextField menuParent = new JBTextField(24);
    private final JBTextField menuCode = new JBTextField(24);
    private final JBTextField menuName = new JBTextField(24);
    private final ComboBox<BmfLcdpPlan.FunctionType> functionType = new ComboBox<>(BmfLcdpPlan.FunctionType.values());
    private final JBCheckBox attachments = new JBCheckBox("附件管理");
    private final JBCheckBox printing = new JBCheckBox("打印与输出");
    private final JBCheckBox listDetails = new JBCheckBox("列表页显示子表明细");
    private final JBCheckBox embeddedReports = new JBCheckBox("支持嵌入式分析报表");
    private final JBCheckBox approvalFlow = new JBCheckBox("审批流详情和指派");
    private final JBCheckBox archiveStatus = new JBCheckBox("支持档案启用和停用");
    private final JBCheckBox codeRule = new JBCheckBox("编码规则（新增保存时生成编码）");
    private final JBTextField userDefCategory = new JBTextField(24);
    private final JBCheckBox openApi = new JBCheckBox("OpenAPI 单据查询和维护");
    private final ComboBox<String> archiveReference = new ComboBox<>(new String[]{"不生成", "表型", "树型", "树表型"});
    private static final BmfLcdpPlan.Layout[] ARCHIVE_TYPES = {null, BmfLcdpPlan.Layout.GRID,
            BmfLcdpPlan.Layout.TREE_CARD, BmfLcdpPlan.Layout.TREE_GRID};
    private final JBTextField billType = new JBTextField(24);
    private final JBTextField refCode = new JBTextField(24);
    private final JBTextField refName = new JBTextField(24);
    private final JBTextField refParent = new JBTextField(24);
    private final JBCheckBox front = new JBCheckBox("前端源码", true);
    private final JBCheckBox backend = new JBCheckBox("后端源码与 Action 配置", true);
    private final JBCheckBox vo = new JBCheckBox("VO");
    private final JBCheckBox metadata = new JBCheckBox("BMF");
    private final JBCheckBox ddl = new JBCheckBox("建表 SQL");
    private final JBCheckBox execute = new JBCheckBox("直接执行 SQL", true);
    private final JBCheckBox backup = new JBCheckBox("执行 SQL 前备份受影响表");
    private final ComboBox<BmfDdlDialect> dialect = new ComboBox<>(BmfDdlDialect.values());
    private final DatabaseTargetPicker dataSource;
    private final String label;
    private final String component;
    private final List<BmfLcdpPublish.History> history;
    private final String snapshot;
    private BmfLcdpPlan plan;

    private BmfLcdpDialog(Project project, BmfLcdpPlan.Kind kind, String snapshot, Path root) throws Exception {
        super(project);
        this.project = project;
        this.kind = kind;
        this.snapshot = snapshot;
        var preferences = com.intellij.ide.util.PropertiesComponent.getInstance(project);
        String backupKey = "nc.bmf.lcdp.backup." + kind.name();
        backup.setSelected(preferences.getBoolean(backupKey, false));
        execute.addActionListener(event -> backup.setEnabled(execute.isSelected()));
        backup.addActionListener(event -> preferences.setValue(backupKey, backup.isSelected(), false));
        dataSource = new DatabaseTargetPicker(project);
        BmfDdlDialect detected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
        dialect.setSelectedItem(detected == null ? BmfDdlDialect.preferred(project) : detected);
        dataSource.addActionListener(event -> {
            BmfDdlDialect selected = BmfDdlDialect.from(DatabaseTargetPicker.dialect(dataSource.source()));
            if (selected != null) {
                dialect.setSelectedItem(selected);
            }
        });
        var model = BmfCanvasDocument.read(snapshot);
        component = attr(model.root(), "id");
        history = BmfLcdpPublish.history(root, kind, component);
        var head = model.mainEntity();
        label = BmfCanvasDocument.label(model.root());
        module.setText(attr(model.root(), "ownModule"));
        name.setText(BmfCanvasDocument.label(head));
        code.setText(attr(head, "name"));
        if (module.getText().matches("[A-Za-z][A-Za-z0-9_]*") && code.getText().matches("[A-Za-z][A-Za-z0-9_]*")) {
            javaPackage.setText("nccloud.web." + module.getText().toLowerCase(Locale.ROOT) + "."
                    + code.getText().toLowerCase(Locale.ROOT));
        }
        refCode.setText("code");
        refName.setText("name");
        refParent.setText("pid");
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
        setOKButtonText("预览…");
        init();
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
        FormBuilder base = FormBuilder.createFormBuilder()
                .addLabeledComponent("模块名", module)
                .addLabeledComponent("编码", code)
                .addLabeledComponent("名称", name)
                .addLabeledComponent("Java 包名", javaPackage);
        if (kind != BmfLcdpPlan.Kind.REFERENCE) {
            base.addLabeledComponent("单据类型编码（选填）", billType);
        }
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            base.addLabeledComponent("应用注册模块编码", moduleCode)
                    .addLabeledComponent("应用分类主键", appCategory)
                    .addLabeledComponent("组织类型编码", orgType)
                    .addLabeledComponent("功能点类型", functionType)
                    .addLabeledComponent("上级菜单项编码（可选）", menuParent)
                    .addLabeledComponent("菜单项编码", menuCode)
                    .addLabeledComponent("菜单项名称", menuName);
        }
        tabs.addTab("基础配置", base.getPanel());
        FormBuilder page = FormBuilder.createFormBuilder().addLabeledComponent("类型", layout);
        if (kind == BmfLcdpPlan.Kind.REFERENCE || kind == BmfLcdpPlan.Kind.DESKTOP) {
            page.addLabeledComponent("编码属性", refCode)
                    .addLabeledComponent("名称属性", refName)
                    .addLabeledComponent("上级属性（树型）", refParent);
        }
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            page.addComponent(attachments).addComponent(printing);
        }
        tabs.addTab("页面配置", page.getPanel());
        if (kind == BmfLcdpPlan.Kind.DESKTOP) {
            tabs.addTab("参数配置", FormBuilder.createFormBuilder()
                    .addComponent(listDetails).addComponent(embeddedReports).addComponent(approvalFlow)
                    .addLabeledComponent("档案参照", archiveReference).addComponent(archiveStatus)
                    .addComponent(codeRule).addLabeledComponent("自定义项分类主键（选填）", userDefCategory)
                    .addComponent(openApi).getPanel());
        }
        tabs.addTab("输出范围", FormBuilder.createFormBuilder()
                .addComponent(front).addComponent(backend).addComponent(vo).addComponent(metadata).addComponent(ddl)
                .addLabeledComponent("数据源", dataSource)
                .addLabeledComponent("数据库方言", dialect)
                .addComponent(execute).addComponent(backup).getPanel());

        JBList<BmfLcdpPublish.History> records = new JBList<>(history);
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
        tabs.setPreferredSize(new Dimension(650, 330));
        return tabs;
    }

    private void loadPublishedApplication(JButton action, JTabbedPane tabs) {
        NCDataSourceVO selected = dataSource.source();
        if (selected == null) {
            Messages.showErrorDialog(project, "请先在输出范围选择项目数据源", "读取已发布应用");
            return;
        }
        String input = Messages.showInputDialog(project, "输入当前 BMF 下已发布的应用编码", "从已发布应用新增", null);
        if (input == null || input.isBlank()) {
            return;
        }
        String sourceCode = input.trim();
        action.setEnabled(false);
        new Task.Backgroundable(project, "读取已发布应用", false) {
            private BmfLcdpPublish.PublishedApplication application;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try (var connection = BmfLcdpPublish.connect(selected)) {
                    application = BmfLcdpPublish.publishedApplication(connection, component, sourceCode);
                } catch (java.sql.SQLException error) {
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
                orgType.setText(application.orgType);
                functionType.setSelectedItem(application.functionType);
                menuParent.setText(application.menuParent);
                menuCode.setText("");
                menuName.setText("");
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

    private JComponent officialHistoryPanel() {
        JBList<BmfLcdpPublish.OfficialHistory> records = new JBList<>();
        JBLabel status = new JBLabel("查询当前组件在所选数据源中的记录");
        JButton refresh = new JButton("查询");
        JButton details = new JButton("查看配置");
        details.setEnabled(false);
        records.addListSelectionListener(event -> details.setEnabled(records.getSelectedValue() != null));
        details.addActionListener(event -> {
            var selected = records.getSelectedValue();
            var source = (NCDataSourceVO) records.getClientProperty("historyDataSource");
            if (source != null && selected != null) {
                showOfficialHistoryConfig(source, selected);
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
            controls.add(details);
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
                    throw new IllegalStateException(error.getMessage(), error);
                }
            }

            @Override
            public void onSuccess() {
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

            @Override
            public void onThrowable(@NotNull Throwable error) {
                Messages.showErrorDialog(project, error.getMessage(), "读取 PC 发布配置失败");
            }
        }.queue();
    }

    private void restore(BmfLcdpPlan.Settings settings) {
        layout.setSelectedItem(settings.layout());
        module.setText(settings.module());
        code.setText(settings.code());
        name.setText(settings.name());
        javaPackage.setText(settings.javaPackage());
        refCode.setText(settings.codeField());
        refName.setText(settings.nameField());
        refParent.setText(settings.parentField());
        moduleCode.setText(settings.moduleCode());
        appCategory.setText(settings.appCategory());
        orgType.setText(settings.orgType());
        menuParent.setText(settings.menuParent());
        functionType.setSelectedItem(settings.pc.functionType);
        menuCode.setText(settings.pc.menuCode);
        menuName.setText(settings.pc.menuName);
        attachments.setSelected(settings.pc.attachments);
        printing.setSelected(settings.pc.printing);
        listDetails.setSelected(settings.pc.listDetails);
        embeddedReports.setSelected(settings.pc.embeddedReports);
        approvalFlow.setSelected(settings.pc.approvalFlow);
        archiveReference.setSelectedIndex(java.util.Arrays.asList(ARCHIVE_TYPES).indexOf(settings.pc.archiveReference));
        archiveStatus.setSelected(settings.pc.archiveStatus);
        codeRule.setSelected(settings.pc.codeRule);
        userDefCategory.setText(settings.pc.userDefCategory);
        openApi.setSelected(settings.pc.openApi);
        billType.setText(settings.billType());
        front.setSelected(settings.front());
        backend.setSelected(settings.java());
        vo.setSelected(settings.vo());
        metadata.setSelected(settings.metadata());
        ddl.setSelected(settings.ddl());
    }

    @Override
    protected void doOKAction() {
        try {
            var settings = new BmfLcdpPlan.Settings(kind, (BmfLcdpPlan.Layout) layout.getSelectedItem(),
                    module.getText().trim(), code.getText().trim(), name.getText().trim(), javaPackage.getText().trim(),
                    refCode.getText().trim(), refName.getText().trim(), refParent.getText().trim(), front.isSelected(),
                    backend.isSelected(), vo.isSelected(), metadata.isSelected(), ddl.isSelected(),
                    moduleCode.getText().trim(), appCategory.getText().trim(), orgType.getText().trim(),
                    menuParent.getText().trim(), billType.getText().trim(),
                    new BmfLcdpPlan.PcOptions((BmfLcdpPlan.FunctionType) functionType.getSelectedItem(),
                            menuCode.getText().trim(), menuName.getText().trim(),
                            attachments.isSelected(), printing.isSelected(), listDetails.isSelected(),
                            embeddedReports.isSelected(), approvalFlow.isSelected(), ARCHIVE_TYPES[archiveReference.getSelectedIndex()],
                            archiveStatus.isSelected(), codeRule.isSelected(), userDefCategory.getText().trim(),
                            openApi.isSelected()));
            plan = BmfLcdpPlan.prepare(snapshot, settings, (BmfDdlDialect) dialect.getSelectedItem(),
                    BmfLcdpRuntime.usesLegacyActions(ProjectNCConfigUtil.getNCHomePath(project)));
            super.doOKAction();
        } catch (Exception error) {
            setErrorText(error.getMessage());
        }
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
            BmfLcdpDialog form = new BmfLcdpDialog(project, kind, snapshot, root);
            if (!form.showAndGet()) {
                return;
            }
            BmfLcdpPlan plan = form.plan;
            boolean hasSql = plan.ddl != null || !BmfLcdpPublish.registrationSql(plan).isBlank();
            boolean execute = hasSql && form.execute.isSelected();
            NCDataSourceVO source = execute ? form.dataSource.source() : null;
            if (execute && source == null) {
                throw new IllegalArgumentException("请配置项目数据源，或取消「直接执行 SQL」");
            }
            if (source != null) {
                BmfDdlDialect actual = BmfDdlDialect.detect(source.getDatabaseUrl());
                if (actual != null && actual != plan.dialect) {
                    throw new IllegalArgumentException("当前数据源使用 " + actual.label() + "，请调整生成方言");
                }
            }
            boolean backup = execute && form.backup.isSelected();
            Preview preview = new Preview(project, root, frontend, plan, execute, source, backup);
            if (!preview.showAndGet()) {
                return;
            }
            if (!file.isValid() || !snapshot.equals(current.get())) {
                throw new IllegalArgumentException("BMF 已修改，请重新生成预览");
            }
            boolean overwrite = preview.overwrite.isSelected();
            boolean clear = execute && preview.clearRegistration.isSelected();
            new Task.Backgroundable(project, kind + " · 发布", true) {
                private Path result;

                @Override
                public void run(@NotNull ProgressIndicator indicator) {
                    try {
                        result = BmfLcdpPublish.publish(root, frontend, plan, source, overwrite, backup, clear, indicator);
                    } catch (Exception error) {
                        throw new IllegalStateException(error.getMessage(), error);
                    }
                }

                @Override
                public void onSuccess() {
                    VirtualFileManager.getInstance().asyncRefresh(null);
                    Messages.showInfoMessage(project, result.toString(), kind + " · 生成完成");
                }

                @Override
                public void onThrowable(@NotNull Throwable error) {
                    Messages.showErrorDialog(project, error.getMessage(), kind + " · 发布失败");
                }
            }.queue();
        } catch (Exception error) {
            Messages.showErrorDialog(project, error.getMessage(), kind.toString());
        }
    }

    private static final class Preview extends DialogWrapper {
        private final JBCheckBox clearRegistration = new JBCheckBox("先删除本次生成器管理的同主键注册记录");
        private final JBCheckBox overwrite = new JBCheckBox("覆盖已有生成文件");
        private final Project project;
        private final Path root;
        private final Path frontend;
        private final Map<String, String> files;
        private final String target;

        Preview(Project project, Path root, Path frontend, BmfLcdpPlan plan, boolean execute, NCDataSourceVO source, boolean backup) {
            super(project);
            this.project = project;
            this.root = root;
            this.frontend = frontend;
            target = execute ? DatabaseTargetPicker.label(source) + (backup ? " · 执行 SQL 前备份受影响表" : "") : "仅输出文件";
            files = new LinkedHashMap<>(plan.files);
            plan.extensions.forEach((path, content) -> {
                if (Files.isRegularFile(resolve(path))) {
                    try {
                        files.put(path + "（保留已有扩展）",
                                Files.readString(resolve(path), StandardCharsets.UTF_8));
                    } catch (java.io.IOException error) {
                        files.put(path + "（保留已有扩展）", error.getMessage());
                    }
                } else {
                    files.put(path, content);
                }
            });
            if (plan.ddl != null) {
                files.put("script/<时间戳>/01-schema.sql", plan.ddl.script());
            }
            String register = BmfLcdpPublish.registrationSql(plan);
            if (!register.isBlank()) {
                files.put("script/<时间戳>/02-register.sql", register);
                files.put("script/<时间戳>/03-delete.sql", BmfLcdpPublish.deletionSql(plan));
            }
            setTitle(plan.settings.kind() + " · 发布预览");
            setOKButtonText(execute ? "发布并执行 SQL" : "生成文件");
            clearRegistration.setEnabled(execute && !register.isBlank());
            init();
        }

        @Override
        protected JComponent createCenterPanel() {
            JBList<String> paths = new JBList<>(List.copyOf(files.keySet()));
            paths.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
            JBTextArea content = new JBTextArea();
            content.setEditable(false);
            JButton diff = new JButton("比较已有文件");
            diff.setEnabled(false);
            paths.addListSelectionListener(event -> {
                String selected = paths.getSelectedValue();
                content.setText(files.getOrDefault(selected, ""));
                content.setCaretPosition(0);
                diff.setEnabled(selected != null && !selected.contains("/<时间戳>/")
                        && Files.isRegularFile(resolve(selected)));
            });
            diff.addActionListener(event -> {
                String selected = paths.getSelectedValue();
                try {
                    DiffContentFactory factory = DiffContentFactory.getInstance();
                    DiffManager.getInstance().showDiff(project, new SimpleDiffRequest(selected,
                            factory.create(Files.readString(resolve(selected), StandardCharsets.UTF_8)),
                            factory.create(files.get(selected)), "现有文件", "生成预览"));
                } catch (Exception error) {
                    Messages.showErrorDialog(project, error.getMessage(), "读取现有文件失败");
                }
            });
            if (!files.isEmpty()) {
                paths.setSelectedIndex(0);
            }
            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JBScrollPane(paths), new JBScrollPane(content));
            split.setResizeWeight(0.35);
            JPanel panel = new JPanel(new BorderLayout(6, 6));
            panel.add(FormBuilder.createFormBuilder().addComponent(new JBLabel("目标 · " + target))
                    .addComponent(new JBLabel("输出模块 · " + root))
                    .addComponent(new JBLabel("前端项目 · " + frontend)).getPanel(), BorderLayout.NORTH);
            panel.add(split, BorderLayout.CENTER);
            JPanel controls = new JPanel(new BorderLayout());
            JPanel options = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING));
            options.add(overwrite);
            options.add(clearRegistration);
            controls.add(options, BorderLayout.WEST);
            controls.add(diff, BorderLayout.EAST);
            panel.add(controls, BorderLayout.SOUTH);
            panel.setPreferredSize(new Dimension(850, 480));
            return panel;
        }

        private Path resolve(String name) {
            return BmfLcdpPublish.outputRoot(root, frontend, name).resolve(name);
        }
    }
}

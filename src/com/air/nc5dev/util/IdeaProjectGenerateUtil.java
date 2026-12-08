package com.air.nc5dev.util;

import com.air.nc5dev.util.template.CodeTemplates;
import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.enums.NcVersionEnum;
import com.air.nc5dev.util.exportpatcher.searchs.AbstractContentSearchImpl;
import com.air.nc5dev.util.exportpatcher.searchs.ModuleJavaClientFileContentSearchImpl;
import com.air.nc5dev.vo.FileContentVO;
import com.air.nc5dev.util.exportpatcher.output.SimpleCopyOutPutFileImpl;
import com.air.nc5dev.util.exportpatcher.beforafter.AbstarctBeforRule;
import com.air.nc5dev.util.exportpatcher.beforafter.EmptyBeforRule;
import com.air.nc5dev.util.exportpatcher.searchs.ModuleJavaFileContentSearchImpl;
import com.air.nc5dev.util.idea.ApplicationLibraryUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.util.idea.RunConfigurationUtil;
import com.air.nc5dev.vo.ExportConfigVO;
import com.air.nc5dev.vo.ExportContentVO;
import com.air.nc5dev.vo.ModuleWarpVO;
import com.intellij.compiler.options.CompileStepBeforeRun;
import com.intellij.execution.ShortenCommandLine;
import com.intellij.execution.application.ApplicationConfiguration;
import com.intellij.execution.application.ApplicationConfigurationType;
import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.execution.impl.RunManagerImpl;
import com.intellij.ide.SaveAndSyncHandler;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.module.ModifiableModuleModel;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.CompilerModuleExtension;
import com.intellij.openapi.roots.ContentEntry;
import com.intellij.openapi.roots.ModifiableRootModel;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ModuleRootModificationUtil;
import com.intellij.openapi.roots.SourceFolder;
import com.intellij.openapi.roots.impl.ModifiableModelCommitter;
import com.intellij.openapi.roots.impl.libraries.LibraryEx;
import com.intellij.openapi.roots.ui.configuration.ModuleEditor;
import com.intellij.openapi.roots.ui.configuration.ModulesConfigurator;
import com.intellij.openapi.roots.ui.configuration.ProjectStructureConfigurable;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.jps.model.java.JavaResourceRootType;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/***
 *    生成新项目里 NC必须的东西  等    <br>
 *     1.NC库依赖      <br>
 *     2.NC 3个源文件夹 和 1个xml     <br>
 *     3.NC 2个运行选项 服务端+客户端
 *     4. 复制项目 ump文件到 NC HOME的工具方法 <br>
 * @author air Email: 209308343@qq.com
 * @date 2019/12/25 0025 9:02
 */
public class IdeaProjectGenerateUtil {
    /**
     * 生成NC默认 几个个文件夹 src和META-INF 到项目
     *
     * @param project
     */
    public static void generateSrcDir(@Nullable Project project) {
        Project project1 = project == null ? ProjectUtil.getDefaultProject() : project;

        if (!ProjectNCConfigUtil.hasSetNCHOME()) {
            return;
        }

        Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project1);
        for (Module module : modules) {
            // 只建目录和配置文件；部署放到循环外统一做一次，
            // 否则 n 个模块会把所有模块重复部署 n 遍（老代码就是这么写的，项目打开时会明显卡）
            generateSrcDirStructure(module);
            generatePatherConfigFile(module);
        }

        copyProjectMetaInfFiles2NCHomeModules(project1);
    }

    /**
     * 生成NC默认 几个个文件夹 src和META-INF 等文件夹 到项目
     *
     * @param module
     */
    public static void generateSrcDir4Modules(Module module) {
        ProjectUtil.setProject(module.getProject());
        if (ProjectNCConfigUtil.getNCHome() == null) {
            return;
        }

        generateSrcDir(module);
        generatePatherConfigFile(module);
    }

    private static File createDirIfNotExists(File root, String... names) {
        String p = "";
        for (String name : names) {
            p += File.separatorChar + name;
        }
        File f = new File(root, p);
        if (!f.exists()) {
            f.mkdirs();
        }
        return f;
    }

    /**
     * 生成NC默认 几个个文件夹 src和META-INF 到指定模块       <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/1/18 0018 12:25
     * @Param [module]
     */
    public static void generateSrcDir(@NotNull Module module) {
        generateSrcDirStructure(module);
        copyProjectMetaInfFiles2NCHomeModules();
    }

    /**
     * 只生成 模块的标准目录结构和 module.xml，<b>不</b>部署到 NC HOME。 <br>
     * 拆出来是为了进度框里可以自己控制「建目录」和「部署到 HOME」两个阶段的顺序，避免重复部署。
     *
     * @param module 模块
     */
    public static void generateSrcDirStructure(@NotNull Module module) {
        if (!ProjectNCConfigUtil.hasSetNCHOME(module.getProject())) {
            return;
        }

        File homeDir = new File(module.getModuleFilePath()).getParentFile();
        File src = new File(homeDir, "src");
        createDirIfNotExists(src, "public");
        createDirIfNotExists(src, "private");
        createDirIfNotExists(src, "client");
        createDirIfNotExists(src, "test");
        createDirIfNotExists(homeDir, "META-INF");
        createDirIfNotExists(homeDir, "METADATA");
        createDirIfNotExists(homeDir, "resources");
        createDirIfNotExists(homeDir, "designmodel", "ace");
        createDirIfNotExists(homeDir, "designmodel", "coderule");
        createDirIfNotExists(homeDir, "designmodel", "funcmodel");
        createDirIfNotExists(homeDir, "designmodel", "systemplatebase");
        createDirIfNotExists(homeDir, "designmodel", "templet");
        createDirIfNotExists(homeDir, "config", "billcodepredata");
        createDirIfNotExists(homeDir, "config", "doc-lucene-config");
        createDirIfNotExists(homeDir, "config", "pfxx");
        createDirIfNotExists(homeDir, "config", "tabconfig");
        createDirIfNotExists(homeDir, "script", "dbcreate");
        createDirIfNotExists(homeDir, "script", "dbml", "simpchn");
        createDirIfNotExists(homeDir, "script", "conf", "pdm");
        File initdata = createDirIfNotExists(homeDir, "script", "conf", "initdata");

        File umpFile = new File(new File(homeDir, "META-INF"), "module.xml");
        if (!umpFile.exists()) {
            try {
                PrintWriter out = new PrintWriter(new FileOutputStream(umpFile));
                out.print(
                        CodeTemplates.render("idea/project/module.xml", java.util.Map.of(
                                "moduleName", CodeTemplates.xml(module.getName())))
                );
                out.flush();
                out.close();
            } catch (FileNotFoundException e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * 生成 插件补丁 标准导出配置文件 到 到指定模块       <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/1/18 0018 12:25
     * @Param [module]
     */
    public static void generatePatherConfigFile(@NotNull Module module) {
        if (!ProjectNCConfigUtil.hasSetNCHOME(module.getProject())) {
            return;
        }

        File homeDir = new File(module.getModuleFilePath()).getParentFile();
        File outFile = new File(homeDir, "patcherconfig.properties");
        if (!outFile.exists()) {
            try {
                PrintWriter out = new PrintWriter(outFile, "UTF-8");
                out.print(CodeTemplates.render("patcher/config/patcherconfig.properties", java.util.Map.of(
                        "moduleName", module.getName(), "modulePath", homeDir.getPath())));
                out.flush();
                out.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public static Module getRunMenuNCServiceModel(Project project) {
        if (!checkNCHomeSetPass()) {
            return null;
        }

        RunManagerImpl runManager = RunConfigurationUtil.getRunManagerImpl(ProjectUtil.getDefaultProject());
        List<RunConfiguration> configurationsList = runManager.getConfigurationsList(ApplicationConfigurationType
                .getInstance());

        if (CollUtil.isEmpty(configurationsList)) {
            return null;
        }

        for (RunConfiguration cf : configurationsList) {
            ApplicationConfiguration c = (ApplicationConfiguration) cf;
            if ("ufmiddle.start.tomcat.StartDirectServer".equals(c.getMainClassName())) {
                return c.getConfigurationModule().getModule();
            }
        }

        return null;
    }

    /**
     * 重新配置模块结构（带进度条，不卡界面）。 <br>
     * 每个模块做三件事：生成标准目录和配置文件 → 部署到 NC HOME → 配置依赖库和源码文件夹。 <br>
     * 前两件是磁盘操作放后台线程，最后一件必须在 EDT 上做。
     *
     * @param theProject 项目
     * @param onlyModule 只配置这个模块；传 null 表示配置项目里的所有模块
     */
    public static void reConfigModuleStructures(@Nullable Project theProject, @Nullable Module onlyModule) {
        Project project = null == theProject ? ProjectUtil.getDefaultProject() : theProject;

        if (project == null || project.isDisposed()) {
            return;
        }

        if (!checkNCHomeSetPass()) {
            return;
        }

        final List<Module> targets = new ArrayList<>();
        if (onlyModule != null) {
            targets.add(onlyModule);
        } else {
            for (Module module : getProjectModules(project)) {
                targets.add(module);
            }
        }

        if (targets.isEmpty()) {
            LogUtil.infoAndHide("项目里没有找到模块，无法重新配置。");
            return;
        }

        final String title = onlyModule == null ? "重新配置整个项目NC结构"
                : "重新配置模块结构（只针对：" + onlyModule.getName() + "）";

        ProgressManager.getInstance().run(new Task.Modal(project, title, true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(false);
                indicator.setFraction(0D);

                reConfigModuleStructuresInBackground(project, targets, indicator);
            }

            @Override
            public void onSuccess() {
                LogUtil.infoAndHide(title + " 完成。");
            }

            @Override
            public void onCancel() {
                LogUtil.infoAndHide(title + " 已取消。");
            }
        });
    }

    /**
     * 重新配置模块结构的真正实现
     *
     * @param project   项目
     * @param targets   要配置的模块
     * @param indicator 进度条
     */
    private static void reConfigModuleStructuresInBackground(@NotNull Project project, @NotNull List<Module> targets,
                                                            @NotNull ProgressIndicator indicator) {
        try {
            final int totalWork = Math.max(1, targets.size() * 3);
            int step = 0;

            indicator.setText("准备模块信息...");
            indicator.setFraction(0D);

            // 导出上下文只构建一次，避免每个模块都重新扫一遍项目
            ExportContentVO contentVO = new ExportContentVO();
            contentVO.setProject(project);
            AbstractContentSearchImpl.initModules(contentVO);
            contentVO.initSelectModules();

            // 1. 目录结构 + module.xml / patcherconfig.properties
            for (Module module : targets) {
                checkCanceled(indicator);
                indicator.setText("生成模块目录：" + module.getName());
                indicator.setFraction((double) step / totalWork);
                ++step;

                generateSrcDirStructure(module);
                generatePatherConfigFile(module);
            }

            // 2. 部署 META-INF / NCC 客户端配置到 NC HOME
            for (Module module : targets) {
                checkCanceled(indicator);
                indicator.setText("部署模块配置到 NC HOME：" + module.getName());
                indicator.setFraction((double) step / totalWork);
                ++step;

                copyProjectMetaInfFiles2NCHomeModules(contentVO, module);
            }

            // 3. 依赖库 + 源码文件夹（必须回 EDT）
            for (Module module : targets) {
                checkCanceled(indicator);
                indicator.setText("配置模块依赖和源码结构：" + module.getName());
                indicator.setFraction((double) step / totalWork);
                ++step;

                ApplicationManager.getApplication().invokeAndWait(() -> {
                    ApplicationLibraryUtil.addLibs2Module(module);
                    // 设置模块 源文件结构 ModulesStructureConfigurable
                    setModuleStructureConfigurable(module);
                }, ModalityState.any());
            }

            indicator.setText("重新配置模块结构 完成");
            indicator.setFraction(1D);
        } catch (ProcessCanceledException pce) {
            throw pce;
        } catch (Exception e) {
            e.printStackTrace();
            LogUtil.error("重新配置模块结构失败:" + e.getMessage(), e);
        }
    }

    /**
     * 生成默认 NC 运行配置（带进度条，界面不卡死） <br>
     * 1. 给每个模块生成标准目录结构 + module.xml + patcherconfig.properties <br>
     * 2. 把每个模块的 META-INF、NCC 客户端配置部署到 NC HOME <br>
     * 3. 回 EDT 创建/更新 服务端 + 客户端 两个运行配置 <br>
     *
     * @param theProject 项目，null 时取默认项目
     */
    public static void generateRunMenuWithProgress(@Nullable Project theProject) {
        Project project = null == theProject ? ProjectUtil.getDefaultProject() : theProject;

        if (project == null || project.isDisposed()) {
            return;
        }

        if (!checkNCHomeSetPass()) {
            return;
        }

        final Project targetProject = project;

        // 建目录、写 xml、复制文件到 NC HOME 都是磁盘操作，放后台线程做，EDT 只负责最后创建运行配置
        ProgressManager.getInstance().run(new Task.Modal(project, "生成默认 NC 运行配置", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(false);
                indicator.setFraction(0D);

                generateRunConfigInBackground(targetProject, indicator);
            }

            @Override
            public void onSuccess() {
                LogUtil.info("生成运行配置 操作成功完成");
            }

            @Override
            public void onCancel() {
                LogUtil.infoAndHide("生成运行配置 已取消。");
            }
        });
    }

    /**
     * 生成默认 NC 运行配置的真正实现
     *
     * @param project   项目
     * @param indicator 进度条
     */
    private static void generateRunConfigInBackground(@NotNull Project project, @NotNull ProgressIndicator indicator) {
        try {
            Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project);
            final int totalWork = Math.max(1, modules.length * 2 + 1);

            indicator.setText("准备模块信息...");
            indicator.setFraction(0D);

            // 导出上下文只构建一次。原来每个模块都会重新构建一次并重新部署所有模块，模块多时会成倍放大耗时
            ExportContentVO contentVO = new ExportContentVO();
            contentVO.setProject(project);
            AbstractContentSearchImpl.initModules(contentVO);
            contentVO.initSelectModules();

            int step = 0;

            // 1. 目录结构 + 配置文件
            for (Module module : modules) {
                checkCanceled(indicator);
                indicator.setText("生成模块目录：" + module.getName());
                indicator.setFraction((double) step / totalWork);
                ++step;

                generateSrcDirStructure(module);
                generatePatherConfigFile(module);
            }

            // 2. 部署到 NC HOME
            for (Module module : modules) {
                checkCanceled(indicator);
                indicator.setText("部署模块配置到 NC HOME：" + module.getName());
                indicator.setFraction((double) step / totalWork);
                ++step;

                copyProjectMetaInfFiles2NCHomeModules(contentVO, module);
            }

            // 3. 运行配置必须在 EDT 上创建
            checkCanceled(indicator);
            indicator.setText("生成运行配置...");
            indicator.setFraction((double) step / totalWork);

            ApplicationManager.getApplication().invokeAndWait(() -> generateRunMenu(project), ModalityState.any());

            indicator.setText("生成默认 NC 运行配置 完成");
            indicator.setFraction(1D);
        } catch (ProcessCanceledException pce) {
            throw pce;
        } catch (Exception e) {
            e.printStackTrace();
            LogUtil.error("生成运行配置失败:" + e.getMessage(), e);
        }
    }

    /**
     * 生成 项目的 NC2个运行配置
     *
     * @param project
     */
    public static void generateRunMenu(@NotNull Project project) {
        if (!checkNCHomeSetPass()) {
            return;
        }

        File ncHome = ProjectNCConfigUtil.getNCHome();

        RunManagerImpl runManager = RunConfigurationUtil.getRunManagerImpl(ProjectUtil.getDefaultProject());
        List<RunConfiguration> configurationsList = runManager.getConfigurationsList(ApplicationConfigurationType
                .getInstance());

        final byte[] hasNc = new byte[2];
        final String serverClass = "ufmiddle.start.tomcat.StartDirectServer";
        final String clientClass = "nc.starter.test.JStarter";

        if (null != configurationsList && !configurationsList.isEmpty()) {
            //已经有配置了，检查是否有了NC的，有的要更新，没有的要新增
            configurationsList.stream().forEach(rc -> {
                ApplicationConfiguration conf = (ApplicationConfiguration) rc;
                if (serverClass.equals(((ApplicationConfiguration) rc).MAIN_CLASS_NAME)) {
                    hasNc[0] = 1;
                    //更新配置
                    Map<String, String> envs = conf.getEnvs();
                    //FIELD_NC_HOME
                    //FIELD_EX_MODULES
                    envs.put("FIELD_NC_HOME", ProjectNCConfigUtil.getNCHomePath());
                    envs.put("FIELD_CLINET_PORT", ProjectNCConfigUtil.getNCClientPort());
                    conf.setEnvs(envs);
                    conf.setWorkingDirectory(ncHome.getPath());

                    if (conf.getBeforeRunTasks() != null) {
                        conf.setBeforeRunTasks(new ArrayList<>(conf.getBeforeRunTasks()));
                    } else {
                        conf.setBeforeRunTasks(new ArrayList<>());
                    }
                    conf.getBeforeRunTasks().add(new CompileStepBeforeRun.MakeBeforeRunTask());
                } else if (clientClass.equals(((ApplicationConfiguration) rc).MAIN_CLASS_NAME)) {
                    hasNc[1] = 1;
                    //更新配置
                    Map<String, String> envs = conf.getEnvs();
                    //FIELD_CLINET_IP
                    //FIELD_CLINET_PORT
                    //FIELD_NC_HOME
                    envs.put("FIELD_CLINET_IP", ProjectNCConfigUtil.getNCClientIP());
                    envs.put("FIELD_CLINET_PORT", ProjectNCConfigUtil.getNCClientPort());
                    envs.put("FIELD_NC_HOME", ProjectNCConfigUtil.getNCHomePath());
                    conf.setEnvs(envs);
                    conf.setWorkingDirectory(ncHome.getPath());

                    if (conf.getBeforeRunTasks() != null) {
                        conf.setBeforeRunTasks(new ArrayList<>(conf.getBeforeRunTasks()));
                    } else {
                        conf.setBeforeRunTasks(new ArrayList<>());
                    }
                    conf.getBeforeRunTasks().add(new CompileStepBeforeRun.MakeBeforeRunTask());
                }
            });
        }

        if (0 == hasNc[0]) {
            //新增服务端
            ApplicationConfiguration conf = new ApplicationConfiguration(
                    ProjectNCConfigUtil.getNCVersion() + "服务端"
                    , project,
                    ApplicationConfigurationType.getInstance());
            conf.setMainClassName(serverClass);

            HashMap<String, String> envs = new HashMap<>();
            envs.put("FIELD_NC_HOME", ProjectNCConfigUtil.getNCHomePath());
            envs.put("FIELD_CLINET_PORT", ProjectNCConfigUtil.getNCClientPort());
            conf.setEnvs(envs);

            String jvmpar = " -Dnc.http.port=$FIELD_CLINET_PORT$ "
                    + " -Dcom.sun.management.jmxremote "
                    //  + " -Dcom.sun.management.jmxremote.port=" + RandomUtil.randomInt(25000, 55000)
                    + " -Dcom.sun.management.jmxremote.ssl=false "
                    + " -Dcom.sun.management.jmxremote.authenticate=false "
                    + " -Dnc.exclude.modules=" //${FIELD_EX_MODULES}
                    + " -Dnc.runMode=develop "
                    + " -Dnc.server.location=$FIELD_NC_HOME$ "
                    + " -Dorg.owasp.esapi.resources=$FIELD_NC_HOME$/ierp/bin/esapi "
                    + " -DEJBConfigDir=$FIELD_NC_HOME$/ejbXMLs"
                    + " -DExtServiceConfigDir=$FIELD_NC_HOME$/ejbXMLs"
                    + " -XX:+HeapDumpOnOutOfMemoryError "
                    + " -Duap.hotwebs=" + ProjectNCConfigUtil.getNcHotWebsList()
                    + " -Djava.awt.headless=true "
                    + " -Dlog4j.ignoreTCL=true "
                    + " -Duser.timezone=GMT+8 ";

            if (NcVersionEnum.isNCCOrBIP(ProjectNCConfigUtil.getNCVersion())) {
                jvmpar += " -Dfile.encoding=UTF-8 \n";
            } else {
                jvmpar += " -Xmx1024m -XX:MaxPermSize=256m "
                        + " -Dfile.encoding=GBK ";
            }

            // + " -Xdebug -Xrunjdwp:transport=dt_socket,address=" + RandomUtil.randomInt(25000,
            // 55000) + ",server=y,suspend=n "
                          /*  + " -Dnc.server.name= "
                            + " -Dnc.server.startCount=0 "
                            + " -Dnc.bs.logging.format=text "
                            + " -Drun.side=server "
                            + " -Dnc.run.side=server "*/
            jvmpar += " -Dnc.fi.autogenfile=N "
                    + " -Duap.disable.codescan=false "
                    + " -Dlocal.exclude.modules= ";

            if (NcVersionEnum.BIP.equals(ProjectNCConfigUtil.getNCVersion())) {
                jvmpar += "\n\n\n--add-opens java.base/java.lang=ALL-UNNAMED\n" +
                        "--add-opens java.base/java.lang.reflect=ALL-UNNAMED  ";
            }

            conf.setVMParameters(jvmpar);
            conf.setWorkingDirectory(ncHome.getPath());
            conf.setModule(IdeaProjectGenerateUtil.getProjectModules(project)[0]);
            conf.setShowConsoleOnStdErr(true);
            conf.setShortenCommandLine(ShortenCommandLine.MANIFEST);

            if (conf.getBeforeRunTasks() != null) {
                conf.setBeforeRunTasks(new ArrayList<>(conf.getBeforeRunTasks()));
            } else {
                conf.setBeforeRunTasks(new ArrayList<>());
            }
            conf.getBeforeRunTasks().add(new CompileStepBeforeRun.MakeBeforeRunTask());

            RunConfigurationUtil.addRunJavaApplicationMenu(ProjectUtil.getDefaultProject(), conf, true, true);
        }

        if (0 == hasNc[1]) {
            //新增客户端
            ApplicationConfiguration conf = new ApplicationConfiguration(
                    ProjectNCConfigUtil.getNCVersion() + "客户端", project,
                    ApplicationConfigurationType.getInstance());
            conf.setMainClassName(clientClass);
            HashMap<String, String> envs = new HashMap<>();
            envs.put("FIELD_CLINET_IP", ProjectNCConfigUtil.getNCClientIP());
            envs.put("FIELD_CLINET_PORT", ProjectNCConfigUtil.getNCClientPort());
            envs.put("FIELD_NC_HOME", ProjectNCConfigUtil.getNCHomePath());
            conf.setEnvs(envs);

            conf.setVMParameters(
                    " -Dcom.sun.management.jmxremote "
                            //    + "-Dcom.sun.management.jmxremote.port=" + RandomUtil.randomInt(25000, 55000)
                            + " -Dcom.sun.management.jmxremote.ssl=false "
                            + "-Dcom.sun.management.jmxremote.authenticate=false "
                            + "-Dnc.runMode=develop"
                            + " -Dnc.jstart.server=$FIELD_CLINET_IP$"
                            + " -Dnc.jstart.port=$FIELD_CLINET_PORT$"
                            + " -Dnc.fi.autogenfile=N "
            );
            conf.setModule(IdeaProjectGenerateUtil.getProjectModules(project)[0]);
            conf.setWorkingDirectory(ncHome.getPath());
            conf.setShowConsoleOnStdErr(true);
            conf.setShortenCommandLine(ShortenCommandLine.MANIFEST);

            if (conf.getBeforeRunTasks() != null) {
                conf.setBeforeRunTasks(new ArrayList<>(conf.getBeforeRunTasks()));
            } else {
                conf.setBeforeRunTasks(new ArrayList<>());
            }
            conf.getBeforeRunTasks().add(new CompileStepBeforeRun.MakeBeforeRunTask());

            RunConfigurationUtil.addRunJavaApplicationMenu(ProjectUtil.getDefaultProject(), conf, false, true);
        }
    }

    public static boolean checkNCHomeSetPass() {
        if (StringUtil.isEmpty(ProjectNCConfigUtil.getNCHomePath())) {
            Messages.showInfoMessage("未配置NC HOME，请在 Tools 菜单下 配置NC HOME 菜单进行配置！", "警告");
            return false;
        }

        return true;
    }

    public static void updateApplicationNCLibrarys(@Nullable Project theProject) {
        Project project = null == theProject ? ProjectUtil.getDefaultProject() : theProject;

        if (project == null || project.isDisposed()) {
            return;
        }

        if (!checkNCHomeSetPass()) {
            return;
        }

        File ncHome = new File(ProjectNCConfigUtil.getNCHomePath(project));

        if (!ncHome.exists() || !ncHome.isDirectory()) {
            Messages.showInfoMessage("NC HOME不正确，请在 Tools 菜单下 配置NC HOME 菜单进行配置！", "警告");
            return;
        }

        final Project targetProject = project;
        final File targetNcHome = ncHome;

        // NCHOME 下面动辄几万个 jar，扫描 + 建库都很耗时。
        // 原来整段逻辑都跑在 EDT 的单个 write action 里，所以没有进度、界面还会卡死。
        // 现在：扫描和建库都放后台线程，带进度条、可取消；只有真正改项目模型时才回 EDT 执行写操作。
        ProgressManager.getInstance().run(new Task.Modal(project, "更新 NC 库依赖", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(false);
                indicator.setFraction(0D);

                updateApplicationNCLibrarysInBackground(targetProject, targetNcHome, indicator);
            }

            @Override
            public void onSuccess() {
                LogUtil.infoAndHide("更新 NC 库依赖 完成。");
            }

            @Override
            public void onCancel() {
                LogUtil.infoAndHide("更新 NC 库依赖 已取消。");
            }
        });
    }

    /**
     * 扫描一种依赖库需要的文件
     */
    private interface JarScan {
        ArrayList<File> scan(File ncHome);
    }

    /**
     * 一个依赖库的扫描定义
     */
    private static final class NcLibraryScan {
        /**
         * 依赖库名称
         */
        private final String libraryName;
        /**
         * 扫不到任何文件时是否跳过创建这个库
         */
        private final boolean skipWhenEmpty;
        /**
         * 怎么扫
         */
        private final JarScan jarScan;
        /**
         * 扫描结果
         */
        private ArrayList<File> files;

        private NcLibraryScan(String libraryName, boolean skipWhenEmpty, JarScan jarScan) {
            this.libraryName = libraryName;
            this.skipWhenEmpty = skipWhenEmpty;
            this.jarScan = jarScan;
        }
    }

    /**
     * 更新 NC 库依赖的真正实现，耗时操作全部在这个后台线程里做 <br>
     * 1. 扫描 NCHOME 得到每种库需要引用的文件（最耗时） <br>
     * 2. 回 EDT 创建/更新 Library <br>
     * 3. 回 EDT 写模块依赖 <br>
     *
     * @param project   项目
     * @param ncHome    NC HOME
     * @param indicator 进度条
     */
    private static void updateApplicationNCLibrarysInBackground(@NotNull Project project, @NotNull File ncHome,
                                                               @NotNull ProgressIndicator indicator) {
        try {
            ArrayList<LibraryEx> libraries = new ArrayList<>();
            // 是否为行业版
            boolean hyVersion = true; // ProjectNCConfigUtil.isHyVersion(project);
            boolean u8Cloud = NcVersionEnum.U8Cloud.equals(ProjectNCConfigUtil.getNCVersion());

            // 1. 先把需要扫描的库全部列出来，方便算总进度
            ArrayList<NcLibraryScan> scans = new ArrayList<>();
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Ant_Library
                    , false, IoUtil::serachAllNcAntJars));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Product_Common_Library
                    , false, IoUtil::serachProduct_Common_LibraryJars));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Middleware_Library
                    , false, IoUtil::serachMiddleware_LibraryJars));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Framework_Library
                    , false, IoUtil::serachFramework_LibraryJars));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Public_Extra_Library
                    , true, IoUtil::serachModule_Public_Extra_Library));
            if (hyVersion) {
                scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_NC_Module_Public_Hyext_Library
                        , false, IoUtil::serachNC_Module_Public_Hyext_Library));
            }
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_NC_Module_Public_Library
                    , false, IoUtil::serachNC_Module_Public_Library));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Client_Extra_Library
                    , true, IoUtil::serachModule_Client_Extra_Library));
            if (hyVersion) {
                scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Client_Hyext_Library
                        , false, IoUtil::serachModule_Client_Hyext_Library));
            }
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Client_Library
                    , false, IoUtil::serachModule_Client_Library));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Private_Extra_Library
                    , true, IoUtil::serachModule_Private_Extra_Library));
            if (hyVersion) {
                scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Private_Hyext_Library
                        , false, IoUtil::serachModule_Private_Hyext_Library));
            }
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Private_Library
                    , false, IoUtil::serachModule_Private_Library));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Module_Lang_Library
                    , false, IoUtil::serachModule_Lang_Library));
            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_Generated_EJB
                    , false, IoUtil::serachGenerated_EJB));

            // hotwebs 系列
            List<File> hotwebs = ApplicationLibraryUtil.getHotwebsModules(project);
            if (!hotwebs.isEmpty()) {
                for (final File h : hotwebs) {
                    scans.add(new NcLibraryScan(StringUtil.format("NC_LIBS/hotwebs_%s", h.getName())
                            , false, home -> IoUtil.serachHotwebs_Library(home, h.getName())));
                }
            }

            scans.add(new NcLibraryScan(ProjectNCConfigUtil.LIB_RESOURCES
                    , false, IoUtil::serachResources));

            // 扫描 + 建库 两个阶段，外加 U8Cloud 的 xerces.jar 和 模块依赖 两个小步骤
            final int totalWork = scans.size() * 2 + 2;
            int step = 0;

            // U8Cloud 的第一个依赖：xerces.jar
            if (u8Cloud) {
                File jar = new File(ncHome, "external" + File.separatorChar + "lib" + File.separatorChar
                        + "xerces.jar");
                if (jar.isFile()) {
                    checkCanceled(indicator);
                    indicator.setText("创建依赖库：" + ProjectNCConfigUtil.U8C_RUN_FIRST_DEPEND);
                    indicator.setFraction((double) ++step / totalWork);
                    addLibrary(project, ProjectNCConfigUtil.U8C_RUN_FIRST_DEPEND
                            , CollUtil.toList(jar), libraries);
                }
            }

            // 2. 后台线程扫描所有文件（大目录扫描支持取消，见 IoUtil#scanProgressTick）
            for (NcLibraryScan scan : scans) {
                checkCanceled(indicator);
                indicator.setText("扫描依赖：" + scan.libraryName);
                indicator.setFraction((double) step / totalWork);
                ++step;

                IoUtil.setScanProgress(indicator);
                try {
                    scan.files = scan.jarScan.scan(ncHome);
                } finally {
                    IoUtil.setScanProgress(null);
                }

                if (scan.files == null) {
                    scan.files = new ArrayList<>();
                }
            }

            // 3. 回 EDT 创建/更新 Library
            for (NcLibraryScan scan : scans) {
                checkCanceled(indicator);
                indicator.setText("创建依赖库：" + scan.libraryName);
                indicator.setFraction((double) step / totalWork);
                ++step;

                if (scan.skipWhenEmpty && scan.files.isEmpty()) {
                    continue;
                }

                addLibrary(project, scan.libraryName, scan.files, libraries);
            }

            // 4. 回 EDT 向项目模块依赖中增加新增的库
            checkCanceled(indicator);
            indicator.setText("写入模块依赖...");
            indicator.setFraction((double) step / totalWork);

            final ArrayList<LibraryEx> finalLibraries = libraries;
            // 进度框是模态的，必须用 ModalityState.any()，否则 EDT 上的写操作会被模态状态挡住导致卡死
            ApplicationManager.getApplication().invokeAndWait(() ->
                    ApplicationManager.getApplication().runWriteAction(() -> {
                        Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project);
                        for (Module module : modules) {
                            for (LibraryEx library : finalLibraries) {
                                if (library == null) {
                                    continue;
                                }

                                ApplicationLibraryUtil.removeLib(module, library.getName());

                                ModuleRootModificationUtil.addDependency(module, library
                                        , ProjectNCConfigUtil.getLibScope(module), false);
                            }
                        }
                    }), ModalityState.any());

            indicator.setText("更新 NC 库依赖 完成");
            indicator.setFraction(1D);
        } catch (ProcessCanceledException pce) {
            throw pce;
        } catch (Exception e) {
            e.printStackTrace();
            LogUtil.error("更新NC依赖库失败:" + e.getMessage(), e);
        } finally {
            IoUtil.setScanProgress(null);
        }
    }

    /**
     * 回 EDT 创建/更新一个 Library（ApplicationLibraryUtil#addApplicationLibrary 内部自己开写操作）
     *
     * @param project     项目
     * @param libraryName 库名
     * @param files       库文件
     * @param collector   收集创建好的库
     */
    private static void addLibrary(@NotNull Project project, @NotNull String libraryName, @NotNull List<File> files
            , @NotNull final ArrayList<LibraryEx> collector) {
        ApplicationManager.getApplication().invokeAndWait(() -> {
            LibraryEx library = ApplicationLibraryUtil.addApplicationLibrary(project, libraryName, files);
            if (library != null) {
                collector.add(library);
            }
        }, ModalityState.any());
    }

    /**
     * 进度条被取消就抛异常终止
     *
     * @param indicator 进度条
     */
    private static void checkCanceled(@NotNull ProgressIndicator indicator) {
        if (indicator.isCanceled()) {
            throw new ProcessCanceledException();
        }
    }

    /**
     * <br>
     * 马上把最新的项目里所有模块的 META-INF 里所有文件复制到(包括ncc项目的hotwebs的文件)
     * NC HOME里对应的项目模块文件夹，主要是 ejb部署xml       <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2019/12/25 0025 15:04
     * @Param []
     */
    public static void copyProjectMetaInfFiles2NCHomeModules() {
        copyProjectMetaInfFiles2NCHomeModules(ProjectUtil.getDefaultProject());
    }

    public static void copyProjectMetaInfFiles2NCHomeModules(Project project) {
        if (project == null || project.isDisposed()) return;
        Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project);

        ExportContentVO contentVO = new ExportContentVO();
        contentVO.setProject(project);
        AbstractContentSearchImpl.initModules(contentVO);
        contentVO.initSelectModules();

        for (Module module : modules) {
            LogUtil.tryInfo(module.getModuleFilePath()
                    + " 模块执行：NC 各种配置文件 复制到NCHOME:"
                    + ProjectNCConfigUtil.getNCHomePath(project));
            copyProjectMetaInfFiles2NCHomeModules(contentVO, module);
        }
    }

    /**
     * <br>
     * 马上把指定模块的 META-INF 里所有文件复制到
     * NC HOME里对应的项目模块文件夹，主要是 ejb部署xml       <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2019/12/25 0025 15:04
     * @Param []
     */
    public static void copyProjectMetaInfFiles2NCHomeModules(ExportContentVO contentVO, @NotNull Module module) {
        try {
            Project project = contentVO.getProject();
            String ncHomePath = ProjectNCConfigUtil.getNCHomePath(project);
            if (ncHomePath == null || ncHomePath.isBlank()) return;
            copyModuleMetainfoDir2NChome(module, ncHomePath);

            if (NcVersionEnum.isNCCOrBIP(ProjectNCConfigUtil.getNCVersion(project))) {
                try (NcHomeClientDeployment.Lease deployment = NcHomeClientDeployment.tryDeploy(new File(ncHomePath))) {
                    if (deployment == null) {
                        LogUtil.tryInfo("NC HOME 正在重命名或回滚，跳过本次客户端部署：" + ncHomePath);
                        return;
                    }
                    copyModuleNccConfigDir2NChome(module, ncHomePath);
                    if (!"true".equals(ProjectNCConfigUtil.getConfigValue(project, "close_client_copy"))) {
                        copyModuleNccActionDir2NChome(contentVO, module, ncHomePath);
                    } else {
                        LogUtil.tryInfo(module.getModuleFilePath() + " 已配置跳过 NCC 客户端代码部署");
                    }
                }
            }
        } catch (Throwable e) {
            LogUtil.error(e.toString(), e);
        }
    }

    private static void copyModuleMetainfoDir2NChome(@NotNull Module module, String ncHomePath) {
        if (null == ncHomePath || ncHomePath.trim().isEmpty()) {
            return;
        }

        File umpDir = new File(new File(module.getModuleFilePath()).getParentFile(), "META-INF");
        if (!umpDir.exists()) {
            return;
        }

        File nchome = new File(ncHomePath);
        if (!nchome.exists() || !nchome.isDirectory()) {
            return;
        }

        File modeluUmpDir = new File(ncHomePath, File.separatorChar + "modules"
                + File.separatorChar + module.getName() + File.separatorChar + "META-INF");
        if (!modeluUmpDir.exists() || !modeluUmpDir.isDirectory()) {
            modeluUmpDir.mkdirs();
        }

        //复制 ump 文件到这里
        File[] projectFiles = umpDir.listFiles(f -> f.isFile());
        Stream.of(projectFiles).forEach(f -> {
            try {
                //判断文件是否改变， 不改变的跳过复制
                File tof = new File(modeluUmpDir, f.getName());
                if (IoUtil.isNoChange(f, tof)) {
                    return;
                }
                Files.copy(f.toPath(), tof.toPath(), StandardCopyOption
                        .REPLACE_EXISTING);
            } catch (Exception e) {
            }
        });
    }

    /**
     * 复制NCC的配置文件：client
     *
     * @param module
     */
    private static void copyModuleNccConfigDir2NChome(@NotNull Module module, String ncHomePath) {
        if (null == ncHomePath || ncHomePath.trim().isEmpty()) {
            return;
        }

        File clientDir = new File(new File(module.getModuleFilePath()).getParentFile(), "src"
                + File.separatorChar + "client");
        if (!clientDir.exists()) {
            return;
        }

        File yyconfigDir = new File(clientDir, "yyconfig");
        if (!yyconfigDir.exists()) {
            return;
        }

        File nchome = new File(ncHomePath);
        if (!nchome.exists() || !nchome.isDirectory()) {
            return;
        }

        // hotwebs\nccloud\WEB-INF\extend\yyconfig\modules\recr
        File ncHomeyyconfigDir = new File(ncHomePath, "hotwebs"
                + File.separatorChar + "nccloud"
                + File.separatorChar + "WEB-INF"
                + File.separatorChar + "extend"
                + File.separatorChar + "yyconfig"
        );
        if (!ncHomeyyconfigDir.exists() || !ncHomeyyconfigDir.isDirectory()) {
            ncHomeyyconfigDir.mkdirs();
        }

        //复制 ump 文件到这里
        LogUtil.tryInfo("开始复制：NCC-hotwebs yyconfig文件复制到NCHOME: " + yyconfigDir.getPath());
        List<File> fs = IoUtil.getAllFiles(yyconfigDir, true);
        for (File f : fs) {
            try {
                File tof = IoUtil.replaceDir(f, yyconfigDir, ncHomeyyconfigDir);
                if (!tof.getParentFile().isDirectory()) {
                    tof.getParentFile().mkdirs();
                }

                LogUtil.tryInfo(module.getModuleFilePath()
                        + " 模块执行：NCC-hotwebs yyconfig文件复制到NCHOME: "
                        + f.getPath() + "   ->  " + tof.getPath());

                Files.copy(f.toPath()
                        , tof.toPath()
                        , StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
            }
        }
    }

    /**
     * 复制NCC的client action代码到hotwebs
     *
     * @param module
     */
    private static void copyModuleNccActionDir2NChome(ExportContentVO contentVO, @NotNull Module module,
                                                      String ncHomePath) {
        if (null == ncHomePath || ncHomePath.trim().isEmpty()) {
            return;
        }

        ModuleWarpVO moduleWarpVO = new ModuleWarpVO(module);
        File nchome = new File(ncHomePath);
        if (!nchome.exists() || !nchome.isDirectory()) {
            LogUtil.tryInfo("NCHOME无法找到，跳过NCC配置文件复制.");
            return;
        }

        // hotwebs\nccloud\WEB-INF\extend\yyconfig\modules\recr
        File nccClientClassDir = new File(ncHomePath, "hotwebs"
                + File.separatorChar + "nccloud"
                + File.separatorChar + "WEB-INF"
                + File.separatorChar + "classes"
        );
        if (!nccClientClassDir.exists() || !nccClientClassDir.isDirectory()) {
            nccClientClassDir.mkdirs();
        }

        //复制
        VirtualFile[] sourceRoots = ModuleRootManager.getInstance(module).getSourceRoots();
        File classBaseDirFile = null;
        try {
            classBaseDirFile = new File(CompilerModuleExtension.getInstance(module).getCompilerOutputPath().getPath());
        } catch (Exception e) {
        }

        File outPathRoot = nccClientClassDir;
        ExportConfigVO configVO = contentVO.module2ExportConfigVoMap.get(module);
        if (classBaseDirFile != null && configVO != null) {
            File clientDir = new File(new File(module.getModuleFilePath()).getParentFile(), "src"
                    + File.separatorChar + "client"
            );
            if (configVO.clientToModuleHotwebs && clientDir.exists()) {
                searchJavas(AbstractContentSearchImpl.NC_TYPE_CLIENT, contentVO
                        , moduleWarpVO
                        , nccClientClassDir
                        , classBaseDirFile
                        , outPathRoot
                        , clientDir
                        , classBaseDirFile.getPath());
            }

            File publicDir = new File(new File(module.getModuleFilePath()).getParentFile(), "src"
                    + File.separatorChar + "public"
            );
            if (configVO.publicToModuleHotwebs && publicDir.exists()) {
                searchJavas(AbstractContentSearchImpl.NC_TYPE_PUBLIC, contentVO
                        , moduleWarpVO
                        , nccClientClassDir
                        , classBaseDirFile
                        , outPathRoot
                        , publicDir
                        , classBaseDirFile.getPath());
            }

            File privateDir = new File(new File(module.getModuleFilePath()).getParentFile(), "src"
                    + File.separatorChar + "private"
            );
            if (configVO.privateToModuleHotwebs && privateDir.exists()) {
                searchJavas(AbstractContentSearchImpl.NC_TYPE_PUBLIC, contentVO
                        , moduleWarpVO
                        , nccClientClassDir
                        , classBaseDirFile
                        , outPathRoot
                        , privateDir
                        , classBaseDirFile.getPath());
            }
        }

        SimpleCopyOutPutFileImpl executor = new SimpleCopyOutPutFileImpl();
        AbstarctBeforRule beforRule = new EmptyBeforRule();
        beforRule.addNext(new HotwebsNccloudClass2NCHOMEBeforRule());
        for (FileContentVO outFile : contentVO.getOutFiles()) {
            if (outFile.getExecutor() == null) {
                outFile.setExecutor(executor);
            }

            outFile.getExecutor().outPut(contentVO, outFile, beforRule, null);
        }
    }

    public static Module[] getProjectModules(Project project) {
        if (project == null) {
            LogUtil.infoAndHide("项目为空，无法获取到模块！！！！");
            return null;
        }

        Module[] modules = null;

        try {
            modules = ModuleManager.getInstance(project).getSortedModules();

            if (CollUtil.isEmpty(modules)) {
                LogUtil.infoAndHide("项目无法获取到模块！！！！" + project.getBasePath());
            }
        } catch (Throwable e) {
            modules = ModuleManager.getInstance(project).getModules();
            if (CollUtil.isEmpty(modules)) {
                LogUtil.infoAndHide("项目无法获取到模块2！！！！" + project.getBasePath());
            }
        }

        return modules;
    }

    public static String getModuleBaseDir(Module module) {
        if (module == null) {
            return null;
        }

        // 模块文件未出现在 VFS 时改用内容根或模块文件路径，让模块仍能参与补丁导出。
        // Fall back to content roots or the module file path when the module file is absent from the VFS so the
        // module can still be exported.
        VirtualFile moduleFile = module.getModuleFile();
        if (moduleFile == null || moduleFile.getParent() == null) {
            VirtualFile[] roots = ModuleRootManager.getInstance(module).getContentRoots();
            if (roots.length > 0) {
                return roots[0].getPath();
            }
            return new File(module.getModuleFilePath()).getAbsoluteFile().getParent();
        }

        VirtualFile directory = moduleFile.getParent();
        String projectPath = module.getProject().getBasePath();
        if (projectPath != null && new File(projectPath, ".idea").equals(new File(directory.getPath()))) {
            return projectPath;
        }
        return directory.getPath();
    }

    private static void searchJavas(String ncType
            , ExportContentVO contentVO
            , ModuleWarpVO moduleWarpVO
            , File nccClientClassDir
            , File classBaseDirFile
            , File outPathRoot
            , File clientDir
            , String classDir) {
        //获取所有的 有源码的包路径文件夹！
        List<File> allSourcePackges = IoUtil.getAllLastPackges(clientDir);
        for (final File sourcePackge : allSourcePackges) {
            String packgePath = sourcePackge.getPath().substring(clientDir.getPath().length());
            //class文件位置
            File classFileDir = new File(classBaseDirFile, packgePath);
            LogUtil.tryInfo("复制" + ncType + "代码文件夹: " + nccClientClassDir.getPath());
            ModuleJavaFileContentSearchImpl moduleJavaFileContentSearch = new ModuleJavaClientFileContentSearchImpl();
            moduleJavaFileContentSearch.copyClassAndJavaSourceFiles(sourcePackge, clientDir
                    , contentVO, outPathRoot.getPath(), moduleWarpVO
                    , ncType, packgePath, classFileDir, classDir);

            if (!StringUtil.replaceAll(StringUtil.replaceAll(sourcePackge.getPath(), File.separator, "/"), "\\",
                    "/").contains("client/yyconfig/")) {
                moduleJavaFileContentSearch.copyClassPathOtherFile(sourcePackge, outPathRoot.getPath(), moduleWarpVO
                        , ncType, packgePath, contentVO, classDir);
            }
        }
    }

    /**
     * 部署编译后的文件到 nchome中 hotwebs的代码里
     */
    public static class HotwebsNccloudClass2NCHOMEBeforRule extends AbstarctBeforRule {
        @Override
        public void doBefor(ExportContentVO contentVO, FileContentVO fileContentVO) {
            if (fileContentVO.getModule() == null) {
                return;
            }
            ExportConfigVO configVO = contentVO.module2ExportConfigVoMap.get(fileContentVO.getModule().getModule());
            File hotwebs = new File(ProjectNCConfigUtil.getNCHome(contentVO.getProject()), "hotwebs");
            if (configVO.clientToModuleHotwebs && AbstractContentSearchImpl.NC_TYPE_CLIENT.equals(fileContentVO.getName())) {
                if (StringUtil.isAllNotBlank(fileContentVO.getFile(), fileContentVO.getFileTo())) {
                    fileContentVO.setFileTo(hotwebs.getPath()
                            + File.separatorChar + configVO.getModuleHotwebsName()
                            + File.separatorChar + "WEB-INF"
                            + File.separatorChar + "classes"
                            + IoUtil.rigthPathRemovePrefix(fileContentVO.getFile(), fileContentVO.getSrcTop())
                    );
                }
                if (StringUtil.isAllNotBlank(fileContentVO.getSrcFile(), fileContentVO.getSrcFileTo())) {
                    fileContentVO.setSrcFileTo(hotwebs.getPath()
                            + File.separatorChar + configVO.getModuleHotwebsName()
                            + File.separatorChar + "WEB-INF"
                            + File.separatorChar + "classes"
                            + IoUtil.rigthPathRemovePrefix(fileContentVO.getSrcFile(), fileContentVO.getSrcTop())
                    );
                }

                return;
            }

            if (configVO.privateToModuleHotwebs && AbstractContentSearchImpl.NC_TYPE_PRIVATE.equals(fileContentVO.getName())) {
                if (StringUtil.isAllNotBlank(fileContentVO.getFile(), fileContentVO.getFileTo())) {
                    fileContentVO.setFileTo(hotwebs.getPath()
                            + File.separatorChar + configVO.getModuleHotwebsName()
                            + File.separatorChar + "WEB-INF"
                            + File.separatorChar + "classes"
                            + IoUtil.rigthPathRemovePrefix(fileContentVO.getFile(), fileContentVO.getSrcTop())
                    );
                }
                if (StringUtil.isAllNotBlank(fileContentVO.getSrcFile(), fileContentVO.getSrcFileTo())) {
                    fileContentVO.setSrcFileTo(hotwebs.getPath()
                            + File.separatorChar + configVO.getModuleHotwebsName()
                            + File.separatorChar + "WEB-INF"
                            + File.separatorChar + "classes"
                            + IoUtil.rigthPathRemovePrefix(fileContentVO.getSrcFile(), fileContentVO.getSrcTop())
                    );
                }
                return;
            }

            if (configVO.publicToModuleHotwebs && AbstractContentSearchImpl.NC_TYPE_PUBLIC.equals(fileContentVO.getName())) {
                if (StringUtil.isAllNotBlank(fileContentVO.getFile(), fileContentVO.getFileTo())) {
                    fileContentVO.setFileTo(hotwebs.getPath()
                            + File.separatorChar + configVO.getModuleHotwebsName()
                            + File.separatorChar + "WEB-INF"
                            + File.separatorChar + "classes"
                            + IoUtil.rigthPathRemovePrefix(fileContentVO.getFile(), fileContentVO.getSrcTop())
                    );
                }
                if (StringUtil.isAllNotBlank(fileContentVO.getSrcFile(), fileContentVO.getSrcFileTo())) {
                    fileContentVO.setSrcFileTo(hotwebs.getPath()
                            + File.separatorChar + configVO.getModuleHotwebsName()
                            + File.separatorChar + "WEB-INF"
                            + File.separatorChar + "classes"
                            + IoUtil.rigthPathRemovePrefix(fileContentVO.getSrcFile(), fileContentVO.getSrcTop())
                    );
                }
                return;
            }
        }
    }

    private IdeaProjectGenerateUtil() {
    }

    /**
     * 设置 新模块的 源码等文件夹 结构
     *
     * @param module
     * @commot file://
     * @see ModulesConfigurator#apply()
     */
    public static void setModuleStructureConfigurable(Module module) {
        //这里必须 ！防止文件还没出现！！！！！！！
        FileDocumentManager.getInstance().saveAllDocuments();
        SaveAndSyncHandler.getInstance().refreshOpenFiles();
        VirtualFileManager.getInstance().refreshWithoutFileWatcher(true);

        ModifiableModuleModel modifiableModel = ModuleManager.getInstance(module.getProject()).getModifiableModel();
        ModulesConfigurator modulesConfigurator = new ModulesConfigurator(module.getProject(),
                ProjectStructureConfigurable.getInstance(module.getProject()));
        ModuleEditor editor = modulesConfigurator.getOrCreateModuleEditor(module);
        ContentEntry[] contentEntries = editor.getModifiableRootModel().getContentEntries();
        ContentEntry contentEntry = contentEntries[0];
        VirtualFile root = contentEntry.getRootModel().getContentRoots()[0];
        VirtualFile f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/src/public");
        if (f != null) {
            contentEntry.addSourceFolder(f, false);
        }
        f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/src/client");
        if (f != null) {
            contentEntry.addSourceFolder(f, false);
        }
        f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/src/private");
        if (f != null) {
            contentEntry.addSourceFolder(f, false);
        }
        f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/src/test");
        if (f != null) {
            contentEntry.addSourceFolder(f, true);
        }
        f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/resources");
        if (f != null) {
            contentEntry.addSourceFolder(f, JavaResourceRootType.RESOURCE);
        }
        f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/METADATA");
        if (f != null) {
            contentEntry.addSourceFolder(f, JavaResourceRootType.RESOURCE);
        }
        f = VirtualFileManager.getInstance().refreshAndFindFileByUrl(root.getUrl() + "/META-INF");
        if (f != null) {
            contentEntry.addSourceFolder(f, JavaResourceRootType.RESOURCE);
        }

        SourceFolder[] sfs = contentEntry.getSourceFolders();
        for (SourceFolder sf : sfs) {
            if (sf.getUrl().endsWith("src")) {
                contentEntry.removeSourceFolder(sf);
            }
        }

        ApplicationManager.getApplication().runWriteAction(() -> {
            try {
                ModifiableModelCommitter.multiCommit(new ModifiableRootModel[]{editor.apply()}, modifiableModel);
            } catch (ConfigurationException e) {
                e.printStackTrace();
                LogUtil.error("新模块自动配置结构失败:" + e.getMessage(), e);
            }
        });
    }
}

package com.air.nc5dev.acion;

import cn.hutool.core.collection.ConcurrentHashSet;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.XmlUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.vo.UpmFileVO;
import com.air.nc5dev.vo.meta.ComponentAggVO;
import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.impl.compiled.ClsClassImpl;
import com.intellij.psi.impl.source.PsiClassImpl;
import com.intellij.psi.impl.source.PsiJavaFileBaseImpl;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class OpenIntefaceInNCHOMEUpmFileAction extends AbstractIdeaAction {
    /**
     * key= 项目， value=( key=接口类名， value=upm文件路径描述 )
     */
    public static Map<Project, Map<String, Set<UpmFileVO>>> CACHE = new ConcurrentHashMap<>();
    /**
     * 已经完整扫描过一次 NCHOME 的项目，避免重复全量扫描
     */
    public static final Set<Project> INITIALIZED = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public static void scanOnProjectOpen(Project project) {
        Disposer.register(project, () -> {
            INITIALIZED.remove(project);
            CACHE.remove(project);
        });
        new Task.Backgroundable(project, "扫描 NCHOME 和项目中的 UPM 配置", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                init(indicator, project);
            }

            @Override
            public void onSuccess() {
                if (!project.isDisposed()) {
                    DaemonCodeAnalyzer.getInstance(project).restart();
                }
            }
        }.queue();
    }

    @Override
    protected void doHandler(AnActionEvent e) {
        Collection<String> clzs = getSelectedFile(e);
        if (CollUtil.isEmpty(clzs)) {
            LogUtil.infoAndHide("没有选中 Java 类/接口，无法查找它在 NCHOME 中的 upm 配置。");
            return;
        }

        openUpmOf(e.getProject(), clzs);
    }

    /**
     * 后台搜索并打开指定类的 upm / aop 配置（菜单和编辑器里的行号图标都走这里）。 <br>
     * 第一次调用会扫描 NCHOME/modules 下的 upm/xml/aop 文件，之后直接读缓存。
     */
    public static void openUpmOf(@Nullable final Project project,
                                 @NotNull final Collection<String> classNames) {
        if (project == null || project.isDisposed() || CollUtil.isEmpty(classNames)) {
            return;
        }

        final boolean firstTime = !isInitialized(project);
        String title = firstTime
                ? "正在搜索 upm 配置...第一次会扫描 NCHOME 中的 upm/xml/aop 文件（只扫描一次）"
                : "正在搜索 upm 配置...";

        Task.Backgroundable backgroundable = new Task.Backgroundable(project, title) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                init(indicator, project);
                if (indicator.isCanceled()) {
                    return;
                }
                for (String clz : classNames) {
                    if (indicator.isCanceled()) {
                        return;
                    }
                    indicator.setText("正在打开类的upm等配置文件:" + clz);
                    doOpen(project, CACHE.get(project), indicator, clz);
                }
            }

            @Override
            public void onSuccess() {
                if (firstTime && !project.isDisposed()) {
                    // 缓存第一次建好，刷新编辑器里的行号图标
                    DaemonCodeAnalyzer.getInstance(project).restart();
                }
            }
        };
        backgroundable.setCancelText("停止任务");
        backgroundable.setCancelTooltipText("停止这个任务");
        ProgressManager.getInstance().run(backgroundable);
    }

    /**
     * 从缓存里取某个类（全限定名）对应的 upm 配置；没有就返回空集合。编辑器行号图标用。
     */
    @NotNull
    public static Set<UpmFileVO> findInCache(@Nullable Project project, @Nullable String className) {
        if (project == null || className == null) {
            return Collections.emptySet();
        }
        Map<String, Set<UpmFileVO>> map = CACHE.get(project);
        if (CollUtil.isEmpty(map)) {
            return Collections.emptySet();
        }
        Set<UpmFileVO> vos = map.get(className);
        if (CollUtil.isEmpty(vos)) {
            return Collections.emptySet();
        }
        // 复制一份，避免界面线程遍历时被后台线程改动
        return new LinkedHashSet<>(vos);
    }

    public static boolean isInitialized(@Nullable Project project) {
        return project != null && INITIALIZED.contains(project);
    }

    public static void doOpen(Project project, Map<String, Set<UpmFileVO>> map
            , ProgressIndicator indicator, String clz) {
        if (indicator.isCanceled() || CollUtil.isEmpty(map)) {
            return;
        }

        Set<UpmFileVO> vos = map.get(clz);
        if (CollUtil.isEmpty(vos)) {
            return;
        }
        indicator.setText("正在打开满足条件的文件: " + vos.size());

        for (UpmFileVO v : vos) {
            if (indicator.isCanceled()) {
                return;
            }

            ProjectUtil.openFile(project, v.getPath(), v.getRow(), v.getColumn());
        }
    }

    public static void init(ProgressIndicator indicator, Project project) {
        var map = CACHE.computeIfAbsent(project, ignored -> new ConcurrentHashMap<>());
        synchronized (map) {
            if (isInitialized(project) || project.isDisposed()) {
                return;
            }
            scanHome(indicator, project);
            scanProjectFiles(indicator, project);
            if (indicator.isCanceled() || project.isDisposed()) {
                map.clear();
            } else {
                INITIALIZED.add(project);
            }
        }
    }

    private static void scanHome(ProgressIndicator indicator, Project project) {
        String path = ProjectNCConfigUtil.getNCHomePath(project);
        if (StringUtil.isBlank(path)) {
            return;
        }
        File home = new File(path);
        File modules = new File(home, "modules");
        File[] fs = modules.listFiles();
        if (CollUtil.isEmpty(fs)) {
            return;
        }
        for (File f : fs) {
            indicator.setText("搜索NCHOME的模块中:" + f.getPath());
            if (!f.isDirectory()) {
                continue;
            }
            if (indicator.isCanceled()) {
                return;
            }

            File metainf = new File(f, "META-INF");
            if (!metainf.isDirectory()) {
                continue;
            }

            File[] mfs = metainf.listFiles();
            if (CollUtil.isEmpty(mfs)) {
                continue;
            }

            for (File mf : mfs) {
                if (indicator.isCanceled()) {
                    return;
                }

                if (!mf.isFile()) {
                    continue;
                }

                String name = mf.getName().toLowerCase();
                if (!StrUtil.endWithAny(name, ".upm", ".xml", ".aop")) {
                    continue;
                }

                read2CacheNoError(f.getName(), mf, indicator, project);
            }
        }
    }

    private static void scanProjectFiles(ProgressIndicator indicator, Project project) {
        String basePath = project.getBasePath();
        if (basePath == null || indicator.isCanceled()) {
            return;
        }
        indicator.setText("扫描项目中的 UPM 配置");
        Set<String> ignoredDirs = Set.of(".idea", ".git", ".settings", ".svn", "node_modules", "out", "target");
        try {
            Files.walkFileTree(Path.of(basePath), new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (indicator.isCanceled() || project.isDisposed()) {
                        return FileVisitResult.TERMINATE;
                    }
                    return dir.getFileName() != null && ignoredDirs.contains(dir.getFileName().toString())
                            ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) {
                    if (indicator.isCanceled() || project.isDisposed()) {
                        return FileVisitResult.TERMINATE;
                    }
                    String filename = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                    Path parent = path.getParent();
                    Path metadata = parent;
                    while (metadata != null && metadata.getFileName() != null
                            && !"META-INF".equalsIgnoreCase(metadata.getFileName().toString())) {
                        metadata = metadata.getParent();
                    }
                    if (attrs.isRegularFile() && (StrUtil.endWithAny(filename, ".upm", ".aop")
                            || (metadata != null && filename.endsWith(".xml")))) {
                        Path module = metadata == null ? parent : metadata.getParent();
                        String name = module == null || module.getFileName() == null ? "" : module.getFileName().toString();
                        read2CacheNoError(name, path.toFile(), indicator, project);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path path, IOException error) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException error) {
            LogUtil.error(error.getMessage(), error);
        }
    }

    protected static void read2CacheNoError(String moduleName, File f, ProgressIndicator indicator, Project project) {
        try {
            read2Cache(moduleName, f, indicator, project);
        } catch (Throwable e) {
            LogUtil.error(e.getMessage(), e);
        }
    }

    protected static void read2Cache(String moduleName, File f, ProgressIndicator indicator, Project project) {
        String name = f.getName().toLowerCase();
        Document doc = XmlUtil.readXML(f);
        if (doc == null) {
            return;
        }

        List<String> xmls = FileUtil.readUtf8Lines(f);
        CACHE.putIfAbsent(project, new ConcurrentHashMap<>());
        Map<String, Set<UpmFileVO>> map = CACHE.get(project);
        Element module = XmlUtil.getRootElement(doc);
        if (name.endsWith(".upm") || name.endsWith(".xml")) {
            List<Element> publics = XmlUtil.getElements(module, "public");
            for (Element p : publics) {
                List<Element> components = XmlUtil.getElements(p, "component");
                for (Element component : components) {
                    Element interfacee = XmlUtil.getElement(component, "interface");
                    Element implementation = XmlUtil.getElement(component, "implementation");
                    String interfaceName = null;
                    String implementationName = null;
                    if (interfacee != null) {
                        interfaceName = StringUtil.trim(interfacee.getTextContent());
                    }
                    if (implementation != null) {
                        implementationName = StringUtil.trim(implementation.getTextContent());
                    }
                    if (interfaceName == null) {
                        interfaceName = implementationName;
                    }
                    if (implementationName == null) {
                        implementationName = interfaceName;
                    }

                    if (interfaceName == null && implementationName == null) {
                        continue;
                    }
                    Element ele = interfacee == null ? implementation : interfacee;

                    int row = 0;
                    for (int i = 0; i < xmls.size(); i++) {
                        if (StringUtil.contains(xmls.get(i), interfaceName)) {
                            row = i;
                            break;
                        }
                    }

                    map.putIfAbsent(interfaceName, new ConcurrentHashSet<>());
                    map.putIfAbsent(implementationName, new ConcurrentHashSet<>());
                    UpmFileVO v = new UpmFileVO().setModule(moduleName)
                            .setType(UpmFileVO.TYPE_NORMAL)
                            .setPath(f.getPath())
                            .setInterfaceName(interfaceName)
                            .setImplName(implementationName)
                            .setRow(row)
                            .setColumn(3)
                            .setTag("public");
                    ComponentAggVO.attr2VO(v, component, null);
                    map.get(interfaceName).add(v);
                    map.get(implementationName).add(v);
                }
            }

            List<Element> privates = XmlUtil.getElements(module, "private");
            for (Element p : privates) {
                List<Element> components = XmlUtil.getElements(p, "component");
                for (Element component : components) {
                    Element interfacee = XmlUtil.getElement(component, "interface");
                    Element implementation = XmlUtil.getElement(component, "implementation");
                    String interfaceName = null;
                    String implementationName = null;
                    if (interfacee != null) {
                        interfaceName = StringUtil.trim(interfacee.getTextContent());
                    }
                    if (implementation != null) {
                        implementationName = StringUtil.trim(implementation.getTextContent());
                    }
                    if (interfaceName == null) {
                        interfaceName = implementationName;
                    }
                    if (implementationName == null) {
                        implementationName = interfaceName;
                    }

                    if (interfaceName == null && implementationName == null) {
                        continue;
                    }
                    Element ele = interfacee == null ? implementation : interfacee;

                    int row = 0;
                    for (int i = 0; i < xmls.size(); i++) {
                        if (StringUtil.contains(xmls.get(i), interfaceName)) {
                            row = i;
                            break;
                        }
                    }

                    map.putIfAbsent(interfaceName, new ConcurrentHashSet<>());
                    map.putIfAbsent(implementationName, new ConcurrentHashSet<>());
                    UpmFileVO v = new UpmFileVO().setModule(moduleName)
                            .setType(UpmFileVO.TYPE_NORMAL)
                            .setPath(f.getPath())
                            .setInterfaceName(interfaceName)
                            .setImplName(implementationName)
                            .setRow(row)
                            .setColumn(3)
                            .setTag("private");
                    ComponentAggVO.attr2VO(v, component, null);
                    map.get(interfaceName).add(v);
                    map.get(implementationName).add(v);
                }
            }
        } else if (name.endsWith(".aop")) {
            List<Element> aopsList = XmlUtil.getElements(module, "aops");
            for (Element aops : aopsList) {
                List<Element> aspects = XmlUtil.getElements(aops, "aspect");
                for (Element aspect : aspects) {
                    String className = aspect.getAttribute("class");
                    String component = aspect.getAttribute("component");

                    if (StrUtil.isBlank(className) || StrUtil.isBlank(component)) {
                        continue;
                    }

                    int row = 0;
                    for (int i = 0; i < xmls.size(); i++) {
                        if (StringUtil.contains(xmls.get(i), component)) {
                            row = i;
                            break;
                        }
                    }

                    map.putIfAbsent(className, new ConcurrentHashSet<>());
                    map.putIfAbsent(component, new ConcurrentHashSet<>());
                    UpmFileVO v = new UpmFileVO().setModule(moduleName)
                            .setType(UpmFileVO.TYPE_AOP)
                            .setPath(f.getPath())
                            .setInterfaceName(component)
                            .setImplName(className)
                            .setRow(row)
                            .setColumn(3);
                    map.get(className).add(v);
                    map.get(component).add(v);
                }
            }
        }
    }

    @Nullable
    public Collection<String> getSelectedFile(AnActionEvent e) {
        HashSet<String> clzs = new HashSet<>();
        PsiElement psiElement = e.getDataContext().getData(CommonDataKeys.PSI_ELEMENT);
        if (psiElement == null) {
            psiElement = e.getDataContext().getData(CommonDataKeys.PSI_FILE);
        }

        if (psiElement instanceof ClsClassImpl) {
            ClsClassImpl clze = (ClsClassImpl) psiElement;
            clzs.add(clze.getQualifiedName());
        } else if (psiElement instanceof PsiJavaFileBaseImpl) {
            PsiJavaFileBaseImpl clze = (PsiJavaFileBaseImpl) psiElement;
            PsiClass[] cs = clze.getClasses();
            if (cs != null) {
                for (PsiClass c : cs) {
                    clzs.add(c.getQualifiedName());
                }
            }
        } else if (psiElement instanceof PsiClassImpl) {
            PsiClassImpl clze = (PsiClassImpl) psiElement;
            clzs.add(clze.getQualifiedName());
        }

        return clzs;
    }

    @Override
    public void update(final @NotNull AnActionEvent e) {
        super.update(e);

        e.getPresentation().setEnabled(!getSelectedFile(e).isEmpty());
    }
}

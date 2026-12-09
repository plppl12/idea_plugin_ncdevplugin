package com.air.nc5dev.editor.hints;

import com.air.nc5dev.nccrequstsearch.RequestMappingItemProvider;
import com.air.nc5dev.util.NCCActionRefreshUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import javax.lang.model.SourceVersion;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class NcActionJavaTargets {
    private NcActionJavaTargets() {
    }

    public static void openForAction(Project project, String actionName, String className) {
        var linkedClasses = RequestMappingItemProvider.findByActionName(project, actionName).stream()
                .map(com.air.nc5dev.vo.NCCActionInfoVO::getClazz);
        open(project, Stream.concat(Stream.of(className), linkedClasses).filter(java.util.Objects::nonNull)
                .collect(Collectors.toList()));
    }

    public static void open(Project project, List<String> qualifiedNames) {
        List<String> names = qualifiedNames.stream().filter(SourceVersion::isName).distinct().collect(Collectors.toList());
        new Task.Backgroundable(project, "查找 Action Java 实现", true) {
            private final Map<String, NcTargetChooser.Target> targets = new LinkedHashMap<>();

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                List<File> projectRoots = ReadAction.compute(() -> Arrays.stream(ModuleManager.getInstance(project).getModules())
                        .flatMap(module -> NCCActionRefreshUtil.clientRoots(module).stream()).distinct().collect(Collectors.toList()));
                for (File root : projectRoots) {
                    for (String name : names) {
                        indicator.checkCanceled();
                        addLocal(root, name, ".java", "工程");
                    }
                }
                File home = ProjectNCConfigUtil.getNCHome(project);
                if (home == null) {
                    return;
                }
                File web = new File(home, "hotwebs/nccloud");
                for (String relative : List.of("WEB-INF/extend", "WEB-INF/extend/classes", "WEB-INF/classes", "")) {
                    File root = new File(web, relative);
                    for (String name : names) {
                        addLocal(root, name, ".java", "HOME 解压");
                        addLocal(root, name, ".class", "HOME 解压");
                    }
                }
                File[] jars = new File(web, "WEB-INF/lib").listFiles(file ->
                        file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".jar"));
                if (jars == null) {
                    return;
                }
                Arrays.sort(jars);
                for (File file : jars) {
                    indicator.checkCanceled();
                    try (JarFile jar = new JarFile(file)) {
                        for (String name : names) {
                            String entry = name.replace('.', '/') + ".class";
                            if (jar.getJarEntry(entry) != null) {
                                add(file.getAbsolutePath() + File.separator + entry, name, "HOME JAR");
                            }
                        }
                    } catch (IOException ignored) {
                        // A missing or unreadable archive does not hide other implementations.
                    }
                }
            }

            private void addLocal(File root, String name, String extension, String source) {
                File file = new File(root, name.replace('.', '/') + extension);
                if (file.isFile()) {
                    add(file.toPath().toAbsolutePath().normalize().toString(), name, source);
                }
            }

            private void add(String path, String name, String source) {
                targets.putIfAbsent(path, new NcTargetChooser.Target(null, path, 0, 0, name, source + " · " + path));
            }

            @Override
            public void onSuccess() {
                NcTargetChooser.openOrChoose(project, "选择 Action Java 实现", targets.values());
            }
        }.queue();
    }
}

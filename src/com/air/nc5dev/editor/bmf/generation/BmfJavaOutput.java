package com.air.nc5dev.editor.bmf.generation;

import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把生成的 Java 源码写进元数据所在模块的 src/public 目录，写完刷新 VFS，让 IDEA 立刻看到新文件。
 * Writes generated Java sources into src/public of the module that owns the metadata file and refreshes the VFS.
 */
public final class BmfJavaOutput {
    private BmfJavaOutput() {
    }

    /** 写入结果：目标目录、实际写入和因已存在而跳过的文件。 */
    static final class Result {
        final Path root;
        final List<String> written = new ArrayList<>();
        final List<String> skipped = new ArrayList<>();

        Result(Path root) {
            this.root = root;
        }

        /** 失败信息带上已完成进度，避免用户以为一个文件都没写。 */
        String failMessage(String file, Exception error) {
            String message = "写入 " + file + " 失败：" + error.getMessage();
            if (!written.isEmpty()) message += "\n已成功写入 " + written.size() + " 个文件，可重新执行补齐其余文件。";
            return message;
        }
    }

    /** 写入中断：带上已完成的进度，界面只需展示 message。 */
    static final class WriteFailure extends RuntimeException {
        WriteFailure(String message) {
            super(message);
        }
    }

    /** 元数据所在模块的 src/public；模块无法确定时返回 null。 */
    public static Path modulePublicDir(Project project, VirtualFile metadata) {
        Module module = moduleOf(project, metadata);
        if (module == null) return null;
        String base = IdeaProjectGenerateUtil.getModuleBaseDir(module);
        if (base == null || base.isBlank()) return null;
        return Paths.get(base, "src", "public");
    }

    /**
     * 定位元数据所属模块：先交给 IDEA 按文件归属判断，再退回最长模块根目录前缀匹配。
     * bmf 常放在 src/public 的深层目录里，模块没有标记源码根时 IDEA 可能找不到归属。
     */
    private static Module moduleOf(Project project, VirtualFile metadata) {
        if (project == null || project.isDisposed()) return null;
        if (metadata != null) {
            try {
                Module module = ModuleUtil.findModuleForFile(metadata, project);
                if (module != null) return module;
            } catch (RuntimeException ignored) {
                // 模块模型尚未就绪时退回按路径前缀匹配。
            }
        }
        Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project);
        if (modules == null || modules.length == 0) return null;
        if (metadata == null) return modules.length == 1 ? modules[0] : null;
        Path target = Paths.get(metadata.getPath()).toAbsolutePath().normalize();
        Module best = null;
        int bestDepth = -1;
        for (Module module : modules) {
            String base = IdeaProjectGenerateUtil.getModuleBaseDir(module);
            if (base == null || base.isBlank()) continue;
            Path root = Paths.get(base).toAbsolutePath().normalize();
            if (target.startsWith(root) && root.getNameCount() > bestDepth) {
                best = module;
                bestDepth = root.getNameCount();
            }
        }
        return best;
    }

    /** 目标目录里已存在的文件（相对路径），用于写之前的覆盖确认。 */
    static List<String> existing(Path root, Map<String, String> files) {
        List<String> existing = new ArrayList<>();
        for (String path : files.keySet()) {
            if (Files.exists(root.resolve(path))) existing.add(path);
        }
        return existing;
    }

    /**
     * @param overwrite true 覆盖同名文件；false 只写不存在的文件
     * @throws WriteFailure 写入中断，message 已包含失败文件和已完成进度
     */
    public static Result write(Path root, Map<String, String> files, boolean overwrite) {
        Result result = new Result(root);
        // 按路径排序写出，让失败时已写文件数稳定可预期。
        Map<String, String> ordered = new LinkedHashMap<>();
        files.keySet().stream().sorted().forEach(path -> ordered.put(path, files.get(path)));
        for (Map.Entry<String, String> entry : ordered.entrySet()) {
            Path target = root.resolve(entry.getKey()).normalize();
            String name = entry.getKey().replace('\\', '/');
            try {
                if (!target.startsWith(root.normalize())) throw new IOException("路径越界");
                if (!overwrite && Files.exists(target)) {
                    result.skipped.add(name);
                    continue;
                }
                Files.createDirectories(target.getParent());
                Files.write(target, entry.getValue().getBytes(StandardCharsets.UTF_8));
                result.written.add(name);
            } catch (IOException | RuntimeException error) {
                refresh(root, result.written);
                throw new WriteFailure(result.failMessage(name, error));
            }
        }
        refresh(root, result.written);
        return result;
    }

    /** 写入完成后在 EDT 上刷新一次目标目录，IDEA 才能立刻索引到新增源码。 */
    private static void refresh(Path root, List<String> written) {
        var application = ApplicationManager.getApplication();
        if (written.isEmpty() || application == null || application.isDisposed()) {
            return;
        }
        application.invokeLater(() -> {
            VirtualFile directory = LocalFileSystem.getInstance().refreshAndFindFileByPath(root.toString());
            if (directory != null) directory.refresh(false, true);
        });
    }
}

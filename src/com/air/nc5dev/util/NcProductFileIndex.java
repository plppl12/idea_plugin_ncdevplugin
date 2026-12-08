package com.air.nc5dev.util;

import com.air.nc5dev.ui.actionurlsearch.ActionResultListTable;
import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;

/**
 * 「标品类」文件索引：项目源码里的某个文件，去 NCHOME 里找出它的标品副本。 <br>
 * .java 走全限定类名搜索（沿用旧逻辑），其它任意类型（js/css/xml/properties/jsp/upm ...） <br>
 * 以及算不出全限定类名的情况，用「源码根相对路径」映射兜底。 <br>
 * 全程 try/catch 兜住，任何异常返回空集合，不抛给调用方（项目树重绘/编辑器高亮线程会高频调用）。 <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 */
public final class NcProductFileIndex {

    private NcProductFileIndex() {
    }

    /*** 路径里用来截取全限定类名的源码根标记（路径分隔符已被替换成 .） ***/
    private static final String[] SRC_MARKS = {"src.public", "src.private", "src.client"};
    /*** 常见源码根/资源目录最后一段，用于兜底计算相对路径和路径映射 ***/
    private static final String[] ROOT_LAST = {"client", "public", "private", "config", "templates", "META-INF"};
    /*** 本次查找是否整体失败；供缓存写入方区分「非标品」与「识别失败」。 ***/
    private static final ThreadLocal<Boolean> LAST_FIND_FAILED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /**
     * 找出项目文件在 NCHOME 里的标品副本（File 版，委托给 VirtualFile 版）。
     */
    public static Collection<VirtualFile> findHomeCopies(Project project, File projectFile) {
        if (project == null || projectFile == null) {
            return new ArrayList<>();
        }
        try {
            LocalFileSystem lfs = LocalFileSystem.getInstance();
            VirtualFile vf = lfs.findFileByIoFile(projectFile);
            if (vf == null) {
                // 文件还没进 VFS 时再刷一次，正常情况不会走到这里
                vf = lfs.refreshAndFindFileByIoFile(projectFile);
            }
            if (vf == null) {
                return new ArrayList<>();
            }
            return findHomeCopies(project, vf);
        } catch (Throwable ignore) {
            return new ArrayList<>();
        }
    }

    /**
     * 找出项目文件在 NCHOME 里的标品副本（核心实现）。 <br>
     * .java 且能算出全限定类名 → 同类搜索；没搜到 / 非 java / 算不出类名 → 路径映射兜底。
     */
    public static Collection<VirtualFile> findHomeCopies(Project project, VirtualFile projectFile) {
        Collection<VirtualFile> empty = new ArrayList<>();
        if (project == null || projectFile == null) {
            return empty;
        }
        LAST_FIND_FAILED.set(Boolean.FALSE);
        try {
            LinkedHashSet<VirtualFile> result = new LinkedHashSet<>();
            String name = projectFile.getName() == null ? "" : projectFile.getName().toLowerCase();
            String fqn = calcClassFullName(projectFile.getPath());
            boolean javaWithFqn = name.endsWith(".java") && fqn != null;

            if (javaWithFqn) {
                // .java：沿用旧的 findClass 全限定类名搜索，再剔除项目目录下的文件。
                // 这一步失败不能阻断下面的路径映射兜底，只在异常时记日志。
                try {
                    Collection<VirtualFile> fs = ActionResultListTable.findClass(project, fqn, true, false, false);
                    if (fs != null) {
                        for (VirtualFile f : fs) {
                            if (f != null && !isUnderProject(project, f)) {
                                result.add(f);
                            }
                        }
                    }
                } catch (Throwable e) {
                    LogUtil.error("标品类名搜索失败: " + fqn, e);
                }
            }

            // 其它任何类型、算不出类名、或同类搜索没结果：用路径映射兜底补齐
            if (!javaWithFqn || result.isEmpty()) {
                for (VirtualFile f : findByPathMapping(project, projectFile)) {
                    if (f != null && !isUnderProject(project, f)) {
                        result.add(f);
                    }
                }
            }
            return new ArrayList<>(result);
        } catch (Throwable e) {
            LAST_FIND_FAILED.set(Boolean.TRUE);
            LogUtil.error("标品副本查找失败: " + projectFile.getPath(), e);
            return empty;
        }
    }

    /**
     * 读取并清除当前线程最近一次查找的失败标记。调用方用它区分空结果与识别失败。
     */
    public static boolean consumeLastFindFailure() {
        try {
            return Boolean.TRUE.equals(LAST_FIND_FAILED.get());
        } finally {
            LAST_FIND_FAILED.remove();
        }
    }

    /**
     * .java 文件的全限定类名（沿用旧逻辑：src.public/private/client 之后的部分，去掉扩展名）。
     */
    public static String classFullName(File projectFile) {
        return projectFile == null ? null : calcClassFullName(projectFile.getPath());
    }

    /**
     * 计算「相对路径」，形如 client/com/x/a.js，给非 java 文件当类名称展示用。 <br>
     * 优先用 ProjectFileIndex 的源码根；拿不到时按常见源码根名字从路径里兜底截取。
     */
    public static String relativePath(Project project, File projectFile) {
        if (projectFile == null) {
            return null;
        }
        String p = normalize(projectFile.getPath());
        try {
            VirtualFile vf = project == null ? null
                    : LocalFileSystem.getInstance().findFileByIoFile(projectFile);
            VirtualFile root = (vf == null || project == null) ? null
                    : ProjectFileIndex.getInstance(project).getSourceRootForFile(vf);
            if (root != null) {
                String rp = normalize(root.getPath());
                if (p.startsWith(rp + "/")) {
                    return root.getName() + "/" + p.substring(rp.length() + 1);
                }
            }
        } catch (Throwable ignore) {
        }
        String[] guessed = guessRelative(projectFile.getPath());
        return guessed == null ? projectFile.getName() : guessed[0] + "/" + guessed[1];
    }

    /**
     * 路径映射兜底：按源码根相对路径，去 NCHOME/modules/&lt;模块&gt; 下逐个探测候选文件。
     */
    private static Collection<VirtualFile> findByPathMapping(Project project, VirtualFile projectFile) {
        LinkedHashSet<VirtualFile> result = new LinkedHashSet<>();
        try {
            ProjectFileIndex idx = ProjectFileIndex.getInstance(project);
            Module module = idx.getModuleForFile(projectFile);
            if (module == null) {
                return result;
            }
            VirtualFile sourceRoot = idx.getSourceRootForFile(projectFile);

            String rootLast;
            String rel;
            if (sourceRoot != null) {
                String p = normalize(projectFile.getPath());
                String rp = normalize(sourceRoot.getPath());
                if (!p.startsWith(rp + "/")) {
                    return result;
                }
                rel = p.substring(rp.length() + 1);
                rootLast = sourceRoot.getName();
            } else {
                // META-INF/config 等资源目录往往不是 Java source root，按 NC 固定目录名从路径里兜底截取
                String[] guessed = guessRelative(projectFile.getPath());
                if (guessed == null) {
                    return result;
                }
                rootLast = guessed[0];
                rel = guessed[1];
            }
            if (rel.isEmpty()) {
                return result;
            }
            rel = rel.replace('/', File.separatorChar);

            File home = ProjectNCConfigUtil.getNCHome(project);
            if (home == null) {
                return result;
            }
            File modDir = new File(new File(home, "modules"), module.getName());

            String[] dirs = {rootLast, "client", "public", "private", "META-INF", ""};
            LocalFileSystem lfs = LocalFileSystem.getInstance();
            for (String d : dirs) {
                File parent = (d == null || d.isEmpty()) ? modDir : new File(modDir, d);
                File f = new File(parent, rel);
                if (!f.isFile()) {
                    continue;
                }
                VirtualFile vf = lfs.refreshAndFindFileByIoFile(f);
                if (vf != null && !isUnderProject(project, vf)) {
                    result.add(vf);
                }
            }
        } catch (Throwable ignore) {
        }
        return result;
    }

    /**
     * 拿不到源码根时，按常见源码根/资源目录名从路径里兜底截取：返回 {目录名, 相对路径}。
     */
    private static String[] guessRelative(String path) {
        String p = normalize(path);
        for (String n : ROOT_LAST) {
            String token = "/" + n + "/";
            int i = p.lastIndexOf(token);
            if (i >= 0 && i + token.length() < p.length()) {
                return new String[]{n, p.substring(i + token.length())};
            }
        }
        return null;
    }

    /**
     * 由路径算出全限定类名；算不出返回 null（异常安全）。
     */
    private static String calcClassFullName(String path) {
        if (path == null) {
            return null;
        }
        try {
            String p = path.replace('\\', '.').replace('/', '.');
            for (String mark : SRC_MARKS) {
                int i = p.indexOf(mark);
                if (i < 0) {
                    continue;
                }
                int from = i + mark.length() + 1;
                int to = p.lastIndexOf('.');
                return from < to ? p.substring(from, to) : null;
            }
            return null;
        } catch (Throwable ignore) {
            return null;
        }
    }

    /**
     * 是否位于项目目录下（标品副本必须来自 NCHOME，不能是项目里的文件）。
     */
    private static boolean isUnderProject(Project project, VirtualFile f) {
        if (project == null || f == null) {
            return false;
        }
        try {
            String base = project.getBasePath();
            if (base == null) {
                return false;
            }
            String bp = normalize(base);
            while (bp.endsWith("/") && bp.length() > 1) {
                bp = bp.substring(0, bp.length() - 1);
            }
            String fp = normalize(f.getPath()).toLowerCase();
            String bpLower = bp.toLowerCase();
            return fp.equals(bpLower) || fp.startsWith(bpLower + "/");
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static String normalize(String path) {
        return path == null ? "" : path.replace('\\', '/');
    }
}

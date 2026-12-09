package com.air.nc5dev.util;

import com.air.nc5dev.ui.actionurlsearch.ActionResultListTable;
import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「标品类」文件索引：项目源码里的某个文件，去 NCHOME 里找出它的标品副本。 <br>
 * 三条查找路径，任一命中即返回，结果去重：<br>
 * 1) NCHOME 源码索引（本次新增的核心兜底）：按「源码根相对路径   文件名」在 NCHOME modules * src 下查找，
 * 不依赖 IDEA 的 module 名，也不依赖 NC5 的 hotwebs 散装 class 目录，适用于 NC6 / BIP2505；<br>
 * 2) 路径映射：遍历 NCHOME/modules 下所有模块目录，按多种布局探测（module 名匹配优先，其余兜底）；<br>
 * 3) 类名搜索 findClass：.java 且能算全限定类名时，作为补充（主要找已加入项目依赖库的 jar 内 class）。<br>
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
    /*** 索引时跳过的二进制/归档后缀（其余都当文本源码索引，覆盖任意文件类型） ***/
    private static final Set<String> SKIP_EXT = new HashSet<>(Arrays.asList(
            ".jar", ".class", ".zip", ".war", ".ear", ".tar", ".gz", ".7z", ".rar",
            ".png", ".jpg", ".jpeg", ".gif", ".bmp", ".ico", ".svg", ".psd",
            ".pdf", ".exe", ".dll", ".so", ".dylib", ".bin", ".dat", ".db", ".mdb"));
    /*** 索引时跳过的构建/版本控制目录名 ***/
    private static final Set<String> SKIP_DIR = new HashSet<>(Arrays.asList(
            ".git", ".svn", ".idea", "target", "out", "build", "node_modules", "classes"));
    /*** 单个 NCHOME 索引的文件数上限，防止异常庞大的安装目录拖垮首屏 ***/
    private static final int MAX_INDEX_FILES = 120000;
    /*** 索引递归深度上限 ***/
    private static final int MAX_INDEX_DEPTH = 14;
    /*** 单个查询最多采纳的候选副本数，避免同名文件过多造成误报刷屏 ***/
    private static final int MAX_HITS_PER_QUERY = 20;

    /*** 本次查找是否整体失败；供缓存写入方区分「非标品」与「识别失败」。 ***/
    private static final ThreadLocal<Boolean> LAST_FIND_FAILED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /*** NCHOME 源码索引缓存：key = NCHOME 绝对路径；一次会话只建一次，配置变更由 clearHomeIndex() 清。 ***/
    private static final ConcurrentHashMap<String, HomeIndex> HOME_INDEXES = new ConcurrentHashMap<>();
    /*** 一次性日志去重标记，避免 NCHOME 未配置等提示在项目树重绘时刷屏 ***/
    private static final Set<String> WARNED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /**
     * NCHOME 源码索引：文件名 / 相对路径 → 候选文件（存 File，命中时才转 VirtualFile，构建快）。
     */
    private static final class HomeIndex {
        final Map<String, List<File>> byFileName = new ConcurrentHashMap<>();
        final Map<String, List<File>> byRelPath = new ConcurrentHashMap<>();
        int fileCount = 0;
        int moduleCount = 0;

        void add(String fileName, String relPath, File file) {
            byFileName.computeIfAbsent(fileName.toLowerCase(), k -> new ArrayList<>()).add(file);
            String rel = normalizeRel(relPath);
            if (rel != null && !rel.isEmpty()) {
                byRelPath.computeIfAbsent(rel, k -> new ArrayList<>()).add(file);
            }
            fileCount++;
        }
    }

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
     * 找出项目文件在 NCHOME 里的标品副本（核心实现）。
     * 索引命中 → 路径映射 → 类名搜索，三路结果合并去重，任一命中即视为标品。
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
            String[] relRoot = calcRelRoot(project, projectFile);

            File home = ProjectNCConfigUtil.getNCHome(project);
            HomeIndex index = null;
            if (home != null && home.isDirectory()) {
                index = getHomeIndex(home);
            } else {
                warnOnce("nchome-missing-" + project.getBasePath(),
                        "标品识别: NCHOME 目录无效(未配置或不存在), home="
                                + (home == null ? "null" : home.getPath()));
            }

            // 1) NCHOME 源码索引兜底：BIP2505 / NC6 标品源码都在 modules/*/src 下，最可靠
            if (index != null && relRoot != null) {
                addIndexed(result, project, index, relRoot[1], name);
            }

            // 2) 路径映射：遍历所有模块目录、多布局探测（不再要求 module 名精确匹配）
            addAll(result, findByPathMapping(project, projectFile, home), project);

            // 3) 上面都没命中才走重量级的类名/PSI 搜索（找加入依赖库的 jar 内 class）
            if (result.isEmpty() && javaWithFqn) {
                try {
                    Collection<VirtualFile> fs = ActionResultListTable.findClass(project, fqn, true, false, false);
                    addAll(result, fs, project);
                } catch (Throwable e) {
                    LogUtil.error("标品类名搜索失败: " + fqn, e);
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
     * 清空 NCHOME 源码索引缓存，供配置变更后的手动刷新入口调用。
     */
    public static void clearHomeIndex() {
        HOME_INDEXES.clear();
        WARNED.clear();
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
        String[] rr = calcRelRoot(project, projectFile);
        if (rr == null) {
            return projectFile.getName();
        }
        return rr[0] == null || rr[0].isEmpty() ? rr[1] : rr[0] + "/" + rr[1];
    }

    /**
     * 计算 {源码根名, 相对路径}，相对路径统一用 / 且去掉源码根本身。
     */
    private static String[] calcRelRoot(Project project, File projectFile) {
        return calcRelRoot(project, projectFile == null ? null : projectFile.getPath(), null);
    }

    private static String[] calcRelRoot(Project project, VirtualFile projectFile) {
        return calcRelRoot(project, projectFile == null ? null : projectFile.getPath(), projectFile);
    }

    private static String[] calcRelRoot(Project project, String path, VirtualFile vf) {
        String p = normalize(path);
        if (p.isEmpty()) {
            return null;
        }
        try {
            VirtualFile file = vf;
            if (file == null && project != null) {
                file = LocalFileSystem.getInstance().findFileByIoFile(new File(path));
            }
            VirtualFile root = (file == null || project == null) ? null
                    : ProjectFileIndex.getInstance(project).getSourceRootForFile(file);
            if (root != null) {
                String rp = normalize(root.getPath());
                if (p.startsWith(rp + "/")) {
                    return new String[]{root.getName(), p.substring(rp.length() + 1)};
                }
            }
        } catch (Throwable ignore) {
        }
        String[] guessed = guessRelative(path);
        return guessed == null ? new String[]{"", new File(path).getName()} : guessed;
    }

    /**
     * 路径映射兜底：遍历 NCHOME/modules 下所有模块目录，按多种布局探测候选文件。 <br>
     * IDEA 的 module 名往往与 NCHOME 模块目录名不一致（BIP2505 尤其如此），
     * 因此只对同名模块优先排序，其余模块一律兜底参与查找。
     */
    private static Collection<VirtualFile> findByPathMapping(Project project, VirtualFile projectFile, File home) {
        LinkedHashSet<VirtualFile> result = new LinkedHashSet<>();
        try {
            if (home == null || !home.isDirectory()) {
                return result;
            }
            String[] rr = calcRelRoot(project, projectFile);
            if (rr == null || rr[1] == null || rr[1].isEmpty()) {
                return result;
            }
            String rel = rr[1].replace('/', File.separatorChar);

            File modules = new File(home, "modules");
            File[] mods = modules.listFiles(File::isDirectory);
            if (mods == null || mods.length == 0) {
                return result;
            }

            // IDEA module 名匹配优先，其余模块兜底（解决 module 名与 NCHOME 目录名不一致）
            String moduleName = null;
            try {
                Module m = ProjectFileIndex.getInstance(project).getModuleForFile(projectFile);
                moduleName = m == null ? null : m.getName();
            } catch (Throwable ignore) {
            }
            List<File> ordered = new ArrayList<>();
            if (moduleName != null) {
                for (File d : mods) {
                    if (moduleName.equals(d.getName())) {
                        ordered.add(d);
                    }
                }
            }
            for (File d : mods) {
                if (!ordered.contains(d)) {
                    ordered.add(d);
                }
            }

            // 覆盖 NC5 / NC6 / BIP 各种源码布局
            String rootLast = rr[0] == null ? "" : rr[0];
            String[] dirs = {rootLast, "src" + File.separator + rootLast,
                    "src" + File.separator + "public", "src" + File.separator + "client",
                    "src", "client", "public", "private", "META-INF", ""};
            LocalFileSystem lfs = LocalFileSystem.getInstance();
            for (File mod : ordered) {
                for (String d : dirs) {
                    File parent = (d == null || d.isEmpty()) ? mod : new File(mod, d);
                    File f = new File(parent, rel);
                    if (!f.isFile()) {
                        continue;
                    }
                    VirtualFile vf = lfs.refreshAndFindFileByIoFile(f);
                    if (vf != null && !isUnderProject(project, vf)) {
                        result.add(vf);
                    }
                    if (result.size() >= MAX_HITS_PER_QUERY) {
                        return result;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return result;
    }

    /**
     * 从 NCHOME 索引里按「相对路径」和「文件名」查候选副本。
     */
    private static void addIndexed(Collection<VirtualFile> out, Project project,
                                   HomeIndex index, String rel, String fileName) {
        String relKey = normalizeRel(rel);
        List<File> byRel = relKey == null ? null : index.byRelPath.get(relKey);
        List<File> byName = index.byFileName.get(fileName);
        if (byRel != null) {
            for (File f : byRel) {
                addFile(out, project, f);
            }
        }
        if (byName != null && out.size() < MAX_HITS_PER_QUERY) {
            for (File f : byName) {
                addFile(out, project, f);
                if (out.size() >= MAX_HITS_PER_QUERY) {
                    break;
                }
            }
        }
    }

    private static void addFile(Collection<VirtualFile> out, Project project, File f) {
        if (f == null || !f.isFile() || out.size() >= MAX_HITS_PER_QUERY) {
            return;
        }
        try {
            LocalFileSystem lfs = LocalFileSystem.getInstance();
            VirtualFile vf = lfs.findFileByIoFile(f);
            if (vf == null) {
                vf = lfs.refreshAndFindFileByIoFile(f);
            }
            if (vf != null && !isUnderProject(project, vf)) {
                out.add(vf);
            }
        } catch (Throwable ignore) {
        }
    }

    private static void addAll(Collection<VirtualFile> out, Collection<VirtualFile> in, Project project) {
        if (in == null) {
            return;
        }
        int added = 0;
        for (VirtualFile f : in) {
            if (f != null && !isUnderProject(project, f)) {
                out.add(f);
                if (++added >= MAX_HITS_PER_QUERY) {
                    break;
                }
            }
        }
    }

    /**
     * 获取（懒加载）NCHOME 源码索引：递归 NCHOME/modules/* 下所有模块目录，
     * 按文件名与源码根相对路径建立映射。一次会话只建一次，带文件数/深度上限保护。
     */
    private static HomeIndex getHomeIndex(File home) {
        String key = home.getAbsolutePath();
        HomeIndex idx = HOME_INDEXES.get(key);
        if (idx != null) {
            return idx;
        }
        synchronized (HOME_INDEXES) {
            idx = HOME_INDEXES.get(key);
            if (idx != null) {
                return idx;
            }
            idx = new HomeIndex();
            long t = System.currentTimeMillis();
            File modules = new File(home, "modules");
            File[] mods = modules.listFiles(File::isDirectory);
            if (mods != null) {
                idx.moduleCount = mods.length;
                Set<String> visited = new HashSet<>();
                for (File mod : mods) {
                    if (idx.fileCount >= MAX_INDEX_FILES) {
                        break;
                    }
                    indexTree(mod, "", idx, visited, 0);
                }
            }
            HOME_INDEXES.put(key, idx);
            LogUtil.output("标品索引就绪: home=" + home.getPath()
                    + ", 模块数=" + idx.moduleCount + ", 文件数=" + idx.fileCount
                    + ", 耗时=" + (System.currentTimeMillis() - t) + "ms");
            return idx;
        }
    }

    /**
     * 递归索引一个模块目录。relPrefix 为相对模块根的路径（用 / 分隔）。
     */
    private static void indexTree(File dir, String relPrefix, HomeIndex idx, Set<String> visited, int depth) {
        if (dir == null || depth > MAX_INDEX_DEPTH || idx.fileCount >= MAX_INDEX_FILES) {
            return;
        }
        if (!visited.add(dir.getAbsolutePath())) {
            return;
        }
        File[] fs = dir.listFiles();
        if (fs == null) {
            return;
        }
        for (File f : fs) {
            if (idx.fileCount >= MAX_INDEX_FILES) {
                return;
            }
            if (f.isDirectory()) {
                if (!SKIP_DIR.contains(f.getName().toLowerCase())) {
                    indexTree(f, relPrefix + f.getName() + "/", idx, visited, depth + 1);
                }
            } else if (f.isFile()) {
                String name = f.getName();
                int dot = name.lastIndexOf('.');
                if (dot >= 0 && SKIP_EXT.contains(name.substring(dot).toLowerCase())) {
                    continue;
                }
                idx.add(name, relPrefix + name, f);
            }
        }
    }

    /**
     * 一次性提示（按 key 去重），避免项目树重绘时刷屏。
     */
    private static void warnOnce(String key, String msg) {
        if (WARNED.add(key)) {
            LogUtil.info(msg);
        }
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
            String fp = normalize(f.getPath()).toLowerCase();

            // 关键：BIP/NC 开发环境的 NCHOME 常常就配置在项目目录内（如 <项目根>/nchome）。
            // 这类文件是「标品副本」而非「项目自己写的代码」，不能因为落在项目目录下就被剔除，
            // 否则 orgins 恒空、项目树/inlay 提示完全不出现。凡位于 NCHOME 目录下一律保留。
            File home = ProjectNCConfigUtil.getNCHome(project);
            if (home != null) {
                String hp = normalize(home.getAbsolutePath()).toLowerCase();
                while (hp.endsWith("/") && hp.length() > 1) {
                    hp = hp.substring(0, hp.length() - 1);
                }
                if (fp.equals(hp) || fp.startsWith(hp + "/")) {
                    return false;
                }
            }

            String base = project.getBasePath();
            if (base == null) {
                return false;
            }
            String bp = normalize(base);
            while (bp.endsWith("/") && bp.length() > 1) {
                bp = bp.substring(0, bp.length() - 1);
            }
            String bpLower = bp.toLowerCase();
            return fp.equals(bpLower) || fp.startsWith(bpLower + "/");
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static String normalize(String path) {
        return path == null ? "" : path.replace('\\', '/');
    }

    /**
     * 归一化相对路径：统一 /、去 ./ 前缀、去 src/ 与源码根前缀，转小写。
     */
    private static String normalizeRel(String rel) {
        if (rel == null) {
            return null;
        }
        String r = normalize(rel);
        while (r.startsWith("./")) {
            r = r.substring(2);
        }
        if (r.startsWith("src/")) {
            r = r.substring(4);
        }
        r = r.toLowerCase();
        for (String root : ROOT_LAST) {
            String p = root.toLowerCase() + "/";
            if (r.startsWith(p)) {
                r = r.substring(p.length());
                break;
            }
        }
        return r;
    }
}

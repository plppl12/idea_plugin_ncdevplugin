package com.air.nc5dev.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 先建立重命名计划（每项都带：原文件名 / 变更后文件名 / 所在目录），界面勾选后再逐项执行。 <br>
 * Plan first with all display info, then execute only the items the user checked.
 *
 * @author 唐粟 Email:209308343@qq.com
 */
public final class NcHomeClassRenames {
    public static final int LIMIT = 100_000;
    public static final String SUFFIX = ".idea_plugin_rename";

    private NcHomeClassRenames() {
    }

    /**
     * 扫描过程的统计信息，供界面解释「为什么一个都没匹配到」。 <br>
     * Scan counters so the UI can explain an empty result instead of showing a bare "no files" message.
     */
    public static final class ScanStats {
        /** 参与扫描的源码根数量 */
        public int sourceRoots;
        /** 扫描到的工程 java 源文件数量 */
        public int sourceFiles;
        /** HOME 里遍历到的候选 class/java 文件数量（命中包名判断之前） */
        public int homeCandidates;
        /** 最终命中（待重命名/可回滚）的文件数量 */
        public int matched;

        public void reset() {
            sourceRoots = 0;
            sourceFiles = 0;
            homeCandidates = 0;
            matched = 0;
        }
    }

    /**
     * 一个待处理文件
     */
    public static final class Item {
        private final Path file;
        private final Path root;
        private final String originalName;
        private final String newName;

        private Item(Path file, Path root, String originalName, String newName) {
            this.file = file;
            this.root = root;
            this.originalName = originalName;
            this.newName = newName;
        }

        /**
         * 当前磁盘上的文件
         */
        public Path file() {
            return file;
        }

        /**
         * modules / hotwebs / external 这个根目录，界面按它判断 client/public/private 部署层级
         */
        public Path root() {
            return root;
        }

        /**
         * 原文件名
         */
        public String originalName() {
            return originalName;
        }

        /**
         * 变更后文件名
         */
        public String newName() {
            return newName;
        }

        /**
         * 文件所在目录
         */
        public String directory() {
            Path parent = file.getParent();
            return parent == null ? "" : parent.toString();
        }

        /**
         * 变更后的完整路径
         */
        public Path target() {
            return file.resolveSibling(newName);
        }

        @Override
        public String toString() {
            return originalName + " -> " + newName + " (" + directory() + ")";
        }
    }

    /**
     * 扫描 HOME 得到待处理文件清单（不改任何文件）。
     *
     * @param home          NC HOME 根目录
     * @param sourceRoots   工程源码根目录 -> 包前缀，restore 时可以传空 Map
     * @param restore       true 表示回滚（找 *.idea_plugin_rename），false 表示重命名
     * @param checkCanceled 取消检查
     * @return 待处理文件清单
     */
    public static List<Item> planItems(Path home, Map<Path, String> sourceRoots, boolean restore,
                                       Runnable checkCanceled) throws IOException {
        return planItems(home, sourceRoots, restore, checkCanceled, null);
    }

    /**
     * 扫描 HOME 得到待处理文件清单（不改任何文件），并回填统计信息。
     *
     * @param stats 可为 null；非 null 时回填源码根/源文件/HOME 候选/命中数量
     */
    public static List<Item> planItems(Path home, Map<Path, String> sourceRoots, boolean restore,
                                       Runnable checkCanceled, ScanStats stats) throws IOException {
        if (stats != null) stats.reset();
        Map<String, Set<String>> sourcePackages = new HashMap<>();
        if (!restore) {
            int[] sourceFiles = {0};
            int[] sourceRootCount = {0};
            for (Map.Entry<Path, String> root : sourceRoots.entrySet()) {
                if (!Files.isDirectory(root.getKey())) continue;
                sourceRootCount[0]++;
                final Path sourceRoot = root.getKey();
                final String prefixValue = root.getValue();
                visit(sourceRoot, checkCanceled, file -> {
                    String name = file.getFileName().toString();
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".java")) return;
                    if (++sourceFiles[0] > LIMIT) throw new IOException("工程 Java 源文件超过 " + LIMIT + " 个");
                    Path relative = sourceRoot.relativize(file.getParent());
                    String packagePath = relative.toString().replace(File.separatorChar, '/');
                    String prefix = prefixValue.replace('.', '/');
                    if (!prefix.isEmpty()) packagePath = packagePath.isEmpty() ? prefix : prefix + "/" + packagePath;
                    sourcePackages.computeIfAbsent(name.substring(0, name.length() - 5), ignored -> new HashSet<>())
                            .add(packagePath);
                });
            }
            if (stats != null) {
                stats.sourceRoots = sourceRootCount[0];
                stats.sourceFiles = sourceFiles[0];
            }
        }

        int[] candidates = {0};
        List<Item> plan = new ArrayList<>();
        for (String dir : List.of("modules", "hotwebs", "external")) {
            Path root = home.resolve(dir);
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) continue;
            visit(root, checkCanceled, file -> {
                String name = file.getFileName().toString();
                String newName;
                if (restore) {
                    if (!name.endsWith(SUFFIX)) return;
                    newName = name.substring(0, name.length() - SUFFIX.length());
                    if (!newName.endsWith(".class") && !newName.endsWith(".java")) return;
                } else {
                    if (!name.endsWith(".class") && !name.endsWith(".java")) return;
                    candidates[0]++;
                    if (!matches(root, file, name, sourcePackages)) return;
                    newName = name + SUFFIX;
                }
                if (plan.size() >= LIMIT) throw new IOException("待处理的 HOME 文件超过 " + LIMIT + " 个");
                plan.add(new Item(file, root, name, newName));
            });
        }
        if (stats != null) {
            stats.homeCandidates = candidates[0];
            stats.matched = plan.size();
        }
        return plan;
    }

    /**
     * 路径中若含被取消勾选的部署层级段则排除；没有这些段或全部勾选时保留。
     *
     * @param root           modules / hotwebs / external 根目录
     * @param file           文件
     * @param includeClient  是否包含 client 层
     * @param includePublic  是否包含 public 层
     * @param includePrivate 是否包含 private 层
     * @return true 表示允许
     */
    public static boolean segmentAllowed(Path root, Path file, boolean includeClient, boolean includePublic,
                                         boolean includePrivate) {
        Path relative = root.relativize(file);
        String rel = relative.toString().replace(File.separatorChar, '/').toLowerCase(Locale.ROOT);
        String rootName = root.getFileName() == null ? ""
                : root.getFileName().toString().toLowerCase(Locale.ROOT);

        // 先认显式目录段（老 HOME 的 modules/xxx/client|public|private/classes）。
        // 只看 classes 之前的段，避免把 nc.client 这类包名误判成部署层级。
        String beforeClasses = rel;
        int classesAt = rel.indexOf("/classes/");
        if (classesAt >= 0) {
            beforeClasses = rel.substring(0, classesAt);
        }
        if (hasSegment(beforeClasses, "client") && !includeClient) return false;
        if (hasSegment(beforeClasses, "private") && !includePrivate) return false;
        if (hasSegment(beforeClasses, "public") && !includePublic) return false;

        // NC HOME 实际布局（用户确认）：
        //   hotwebs/xxx/WEB-INF/classes        -> client
        //   modules/xxx/client/classes         -> client
        //   modules/xxx/classes                -> public
        //   modules/xxx/META-INF/classes       -> private
        //   external/classes                   -> public（兜底）
        boolean client = "hotwebs".equals(rootName)
                || beforeClasses.contains("/web-inf")
                || hasSegment(beforeClasses, "client");
        boolean priv = hasSegment(beforeClasses, "private")
                || hasSegment(beforeClasses, "meta-inf");
        if (client) return includeClient;
        if (priv) return includePrivate;
        // modules/xxx/classes、external 以及无法识别的目录归入 public。
        return includePublic;
    }

    private static boolean hasSegment(String lowerSlashPath, String segment) {
        if (lowerSlashPath.isEmpty()) {
            return false;
        }
        return lowerSlashPath.equals(segment)
                || lowerSlashPath.startsWith(segment + "/")
                || lowerSlashPath.contains("/" + segment + "/")
                || lowerSlashPath.endsWith("/" + segment);
    }

    /**
     * 执行清单里的文件重命名/回滚。
     *
     * @param plan          要处理的文件
     * @param checkCanceled 取消检查
     * @param progress      进度回调（当前处理的文件）
     * @param error         单个文件失败回调
     * @return 成功数量
     */
    public static int apply(List<Item> plan, Runnable checkCanceled, Consumer<Path> progress,
                            Consumer<IOException> error) {
        int changed = 0;
        for (Item item : plan) {
            checkCanceled.run();
            progress.accept(item.file());
            try {
                // 不覆盖原文件或备份。 Never overwrite an original file or a previous backup.
                Files.move(item.file(), item.target());
                changed++;
            } catch (IOException e) {
                error.accept(e);
            }
        }
        return changed;
    }

    private static boolean matches(Path root, Path file, String name, Map<String, Set<String>> sourcePackages) {
        String simpleName = name.substring(0, name.lastIndexOf('.'));
        int nested = simpleName.indexOf('$');
        String directory = root.relativize(file.getParent()).toString().replace(File.separatorChar, '/');
        String marker = "/classes/";
        String candidate = "/" + directory + "/";
        int classRoot = candidate.indexOf(marker);
        if (classRoot >= 0) {
            directory = candidate.substring(classRoot + marker.length());
            if (directory.endsWith("/")) directory = directory.substring(0, directory.length() - 1);
            return sourcePackages.getOrDefault(simpleName, Set.of()).contains(directory)
                    || nested > 0 && sourcePackages.getOrDefault(simpleName.substring(0, nested), Set.of())
                    .contains(directory);
        }
        // 旧 HOME 也可能直接放置包目录，按完整路径后缀匹配。 Older layouts may place packages directly under the module.
        final String packagePath = directory;
        return suffixMatches(sourcePackages.get(simpleName), packagePath)
                || nested > 0 && suffixMatches(sourcePackages.get(simpleName.substring(0, nested)), packagePath);
    }

    private static boolean suffixMatches(Set<String> packages, String directory) {
        return packages != null && packages.stream().anyMatch(path -> path.equals(directory)
                || !path.isEmpty() && directory.endsWith("/" + path));
    }

    private static void visit(Path root, Runnable checkCanceled, FileVisitor visit) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                checkCanceled.run();
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                checkCanceled.run();
                if (attrs.isRegularFile()) visit.accept(file);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private interface FileVisitor {
        void accept(Path file) throws IOException;
    }
}

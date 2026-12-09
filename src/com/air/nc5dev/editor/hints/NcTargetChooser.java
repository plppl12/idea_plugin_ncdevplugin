package com.air.nc5dev.editor.hints;

import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import java.awt.Component;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * 「一个类/文件对应多个目标文件」时的跳转工具。 <br>
 * 只有一个目标 → 直接打开；多个目标 → 弹 IDEA 标准的列表选择框，选哪个开哪个。 <br>
 * 顺便提供文件 MD5 计算（标品类识别用来判断"和 HOME 里的文件内容一样"）。
 */
public final class NcTargetChooser {

    private NcTargetChooser() {
    }

    /**
     * 一个可跳转目标。
     */
    public static final class Target {
        private final VirtualFile file;
        /**
         * 原始路径。NCHOME 在项目外、文件没进 VFS 或路径在 jar 里时 file 可能为 null，
         * 这时保留 path，由 {@link NcTargetChooser#open} 在后台线程刷新 VFS 再解析并打开
         * （EDT 上做 VFS 写刷新会抛 "Write-unsafe context!"）。
         */
        private final String path;
        private final int row;
        private final int column;
        private final String title;
        private final String detail;

        public Target(@NotNull VirtualFile file, int row, int column, @NotNull String title, @Nullable String detail) {
            this(file, file.getPath(), row, column, title, detail);
        }

        public Target(@Nullable VirtualFile file, @NotNull String path, int row, int column,
                      @NotNull String title, @Nullable String detail) {
            this.file = file;
            this.path = path;
            this.row = row;
            this.column = column;
            this.title = title;
            this.detail = detail;
        }

        @Nullable
        public VirtualFile getFile() {
            return file;
        }

        @NotNull
        public String getPath() {
            return path;
        }

        public int getRow() {
            return row;
        }

        public int getColumn() {
            return column;
        }

        @NotNull
        public String getTitle() {
            return title;
        }

        @Nullable
        public String getDetail() {
            return detail;
        }

        @NotNull
        public String displayText() {
            return detail == null || detail.isEmpty() ? title : title + "    " + detail;
        }
    }

    /**
     * 打开目标；多个时弹出 IDEA 标准列表让用户选。
     */
    public static void openOrChoose(@Nullable Project project, @NotNull String title,
                                    @Nullable Collection<Target> targets) {
        if (project == null || project.isDisposed()) {
            return;
        }
        if (CollUtil.isEmpty(targets)) {
            // 以前只写 infoAndHide 静默日志，用户点了完全看不到反馈 → 误以为"点击没反应"
            ProjectUtil.errorNotification("没有找到可跳转的目标文件，请检查 NC Home 路径配置。", project);
            LogUtil.infoAndHide("没有找到可跳转的目标文件。");
            return;
        }
        List<Target> list = new ArrayList<>(targets);
        if (list.size() == 1) {
            open(project, list.get(0));
            return;
        }

        JBPopup popup = JBPopupFactory.getInstance()
                .createPopupChooserBuilder(list)
                .setTitle(title)
                .setRenderer(renderer())
                .setItemChosenCallback(target -> open(project, target))
                .createPopup();
        popup.showInFocusCenter();
    }

    public static void open(@Nullable Project project, @Nullable Target target) {
        if (project == null || project.isDisposed() || target == null) {
            return;
        }
        VirtualFile file = target.getFile();
        if (file != null && file.isValid()) {
            // 文件已在 VFS 且有效：走原来的打开逻辑，不引入后台任务
            ProjectUtil.openFile(project, file, target.getRow(), target.getColumn());
            return;
        }

        // file 解析不到（NCHOME 在项目外、文件未进 VFS、路径在 jar 里等）：
        // EDT 上不能做 VFS 写刷新（2020.3+ 会抛 "Write-unsafe context!"），
        // 所以丢到 Task.Backgroundable 的后台线程刷新并解析，解析完在 onSuccess()（EDT）里精确定位打开。
        // 实在找不到给用户可见提示，不再静默"点了没反应"。
        final String path = target.getPath();
        if (path == null || path.isEmpty()) {
            ProjectUtil.errorNotification("配置文件路径为空，无法打开。", project);
            LogUtil.infoAndHide("配置文件路径为空，无法打开。");
            return;
        }
        final int row = target.getRow();
        final int column = target.getColumn();
        new Task.Backgroundable(project, "定位 NC 配置文件...", false) {
            /** run() 在后台线程写入，onSuccess() 在 EDT 读取，用 volatile 保证可见性。 */
            private volatile VirtualFile resolved = null;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                // 后台线程允许 VFS 写刷新，这里把文件刷进 VFS 并解析出来
                resolved = resolveForNavigation(path);
            }

            @Override
            public void onSuccess() {
                // IDEA 保证 onSuccess() 在 EDT 回调，可以安全打开编辑器 / 弹通知
                if (project.isDisposed()) {
                    return;
                }
                VirtualFile vf = resolved;
                if (vf != null && vf.isValid()) {
                    navigate(project, vf, row, column);
                } else {
                    ProjectUtil.errorNotification("找不到配置文件：" + path, project);
                    LogUtil.infoAndHide("找不到配置文件：" + path);
                }
            }
        }.queue();
    }

    /**
     * 后台线程把路径解析成 VirtualFile：先纯读查找，找不到再刷新 VFS（后台线程允许写刷新），
     * 最后兜底 jar 内路径。任何异常都吞掉并返回 null，由调用方给出可见提示。
     */
    @Nullable
    private static VirtualFile resolveForNavigation(@NotNull String path) {
        File ioFile = new File(path);

        // 1. 先在 VFS 里纯读查找（已在 VFS 的工程内文件走这里）
        try {
            VirtualFile vf = VirtualFileManager.getInstance().findFileByNioPath(ioFile.toPath());
            if (vf != null && vf.isValid()) {
                return vf;
            }
        } catch (Throwable ignore) {
            // 不是本地文件路径 → 继续试刷新
        }

        // 2. NCHOME 在项目外、文件第一次没进 VFS → 后台线程刷新一次再找（EDT 上做会抛异常）
        try {
            VirtualFile vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(ioFile);
            if (vf != null && vf.isValid()) {
                return vf;
            }
        } catch (Throwable ignore) {
            // 刷新失败 → 继续试 jar 路径
        }

        // 3. jar 内配置：xx.jar/yyconfig/... → jar://xx.jar!/yyconfig/...
        String jarPath = path.replace('\\', '/');
        int separator = jarPath.toLowerCase(Locale.ROOT).indexOf(".jar/");
        if (separator >= 0) {
            try {
                VirtualFile jar = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(new File(jarPath.substring(0, separator + 4)));
                VirtualFile root = jar == null ? null : com.intellij.openapi.vfs.JarFileSystem.getInstance().getJarRootForLocalFile(jar);
                VirtualFile vf = root == null ? null : root.findFileByRelativePath(jarPath.substring(separator + 5));
                if (vf != null && vf.isValid()) {
                    return vf;
                }
            } catch (Throwable ignore) {
                // URL 不合法 → 返回 null
            }
        }
        return null;
    }

    /**
     * 在 EDT 打开并定位到行/列。带行列 navigate 失败就退化成不带行列的打开方式，
     * 都失败才给用户可见提示（参照 NcActionInlayHintProvider#open）。
     * row/column 都是 0-based，这里不做 +1。
     */
    private static void navigate(@NotNull Project project, @NotNull VirtualFile vf, int row, int column) {
        int line = Math.max(row, 0);
        int col = Math.max(column, 0);
        try {
            // 走 ProjectUtil.openFile：内部已包含未知 FileType 强制映射、openTextEditor 兜底
            // 和失败可见提示，避免这条后台解析路径绕过 openFile0 的修复。
            ProjectUtil.openFile(project, vf, line, col);
        } catch (Throwable ignore) {
            // 带行列定位失败就退化成不带行列的打开方式，别让点击完全没反应
            try {
                ProjectUtil.openFile(project, vf, -1, -1);
            } catch (Throwable ignore2) {
                ProjectUtil.errorNotification("打开配置文件失败：" + vf.getPath(), project);
                LogUtil.error(ignore2.getMessage(), ignore2);
            }
        }
    }

    private static ListCellRenderer<? super Target> renderer() {
        return new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Target) {
                    label.setText(((Target) value).displayText());
                    label.setToolTipText(((Target) value).getPath());
                }
                return label;
            }
        };
    }

    /**
     * 计算文件 MD5；jar 内文件 / 不存在 / 读失败返回 null。
     */
    @Nullable
    public static String md5(@Nullable VirtualFile file) {
        if (file == null || !file.isValid() || !file.isInLocalFileSystem()) {
            return null;
        }
        return md5(new File(file.getPath()));
    }

    @Nullable
    public static String md5(@Nullable File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) {
                digest.update(buf, 0, len);
            }
            return toHex(digest.digest());
        } catch (Throwable ignore) {
            return null;
        }
    }

    @NotNull
    public static String toHex(@NotNull byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            String hex = Integer.toHexString(b & 0xFF);
            if (hex.length() == 1) {
                sb.append('0');
            }
            sb.append(hex);
        }
        return sb.toString();
    }

    /**
     * 两个文件内容是否完全一致（MD5 相同）。任一方算不出来就返回 false。
     */
    public static boolean sameContent(@Nullable VirtualFile a, @Nullable VirtualFile b) {
        String md5A = md5(a);
        if (md5A == null) {
            return false;
        }
        return md5A.equals(md5(b));
    }
}

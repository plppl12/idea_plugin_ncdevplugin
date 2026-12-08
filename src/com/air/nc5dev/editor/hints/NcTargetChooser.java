package com.air.nc5dev.editor.hints;

import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.vfs.VirtualFile;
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
         * 这时用 path 字符串兜底打开（ProjectUtil 的字符串重载会再解析一次，还找不到就用系统默认程序）。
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
            ProjectUtil.openFile(project, file, target.getRow(), target.getColumn());
            return;
        }
        // file 解析不到（NCHOME 在项目外、文件未进 VFS、路径在 jar 里等）→
        // 用原始路径兜底：字符串重载会再解析一次，还找不到就用系统默认程序打开，至少不会"点了没反应"
        String path = target.getPath();
        if (path != null && !path.isEmpty()) {
            try {
                ProjectUtil.openFile(project, path, target.getRow(), target.getColumn());
            } catch (Throwable error) {
                ProjectUtil.errorNotification("打开配置文件失败：" + path, project);
                LogUtil.error(error.getMessage(), error);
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

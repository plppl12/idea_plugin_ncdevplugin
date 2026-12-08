package com.air.nc5dev.util;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 统一的文件/目录选择入口：统一父窗口、标题、初始目录和扩展名过滤。 <br>
 * Central file/directory pickers: consistent parent window, title, start directory and extension filter. <br>
 * <br>
 * 目的：替代散落各处的 {@code new JFileChooser(...)}，避免出现 {@code showOpenDialog(null)}
 * 导致弹框不居中、被主窗口遮挡，以及各处扩展名过滤写法不一致的问题。
 */
public final class FilePickUtil {
    private FilePickUtil() {
    }

    /** 选择一个目录；取消返回 null。 */
    public static Path chooseDirectory(Component parent, String title, File initial) {
        JFileChooser chooser = chooser(title, initial);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        return approve(chooser.showSaveDialog(parent)) ? path(chooser.getSelectedFile()) : null;
    }

    /** 以"打开"语义选择目录；取消返回 null。 */
    public static Path chooseOpenDirectory(Component parent, String title, File initial) {
        JFileChooser chooser = chooser(title, initial);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        return approve(chooser.showOpenDialog(parent)) ? path(chooser.getSelectedFile()) : null;
    }

    /** 选择一个文件；取消返回 null。extensions 为空时不加过滤。 */
    public static Path chooseFile(Component parent, String title, File initial, String description,
                                  String... extensions) {
        return chooseFile(parent, title, initial, description, null, extensions);
    }

    /** 同上，允许调用方在弹出前追加配置（例如按右键上下文预选文件）。 */
    public static Path chooseFile(Component parent, String title, File initial, String description,
                                  Consumer<JFileChooser> configure, String... extensions) {
        JFileChooser chooser = fileChooser(title, initial, description, extensions);
        chooser.setMultiSelectionEnabled(false);
        if (configure != null) configure.accept(chooser);
        return approve(chooser.showOpenDialog(parent)) ? path(chooser.getSelectedFile()) : null;
    }

    /** 选择多个文件；取消返回空列表。 */
    public static List<Path> chooseFiles(Component parent, String title, File initial, String description,
                                         String... extensions) {
        return chooseFiles(parent, title, initial, description, null, extensions);
    }

    /** 同上，允许调用方在弹出前追加配置（例如按右键上下文预选文件）。 */
    public static List<Path> chooseFiles(Component parent, String title, File initial, String description,
                                         Consumer<JFileChooser> configure, String... extensions) {
        JFileChooser chooser = fileChooser(title, initial, description, extensions);
        chooser.setMultiSelectionEnabled(true);
        if (configure != null) configure.accept(chooser);
        List<Path> result = new ArrayList<>();
        if (!approve(chooser.showOpenDialog(parent))) return result;
        for (File file : chooser.getSelectedFiles()) {
            Path path = path(file);
            if (path != null) result.add(path);
        }
        return result;
    }

    /** 选择保存文件；取消返回 null。文件名缺少目标扩展名时自动补齐。 */
    public static Path chooseSaveFile(Component parent, String title, File initialFile, String description,
                                      String... extensions) {
        JFileChooser chooser = fileChooser(title, initialFile == null ? null : initialFile.getParentFile(),
                description, extensions);
        if (initialFile != null) chooser.setSelectedFile(initialFile);
        if (!approve(chooser.showSaveDialog(parent))) return null;
        return withExtension(path(chooser.getSelectedFile()), extensions);
    }

    /** 给路径补齐扩展名（已有任意一个目标扩展名时保持原样）。 */
    public static Path withExtension(Path path, String... extensions) {
        if (path == null || extensions == null || extensions.length == 0) return path;
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        for (String extension : extensions) {
            String suffix = extension.startsWith(".") ? extension : "." + extension;
            if (name.endsWith(suffix.toLowerCase(Locale.ROOT))) return path;
        }
        String suffix = extensions[0].startsWith(".") ? extensions[0] : "." + extensions[0];
        return path.resolveSibling(path.getFileName() + suffix);
    }

    private static JFileChooser fileChooser(String title, File initial, String description, String... extensions) {
        JFileChooser chooser = chooser(title, initial);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        if (extensions != null && extensions.length > 0) {
            chooser.setFileFilter(new FileNameExtensionFilter(
                    description == null || description.isBlank() ? String.join(" / ", extensions) : description,
                    extensions));
            chooser.setAcceptAllFileFilterUsed(false);
        }
        return chooser;
    }

    private static JFileChooser chooser(String title, File initial) {
        JFileChooser chooser = new JFileChooser();
        if (title != null && !title.isBlank()) chooser.setDialogTitle(title);
        File start = startDirectory(initial);
        if (start != null) chooser.setCurrentDirectory(start);
        return chooser;
    }

    /**
     * 初始目录：传目录用它本身，传文件用其所在目录；不存在的路径向上回溯到最近的已存在目录。
     */
    private static File startDirectory(File initial) {
        File current = initial;
        if (current != null && current.isFile()) current = current.getParentFile();
        while (current != null && !current.isDirectory()) current = current.getParentFile();
        return current;
    }

    private static boolean approve(int result) {
        return result == JFileChooser.APPROVE_OPTION;
    }

    private static Path path(File file) {
        return file == null ? null : file.toPath().toAbsolutePath().normalize();
    }

    /** 目录是否可写；选择前提示用。 */
    public static boolean isWritableDirectory(File directory) {
        return directory != null && Files.isDirectory(directory.toPath()) && Files.isWritable(directory.toPath());
    }
}

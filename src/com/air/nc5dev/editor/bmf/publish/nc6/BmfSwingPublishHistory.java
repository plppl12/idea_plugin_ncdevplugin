package com.air.nc5dev.editor.bmf.publish.nc6;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * NC6 重量端发布的本地历史（对应 NCC 的 BmfLcdpPublish 历史机制）。
 *
 * <p>每次点“执行发布”/“生成文件”时把整张表单的填写快照写到输出目录下的
 * {@code .nc-swing-publish-history/<时间戳>/swing.properties}；弹框打开时默认载入最新一条，
 * 也可在“本地发布记录”页里选中任意一条载入。只存界面填写，不碰发布产物。</p>
 */
final class BmfSwingPublishHistory {
    static final String FORMAT = "1";
    private static final String DIR = ".nc-swing-publish-history";
    private static final String RECORD = "swing.properties";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuu_MM_dd_HH_mm_ss");

    private BmfSwingPublishHistory() {
    }

    static final class History {
        final Path directory;
        final String stamp;
        final Properties properties;

        History(Path directory, String stamp, Properties properties) {
            this.directory = directory;
            this.stamp = stamp;
            this.properties = properties;
        }

        String code() {
            return properties.getProperty("code", "");
        }

        @Override
        public String toString() {
            String code = code();
            return code.isEmpty() ? stamp : stamp + "  ·  " + code;
        }
    }

    /** 读取输出目录下全部历史，按时间戳倒序（最新在前）。目录不存在或读失败时返回空列表。 */
    static List<History> history(Path output) {
        if (output == null) {
            return List.of();
        }
        Path root = output.resolve(DIR);
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<History> result = new ArrayList<>();
        try (Stream<Path> directories = Files.list(root)) {
            List<Path> sorted = directories.filter(Files::isDirectory)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString())).collect(Collectors.toList());
            for (Path directory : sorted) {
                String name = directory.getFileName().toString();
                if (!name.matches("[0-9]{4}_[0-9]{2}_[0-9]{2}_[0-9]{2}_[0-9]{2}_[0-9]{2}")) {
                    continue;
                }
                Path record = directory.resolve(RECORD);
                if (!Files.isRegularFile(record)) {
                    continue;
                }
                Properties properties = new Properties();
                try (var reader = Files.newBufferedReader(record, StandardCharsets.UTF_8)) {
                    properties.load(reader);
                } catch (IOException unreadable) {
                    continue;
                }
                if (!FORMAT.equals(properties.getProperty("format", FORMAT))
                        || !output.toString().equals(properties.getProperty("output"))) {
                    continue;
                }
                result.add(new History(directory, name, properties));
            }
        } catch (IOException unavailable) {
            return List.of();
        }
        result.sort(Comparator.comparing((History history) -> history.stamp).reversed());
        return List.copyOf(result);
    }

    /** 保存一份表单快照；同一秒重复发布时追加序号避免覆盖。 */
    static Path save(Path output, Properties properties) throws IOException {
        Path root = output.resolve(DIR);
        Files.createDirectories(root);
        String stamp = LocalDateTime.now().format(STAMP);
        Path directory = root.resolve(stamp);
        for (int suffix = 2; Files.exists(directory); suffix++) {
            directory = root.resolve(stamp + "_" + suffix);
        }
        Files.createDirectory(directory);
        properties.setProperty("format", FORMAT);
        properties.setProperty("output", output.toString());
        Path temporary = Files.createTempFile(directory, "swing-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, null);
            }
            Files.move(temporary, directory.resolve(RECORD), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return directory;
    }
}

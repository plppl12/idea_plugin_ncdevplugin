package com.air.nc5dev.editor.bmf.publish.ncc;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * NCC 三个发布入口的本地历史存储：固定写到项目 base 路径下
 * {@code .idea/ncc-publish-history.json}，不再写到输出目录的 script 时间戳目录里。
 *
 * <p>每个 JSON 元素是一条发布快照，至少包含 stamp / kind / component / historyFormat
 * 以及还原 {@link BmfLcdpPlan.Settings} 需要的全部字段。官方发布记录仍走数据库历史表，
 * 这里是弹框「本地发布记录」页用的本地快照，两者互不影响。</p>
 */
public final class BmfLcdpPublishHistory {
    public static final String FORMAT = "2";
    private static final String IDEA_DIR = ".idea";
    private static final String FILE = "ncc-publish-history.json";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuu_MM_dd_HH_mm_ss");

    private BmfLcdpPublishHistory() {
    }

    public static Path historyFile(Path projectBase) {
        if (projectBase == null) {
            return null;
        }
        return projectBase.resolve(IDEA_DIR).resolve(FILE);
    }

    /** 读取全部本地历史，按 stamp 倒序（最新在前）。文件不存在或读失败时返回空列表。 */
    public static List<Properties> records(Path projectBase) {
        Path file = historyFile(projectBase);
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) {
                return List.of();
            }
            JSONObject root = JSON.parseObject(text);
            if (root == null || !FORMAT.equals(root.getString("format"))) {
                return List.of();
            }
            JSONArray array = root.getJSONArray("records");
            if (array == null) {
                return List.of();
            }
            List<Properties> result = new ArrayList<>();
            for (int i = 0; i < array.size(); i++) {
                JSONObject item = array.getJSONObject(i);
                if (item == null) {
                    continue;
                }
                JSONObject values = item.getJSONObject("properties");
                if (values == null) {
                    continue;
                }
                Properties properties = new Properties();
                for (Map.Entry<String, Object> entry : values.entrySet()) {
                    if (entry.getValue() != null) {
                        properties.setProperty(entry.getKey(), String.valueOf(entry.getValue()));
                    }
                }
                String stamp = item.getString("stamp");
                if (stamp != null && !stamp.isBlank()) {
                    properties.setProperty("stamp", stamp);
                }
                result.add(properties);
            }
            result.sort(Comparator.comparing((Properties properties) -> properties.getProperty("stamp", ""))
                    .reversed());
            return List.copyOf(result);
        } catch (Exception unreadable) {
            return List.of();
        }
    }

    /** 追加一条发布快照；同一秒重复发布时追加序号避免覆盖。 */
    public static Path save(Path projectBase, Properties properties) throws IOException {
        Path file = historyFile(projectBase);
        if (file == null) {
            throw new IOException("项目 base 路径为空，无法保存 NCC 本地发布历史");
        }
        Path idea = file.getParent();
        Files.createDirectories(idea);

        List<Properties> records = Files.isRegularFile(file) ? new ArrayList<>(records(projectBase)) : new ArrayList<>();
        String base = LocalDateTime.now().format(STAMP);
        String stamp = base;
        Set<String> used = new HashSet<>();
        for (Properties record : records) {
            used.add(record.getProperty("stamp", ""));
        }
        for (int suffix = 2; used.contains(stamp); suffix++) {
            stamp = base + "_" + suffix;
        }

        Properties copy = new Properties();
        for (String key : properties.stringPropertyNames()) {
            copy.setProperty(key, properties.getProperty(key, ""));
        }
        copy.setProperty("stamp", stamp);
        records.add(0, copy);

        JSONArray array = new JSONArray();
        for (Properties record : records) {
            JSONObject item = new JSONObject(true);
            item.put("stamp", record.getProperty("stamp", ""));
            JSONObject values = new JSONObject(true);
            for (String key : record.stringPropertyNames()) {
                values.put(key, record.getProperty(key, ""));
            }
            item.put("properties", values);
            array.add(item);
        }
        JSONObject root = new JSONObject(true);
        root.put("format", FORMAT);
        root.put("records", array);
        String json = JSON.toJSONString(root, SerializerFeature.PrettyFormat);

        Path temporary = Files.createTempFile(idea, "ncc-publish-history-", ".tmp");
        try {
            Files.writeString(temporary, json, StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return file;
    }
}

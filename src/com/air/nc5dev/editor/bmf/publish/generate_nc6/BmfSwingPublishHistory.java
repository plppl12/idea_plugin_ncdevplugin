package com.air.nc5dev.editor.bmf.publish.generate_nc6;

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
 * NC6 重量端发布的本地历史（对应 NCC 的 BmfLcdpPublish 历史机制）。
 *
 * <p>历史固定写到项目 base 路径下 {@code .idea/nc-swing-publish-history.json}，
 * 不再按输出目录分散存储。文件里是一个 JSON 数组，每条记录保存整张表单的填写快照；
 * 弹框打开时默认载入最新一条，也可在“本地发布记录”页里选中任意一条载入。
 * 只存界面填写，不碰发布产物。</p>
 */
public final class BmfSwingPublishHistory {
    public static final String FORMAT = "2";
    private static final String IDEA_DIR = ".idea";
    private static final String FILE = "nc-swing-publish-history.json";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuu_MM_dd_HH_mm_ss");

    private BmfSwingPublishHistory() {
    }

    public static final class History {
        public final String stamp;
        public final Properties properties;

        History(String stamp, Properties properties) {
            this.stamp = stamp;
            this.properties = properties;
        }

        String code() {
            return properties.getProperty("code", "");
        }

        /** 功能名称：第一页文本字段 name。 */
        String name() {
            return properties.getProperty("name", "");
        }

        /** 菜单编码：第一页参照字段 menuCode 的 key。 */
        String menuCode() {
            return properties.getProperty("menuCode", "");
        }

        /** 菜单名称：单据与模板页文本字段 menuName。 */
        String menuName() {
            return properties.getProperty("menuName", "");
        }

        @Override
        public String toString() {
            String code = code();
            return code.isEmpty() ? stamp : stamp + "  ·  " + code;
        }
    }

    /** 项目 base 路径下固定的历史文件路径。 */
    public static Path historyFile(Path projectBase) {
        if (projectBase == null) {
            return null;
        }
        return projectBase.resolve(IDEA_DIR).resolve(FILE);
    }

    /** 读取项目下全部历史，按时间戳倒序（最新在前）。文件不存在或读失败时返回空列表。 */
    public static List<History> history(Path projectBase) {
        Path file = historyFile(projectBase);
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        return readRecords(file);
    }

    private static List<History> readRecords(Path file) {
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
            List<History> result = new ArrayList<>();
            for (int i = 0; i < array.size(); i++) {
                JSONObject item = array.getJSONObject(i);
                if (item == null) {
                    continue;
                }
                String stamp = item.getString("stamp");
                JSONObject values = item.getJSONObject("properties");
                if (stamp == null || stamp.isBlank() || values == null) {
                    continue;
                }
                Properties properties = new Properties();
                for (Map.Entry<String, Object> entry : values.entrySet()) {
                    if (entry.getValue() != null) {
                        properties.setProperty(entry.getKey(), String.valueOf(entry.getValue()));
                    }
                }
                result.add(new History(stamp, properties));
            }
            result.sort(Comparator.comparing((History history) -> history.stamp).reversed());
            return List.copyOf(result);
        } catch (Exception unreadable) {
            return List.of();
        }
    }

    /** 把当前表单快照追加到固定 JSON 文件；同一秒重复发布时追加序号避免覆盖。 */
    public static Path save(Path projectBase, Properties properties) throws IOException {
        Path file = historyFile(projectBase);
        if (file == null) {
            throw new IOException("项目 base 路径为空，无法保存 NC6 本地发布历史");
        }
        Path idea = file.getParent();
        Files.createDirectories(idea);

        List<History> records = Files.isRegularFile(file) ? new ArrayList<>(readRecords(file)) : new ArrayList<>();
        String base = LocalDateTime.now().format(STAMP);
        String stamp = base;
        Set<String> used = new HashSet<>();
        for (History record : records) {
            used.add(record.stamp);
        }
        for (int suffix = 2; used.contains(stamp); suffix++) {
            stamp = base + "_" + suffix;
        }

        Properties copy = new Properties();
        for (String key : properties.stringPropertyNames()) {
            copy.setProperty(key, properties.getProperty(key, ""));
        }
        records.add(0, new History(stamp, copy));

        JSONArray array = new JSONArray();
        for (History record : records) {
            JSONObject item = new JSONObject(true);
            item.put("stamp", record.stamp);
            JSONObject values = new JSONObject(true);
            for (String key : record.properties.stringPropertyNames()) {
                values.put(key, record.properties.getProperty(key, ""));
            }
            item.put("properties", values);
            array.add(item);
        }
        JSONObject root = new JSONObject(true);
        root.put("format", FORMAT);
        root.put("records", array);
        String json = JSON.toJSONString(root, SerializerFeature.PrettyFormat);

        Path temporary = Files.createTempFile(idea, "nc-swing-publish-history-", ".tmp");
        try {
            Files.writeString(temporary, json, StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return file;
    }
}

package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.bmf.generation.BmfJavaOutput;
import com.air.nc5dev.editor.bmf.publish.generate_ncc_pc.BmfLcdpPcPages;
import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.editor.database.DatabaseTableBackup;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.parser.Feature;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.intellij.openapi.progress.ProgressIndicator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class BmfLcdpPublish {
    /**
     * 发布脚本目录名：年_月_日_时_分_秒（如 2026_12_08_21_23_07）。
     */
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuu_MM_dd_HH_mm_ss");
    public static final DateTimeFormatter NC_TIMESTAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private static final int SQL_TIMEOUT_SECONDS = 30;

    /* 界面查询 SQL：只用于插件读取目标库，不属于发布产物，因此内嵌在 Java 中而不是模板文件。
       只有发布最终生成的插入/更新数据库 SQL 与代码文件才走 templates。 */
    /**
     * NCC PC 代码定制：发布弹框"从官方记录导入"下拉的历史列表（表 cfy_history）。
     */
    private static String DESKTOP_HISTORY_SQL =
            "SELECT h.pk_history, COALESCE(a.code, h.pk_appregister), h.page_type, h.ts "
                    + "FROM cfy_history h LEFT JOIN sm_appregister a ON a.pk_appregister = h.pk_appregister "
                    + "WHERE h.componentid = ? AND COALESCE(h.dr, 0) = 0 ORDER BY h.ts DESC";
    /**
     * NCC 移动端发布：发布弹框"从官方记录导入"下拉的历史列表（表 cfy_mobile_history）。
     */
    private static String MOBILE_HISTORY_SQL =
            "SELECT h.pk_history, COALESCE(a.code, h.pk_appregister), h.page_type, h.ts "
                    + "FROM cfy_mobile_history h LEFT JOIN sm_appregister a ON a.pk_appregister = h.pk_appregister "
                    + "WHERE h.componentid = ? AND COALESCE(h.dr, 0) = 0 ORDER BY h.ts DESC";
    /**
     * NCC 参照发布：发布弹框"从官方记录导入"下拉的历史列表，合并 cfy_ref_config 与 cfy_ref_history。
     */
    private static String REF_HISTORY_SQL =
            "SELECT pk_config, code, name, ts FROM cfy_ref_config "
                    + "WHERE componentid = ? AND COALESCE(dr, 0) = 0 "
                    + "UNION ALL "
                    + "SELECT pk_history, NULL, NULL, ts FROM cfy_ref_history "
                    + "WHERE componentid = ? AND COALESCE(dr, 0) = 0 ORDER BY 4 DESC";

    /**
     * NCC PC 代码定制：在"从官方记录导入"里选中某条历史后，读取其 history_data 配置正文。
     */
    private static String DESKTOP_HISTORY_CONFIG_SQL =
            "SELECT history_data FROM cfy_history WHERE pk_history = ? AND componentid = ? "
                    + "AND COALESCE(dr, 0) = 0";

    /**
     * NCC 代码定制：点"从已发布应用新增"并选中应用后，读取该应用的名称/模块/组织类型/功能类型/上级菜单，
     * 用于回填发布弹框表单。与 BmfLcdpReferences.PUBLISHED_APP_SQL 不同：这里是选中后取详情，
     * 那边是按钮弹出参照列表；两者按 code 或 mdid 命中均已发布应用（apptype=1）。
     */
    private static String PUBLISHED_APP_SQL =
            "SELECT a.name, a.own_module, "
                    + "(SELECT c.code FROM sm_appregister c WHERE c.pk_appregister = a.parent_id "
                    + "AND COALESCE(c.dr, 0) = 0), "
                    + "a.orgtypecode, a.funtype, "
                    + "(SELECT CASE WHEN COUNT(DISTINCT m.parentcode) = 1 THEN MIN(m.parentcode) END "
                    + "FROM sm_appmenuitem m WHERE m.appid = a.pk_appregister AND COALESCE(m.dr, 0) = 0), "
                    + "(SELECT CASE WHEN COUNT(DISTINCT m.menuitemcode) = 1 THEN MIN(m.menuitemcode) END "
                    + "FROM sm_appmenuitem m WHERE m.appid = a.pk_appregister AND COALESCE(m.dr, 0) = 0), "
                    + "(SELECT CASE WHEN COUNT(DISTINCT m.menuitemname) = 1 THEN MIN(m.menuitemname) END "
                    + "FROM sm_appmenuitem m WHERE m.appid = a.pk_appregister AND COALESCE(m.dr, 0) = 0) "
                    + "FROM sm_appregister a "
                    + "WHERE 1=1 and ( a.pk_appregister=? or UPPER(a.code) = UPPER(?) or a.mdid = ? )"
                    + " AND a.apptype = 1 AND COALESCE(a.dr, 0) = 0 ";

    /**
     * NCC 发布前校验：勾选"编码规则"后检查目标库 pub_bcr_nbcr 是否已有同编码规则，避免重复发布。
     */
    private static String CHECK_CODE_RULE_SQL =
            "SELECT pk_nbcr FROM pub_bcr_nbcr WHERE UPPER(code) = UPPER(?) AND COALESCE(dr, 0) = 0";

    /**
     * NCC 发布前校验：勾选"业务流"后检查 bd_billtype 单据类型是否已配置为审批/业务流单据。
     */
    private static String checkBusinessFlowSql(boolean registered) {
        return "SELECT COUNT(*) FROM bd_billtype WHERE pk_billtypecode = ? AND component = ? "
                + "AND isapprovebill = 'Y' AND COALESCE(dr, 0) = 0"
                + (registered ? " AND isbizflowbill = 'Y'" : "");
    }

    /**
     * NCC 发布前校验：发布时按"上级菜单"字段编码定位唯一 pk_menu，供生成的 INSERT 写 parent_id。
     */
    private static String PARENT_MENU_LOCATION_SQL =
            "SELECT m.pk_menu FROM sm_appmenuitem m WHERE m.menuitemcode = ? AND COALESCE(m.dr, 0) = 0 "
                    + "AND (EXISTS (SELECT 1 FROM sm_appmenureg r WHERE r.pk_menu = m.pk_menu "
                    + "AND r.isdefault = 'Y' AND COALESCE(r.dr, 0) = 0) "
                    + "OR NOT EXISTS (SELECT 1 FROM sm_appmenuitem p JOIN sm_appmenureg r ON r.pk_menu = p.pk_menu "
                    + "WHERE p.menuitemcode = m.menuitemcode AND COALESCE(p.dr, 0) = 0 "
                    + "AND r.isdefault = 'Y' AND COALESCE(r.dr, 0) = 0))";
    /**
     * NCC 发布前校验：勾选"自定义项"后核对"用户定义属性组分类"编码在目标库是否存在且为顶层规则。
     */
    private static String USERDEF_CATEGORY_SQL =
            "SELECT pk_userdefrule FROM bd_userdefrule "
                    + "WHERE pk_userdefrule = ? AND parent_id IS NULL AND COALESCE(dr, 0) = 0";
    /**
     * NCC 发布前校验：勾选"自定义项"后检查实体是否已注册自定义项规则，已有则要求保留原配置。
     */
    private static String USERDEF_ENTITY_SQL =
            "SELECT pk_userdefrule FROM bd_userdefruleref WHERE refclass = ? AND COALESCE(dr, 0) = 0";

    private BmfLcdpPublish() {
    }

    public static final class History {
        private final String stamp;
        private final BmfLcdpPlan.Settings settings;
        private final BmfDdlDialect dialect;
        private final String state;

        History(String stamp, BmfLcdpPlan.Settings settings, BmfDdlDialect dialect, String state) {
            this.stamp = stamp;
            this.settings = settings;
            this.dialect = dialect;
            this.state = state;
        }

        String stamp() {
            return stamp;
        }

        BmfLcdpPlan.Settings settings() {
            return settings;
        }

        BmfDdlDialect dialect() {
            return dialect;
        }

        String state() {
            return state;
        }

        @Override
        public String toString() {
            return settings.code() + " · " + settings.name() + " · " + state + " · " + stamp;
        }
    }

    /**
     * 从项目 base 路径下固定的 JSON 文件读取本地历史，按 kind 与 component 过滤。
     */
    public static List<History> history(Path projectBase, BmfLcdpPlan.Kind kind, String component) {
        List<History> result = new ArrayList<>();
        for (Properties properties : BmfLcdpPublishHistory.records(projectBase)) {
            if (!kind.name().equals(properties.getProperty("kind"))
                    || !BmfLcdpPlan.HISTORY_FORMAT.equals(properties.getProperty("historyFormat", "1"))
                    || !component.equals(properties.getProperty("component"))) {
                continue;
            }
            result.add(historyFrom(properties));
        }
        return List.copyOf(result);
    }

    private static History historyFrom(Properties properties) {
        var settings = new BmfLcdpPlan.Settings(properties.getProperty("kind") == null
                ? BmfLcdpPlan.Kind.DESKTOP : BmfLcdpPlan.Kind.valueOf(properties.getProperty("kind")),
                BmfLcdpPlan.Layout.valueOf(properties.getProperty("layout")),
                properties.getProperty("module"), properties.getProperty("code"), properties.getProperty("name"),
                properties.getProperty("javaPackage"), properties.getProperty("codeField"),
                properties.getProperty("nameField"), properties.getProperty("parentField"),
                flag(properties, "front"), flag(properties, "java"), flag(properties, "vo"),
                flag(properties, "metadata"), flag(properties, "ddl"), properties.getProperty("moduleCode", ""),
                properties.getProperty("appCategory", ""), properties.getProperty("orgType", ""),
                properties.getProperty("menuParent", ""), properties.getProperty("billType", ""),
                new BmfLcdpPlan.PcOptions(BmfLcdpPlan.FunctionType.valueOf(properties.getProperty(
                        "functionType", "BUSINESS")),
                        properties.getProperty("menuCode", ""), properties.getProperty("menuName", ""),
                        flag(properties, "attachments"), flag(properties, "printing"),
                        flag(properties, "listDetails"), flag(properties, "embeddedReports"),
                        flag(properties, "approvalFlow"), properties.containsKey("archiveReference")
                        ? BmfLcdpPlan.Layout.valueOf(properties.getProperty("archiveReference")) : null,
                        flag(properties, "archiveStatus"), flag(properties, "codeRule"),
                        properties.getProperty("userDefCategory", ""), flag(properties, "openApi"),
                        flag(properties, "spreadsheet"), flag(properties, "businessFlow")),
                new BmfLcdpPlan.Features(flag(properties, "fetchBill"), flag(properties, "outExchange"),
                        flag(properties, "controlScope"), flag(properties, "sharedWorkflow"),
                        flag(properties, "mobileEmbed"), flag(properties, "fiPlatform"),
                        properties.getProperty("fetchSources", ""), properties.getProperty("controlMode", "333"),
                        properties.getProperty("mobileClass", ""), properties.getProperty("mobileCode", ""),
                        properties.getProperty("mobileName", "")));
        return new History(properties.getProperty("stamp", ""), settings,
                BmfDdlDialect.valueOf(properties.getProperty("dialect", "ORACLE")),
                properties.getProperty("state"));
    }

    private static boolean flag(Properties properties, String key) {
        return Boolean.parseBoolean(properties.getProperty(key));
    }

    public static final class OfficialHistory {
        public final String id;
        public final String label;

        OfficialHistory(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static List<OfficialHistory> officialHistory(Connection connection, BmfLcdpPlan.Kind kind, String component)
            throws SQLException {
        String query;
        switch (kind) {
            case DESKTOP:
                query = DESKTOP_HISTORY_SQL;
                break;
            case MOBILE:
                query = MOBILE_HISTORY_SQL;
                break;
            case REFERENCE:
                query = REF_HISTORY_SQL;
                break;
            default:
                throw new IllegalArgumentException("未知代码定制类型：" + kind);
        }
        try (var statement = connection.prepareStatement(query)) {
            statement.setQueryTimeout(20);
            statement.setMaxRows(200);
            statement.setString(1, component);
            if (kind == BmfLcdpPlan.Kind.REFERENCE) {
                statement.setString(2, component);
            }
            try (var rows = statement.executeQuery()) {
                List<OfficialHistory> result = new ArrayList<>();
                while (rows.next()) {
                    String label = rows.getString(1);
                    for (int column = 2; column <= 4; column++) {
                        String value = rows.getString(column);
                        if (value != null && !value.isBlank()) {
                            label += " · " + value.trim();
                        }
                    }
                    result.add(new OfficialHistory(rows.getString(1).trim(), label));
                }
                return result;
            }
        }
    }

    public static String officialDesktopHistoryConfig(Connection connection, String component, String id) throws SQLException {
        try (var query = connection.prepareStatement(DESKTOP_HISTORY_CONFIG_SQL)) {
            query.setQueryTimeout(20);
            query.setString(1, id);
            query.setString(2, component);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("发布记录已被移除，请刷新列表");
                }
                Object raw = rows.getObject(1);
                trace("读取官方发布历史 " + id + " / " + component
                        + "：history_data 类型=" + (raw == null ? "NULL" : raw.getClass().getName()));
                if (raw instanceof Blob) {
                    Blob blob = (Blob) raw;
                    try {
                        raw = blob.getBytes(1, historyLength(blob.length()));
                    } finally {
                        blob.free();
                    }
                } else if (raw instanceof Clob) {
                    Clob clob = (Clob) raw;
                    try {
                        raw = clob.getSubString(1, historyLength(clob.length()));
                    } finally {
                        clob.free();
                    }
                }
                return formatDesktopHistory(raw);
            }
        }
    }

    public static final class PublishedApplication {
        public final String name;
        public final String moduleCode;
        public final String category;
        public final String orgType;
        public final BmfLcdpPlan.FunctionType functionType;
        public final String menuParent;
        public final String menuCode;
        public final String menuName;

        PublishedApplication(java.sql.ResultSet row) throws SQLException {
            name = row.getString(1);
            moduleCode = row.getString(2);
            category = row.getString(3);
            orgType = row.getString(4);
            int type = row.getInt(5);
            var types = BmfLcdpPlan.FunctionType.values();
            if (type < 0 || type >= types.length) {
                throw new SQLException("该应用的功能点类型暂不能载入：" + type);
            }
            functionType = types[type];
            menuParent = row.getString(6);
            menuCode = row.getString(7);
            menuName = row.getString(8);
        }
    }

    public static PublishedApplication publishedApplication(Connection connection, String component, String code)
            throws SQLException {
        try (var query = connection.prepareStatement(PUBLISHED_APP_SQL)) {
            query.setQueryTimeout(20);
            query.setString(1, code);
            query.setString(2, code);
            query.setString(3, component);

            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("当前 BMF 下找不到已发布应用：" + code);
                }
                PublishedApplication result = new PublishedApplication(rows);
                if (rows.next()) {
                    throw new SQLException("找到多个同编码应用，请在目标库核对应用注册：" + code);
                }
                return result;
            }
        }
    }

    /**
     * 仅用 JDK 日志，避免在无 IDEA 上下文（单元测试）里触发 LogUtil 的空指针。
     */
    private static void trace(String message) {
        java.util.logging.Logger.getLogger(BmfLcdpPublish.class.getName()).fine(message);
    }

    public static String formatDesktopHistory(Object value) throws SQLException {
        String json;
        if (value instanceof byte[]) {
            byte[] bytes = (byte[]) value;
            historyLength(bytes.length);
            json = decodeHistoryText(bytes);
        } else if (value instanceof String) {
            json = (String) value;
            historyLength(json.length());
        } else {
            throw new SQLException("当前历史记录没有可读取的配置内容");
        }
        if (json.startsWith("\uFEFF")) {
            json = json.substring(1);
        }
        try {
            Map<?, ?> settings = JSON.parseObject(json, Map.class, Feature.DisableSpecialKeyDetect);
            if (settings == null) {
                throw new SQLException("当前历史记录没有可读取的配置内容");
            }
            return JSON.toJSONString(settings, SerializerFeature.PrettyFormat);
        } catch (com.alibaba.fastjson.JSONException error) {
            throw new SQLException("当前历史记录不是可读取的 PC 代码定制 JSON", error);
        }
    }

    /**
     * 把 cfy_history.history_data 的 BLOB 字节解成文本。
     *
     * <p>官方后端用 fastjson 把表单 JSON 序列化成字符串后交给 BaseDAO 写 BLOB，
     * 在中文环境里驱动常按平台默认编码（GBK）落库，所以不能只按 UTF-8 解。
     * 这里按 UTF-8 → GBK → ISO-8859-1 依次尝试，用"是否像一段 JSON"挑选正确结果；
     * ISO-8859-1 一定能解码任意字节，仅作为最后兜底，让后续 JSON 报错能带出原始内容。</p>
     */
    private static String decodeHistoryText(byte[] bytes) throws SQLException {
        if (bytes.length >= 2) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            if (b0 == 0xFE && b1 == 0xFF) {
                return new String(bytes, StandardCharsets.UTF_16BE);
            }
            if (b0 == 0xFF && b1 == 0xFE) {
                return new String(bytes, StandardCharsets.UTF_16LE);
            }
            if (b0 == 0xAC && b1 == 0xED) {
                return deserializeHistoryText(bytes);
            }
        }

        java.nio.charset.Charset[] candidates = {
                StandardCharsets.UTF_8,
                java.nio.charset.Charset.forName("GBK"),
                StandardCharsets.ISO_8859_1
        };
        String fallback = null;
        // 先按"解码后再用同一编码编回原字节"挑选：只有真实编码才能往返一致，
        // 避免 GBK 字节被 UTF-8 误读成合法但乱码的 JSON（反之亦然）。
        for (java.nio.charset.Charset charset : candidates) {
            try {
                String text = charset.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                if (!looksLikeHistoryJson(text)) continue;
                if (java.util.Arrays.equals(text.getBytes(charset), bytes)) {
                    trace("官方发布历史 BLOB 解码成功（往返一致），编码=" + charset.name()
                            + "，字节数=" + bytes.length);
                    return text;
                }
                if (fallback == null) {
                    fallback = text;
                }
            } catch (java.nio.charset.CharacterCodingException ignored) {
                // 换下一种编码继续尝试
            }
        }
        if (fallback != null) {
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < Math.min(16, bytes.length); i++) {
                hex.append(String.format("%02X ", bytes[i]));
            }
            trace("官方发布历史 BLOB 未识别编码，字节数=" + bytes.length
                    + "，前16字节=" + hex + "，前缀=" + fallback.substring(0, Math.min(64, fallback.length())));
            return fallback;
        }
        throw new SQLException("当前历史记录的 BLOB 不是可识别的文本编码，字节数=" + bytes.length);
    }

    /**
     * 兼容官方 BaseDAO 把 history_data 以 Java 序列化流写进 BLOB 的情况。
     *
     * <p>优先直接 readObject：若流里就是 JSON 字符串则原样返回；若是非 String 对象
     * （例如 Map/BuilderParam），转成 JSON。反序列化因缺类失败时，退而扫描流中的
     * TC_STRING / TC_LONGSTRING 记录，把里面像 JSON 的文本捞出来。</p>
     */
    private static String deserializeHistoryText(byte[] bytes) throws SQLException {
        try (java.io.ObjectInputStream in = new java.io.ObjectInputStream(
                new java.io.ByteArrayInputStream(bytes))) {
            Object value = in.readObject();
            if (value instanceof String) {
                trace("官方发布历史 BLOB 反序列化得到 String，长度=" + ((String) value).length());
                return (String) value;
            }
            if (value instanceof byte[]) {
                return decodeHistoryText((byte[]) value);
            }
            if (value instanceof Map || value instanceof Collection) {
                return JSON.toJSONString(value);
            }
            if (value != null) {
                trace("官方发布历史 BLOB 反序列化得到 " + value.getClass().getName());
                return JSON.toJSONString(value);
            }
        } catch (ClassNotFoundException | IOException ignored) {
            // 缺少官方类时走下面的流扫描兜底
        }
        String scanned = scanSerializedStrings(bytes);
        if (scanned != null) {
            trace("官方发布历史 BLOB 从序列化流中扫描到 JSON 文本");
            return scanned;
        }
        throw new SQLException("当前历史记录的 BLOB 是 Java 序列化数据，且未找到可读取的 JSON 文本");
    }

    /**
     * 扫描 Java 序列化流里的字符串记录（TC_STRING=0x74 / TC_LONGSTRING=0x7c），取第一个像 JSON 的。
     */
    private static String scanSerializedStrings(byte[] bytes) {
        for (int i = 0; i + 3 < bytes.length; i++) {
            int tag = bytes[i] & 0xFF;
            if (tag != 0x74 && tag != 0x7C) continue;
            try {
                java.io.DataInputStream in = new java.io.DataInputStream(
                        new java.io.ByteArrayInputStream(bytes, i + 1, bytes.length - i - 1));
                String text = tag == 0x74 ? in.readUTF() : readLongUtf(in);
                if (looksLikeHistoryJson(text)) {
                    return text;
                }
            } catch (IOException ignored) {
                // 当前位置不是合法字符串记录，继续往后扫
            }
        }
        return null;
    }

    private static String readLongUtf(java.io.DataInputStream in) throws IOException {
        long length = in.readLong();
        if (length < 0 || length > 8L * 1024 * 1024) {
            throw new IOException("非法的长字符串长度");
        }
        byte[] raw = new byte[(int) length];
        in.readFully(raw);
        return new String(raw, StandardCharsets.UTF_8);
    }

    private static boolean looksLikeHistoryJson(String text) {
        if (text == null) return false;
        String trimmed = text.trim();
        if (trimmed.startsWith("\uFEFF")) {
            trimmed = trimmed.substring(1).trim();
        }
        return (trimmed.startsWith("{") && trimmed.endsWith("}"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]"));
    }

    private static int historyLength(long size) throws SQLException {
        if (size > 8L * 1024 * 1024) {
            throw new SQLException("当前历史配置超过 8 MiB");
        }
        return (int) size;
    }

    public static String registrationSql(BmfLcdpPlan plan) {
        return registrationSql(plan, registrationStatements(plan));
    }

    private static String registrationSql(BmfLcdpPlan plan, List<String> statements) {
        if (statements.isEmpty()) {
            return "";
        }
        String script = BmfLcdpTemplates.sql(plan, "publish.sql", Map.of("statements", statements));
        switch (plan.dialect) {
            case SQLSERVER:
                return BmfLcdpTemplates.sql(plan, "sqlserver/publish.sql", Map.of("script", script));
            case MYSQL:
            case POSTGRESQL:
            case KINGBASE:
                return BmfLcdpTemplates.sql(plan, "start-transaction/publish.sql", Map.of("script", script));
            default:
                return script;
        }
    }

    public static List<String> registrationStatements(BmfLcdpPlan plan) {
        return registrations(plan).stream().flatMap(row -> row.statements.stream())
                .collect(java.util.stream.Collectors.toList());
    }

    /**
     * 构造回写历史表用（cfy_history.history_data / cfy_mobile_history.config_data）的表单快照 JSON。
     * 结构与官方 getAllFormData / applyOfficialConfig 兼容：参照字段用 {value,display,refpk,refcode,refname}
     * 对象，普通字段直接取文本；这样插件写出的历史记录可被自身「载入官方配置」原样读回。
     */
    private static String historyConfigJson(BmfLcdpPlan plan) {
        var settings = plan.settings;
        com.alibaba.fastjson.JSONObject root = new com.alibaba.fastjson.JSONObject(true);
        com.alibaba.fastjson.JSONObject base = new com.alibaba.fastjson.JSONObject(true);
        base.put("appcode", settings.code());
        base.put("appname", settings.name());
        base.put("appclass", referenceValue(settings.appCategory()));
        base.put("orgtypecode", referenceValue(settings.orgType()));
        base.put("funtype", settings.pc.functionType.ordinal());
        base.put("pmenucode", referenceValue(settings.menuParent()));
        base.put("menucode", settings.pc.menuCode);
        base.put("menuname", settings.pc.menuName);
        root.put("base_config", base);

        com.alibaba.fastjson.JSONObject page = new com.alibaba.fastjson.JSONObject(true);
        page.put("page_type", pageTypeCode(settings.layout()));
        root.put("page_config", page);

        com.alibaba.fastjson.JSONObject extend = new com.alibaba.fastjson.JSONObject(true);
        extend.put("code", pageTypeCode(settings.layout()));
        com.alibaba.fastjson.JSONObject extendParam = new com.alibaba.fastjson.JSONObject(true);
        extendParam.put("billtypecode", settings.billType());
        extend.put("param", extendParam);
        root.put("extend", extend);

        if (!settings.billType().isBlank()) {
            com.alibaba.fastjson.JSONObject plugin = new com.alibaba.fastjson.JSONObject(true);
            com.alibaba.fastjson.JSONArray params = new com.alibaba.fastjson.JSONArray();
            for (String pluginCode : new String[]{"pluAppr", "pluBusi"}) {
                com.alibaba.fastjson.JSONObject item = new com.alibaba.fastjson.JSONObject(true);
                item.put("plugincode", pluginCode);
                com.alibaba.fastjson.JSONObject param = new com.alibaba.fastjson.JSONObject(true);
                param.put("billtypecode", settings.billType());
                item.put("param", param);
                params.add(item);
            }
            plugin.put("pluginparam", params);
            root.put("plugin", plugin);
        }
        return root.toJSONString();
    }

    /**
     * 参照历史 download_config：官方 RefGeneratorCodeServiceImpl.saveDownloadHistory 结构
     * pk_config → {generateCode, generateScript}。插件无独立 pk_config，用参照编码作 key。
     */
    private static String referenceDownloadConfig(BmfLcdpPlan plan) {
        com.alibaba.fastjson.JSONObject config = new com.alibaba.fastjson.JSONObject(true);
        com.alibaba.fastjson.JSONObject flags = new com.alibaba.fastjson.JSONObject(true);
        flags.put("generateCode", true);
        flags.put("generateScript", true);
        config.put(plan.settings.code(), flags);
        return config.toJSONString();
    }

    /**
     * 参照历史 download_result：官方 RefDownloadResultVO 结构，按 CodeFileTypeEnum 分类产物路径。
     * 从 plan.files 的相对路径后缀推断 JS/JSON/JAVA/XML，写入 indexJs/frontLang/actions/authXmls。
     */
    private static String referenceDownloadResult(BmfLcdpPlan plan) {
        com.alibaba.fastjson.JSONObject result = new com.alibaba.fastjson.JSONObject(true);
        com.alibaba.fastjson.JSONObject paths = new com.alibaba.fastjson.JSONObject(true);
        com.alibaba.fastjson.JSONArray actions = new com.alibaba.fastjson.JSONArray();
        com.alibaba.fastjson.JSONArray authXmls = new com.alibaba.fastjson.JSONArray();
        for (String path : plan.files.keySet()) {
            if (path.endsWith(".js") && !paths.containsKey("indexJs")) {
                paths.put("indexJs", path);
            } else if (path.endsWith(".json") && !paths.containsKey("frontLang")) {
                paths.put("frontLang", path);
            } else if (path.endsWith(".java")) {
                actions.add(path);
            } else if (path.endsWith("_action.xml") || path.endsWith("_authorize.xml")
                    || path.endsWith("/action.xml") || path.endsWith("/authorize.xml")) {
                authXmls.add(path);
            }
        }
        paths.put("actions", actions);
        paths.put("authXmls", authXmls);
        result.put(plan.settings.code(), paths);
        return result.toJSONString();
    }

    /**
     * 构造官方参照字段对象（取 value），空值回退为普通字符串，兼容手工输入编码的场景。
     */
    private static Object referenceValue(String code) {
        if (code == null || code.isBlank()) {
            return "";
        }
        com.alibaba.fastjson.JSONObject ref = new com.alibaba.fastjson.JSONObject(true);
        ref.put("value", code);
        ref.put("display", code);
        ref.put("refpk", code);
        ref.put("refcode", code);
        ref.put("refname", code);
        return ref;
    }

    /**
     * Layout 编码对齐官方 extend.code：uiMasterSlave / uiSingleGrid / uiTreeGrid / uiTreeCard。
     */
    private static String pageTypeCode(BmfLcdpPlan.Layout layout) {
        switch (layout) {
            case MASTER_DETAIL:
                return "uiMasterSlave";
            case GRID:
                return "uiSingleGrid";
            case TREE_GRID:
                return "uiTreeGrid";
            case TREE_CARD:
                return "uiTreeCard";
            default:
                return "uiSingleGrid";
        }
    }

    public static String deletionSql(BmfLcdpPlan plan) {
        List<Map<String, String>> targets = deletionTargets(plan, registrations(plan));
        return targets.isEmpty() ? "" : BmfLcdpTemplates.sql(plan, "delete.sql", Map.of("targets", targets));
    }

    private static List<Map<String, String>> deletionTargets(BmfLcdpPlan plan, List<Registration> rows) {
        List<Map<String, String>> targets = new ArrayList<>();
        // 按表去重：单据模板/区域/字段等表会为每个字段生成一条注册，但删除条件都是按应用编码下钻，
        // 完全等价，只需每个表保留一条 delete。逆序遍历保证子表（字段→区域→模板→页面→应用）优先。
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (int index = rows.size() - 1; index >= 0; index--) {
            Registration row = rows.get(index);
            if (row.key != null && row.idColumn != null && seen.add(row.table)) {
                targets.add(Map.of(
                        "table", row.table,
                        "pk", row.idColumn,
                        "where", row.naturalWhere == null ? row.key : row.naturalWhere));
            }
        }
        return targets;
    }

    private static List<Registration> registrations(BmfLcdpPlan plan) {
        var settings = plan.settings;
        if (settings.kind() == BmfLcdpPlan.Kind.DESKTOP) {
            List<Registration> result = new ArrayList<>();
            if (settings.registerApp()) {
                result.addAll(appRegistration(plan, false));
            }
            if (plan.archiveReference != null) {
                result.addAll(registrations(plan.archiveReference));
            }
            if (settings.pc.codeRule) {
                result.addAll(codeRuleRegistration(plan));
            }
            if (!settings.pc.userDefCategory.isBlank()) {
                result.addAll(userDefRegistration(plan));
            }
            if (plan.businessFlow != null) {
                // Update the platform bill type in place. It may already be used by other application nodes.
                result.add(new Registration("bd_billtype", null, List.of(BmfLcdpTemplates.render(
                                BmfLcdpTemplates.folder(plan), "business-flow.sql",
                                Map.of("billType", literal(plan, settings.billType()), "component", literal(plan,
                                        plan.componentName)))
                        .stripTrailing())));
            }
            // 原本灰色的 6 个特性：按 HOME 官方 IScriptData 补运行时预置数据。
            result.addAll(BmfLcdpFeatureSql.registrations(plan));
            return result;
        }
        if (settings.kind() == BmfLcdpPlan.Kind.MOBILE) {
            // 官方移动代码定制同样写 sm_appregister（fun_property=3），但没有菜单/page_config。
            return settings.registerApp() ? appRegistration(plan, true) : List.of();
        }
        if (settings.kind() == BmfLcdpPlan.Kind.REFERENCE && settings.front()) {
            return referenceRegistration(plan);
        }
        return List.of();
    }

    /**
     * reference type：0 表型、1 树型、2 树表型，与官方参照配置卡片一致。
     */
    private static int referenceType(BmfLcdpPlan plan) {
        switch (plan.settings.layout()) {
            case TREE_CARD:
                return 1;
            case TREE_GRID:
                return 2;
            default:
                return 0;
        }
    }

    /**
     * 官方参照生成器写库：bd_refinfo（参照元数据）+ cfy_ref_config（低代码参照配置）。
     * config_json 保存 lefttree 与展示字段列，BLOB 按方言生成二进制字面量。
     */
    private static List<Registration> referenceRegistration(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String id = referenceId(plan);
        String type = Integer.toString(referenceType(plan));
        String path = BmfLcdpSources.frontRoot(plan).substring("hotwebs/src/".length()) + "index";
        String module = settings.moduleCode().isBlank() ? settings.module() : settings.moduleCode();
        String voClass = plan.head.voClass();
        int dot = voClass.lastIndexOf('.');
        String namespace = dot < 0 ? "" : voClass.substring(0, dot);
        String simpleName = dot < 0 ? voClass : voClass.substring(dot + 1);

        Map<String, String> refInfo = new LinkedHashMap<>();
        refInfo.put("code", literal(plan, settings.code()));
        refInfo.put("name", literal(plan, settings.name()));
        refInfo.put("modulename", literal(plan, module));
        refInfo.put("refpath", literal(plan, path));
        refInfo.put("reftype", type);
        refInfo.put("istreelazyload", "'N'");
        refInfo.put("refclass", "NULL");
        refInfo.put("refsystem", "NULL");
        refInfo.put("resid", literal(plan, "~"));
        refInfo.put("residpath", "NULL");
        refInfo.put("metadatanamespace", literal(plan, namespace));
        refInfo.put("metadatatypename", literal(plan, simpleName));
        List<Registration> result = new ArrayList<>();
        result.add(upsert(plan, "bd_refinfo", "pk_refinfo", id, refInfo));

        Map<String, Object> lefttree = new LinkedHashMap<>();
        String parent = settings.parentField();
        lefttree.put("refpk", parent);
        lefttree.put("refcode", parent);
        lefttree.put("refname", parent);
        List<Map<String, String>> columns = new ArrayList<>();
        for (BmfLcdpPlan.PageField field : plan.head.pageFields) {
            if (field.primary || "ts".equalsIgnoreCase(field.code) || "dr".equalsIgnoreCase(field.code)) {
                continue;
            }
            Map<String, String> column = new LinkedHashMap<>();
            column.put("code", field.code);
            column.put("name", field.label.isEmpty() ? field.code : field.label);
            columns.add(column);
        }
        if (columns.isEmpty()) {
            Map<String, String> column = new LinkedHashMap<>();
            column.put("code", settings.codeField());
            column.put("name", settings.nameField());
            columns.add(column);
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("lefttree", lefttree);
        config.put("columns", columns);
        String json = JSON.toJSONString(config);

        Map<String, String> configRow = new LinkedHashMap<>();
        configRow.put("code", literal(plan, settings.code()));
        configRow.put("name", literal(plan, settings.name()));
        configRow.put("module", literal(plan, module));
        configRow.put("componentid", literal(plan, plan.component));
        configRow.put("type", type);
        configRow.put("pk_bd_refinfo", literal(plan, id));
        configRow.put("ref_order", "0");
        configRow.put("buildrtype", "1");
        configRow.put("config_json", blobLiteral(plan, json));
        configRow.put("creator", literal(plan, "~"));
        configRow.put("creationtime", literal(plan, NC_TIMESTAMP.format(plan.generatedAt)));
        result.add(upsert(plan, "cfy_ref_config", "pk_config", id, configRow));
        return result;
    }

    /**
     * CONFIG_JSON 是 BLOB：按方言把 JSON 文本转换为可写库的二进制字面量。
     */
    public static String blobLiteral(BmfLcdpPlan plan, String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        /*if (bytes.length > 19000 && (plan.dialect == BmfDdlDialect.ORACLE || plan.dialect == BmfDdlDialect.DM)) {
            throw new IllegalArgumentException("参照展示字段过多，config_json 超过 Oracle VARCHAR2 单次转换上限");
        }*/

        switch (plan.dialect) {
            case ORACLE:
            case DM:
                return "utl_raw.cast_to_raw(" + literal(plan, json) + ")";
            case SQLSERVER:
                return "CONVERT(VARBINARY(MAX), " + literal(plan, json) + ")";
            case POSTGRESQL:
            case KINGBASE:
                StringBuilder hex = new StringBuilder(bytes.length * 2);
                for (byte value : bytes) {
                    hex.append(String.format(Locale.ROOT, "%02X", value & 0xFF));
                }
                // X'..' 是 SQL 标准十六进制字面量，PostgreSQL/KingBase 与回归测试使用的 SQLite 都支持。
                return "X'" + hex + "'";
            default:
                return "CAST(" + literal(plan, json) + " AS BINARY)";
        }
    }

    /**
     * 官方 sm_appregister 默认列：height/width=1、image_src=default、uselicense_load=Y、
     * pk_group='~'、iscauserusable=N、fun_property=0、iscopypage=N，外加 creator/creationtime。
     * appclass 写回的是分类 code，parent_id 在库里存 pk，因此执行时按 code 反查。
     */
    private static Map<String, String> appRegisterValues(BmfLcdpPlan plan, boolean mobile) {
        var settings = plan.settings;
        Map<String, String> values = new LinkedHashMap<>();
        values.put("code", literal(plan, settings.code()));
        values.put("name", literal(plan, settings.name()));
        values.put("apptype", "1");
        values.put("funtype", Integer.toString(settings.pc.functionType.ordinal()));
        values.put("fun_property", mobile ? "3" : "0");
        values.put("own_module", literal(plan, settings.moduleCode()));
        values.put("parent_id", appCategoryPk(plan, settings.appCategory()));
        values.put("orgtypecode", literal(plan, settings.orgType()));
        values.put("resid", literal(plan, "APP" + settings.code()));
        values.put("isenable", "'Y'");
        values.put("mdid", literal(plan, plan.component));
        values.put("height", "1");
        values.put("width", "1");
        values.put("image_src", literal(plan, "default"));
        values.put("uselicense_load", "'Y'");
        values.put("pk_group", literal(plan, "~"));
        values.put("iscauserusable", "'N'");
        values.put("iscopypage", "'N'");
        values.put("creator", literal(plan, "~"));
        values.put("creationtime", literal(plan, NC_TIMESTAMP.format(plan.generatedAt)));
        return values;
    }

    /**
     * appclass 值（code）→ sm_appregister.pk_appregister，供 parent_id 在 SQL 执行期解析。
     */
    private static String appCategoryPk(BmfLcdpPlan plan, String code) {
        return "(SELECT MIN(p.pk_appregister) FROM sm_appregister p WHERE p.code = " + literal(plan, code)
                + " AND p.apptype NOT IN (1, 2) AND COALESCE(p.dr, 0) = 0)";
    }

    private static List<Registration> appRegistration(BmfLcdpPlan plan, boolean mobile) {
        var settings = plan.settings;
        String id = recordId(plan, "app");
        List<Registration> result = new ArrayList<>();
        result.add(upsert(plan, "sm_appregister", "pk_appregister", id, appRegisterValues(plan, mobile)));
        if (mobile) {
            return result;
        }
        String pagePath = "/nccloud/resources/" + BmfLcdpSources.frontRoot(plan).substring("hotwebs/src/".length())
                + "index.html";
        result.add(upsert(plan, "sm_apppage", "pk_apppage", recordId(plan, "page"), Map.of(
                "pagecode", literal(plan, BmfLcdpSources.pageCode(plan)), "pagename", literal(plan, settings.name()),
                "parent_id", literal(plan, id), "parentcode", literal(plan, settings.code()),
                "pageurl", literal(plan, pagePath), "isdefault", "'Y'")));
        addPageTemplate(plan, result);
        int order = 0;
        for (var button : BmfLcdpPcPages.buttons(settings).entrySet()) {
            result.add(upsert(plan, "sm_appbutnregister", "pk_btn", recordId(plan, "button/" + button.getKey()), Map.of(
                    "appid", literal(plan, id), "pagecode", literal(plan, BmfLcdpSources.pageCode(plan)),
                    "btnarea", "'common'", "btncode", literal(plan, button.getKey()), "btnname", literal(plan,
                            button.getValue()),
                    "btnorder", Integer.toString(++order), "btncolor", "'button_secondary'", "btntype", "'general_btn'",
                    "isenable", "'Y'", "iskeyfunc", "'N'")));
        }
        // 官方 DESKTOP：pmenucode 写 parentcode（上级菜单项 code），pk_menu 取默认启用菜单。
        if (!settings.menuParent().isBlank()) {
            String parent = literal(plan, settings.menuParent());
            String menuCode = settings.pc.menuCode.isBlank() ? settings.code() : settings.pc.menuCode;
            String menuName = settings.pc.menuName.isBlank() ? settings.name() : settings.pc.menuName;
            result.add(upsert(plan, "sm_appmenuitem", "pk_menuitem", recordId(plan, "menu"), Map.of(
                    "appcode", literal(plan, settings.code()), "appid", literal(plan, id),
                    "menuitemcode", literal(plan, menuCode), "menuitemname", literal(plan, menuName),
                    "parentcode", parent,
                    "pk_menu",
                    "(" + BmfLcdpTemplates.render(BmfLcdpTemplates.folder(plan), "parent-menu-location.sql",
                            Map.of("code", parent)).strip() + ")")));
        }
        return result;
    }

    private static void addPageTemplate(BmfLcdpPlan plan, List<Registration> statements) {
        String template = recordId(plan, "page-template");
        String page = literal(plan, BmfLcdpSources.pageCode(plan));
        String form = plan.head.area();
        String list = BmfLcdpPcPages.listArea(plan);
        var layout = plan.settings.layout();
        boolean card = layout == BmfLcdpPlan.Layout.MASTER_DETAIL || layout == BmfLcdpPlan.Layout.TREE_CARD;
        statements.add(upsert(plan, "pub_page_templet", "pk_page_templet", template, Map.of(
                "appcode", literal(plan, plan.settings.code()), "clazz", literal(plan,
                        card && !plan.aggregateClass.isBlank() ? plan.aggregateClass : plan.head.voClass()),
                "code", page, "pagecode", page, "headcode", literal(plan, card ? form : list),
                "isdefault", "'Y'", "parentid", "'root'", "templatelevel", "1", "name", literal(plan,
                        plan.settings.name()))));
        int position = 1;
        if (layout != BmfLcdpPlan.Layout.TREE_CARD) {
            addPageArea(plan, statements, template, plan.head, list, false, position++);
        }
        if (card) {
            addPageArea(plan, statements, template, plan.head, form, true, position++);
        }
        for (BmfLcdpPlan.Entity entity : plan.bodies) {
            addPageArea(plan, statements, template, entity, entity.area(), false, position++);
        }
    }

    private static List<Registration> codeRuleRegistration(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String ruleCode = literal(plan, settings.code());
        String name = literal(plan, settings.name());
        String rule = recordId(plan, "code-rule-base");
        String orgType = settings.orgType().isBlank() ? "BUSINESSUNIT00000000" : settings.orgType();
        List<Registration> statements = new ArrayList<>();
        statements.add(upsert(plan, "pub_bcr_nbcr", "pk_nbcr", recordId(plan, "code-rule"), Map.of(
                "code", ruleCode, "name", name, "metaid", literal(plan, plan.head.id), "codelenth", "40",
                "codescope", "'global'", "codestyle", "'both'", "orgtype", literal(plan, orgType))));
        statements.add(upsert(plan, "pub_bcr_rulebase", "pk_billcodebase", rule, Map.ofEntries(
                Map.entry("nbcrcode", ruleCode), Map.entry("rulecode", ruleCode), Map.entry("rulename", name),
                Map.entry("pk_group", "'GLOBLE00000000000000'"), Map.entry("codemode", "'after'"),
                Map.entry("codescope", "'g'"), Map.entry("format", "'yyyyMMdd'"), Map.entry("isautofill", "'N'"),
                Map.entry("isdefault", "'Y'"), Map.entry("iseditable", "'N'"), Map.entry("isgetpk", "'N'"),
                Map.entry("islenvar", "'Y'"))));
        Map<String, String> element = Map.of("pk_billcodebase", literal(plan, rule), "pk_billcodeentity", "'~'",
                "fillstyle", "0", "isrefer", "'0'");
        Map<String, String> prefix = new LinkedHashMap<>(element);
        prefix.put("elemtype", "'0'");
        prefix.put("elemvalue", ruleCode);
        prefix.put("elemlenth", Integer.toString(settings.code().length()));
        prefix.put("eorder", "0");
        statements.add(upsert(plan, "pub_bcr_elem", "pk_billcodeelem", recordId(plan, "code-rule-prefix"), prefix));
        Map<String, String> sequence = new LinkedHashMap<>(element);
        sequence.put("elemtype", "'3'");
        sequence.put("elemvalue", "'nc.pub.billcode.BillCodePureDigitalSNGenerator'");
        sequence.put("elemlenth", Integer.toString(BmfLcdpPlan.CODE_SEQUENCE_DIGITS));
        sequence.put("eorder", "1");
        statements.add(upsert(plan, "pub_bcr_elem", "pk_billcodeelem", recordId(plan, "code-rule-sequence"), sequence));
        return statements;
    }

    private static List<Registration> userDefRegistration(BmfLcdpPlan plan) {
        List<Registration> statements = new ArrayList<>();
        for (BmfLcdpPlan.Entity entity : plan.userDefEntities()) {
            // 带 module/code，保证不同应用复用同一元数据时也不会共用同一个主键。
            String rule = recordId(plan, "userdef-rule/" + entity.id);
            long count = entity.pageFields.stream().filter(field -> "CUSTOM".equals(field.dataType)).count();
            statements.add(upsert(plan, "bd_userdefrule", "pk_userdefrule", rule, Map.of(
                    "code", literal(plan, entity.area()), "name", literal(plan, entity.label), "ruletype", "0",
                    "itemcount", Long.toString(count), "parent_id", literal(plan, plan.settings.pc.userDefCategory))));
            statements.add(upsert(plan, "bd_userdefruleref", "pk_userdefruleref",
                    recordId(plan, "userdef-reference/" + entity.id),
                    Map.of("pk_userdefrule", literal(plan, rule), "refclass", literal(plan, entity.id))));
        }
        return statements;
    }

    private static void addPageArea(BmfLcdpPlan plan, List<Registration> statements, String template,
                                    BmfLcdpPlan.Entity entity, String code, boolean form, int position) {
        String area = recordId(plan, "page-area/" + code);
        statements.add(upsert(plan, "pub_area", "pk_area", area, Map.of(
                "templetid", literal(plan, template), "code", literal(plan, code), "name", literal(plan, entity.label),
                "clazz", literal(plan, entity.voClass()), "metaid", literal(plan, entity.id), "metaname",
                literal(plan, entity.label),
                "metaspace", literal(plan, plan.settings.module() + "." + entity.area()), "areatype", form ? "1" : "2",
                "areastatus", "'browse'", "position", Integer.toString(position))));
        int index = 0;
        for (BmfLcdpPlan.PageField field : entity.pageFields) {
            String widget;
            String datatype;
            switch (field.dataType) {
                case "UFDate":
                case "UFDate_begin":
                case "UFDate_end":
                    datatype = "33";
                    widget = "datepicker";
                    break;
                case "UFDateTime":
                    datatype = "34";
                    widget = "datetimepicker";
                    break;
                case "UFBoolean":
                    datatype = "32";
                    widget = "switch";
                    break;
                case "CUSTOM":
                    datatype = "56";
                    widget = "input";
                    break;
                case "UFDouble":
                case "UFMoney":
                case "BigDecimal":
                case "Integer":
                    datatype = "31";
                    widget = "number";
                    break;
                default:
                    datatype = field.primary ? "51" : "1";
                    widget = "input";
            }
            boolean system = field.primary || Set.of("ts", "dr", "pk_group", "creator", "modifier", "creationtime",
                            "modifiedtime")
                    .contains(field.code.toLowerCase(Locale.ROOT));
            Map<String, String> values = new LinkedHashMap<>();
            values.put("areaid", literal(plan, area));
            values.put("classid", literal(plan, entity.id));
            values.put("proid", literal(plan, field.id));
            values.put("code", literal(plan, field.code));
            values.put("metapath", literal(plan, field.code));
            values.put("label", literal(plan, field.label));
            values.put("itemtype", literal(plan, widget));
            values.put("datatype", datatype);
            values.put("visible", system ? "'N'" : "'Y'");
            values.put("disabled", system ? "'Y'" : "'N'");
            values.put("position", Integer.toString(++index));
            values.put("width", "120");
            statements.add(upsert(plan, "pub_form_property", "pk_form_property",
                    recordId(plan, "page-field/" + code + "/" + field.code), values));
        }
        if (!entity.hasField("ts")) {
            statements.add(upsert(plan, "pub_form_property", "pk_form_property", recordId(plan,
                            "page-field/" + code + "/ts"),
                    Map.of("areaid", literal(plan, area), "classid", literal(plan, entity.id), "code", "'ts'",
                            "metapath", "'ts'",
                            "label", literal(plan, "时间戳"), "itemtype", "'input'", "datatype", "1", "position",
                            Integer.toString(++index),
                            "disabled", "'Y'", "visible", "'N'")));
        }
    }

    public static Registration upsert(BmfLcdpPlan plan, String table, String idColumn, String id,
                                      Map<String, String> fields) {
        Map<String, String> values = new java.util.TreeMap<>(fields);
        values.put("dr", "0");
        values.put("ts", literal(plan, NC_TIMESTAMP.format(plan.generatedAt)));
        String assignment = values.entrySet().stream().map(entry -> entry.getKey() + " = " + entry.getValue())
                .collect(java.util.stream.Collectors.joining(", "));
        String key = idColumn + " = " + literal(plan, id);
        String insert = plan.dialect == BmfDdlDialect.ORACLE || plan.dialect == BmfDdlDialect.DM
                ? "oracle/insert-if-missing.sql" : "insert-if-missing.sql";
        // 删除不能依赖本地推导的 id：官方 HOME 或旧版插件发布的行主键不同，必须按业务编码反查。
        String natural = naturalWhere(plan, table, idColumn, id, values);
        return new Registration(table, key, idColumn, natural, List.of(BmfLcdpTemplates.sql(plan, "update.sql",
                        Map.of("table", table, "assignments", assignment, "key", key)).stripTrailing(),
                BmfLcdpTemplates.sql(plan, insert, Map.of("table", table, "key", key,
                        "columns", idColumn + ", " + String.join(", ", values.keySet()),
                        "values", literal(plan, id) + ", " + String.join(", ", values.values()))).stripTrailing()));
    }

    /** 业务列优先级：命中第一个即用它定位真实行，绝不拿父记录的本地 id 当业务键。 */
    private static final String[] NATURAL_COLUMNS = {
            "code", "billtype", "billtypecode", "billcode", "menuitemcode", "btncode", "pagecode",
            "rulecode", "refclass", "src_billtype", "dest_billtype", "destfield"
    };

    /**
     * 生成按业务编码定位当前库中真实主键的条件。主应用链按 appcode/code 逐层下钻：
     * 应用注册 → 页面/按钮/菜单 → 页面模板 → 区域 → 区域字段。
     */
    private static String naturalWhere(BmfLcdpPlan plan, String table, String idColumn, String id,
                                       Map<String, String> values) {
        String app = literal(plan, plan.settings.code());
        String page = literal(plan, BmfLcdpSources.pageCode(plan));
        switch (table) {
            case "sm_appregister":
                return "code = " + app;
            case "sm_apppage":
                return "parentcode = " + app;
            case "sm_appbutnregister":
                return "pagecode = " + page;
            case "sm_appmenuitem":
                return "appcode = " + app;
            case "pub_page_templet":
                return "appcode = " + app;
            case "pub_area":
                return "templetid IN (SELECT pk_page_templet FROM pub_page_templet WHERE appcode = " + app + ")";
            case "pub_form_property":
                return "areaid IN (SELECT pk_area FROM pub_area WHERE templetid IN "
                        + "(SELECT pk_page_templet FROM pub_page_templet WHERE appcode = " + app + "))";
            case "pub_bcr_nbcr":
                return "code = " + app;
            case "pub_bcr_rulebase":
                return "rulecode = " + app;
            case "pub_bcr_elem":
                return "pk_billcodebase IN (SELECT pk_billcodebase FROM pub_bcr_rulebase WHERE rulecode = "
                        + app + ")";
            case "pub_vochange":
                return "dest_billtype = " + app;
            case "pub_vochange_b":
                return "pk_vochange IN (SELECT pk_vochange FROM pub_vochange WHERE dest_billtype = " + app + ")";
            default:
                break;
        }
        for (String column : NATURAL_COLUMNS) {
            String value = values.get(column);
            if (value != null) {
                return column + " = " + value;
            }
        }
        return idColumn + " = " + literal(plan, id);
    }

    public static final class Registration {
        public final String table;
        public final String key;
        public final List<String> statements;
        /** 真实主键列名，删除时按业务编码从库中反查，不依赖本地推导的 id。 */
        public final String idColumn;
        /** 按业务编码定位记录的条件；为空时退回按本地 id 删除。 */
        public final String naturalWhere;

        Registration(String table, String key, List<String> statements) {
            this(table, key, null, null, statements);
        }

        Registration(String table, String key, String idColumn, String naturalWhere, List<String> statements) {
            this.table = table;
            this.key = key;
            this.idColumn = idColumn;
            this.naturalWhere = naturalWhere;
            this.statements = statements;
        }
    }

    private static String referenceId(BmfLcdpPlan plan) {
        return recordId(plan, "reference");
    }

    public static String recordId(BmfLcdpPlan plan, String kind) {
        return stableId(kind + "/" + plan.settings.module() + "/" + plan.settings.code());
    }

    private static String stableId(String value) {
        // 与 NC6 及官方 OidGenerator 一致：4+2+14 = 20 位 NC 主键格式。
        return com.air.nc5dev.util.NcOidUtil.stableOid(value);
    }

    public static String literal(BmfLcdpPlan plan, String value) {
        String quoted = "'" + value.replace("'", "''") + "'";
        if (plan.dialect == BmfDdlDialect.SQLSERVER) {
            return "N" + quoted;
        }
        if (plan.dialect == BmfDdlDialect.MYSQL && value.indexOf('\\') >= 0) {
            return "CONCAT(" + quoted.replace("\\", "', CHAR(92), '") + ")";
        }
        return quoted;
    }

    public static Path publish(Path module, Path frontend, BmfLcdpPlan plan, NCDataSourceVO source, boolean overwrite,
                               ProgressIndicator indicator) throws Exception {
        return publish(module, frontend, plan, source, overwrite, false, false, indicator);
    }

    public static Path publish(Path module, Path frontend, BmfLcdpPlan plan, NCDataSourceVO source, boolean overwrite,
                               boolean backup, boolean clearRegistration, ProgressIndicator indicator) throws Exception {
        return publish(module, frontend, plan, source, overwrite, backup, clearRegistration, indicator, null);
    }

    /**
     * 所有产物（SQL 脚本、后端源码、前端源码、元数据）统一写入指定的本地输出目录。
     */
    public static Path publishTo(Path output, BmfLcdpPlan plan, NCDataSourceVO source, boolean overwrite,
                                 boolean backup, boolean clearRegistration, ProgressIndicator indicator,
                                 String backupSuffix)
            throws Exception {
        return publishTo(output, output, plan, source, overwrite, backup, clearRegistration, indicator, backupSuffix);
    }

    /**
     * 同 {@link #publishTo(Path, BmfLcdpPlan, NCDataSourceVO, boolean, boolean, boolean, ProgressIndicator, String)}，
     * 但本地发布历史写到 {@code projectBase/.idea/ncc-publish-history.json}。
     */
    public static Path publishTo(Path output, Path projectBase, BmfLcdpPlan plan, NCDataSourceVO source,
                                 boolean overwrite, boolean backup, boolean clearRegistration,
                                 ProgressIndicator indicator, String backupSuffix) throws Exception {
        return publishTo(output, projectBase, plan, source, overwrite, backup, clearRegistration, indicator,
                backupSuffix, false);
    }

    /**
     * @param overwriteExisting 勾选「已存在节点是否直接覆盖」时，目标库已有同编码应用不再报错。
     */
    public static Path publishTo(Path output, Path projectBase, BmfLcdpPlan plan, NCDataSourceVO source,
                                 boolean overwrite, boolean backup, boolean clearRegistration,
                                 ProgressIndicator indicator, String backupSuffix, boolean overwriteExisting)
            throws Exception {
        return publish(output, output, output, projectBase, plan, source, overwrite, backup, clearRegistration,
                indicator, backupSuffix, overwriteExisting);
    }

    public static Path publish(Path module, Path frontend, BmfLcdpPlan plan, NCDataSourceVO source, boolean overwrite,
                               boolean backup, boolean clearRegistration, ProgressIndicator indicator,
                               String backupSuffix)
            throws Exception {
        return publish(module, frontend, null, module, plan, source, overwrite, backup, clearRegistration, indicator,
                backupSuffix);
    }

    private static Path publish(Path module, Path frontend, Path output, Path projectBase, BmfLcdpPlan plan,
                                NCDataSourceVO source, boolean overwrite, boolean backup, boolean clearRegistration,
                                ProgressIndicator indicator, String backupSuffix) throws Exception {
        return publish(module, frontend, output, projectBase, plan, source, overwrite, backup, clearRegistration,
                indicator, backupSuffix, false);
    }

    private static Path publish(Path module, Path frontend, Path output, Path projectBase, BmfLcdpPlan plan,
                                NCDataSourceVO source, boolean overwrite, boolean backup, boolean clearRegistration,
                                ProgressIndicator indicator, String backupSuffix, boolean overwriteExisting)
            throws Exception {
        Path root = module.toRealPath();
        Path frontRoot = frontend.toRealPath();
        // output 非空时，前端目录也指向同一个输出根，保持生成文件内的相对路径结构。
        Path codeRoot = output == null ? root : output.toRealPath();
        Path webRoot = output == null ? frontRoot : codeRoot;
        validateOutputs(codeRoot, webRoot, plan.files);
        validateOutputs(codeRoot, webRoot, plan.extensions);
        List<Registration> registrations = registrations(plan);
        List<String> statements = registrations.stream().flatMap(row -> row.statements.stream())
                .collect(java.util.stream.Collectors.toList());
        List<Map<String, String>> deleteTargets = deletionTargets(plan, registrations);
        String schemaSql = plan.ddl == null ? "" : plan.ddl.script();
        String registerSql = registrationSql(plan, statements);
        String deleteSql = deleteTargets.isEmpty() ? ""
                : BmfLcdpTemplates.sql(plan, "delete.sql", Map.of("targets", deleteTargets));
        boolean execute = source != null && (plan.ddl != null || !statements.isEmpty());
        Path script = null;
        List<String> created = new ArrayList<>();
        List<String> backups = new ArrayList<>();
        String stage = "校验发布";
        indicator.setText(stage);
        indicator.checkCanceled();
        try (Connection connection = execute ? connect(source) : null) {
            BmfDdlDialect actual = connection == null ? null
                    : validateDatabase(connection, plan, statements, overwriteExisting);
            stage = "写入脚本";
            indicator.setText(stage);
            indicator.checkCanceled();
            script = newDirectory(codeRoot);
            if (plan.ddl != null) {
                Files.writeString(script.resolve("01-schema.sql"), schemaSql, StandardCharsets.UTF_8);
            }
            if (!statements.isEmpty()) {
                Files.writeString(script.resolve("02-register.sql"),
                        registerSql, StandardCharsets.UTF_8);
                if (!deleteTargets.isEmpty()) {
                    Files.writeString(script.resolve("03-delete.sql"),
                            deleteSql, StandardCharsets.UTF_8);
                }
            }
            save(projectBase, plan, "待执行");
            stage = "生成源码";
            indicator.setText(stage);
            indicator.checkCanceled();
            write(codeRoot, webRoot, plan.files, overwrite);
            write(codeRoot, webRoot, plan.extensions, false);
            if (connection != null) {
                if (backup && !statements.isEmpty()) {
                    stage = "备份受影响表";
                    indicator.setText(stage);
                    DatabaseTableBackup.copy(connection, actual.databaseDialect(),
                            registrations.stream().map(row -> row.table).collect(java.util.stream.Collectors.toList()),
                            backups, indicator, backupSuffix);
                    Files.write(script.resolve("00-backups.txt"), backups, StandardCharsets.UTF_8);
                }
                if (plan.ddl != null) {
                    stage = "执行建表";
                    indicator.setText(stage);
                    plan.ddl.execute(connection, indicator, created, new ArrayList<>(), false);
                }
                if (!statements.isEmpty()) {
                    stage = "执行注册";
                    indicator.setText(stage);
                    connection.setAutoCommit(false);
                    try (var statement = connection.createStatement()) {
                        statement.setQueryTimeout(60);
                        if (clearRegistration) {
                            for (Map<String, String> target : deleteTargets) {
                                indicator.checkCanceled();
                                indicator.setText2("清理 " + target.get("table"));
                                statement.executeUpdate(BmfLcdpTemplates.sql(plan, "delete-record.sql",
                                        Map.of("target", target)).stripTrailing());
                            }
                        }
                        for (String sql : statements) {
                            indicator.checkCanceled();
                            statement.executeUpdate(sql);
                        }
                        if (plan.businessFlow != null) {
                            checkBusinessFlow(connection, plan, true);
                        }
                        connection.commit();
                    } catch (Exception error) {
                        error.printStackTrace();
                        LogUtil.error(error.toString(), error);

                        try {
                            connection.rollback();
                        } catch (SQLException rollback) {
                            rollback.printStackTrace();
                            LogUtil.error(rollback.toString(), rollback);

                            error.addSuppressed(rollback);
                        }
                        throw error;
                    }
                }
                // 回写官方历史表（cfy_history / cfy_mobile_history / cfy_ref_history）：
                // 官方每次下载/发布都会记录表单快照与产物路径，插件原先只读不写。
                // 这是辅助功能，失败只记日志、不阻断已经成功的主发布事务。
                try {
                    stage = "回写历史记录";
                    indicator.setText(stage);
                    String snapshot = historyConfigJson(plan);
                    String downloadConfig = referenceDownloadConfig(plan);
                    String downloadResult = referenceDownloadResult(plan);
                    List<String> history = BmfLcdpHistoryWriter.writebackStatements(plan, snapshot,
                            downloadConfig, downloadResult);
                    if (!history.isEmpty()) {
                        try (var historyStatement = connection.createStatement()) {
                            historyStatement.setQueryTimeout(60);
                            for (String sql : history) {
                                indicator.checkCanceled();
                                historyStatement.executeUpdate(sql);
                            }
                        }
                        connection.commit();
                    }
                } catch (Exception historyError) {
                    LogUtil.info("回写官方历史记录失败（不影响发布结果）：" + historyError);
                }
                stage = "保存发布结果";
                indicator.setText(stage);
                save(script, plan, "已执行");
            } else if (plan.ddl == null && statements.isEmpty()) {
                save(script, plan, "已生成");
            }
            return script;
        } catch (Exception error) {
            if (script != null) {
                try {
                    save(script, plan, "失败 · " + stage);
                } catch (IOException saveFailure) {
                    error.addSuppressed(saveFailure);
                }
            }
            throw new IllegalStateException(stage + "失败 · " + error.getMessage()
                    + missingTableHint(error)
                    + (script == null ? "" : "\n发布记录：" + script)
                    + (created.isEmpty() ? "" : "\n已建表：" + String.join("、", created))
                    + (backups.isEmpty() ? "" : "\n已创建备份表：" + String.join("、", backups)), error);
        }
    }

    private static BmfDdlDialect validateDatabase(Connection connection, BmfLcdpPlan plan, List<String> statements,
                                                  boolean overwriteExisting) throws SQLException {
        BmfDdlDialect actual = BmfDdlDialect.detectProduct(connection.getMetaData().getDatabaseProductName());
        if (actual != plan.dialect) {
            throw new SQLException("已连接的数据库与生成方言不一致：" + plan.dialect.label());
        }
        if (plan.settings.registerApp()) {
            checkApp(connection, plan, overwriteExisting);
        }
        if (plan.settings.kind() == BmfLcdpPlan.Kind.REFERENCE && !statements.isEmpty()) {
            checkReference(connection, plan);
        }
        if (plan.archiveReference != null && plan.archiveReference.settings.front()) {
            checkReference(connection, plan.archiveReference);
        }
        if (plan.settings.pc.codeRule) {
            try (var query = connection.prepareStatement(CHECK_CODE_RULE_SQL)) {
                query.setString(1, plan.settings.code());
                try (var rows = query.executeQuery()) {
                    while (rows.next()) {
                        if (!recordId(plan, "code-rule").equals(rows.getString(1).trim())) {
                            throw new SQLException("目标库已有同编码规则：" + plan.settings.code());
                        }
                    }
                }
            }
        }
        if (!plan.settings.pc.userDefCategory.isBlank()) {
            checkUserDef(connection, plan);
        }
        // 官方 pluFetch 用单据类型参照选择来源；手输编码时同样要求库中真实存在。
        checkFetchSources(connection, plan);
        if (plan.businessFlow != null) {
            checkBusinessFlow(connection, plan, false);
        }
        return actual;
    }

    private static void checkFetchSources(Connection connection, BmfLcdpPlan plan) throws SQLException {
        if (!plan.settings.features.fetchBill || plan.settings.features.fetchSources.isBlank()) {
            return;
        }
        try (var query = connection.prepareStatement(
                "SELECT COUNT(*) FROM bd_billtype WHERE pk_billtypecode = ? AND dr = 0")) {
            query.setQueryTimeout(SQL_TIMEOUT_SECONDS);
            for (String code : plan.settings.features.fetchSources.split(",")) {
                String source = code.trim();
                if (source.isEmpty()) {
                    continue;
                }
                query.setString(1, source);
                try (var rows = query.executeQuery()) {
                    if (!rows.next() || rows.getInt(1) == 0) {
                        throw new SQLException("拉单来源单据类型不存在：" + source);
                    }
                }
            }
        }
    }

    private static void checkBusinessFlow(Connection connection, BmfLcdpPlan plan, boolean registered)
            throws SQLException {
        try (var query = connection.prepareStatement(checkBusinessFlowSql(registered))) {
            query.setString(1, plan.settings.billType());
            query.setString(2, plan.componentName);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || rows.getInt(1) != 1) {
                    String message = registered ? "业务流注册结果已变更，请重新发布"
                            : "业务流需要目标库中有且只有一个属于当前 BMF 组件且启用审批的单据类型";
                    throw new SQLException(message + "：" + plan.settings.billType());
                }
            }
        }
    }

    private static void checkApp(Connection connection, BmfLcdpPlan plan, boolean overwriteExisting)
            throws SQLException {
        var settings = plan.settings;
        // 勾选「已存在节点是否直接覆盖」时，同编码应用不再当作失败：执行阶段本来就会按 code 反查真实主键
        // 先 delete 再 insert；未勾选时保持拦截并提示可勾选覆盖，避免误覆盖目标库已有的节点。
        try (var statement = connection.prepareStatement(
                "SELECT pk_appregister FROM sm_appregister WHERE UPPER(code) = UPPER(?) AND COALESCE(dr, 0) = 0")) {
            statement.setString(1, settings.code());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (!recordId(plan, "app").equals(rows.getString(1).trim()) && !overwriteExisting) {
                        throw new SQLException("目标库已有同编码应用：" + settings.code()
                                + "；如需覆盖请勾选「已存在节点是否直接覆盖」后重试");
                    }
                }
            }
        }
        // appclass 写回 code：按 code 反查 pk，且必须属于当前应用注册模块（恢复严格校验）。
        try (var statement = connection.prepareStatement(
                "SELECT pk_appregister, own_module FROM sm_appregister WHERE code = ?"
                        + " AND apptype NOT IN (1, 2) AND COALESCE(dr, 0) = 0")) {
            statement.setString(1, settings.appCategory());
            try (var rows = statement.executeQuery()) {
                boolean found = false;
                while (rows.next()) {
                    String ownModule = rows.getString(2);
                    if (ownModule == null || ownModule.isBlank() || ownModule.equals(settings.moduleCode())) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    throw new SQLException("找不到指定模块下的应用分类：" + settings.appCategory());
                }
            }
        }
        if (!settings.menuParent().isBlank()) {
            try (var statement = connection.prepareStatement(PARENT_MENU_LOCATION_SQL)) {
                statement.setString(1, settings.menuParent());
                try (var rows = statement.executeQuery()) {
                    if (!rows.next() || rows.getString(1) == null || rows.next()) {
                        throw new SQLException("找不到唯一的上级菜单项：" + settings.menuParent());
                    }
                }
            }
        }
    }

    private static void checkUserDef(Connection connection, BmfLcdpPlan plan) throws SQLException {
        try (var query = connection.prepareStatement(USERDEF_CATEGORY_SQL)) {
            query.setString(1, plan.settings.pc.userDefCategory);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("找不到用户定义属性组分类：" + plan.settings.pc.userDefCategory);
                }
            }
        }
        try (var query = connection.prepareStatement(USERDEF_ENTITY_SQL)) {
            for (BmfLcdpPlan.Entity entity : plan.userDefEntities()) {
                query.setString(1, entity.id);
                try (var rows = query.executeQuery()) {
                    while (rows.next()) {
                        if (!recordId(plan, "userdef-rule/" + entity.id).equals(rows.getString(1).trim())) {
                            throw new SQLException("实体已有自定义项注册，请保留现有配置：" + entity.label);
                        }
                    }
                }
            }
        }
    }

    private static void checkReference(Connection connection, BmfLcdpPlan plan) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT pk_refinfo FROM bd_refinfo WHERE COALESCE(dr, 0) = 0 AND (UPPER(code) = UPPER(?) OR name = ?)"
        )) {
            statement.setString(1, plan.settings.code());
            statement.setString(2, plan.settings.name());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (!referenceId(plan).equals(rows.getString(1).trim())) {
                        throw new SQLException("目标库已存在同编码或同名称的参照：" + plan.settings.code());
                    }
                }
            }
        }
        try (var statement = connection.prepareStatement(
                "SELECT pk_config FROM cfy_ref_config WHERE COALESCE(dr, 0) = 0 AND UPPER(code) = UPPER(?)")) {
            statement.setString(1, plan.settings.code());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (!referenceId(plan).equals(rows.getString(1).trim())) {
                        throw new SQLException("目标库已存在同编码的参照配置：" + plan.settings.code());
                    }
                }
            }
        }
    }

    /** ORA-00942 给出可执行的排查提示，避免只把原始 JDBC 错误抛给用户。 */
    private static String missingTableHint(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            boolean missing = cause instanceof java.sql.SQLException
                    && ((java.sql.SQLException) cause).getErrorCode() == 942;
            String message = cause.getMessage();
            if (missing || (message != null && message.contains("ORA-00942"))) {
                return "\n提示：当前连接 schema 下找不到 NCC 业务表（如 sm_appregister / bd_billtype）。"
                        + "请确认选择的是 NCC/YONPROD 业务库数据源，且连接用户指向业务表所在 schema。";
            }
        }
        return "";
    }

    public static Connection connect(NCDataSourceVO source) throws SQLException {
        try {
            return DatabaseConnections.connect(source);
        } catch (ClassNotFoundException missingDriver) {
            throw new SQLException("当前数据源的 JDBC 驱动不可用：" + source.getDriverClassName(), missingDriver);
        }
    }

    private static void write(Path module, Path frontend, Map<String, String> files, boolean overwrite) {
        Map<String, String> backendFiles = new java.util.LinkedHashMap<>();
        Map<String, String> frontendFiles = new java.util.LinkedHashMap<>();
        files.forEach((path, source) -> (path.startsWith("hotwebs/") ? frontendFiles : backendFiles).put(path, source));
        BmfJavaOutput.write(module, backendFiles, overwrite);
        BmfJavaOutput.write(frontend, frontendFiles, overwrite);
    }

    public static Path outputRoot(Path module, Path frontend, String name) {
        return name.startsWith("hotwebs/") ? frontend : module;
    }

    private static void validateOutputs(Path module, Path frontend, Map<String, String> files) throws IOException {
        for (String name : files.keySet()) {
            Path root = outputRoot(module, frontend, name);
            Path path = root.resolve(name).normalize();
            if (!path.startsWith(root) || path.equals(root) || (Files.exists(path) && !Files.isRegularFile(path))) {
                throw new IOException("生成路径越界：" + name);
            }
            for (Path part = path; part != null && !part.equals(root); part = part.getParent()) {
                if (Files.isSymbolicLink(part)) {
                    throw new IOException("生成路径包含符号链接：" + part);
                }
            }
        }
    }

    /**
     * 脚本目录名（年_月_日_时_分_秒），预览与落盘共用同一格式。
     */
    public static String scriptStamp(LocalDateTime time) {
        return STAMP.format(time);
    }

    public static Path newDirectory(Path root) throws IOException {
        Path script = root.resolve("script");
        if (Files.isSymbolicLink(script)) {
            throw new IOException("脚本目录是符号链接：" + script);
        }
        Files.createDirectories(script);
        if (!script.toRealPath().startsWith(root)) {
            throw new IOException("脚本目录超出所属模块：" + script);
        }
        // 正常路径完全不变：直接以当前时间建目录；仅当目录已存在时顺延 1 秒重试。
        // 最多顺延 300 秒，超限抛回原始 FileAlreadyExistsException，避免异常数据死循环。
        LocalDateTime time = LocalDateTime.now();
        FileAlreadyExistsException conflict = null;
        for (int index = 0; index <= 300; index++) {
            try {
                return Files.createDirectory(script.resolve(scriptStamp(time.plusSeconds(index))));
            } catch (FileAlreadyExistsException occupied) {
                conflict = occupied;
            }
        }
        throw conflict;
    }

    private static void save(Path projectBase, BmfLcdpPlan plan, String state) throws IOException {
        var settings = plan.settings;
        Properties properties = new Properties();
        properties.setProperty("historyFormat", BmfLcdpPlan.HISTORY_FORMAT);
        properties.setProperty("component", plan.component);
        properties.setProperty("dialect", plan.dialect.name());
        properties.setProperty("kind", settings.kind().name());
        properties.setProperty("layout", settings.layout().name());
        properties.setProperty("module", settings.module());
        properties.setProperty("code", settings.code());
        properties.setProperty("name", settings.name());
        properties.setProperty("javaPackage", settings.javaPackage());
        properties.setProperty("codeField", settings.codeField());
        properties.setProperty("nameField", settings.nameField());
        properties.setProperty("parentField", settings.parentField());
        properties.setProperty("front", Boolean.toString(settings.front()));
        properties.setProperty("java", Boolean.toString(settings.java()));
        properties.setProperty("vo", Boolean.toString(settings.vo()));
        properties.setProperty("metadata", Boolean.toString(settings.metadata()));
        properties.setProperty("ddl", Boolean.toString(settings.ddl()));
        properties.setProperty("moduleCode", settings.moduleCode());
        properties.setProperty("appCategory", settings.appCategory());
        properties.setProperty("orgType", settings.orgType());
        properties.setProperty("menuParent", settings.menuParent());
        properties.setProperty("billType", settings.billType());
        properties.setProperty("functionType", settings.pc.functionType.name());
        properties.setProperty("menuCode", settings.pc.menuCode);
        properties.setProperty("menuName", settings.pc.menuName);
        properties.setProperty("attachments", Boolean.toString(settings.pc.attachments));
        properties.setProperty("printing", Boolean.toString(settings.pc.printing));
        properties.setProperty("listDetails", Boolean.toString(settings.pc.listDetails));
        properties.setProperty("embeddedReports", Boolean.toString(settings.pc.embeddedReports));
        properties.setProperty("approvalFlow", Boolean.toString(settings.pc.approvalFlow));
        if (settings.pc.archiveReference != null) {
            properties.setProperty("archiveReference", settings.pc.archiveReference.name());
        }
        properties.setProperty("archiveStatus", Boolean.toString(settings.pc.archiveStatus));
        properties.setProperty("codeRule", Boolean.toString(settings.pc.codeRule));
        properties.setProperty("userDefCategory", settings.pc.userDefCategory);
        properties.setProperty("openApi", Boolean.toString(settings.pc.openApi));
        properties.setProperty("spreadsheet", Boolean.toString(settings.pc.spreadsheet));
        properties.setProperty("businessFlow", Boolean.toString(settings.pc.businessFlow));
        BmfLcdpPlan.Features features = settings.features;
        properties.setProperty("fetchBill", Boolean.toString(features.fetchBill));
        properties.setProperty("outExchange", Boolean.toString(features.outExchange));
        properties.setProperty("controlScope", Boolean.toString(features.controlScope));
        properties.setProperty("sharedWorkflow", Boolean.toString(features.sharedWorkflow));
        properties.setProperty("mobileEmbed", Boolean.toString(features.mobileEmbed));
        properties.setProperty("fiPlatform", Boolean.toString(features.fiPlatform));
        properties.setProperty("fetchSources", features.fetchSources);
        properties.setProperty("controlMode", features.controlMode);
        properties.setProperty("mobileClass", features.mobileClass);
        properties.setProperty("mobileCode", features.mobileCode);
        properties.setProperty("mobileName", features.mobileName);
        properties.setProperty("state", state);
        BmfLcdpPublishHistory.save(projectBase, properties);
    }
}

package com.air.nc5dev.editor.bmf.publish.ncc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 发布成功后回写官方历史表，补齐插件原先"只读不写"的功能缺口。
 *
 * <p>三个发布入口与官方历史表一一对应：代码定制(DESKTOP) → cfy_history、移动代码定制(MOBILE) →
 * cfy_mobile_history、参照生成器(REFERENCE) → cfy_ref_history。每条历史语句由
 * {@link BmfLcdpPublish#upsert} 生成"按主键 UPDATE + INSERT … WHERE NOT EXISTS"两条方言无关的
 * SQL，由调用方和注册语句一起放进同一个事务执行。主键用 {@link BmfLcdpPublish#recordId}
 * 按 componentid + kind + code 生成稳定的 20 位 ID，重复发布同一应用命中同一条记录（幂等）。</p>
 */
public final class BmfLcdpHistoryWriter {

    private static final String VERSION = "2505";

    /**
     * NCC 代码定制（DESKTOP，发布弹框"发布/下载"按钮）回写表 cfy_history。
     * 字段列序：pk_history（主键）、pk_appregister、page_type、componentid、version、history_data、
     * creator、createtime、dr、ts。history_data 为整个表单 JSON（官方 CfyHistoryVO.history_data）。
     */
    public static String DESKTOP_TABLE = "cfy_history";

    /**
     * NCC 移动代码定制（MOBILE，发布弹框"发布/下载"按钮）回写表 cfy_mobile_history。
     * 字段列序：pk_history（主键）、pk_appregister、page_type、componentid、version、config_data、
     * creator、creationtime、dr、ts。注意时间列名为 creationtime（官方 HistoryVO.creationtime）。
     */
    public static String MOBILE_TABLE = "cfy_mobile_history";

    /**
     * NCC 参照生成器（REFERENCE，发布弹框"下载代码"按钮）回写表 cfy_ref_history。
     * 字段列序：pk_history（主键）、componentid、is_debug、front_path、backend_path、
     * download_config、download_result、dr、ts。download_config / download_result 是官方
     * RefHistoryVO 的两个 JSON 列（各参照配置的生成开关与产物路径）。
     */
    public static String REFERENCE_TABLE = "cfy_ref_history";

    private BmfLcdpHistoryWriter() {
    }

    /**
     * 生成历史回写 SQL。
     *
     * @param plan                当前发布计划（提供 kind、component、方言、时间戳、产物路径）
     * @param configJson          表单快照 JSON，DESKTOP 写 history_data、MOBILE 写 config_data
     * @param downloadConfigJson  参照产物配置 JSON（每个参照的 generateCode/generateScript），仅 REFERENCE 使用
     * @param downloadResultJson  参照产物路径 JSON（indexJs/frontLang/actions/authXmls），仅 REFERENCE 使用
     * @return 可直接交给 connection.createStatement().executeUpdate() 的语句列表（每个入口 2 条）
     */
    public static List<String> writebackStatements(BmfLcdpPlan plan, String configJson,
                                            String downloadConfigJson, String downloadResultJson) {
        BmfLcdpPlan.Kind kind = plan.settings.kind();
        String id = BmfLcdpPublish.recordId(plan, "history/" + kind.name().toLowerCase(Locale.ROOT));
        Map<String, String> values;
        String table;
        switch (kind) {
            case DESKTOP:
                table = DESKTOP_TABLE;
                values = desktopValues(plan, configJson);
                break;
            case MOBILE:
                table = MOBILE_TABLE;
                values = mobileValues(plan, configJson);
                break;
            case REFERENCE:
                table = REFERENCE_TABLE;
                values = referenceValues(plan, downloadConfigJson, downloadResultJson);
                break;
            default:
                return List.of();
        }
        return new ArrayList<>(BmfLcdpPublish.upsert(plan, table, "pk_history", id, values).statements);
    }

    /** DESKTOP：pk_appregister 与插件的应用注册共用主键，未注册应用时写官方占位符 '~'。 */
    private static Map<String, String> desktopValues(BmfLcdpPlan plan, String configJson) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("pk_appregister", appRegisterPk(plan));
        values.put("page_type", BmfLcdpPublish.literal(plan, plan.settings.layout().name()));
        values.put("componentid", BmfLcdpPublish.literal(plan, plan.component));
        values.put("version", BmfLcdpPublish.literal(plan, VERSION));
        values.put("history_data", dataLiteral(plan, configJson));
        values.put("creator", BmfLcdpPublish.literal(plan, "~"));
        values.put("createtime", BmfLcdpPublish.literal(plan, BmfLcdpPublish.NC_TIMESTAMP.format(plan.generatedAt)));
        return values;
    }

    /** MOBILE：字段与官方 HistoryVO 一致，时间列是 creationtime。 */
    private static Map<String, String> mobileValues(BmfLcdpPlan plan, String configJson) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("pk_appregister", appRegisterPk(plan));
        values.put("page_type", BmfLcdpPublish.literal(plan, plan.settings.layout().name()));
        values.put("componentid", BmfLcdpPublish.literal(plan, plan.component));
        values.put("version", BmfLcdpPublish.literal(plan, VERSION));
        values.put("config_data", dataLiteral(plan, configJson));
        values.put("creator", BmfLcdpPublish.literal(plan, "~"));
        values.put("creationtime", BmfLcdpPublish.literal(plan, BmfLcdpPublish.NC_TIMESTAMP.format(plan.generatedAt)));
        return values;
    }

    /** REFERENCE：front_path/backend_path 从产物相对路径推导，download_* 直接用官方 JSON 结构。 */
    private static Map<String, String> referenceValues(BmfLcdpPlan plan,
                                                       String downloadConfigJson, String downloadResultJson) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("componentid", BmfLcdpPublish.literal(plan, plan.component));
        values.put("is_debug", "'N'");
        values.put("front_path", BmfLcdpPublish.literal(plan, artifactPath(plan, true)));
        values.put("backend_path", BmfLcdpPublish.literal(plan, artifactPath(plan, false)));
        values.put("download_config", BmfLcdpPublish.literal(plan, jsonOrEmpty(downloadConfigJson)));
        values.put("download_result", BmfLcdpPublish.literal(plan, jsonOrEmpty(downloadResultJson)));
        return values;
    }

    /**
     * 表单快照写 BLOB：优先复用插件已有的按方言二进制字面量；Oracle/DM 下 JSON 超过
     * utl_raw.cast_to_raw 的 VARCHAR2 参数上限时退化为普通字符串字面量，避免回写阻断发布。
     */
    private static String dataLiteral(BmfLcdpPlan plan, String configJson) {
        String json = jsonOrEmpty(configJson);
        try {
            return BmfLcdpPublish.blobLiteral(plan, json);
        } catch (IllegalArgumentException tooLarge) {
            return BmfLcdpPublish.literal(plan, json);
        }
    }

    private static String appRegisterPk(BmfLcdpPlan plan) {
        return BmfLcdpPublish.literal(plan,
                plan.settings.registerApp() ? BmfLcdpPublish.recordId(plan, "app") : "~");
    }

    private static String jsonOrEmpty(String value) {
        return value == null || value.isBlank() ? "{}" : value;
    }

    /** 从 plan.files 中取第一个前端/后端产物所在的目录，供 cfy_ref_history 的路径列回写。 */
    private static String artifactPath(BmfLcdpPlan plan, boolean front) {
        for (String path : plan.files.keySet()) {
            if (path.startsWith("hotwebs/") != front) {
                continue;
            }
            int slash = path.lastIndexOf('/');
            return slash < 0 ? "" : path.substring(0, slash + 1);
        }
        return "";
    }
}

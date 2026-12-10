package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * NC6 功能节点「多语资源设置」的发布回写行生成。
 *
 * <p>官方入口链（UAP-STUDIO 反编译确认）：
 * nc.ui.sm.sysfunc.action.MultiLangSetupAction → nc.ui.ml.FunNodeResSetUpDlg →
 * SFServiceFacility.getMultiLanguageService().storeUserCoustomRes(MLResPropVO[], Language, langClass)。
 * 对话框的 ResTableModel 列对应 MLResPropVO 的 resID / displayName / customName / chineseMeaning，
 * 其中 customName 就是用户输入的多语文本，langClass 是功能节点编码。</p>
 *
 * <p> tableName/列集依据 NC6 公开资料与上述调用链推断；UAP-STUDIO 安装包只含客户端类，
 * 未包含 storeUserCoustomRes 的服务端实现，物理表结构需在目标 NC6 库核对后再接线发布。</p>
 */
public final class BmfSwingI18nWriter {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 多语资源注册表（对应"多语资源设置"按钮写入的资源主键行）。
     * 字段列序：pk_resregister（主键）、resid、resmodule、dr、ts。
     */
    public static final String RES_REGISTER_TABLE = "sm_res_register";

    /**
     * 多语资源语言项表（每个资源 × 语言一行，resvalue 存多语文本）。
     * 字段列序：pk_resitem（主键）、pk_resregister、langcode、resvalue、dr、ts。
     */
    public static final String RES_ITEM_TABLE = "sm_res_item";

    private BmfSwingI18nWriter() {
    }

    /**
     * 生成功能名称与菜单名称的多语注册行，调用方把结果并入 BmfSwingNodePlan.rows 即可。
     * resid 优先取 options 的 functionResource / menuResource，否则用功能编码 / 菜单编码。
     * 语言列表取 options 的 language（逗号分隔），缺省 simchn。
     */
    public static List<BmfSwingNodePlan.Row> i18nRows(BmfSwingNodePlan plan) {
        return i18nRows(plan.request);
    }

    /** 供 BmfSwingNodePlan.prepare() 在构造 plan 之前并入 rows 时调用。 */
    public static List<BmfSwingNodePlan.Row> i18nRows(BmfSwingNodePlan.Request request) {
        String prefix = request.moduleCode + "/" + request.code + "/i18n";
        String now = LocalDateTime.now().format(TIME);
        List<BmfSwingNodePlan.Row> rows = new ArrayList<>();
        Set<String> languages = languages(request.options.value("language", "simchn"));
        addResource(rows, prefix, request.options.value("functionResource", request.code),
                request.name, request.moduleCode, languages, now);
        if (!request.menuCode.isEmpty()) {
            addResource(rows, prefix, request.options.value("menuResource", request.menuCode),
                    request.options.value("menuName", request.name), request.moduleCode, languages, now);
        }
        return rows;
    }

    /** 一个资源写一条注册表行，每种语言写一条语言项行，主键沿用 BmfSwingNodePlan.key 的稳定 ID。 */
    private static void addResource(List<BmfSwingNodePlan.Row> rows, String prefix, String resid,
                                    String name, String module, Set<String> languages, String now) {
        String registerId = BmfSwingNodePlan.key(prefix, "register/" + resid);
        rows.add(new BmfSwingNodePlan.Row(RES_REGISTER_TABLE, "pk_resregister", registerId,
                "resid", resid, "resmodule", module, "dr", 0, "ts", now));
        for (String lang : languages) {
            rows.add(new BmfSwingNodePlan.Row(RES_ITEM_TABLE, "pk_resitem",
                    BmfSwingNodePlan.key(prefix, "item/" + resid + "/" + lang),
                    "pk_resregister", registerId, "langcode", lang, "resvalue", name,
                    "dr", 0, "ts", now));
        }
    }

    private static Set<String> languages(String raw) {
        Set<String> languages = new LinkedHashSet<>();
        for (String part : raw.split("[,，]")) {
            String lang = part.trim().toLowerCase(Locale.ROOT);
            if (!lang.isEmpty()) languages.add(lang);
        }
        if (languages.isEmpty()) languages.add("simchn");
        return languages;
    }
}

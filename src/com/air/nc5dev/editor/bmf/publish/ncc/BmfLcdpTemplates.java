package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.util.template.CodeTemplates;

import java.util.Map;

/**
 * 低代码模板入口。四个发布入口的模板各自隔离在 templates/bmf/generate_* 目录下，
 * 这里按入口分组解析，避免不同按钮共用同一份模板互相干扰。
 */
public final class BmfLcdpTemplates {
    private BmfLcdpTemplates() {
    }

    /** 兼容旧调用：默认走 PC 代码定制模板目录。 */
    public static String render(String name) {
        return render(folder(BmfLcdpPlan.Kind.DESKTOP), name);
    }

    public static String render(String name, Map<String, Object> model) {
        return render(folder(BmfLcdpPlan.Kind.DESKTOP), name, model);
    }

    /** 按发布入口的模板目录渲染。 */
    public static String render(String folder, String name) {
        return CodeTemplates.render("bmf/" + folder + "/" + name);
    }

    public static String render(String folder, String name, Map<String, Object> model) {
        return CodeTemplates.render("bmf/" + folder + "/" + name, model);
    }

    /** 按计划所属入口渲染 SQL 模板。 */
    public static String sql(BmfLcdpPlan plan, String name, Map<String, Object> model) {
        return render(folder(plan), "sql/" + name, model);
    }

    /** 发布入口 → 模板目录。 */
    public static String folder(BmfLcdpPlan.Kind kind) {
        switch (kind) {
            case DESKTOP:
                return "generate_ncc_pc";
            case REFERENCE:
                return "generate_ncc_ref";
            case MOBILE:
                return "generate_ncc_mobile";
            default:
                throw new IllegalArgumentException("未知代码定制类型：" + kind);
        }
    }

    public static String folder(BmfLcdpPlan plan) {
        return folder(plan.settings.kind());
    }
}

package com.air.nc5dev.editor.bmf.publish.generate_ncc_pc;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 补齐官方 codefactory/common/path.catalog 中 DESKTOP 代码定制的标准类骨架。
 *
 * <p>官方模板（CoreService/ICoreService/TranslatorService、Portalclass、CopyAction、
 * ImportService/ExportService、WFlowBillAction/PFlowBillAction/PFlowCheckClass、
 * PushVoucherAction）依赖完整的 application 元数据模型，本插件的模型只有主实体、表、主键等
 * 有限信息，因此按官方类名/包名/继承关系/关键方法生成精简骨架：保留平台标准依赖与 overridden
 * 方法签名，方法体留空或返回安全默认值，开发者可在生成的 NCC 工程中继续补充业务逻辑。
 * 前端 lang.json 按官方 ui/public/lang.ftl 的 19 条固定多语生成。
 *
 * <p>本类由 team-lead 在 {@code BmfLcdpSources.bill()} 的 DESKTOP 分支接线，不改动任何现有文件。
 */
public final class BmfLcdpDesktopStdSources {
    private BmfLcdpDesktopStdSources() {
    }

    /** 按 java()/front() 开关生成标准类与多语资源；非 DESKTOP 直接跳过。 */
    public static void generate(BmfLcdpPlan plan) {
        if (plan.settings.kind() != BmfLcdpPlan.Kind.DESKTOP) {
            return;
        }
        Map<String, Object> model = new LinkedHashMap<>();
        String headClass = plan.head.voClass();
        String cardClass = plan.aggregateClass.isBlank() ? headClass : plan.aggregateClass;
        model.put("packageName", plan.settings.javaPackage());
        model.put("implPackage", BmfLcdpSources.serviceImplPackage(plan));
        model.put("appCode", plan.settings.code());
        model.put("appName", plan.settings.name());
        model.put("module", plan.settings.module());
        model.put("entityId", plan.head.id);
        model.put("billType", plan.settings.billType());
        model.put("headClass", headClass);
        model.put("headSimple", simpleName(headClass));
        model.put("cardClass", cardClass);
        model.put("cardSimple", simpleName(cardClass));
        model.put("pageCode", BmfLcdpSources.pageCode(plan));
        model.put("primaryKey", BmfLcdpPlan.identifier(plan.head.primaryKey()));
        // 服务端 Java 类名一律带主实体名前缀；客户端 Action 维持官方固定类名。
        model.put("coreServiceInterface", BmfLcdpSources.coreServiceInterface(plan));
        model.put("coreServiceImpl", BmfLcdpSources.coreServiceImpl(plan));
        model.put("importServiceClass", BmfLcdpSources.importServiceClass(plan));
        model.put("translatorServiceClass", BmfLcdpSources.translatorServiceClass(plan));
        model.put("exportServiceClass", BmfLcdpSources.exportServiceClass(plan));

        if (plan.settings.java()) {
            generateJava(plan, model);
        }
        if (plan.settings.front()) {
            generateFront(plan);
        }
    }

    private static void generateJava(BmfLcdpPlan plan, Map<String, Object> model) {
        String pkgPath = plan.settings.javaPackage().replace('.', '/');
        String clientRoot = "src/client/" + pkgPath + "/";
        String publicRoot = "src/public/" + pkgPath + "/";
        String privateRoot = "src/private/" + BmfLcdpSources.serviceImplPackage(plan).replace('.', '/') + "/";

        // 公共接口与服务端实现（接口与实现同包，便于骨架间直接引用）。
        put(plan, publicRoot + model.get("coreServiceInterface") + ".java", "std-ICoreService.java", model);
        put(plan, privateRoot + model.get("coreServiceImpl") + ".java", "std-CoreService.java", model);
        put(plan, privateRoot + model.get("translatorServiceClass") + ".java", "std-TranslatorService.java", model);
        put(plan, privateRoot + model.get("importServiceClass") + ".java", "std-ImportService.java", model);
        put(plan, privateRoot + model.get("exportServiceClass") + ".java", "std-ExportService.java", model);

        // 客户端 Action（走标准 action/authorize 注册）。
        action(plan, model, clientRoot, "CopyAction", "std-CopyAction.java");
        put(plan, clientRoot + "Portalclass.java", "std-Portalclass.java", model);
        action(plan, model, clientRoot, "PushVoucherAction", "std-PushVoucherAction.java");

        // 审批流动作脚本与状态回调。
        put(plan, publicRoot + "WFlowBillAction.java", "std-WFlowBillAction.java", model);
        put(plan, publicRoot + "PFlowBillAction.java", "std-PFlowBillAction.java", model);
        put(plan, publicRoot + "PFlowCheckClass.java", "std-PFlowCheckClass.java", model);
    }

    private static void generateFront(BmfLcdpPlan plan) {
        // 官方 ui/public/lang.ftl 的 callback_targetpath 为
        // ${module.name}/public/lang/standard/simpchn/${appcode}.json。
        String lang = "hotwebs/src/" + plan.settings.module()
                + "/public/lang/standard/simpchn/" + plan.settings.code() + ".json";
        plan.files.put(lang, BmfLcdpTemplates.render("generate_ncc_pc", "std-lang.json"));
    }

    private static void action(BmfLcdpPlan plan, Map<String, Object> model, String root, String type,
                               String template) {
        put(plan, root + type + ".java", template, model);
        BmfLcdpSources.register(plan, type);
    }

    private static void put(BmfLcdpPlan plan, String path, String template, Map<String, Object> model) {
        plan.files.putIfAbsent(path, BmfLcdpTemplates.render("generate_ncc_pc", template, model));
    }

    private static String simpleName(String qualified) {
        int dot = qualified.lastIndexOf('.');
        return dot < 0 ? qualified : qualified.substring(dot + 1);
    }
}

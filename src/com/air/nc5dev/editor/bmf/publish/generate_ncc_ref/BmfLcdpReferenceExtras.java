package com.air.nc5dev.editor.bmf.publish.generate_ncc_ref;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPublish;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPlan;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPublish;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpSources;
import com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpTemplates;

import com.alibaba.fastjson.JSON;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 官方 RefCodeGenerator 额外三类产物的对齐实现：多语 JSON、树表双 Action、独立 bd_refinfo SQL。
 * 只写入 plan.files，具体接线由调用方负责。
 */
public final class BmfLcdpReferenceExtras {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu/MM/dd HH:mm:ss");

    private BmfLcdpReferenceExtras() {
    }

    /** 官方 generateLangCode()：src/&lt;module&gt;/public/lang/standard/simpchn/refer_&lt;code&gt;.json。 */
    public static void generateLang(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String code = settings.code().toLowerCase(Locale.ROOT);
        String path = "src/" + module(plan) + "/public/lang/standard/simpchn/refer_" + code + ".json";
        List<String> names = new ArrayList<>();
        for (BmfLcdpPlan.PageField field : plan.head.pageFields) {
            if (displayField(field)) {
                names.add(JSON.toJSONString(field.label.isEmpty() ? field.code : field.label));
            }
        }
        if (names.isEmpty()) {
            names.add(JSON.toJSONString(settings.nameField()));
        }
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("lowerCode", code);
        model.put("refNameJson", JSON.toJSONString(settings.name()));
        model.put("hasExtra", !names.isEmpty());
        model.put("extraNamesJson", names);
        plan.files.put(path, BmfLcdpTemplates.render("generate_ncc_ref", "refx-lang.json", model));
    }

    /** 官方 generateActionCode() 的 TREEGRID 分支：左树 + 右表两个 Action。 */
    public static void generateTreeGridActions(BmfLcdpPlan plan) {
        if (plan.settings.layout() != BmfLcdpPlan.Layout.TREE_GRID) {
            return;
        }
        String module = module(plan);
        String path = plan.componentName.toLowerCase(Locale.ROOT) + "/src/client/nccloud/web/"
                + module + "/refer/action/";
        String prefix = capFirst(plan.head.area().toLowerCase(Locale.ROOT));
        String code = plan.head.column(plan.settings.codeField());
        String name = plan.head.column(plan.settings.nameField());
        String pk = BmfLcdpPlan.identifier(plan.head.primaryKey());
        String table = BmfLcdpPlan.identifier(plan.head.table());
        String parent = plan.head.column(plan.settings.parentField());

        List<String> extra = new ArrayList<>();
        for (BmfLcdpPlan.PageField field : plan.head.pageFields) {
            if (!displayField(field)) {
                continue;
            }
            String column = plan.head.hasField(field.code) ? plan.head.column(field.code) : field.code;
            if (!column.equalsIgnoreCase(code) && !column.equalsIgnoreCase(name) && !extra.contains(column)) {
                extra.add(column);
            }
        }
        if (extra.isEmpty()) {
            extra.add(code);
            extra.add(name);
        }

        Map<String, Object> model = new LinkedHashMap<>();
        model.put("packageName", "nccloud.web." + module + ".refer.action");
        model.put("refName", plan.settings.name());
        model.put("date", DATE.format(plan.generatedAt));
        model.put("actionTree", prefix + "TreeGridRefTreeAction");
        model.put("actionGrid", prefix + "TreeGridRefGridAction");
        model.put("pkColumn", pk);
        model.put("codeColumn", code);
        model.put("nameColumn", name);
        model.put("pidColumn", parent);
        model.put("leftTreeColumn", parent);
        model.put("table", table);
        model.put("extraColumns", extra);
        plan.files.put(path + model.get("actionTree") + ".java",
                BmfLcdpTemplates.render("generate_ncc_ref", "refx-TreeGridRefTreeAction.java", model));
        plan.files.put(path + model.get("actionGrid") + ".java",
                BmfLcdpTemplates.render("generate_ncc_ref", "refx-TreeGridRefGridAction.java", model));
    }

    /** 官方 RefScriptGenerator.buildRegisteredData() 的单条 bd_refinfo 注册语句。 */
    public static String standaloneSql(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String namespace = "";
        String typeName = settings.name();
        String vo = plan.head.voClass();
        int dot = vo.lastIndexOf('.');
        if (dot >= 0) {
            namespace = vo.substring(0, dot);
            typeName = vo.substring(dot + 1);
        }
        String refPath = BmfLcdpSources.frontRoot(plan).substring("hotwebs/src/".length()) + "index";
        int refType;
        switch (plan.settings.layout()) {
            case TREE_CARD:
                refType = 1;
                break;
            case TREE_GRID:
                refType = 2;
                break;
            default:
                refType = 0;
        }
        return "insert into bd_refinfo(code, dr, istreelazyload, metadatanamespace, metadatatypename, modulename, "
                + "name, pk_refinfo, refclass, refpath, refsystem, reftype, resid, residpath) values ("
                + quote(settings.code()) + ", 0, 'N', " + quote(namespace) + ", " + quote(typeName) + ", "
                + quote(module(plan)) + ", " + quote(settings.name()) + ", "
                + quote(BmfLcdpPublish.recordId(plan, "reference")) + ", null, " + quote(refPath)
                + ", null, " + refType + ", '~', null);\n";
    }

    /** 官方 generateSql() 路径：<component>/script/business/bd_refinfo/bd_refinfo_&lt;code&gt;.sql。 */
    public static String standaloneSqlPath(BmfLcdpPlan plan) {
        return plan.componentName.toLowerCase(Locale.ROOT) + "/script/business/bd_refinfo/bd_refinfo_"
                + plan.settings.code().toLowerCase(Locale.ROOT) + ".sql";
    }

    private static boolean displayField(BmfLcdpPlan.PageField field) {
        return !field.primary && !"ts".equalsIgnoreCase(field.code) && !"dr".equalsIgnoreCase(field.code);
    }

    private static String module(BmfLcdpPlan plan) {
        var settings = plan.settings;
        return (settings.moduleCode().isBlank() ? settings.module() : settings.moduleCode())
                .toLowerCase(Locale.ROOT);
    }

    private static String capFirst(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
}

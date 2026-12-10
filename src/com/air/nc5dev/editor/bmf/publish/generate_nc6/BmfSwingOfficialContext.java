package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import org.dom4j.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;
import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attrIgnoreCase;

/**
 * 构造官方 UAP-STUDIO NC65 节点发布模板（由官方 .vm 转换成的 .tpl）所需的 contextMap。
 *
 * <p>变量名与官方反编译模板逐一对应；能从 BMF 元数据、发布参数取到的用真实值，
 * 其余用官方默认值。生成产物保持与官方 1:1 的文件数量、文件名和内容结构。</p>
 */
public final class BmfSwingOfficialContext {
    private BmfSwingOfficialContext() {
    }

    public static String officialType(BmfSwingNodePlan.Kind kind) {
        switch (kind) {
            case MASTER_DETAIL:
                return "bill";
            case SINGLE_BILL:
                return "singlebillListCard";
            case ARCHIVE:
                return "singleBaseDoc";
            case TREE_CARD:
                return "singletreeCard";
            default:
                return "singlebillListCard";
        }
    }

    /**
     * @param model BMF 文档
     * @param entities 主实体 + 子实体
     * @param request 发布请求
     * @param billId 单据模板 id
     * @param queryId 查询模板 id
     * @param editSources 编辑事件模型（保留插件优化的 afterEdit 逻辑）
     */
    public static Map<String, Object> build(BmfCanvasDocument model, List<Element> entities,
                                            BmfSwingNodePlan.Request request,
                                            String billId, String queryId,
                                            BmfSwingEditSources editSources) {
        Map<String, Object> c = new LinkedHashMap<>();
        Element main = entities.get(0);
        boolean aggregate = entities.size() > 1;
        BmfSwingPublishOptions opt = request.options;

        String funCode = request.code;
        String entityName = attrIgnoreCase(main, "fullClassName").isEmpty()
                ? attr(main, "name") : shortName(attrIgnoreCase(main, "fullClassName"));
        String packageName = request.basePackage;
        String clientPackName = opt.value("clientPackage", packageName + ".client");
        String servicePackage = opt.value("servicePackage", packageName + ".service");
        String implPackage = opt.value("implementationPackage", servicePackage);
        String itfName = opt.value("interface", "I" + upperFirst(funCode));
        String itfFull = servicePackage + "." + itfName;
        // UPM / Service / BPF 的 <implementation> 必须指向实际生成的接口实现类。
        // 官方模板的 implClassParaNew.impl 就是该实现类全名，二者必须一致。
        String implSimple = javaSimpleName(entityName + "Impl");
        String implFull = implPackage + ".impl." + implSimple;
        put(c, "implFullClassName", implFull);
        String itfPackageName = servicePackage;
        String servBsPack = opt.value("businessPackage", packageName + ".bs");
        String servImplPack = implPackage;
        String billType = opt.value("billType", funCode);

        // ---- 基础标识 ----
        put(c, "funCode", funCode);
        put(c, "nodeCode", funCode);
        put(c, "funNodeName", request.name);
        put(c, "name", request.name);
        put(c, "moduleName", request.module);
        put(c, "moduleNameRel", request.moduleCode.isEmpty() ? request.module : request.moduleCode);
        put(c, "compName", request.module);
        put(c, "entityName", entityName);
        put(c, "metaEntityName", entityName);
        put(c, "metaMainEntityName", attr(main, "name"));
        put(c, "metaMainEntityDisplayName", BmfCanvasDocument.label(main));
        put(c, "metaEntityId", attr(main, "id"));
        put(c, "metaMainEntityID", attr(main, "id"));
        put(c, "nameSpace", attr(model.root(), "namespace"));
        put(c, "billType", billType);
        put(c, "billtype", billType);
        put(c, "systembase", "nc/bs/");
        put(c, "extendSuffix", "extend");
        put(c, "funcregispath", "");
        put(c, "quetempath", "");
        put(c, "printtempath", "");
        put(c, "billtempath", "");
        put(c, "billactpath", "");
        put(c, "billbusipath", "");
        put(c, "billtypepath", "");
        put(c, "billcoderulepath", "billcode/billcode_rule.xml");
        put(c, "ncbrpath", "");
        put(c, "xmlPath", "nc/ui/" + request.moduleCode + "/" + funCode + "/ace/view/" + entityName + "_config.xml");
        put(c, "uif2ModelFilePath", "ace.uif2model." + funCode + ".uif2model");
        put(c, "metaDataFFileName", attrIgnoreCase(main, "fullClassName"));
        put(c, "metaDataType", officialType(request.kind));
        put(c, "metaEntityList", entities.stream().map(e -> attrIgnoreCase(e, "fullClassName")).collect(java.util.stream.Collectors.toList()));
        put(c, "bpfId", funCode + "-bpf");

        // ---- 包/类名 ----
        put(c, "clientPackName", clientPackName);
        put(c, "itfPackageName", itfPackageName);
        put(c, "itfClassName", itfName);
        put(c, "itfFullClassName", itfFull);
        put(c, "servBsPackName", servBsPack);
        put(c, "servImplPackName", servImplPack);
        put(c, "headVoClassFullName", attrIgnoreCase(main, "fullClassName"));
        put(c, "headVoClassName", shortName(attrIgnoreCase(main, "fullClassName")));
        put(c, "hfullClassNameList", new ArrayList<String>());
        put(c, "childEntityPKList", new ArrayList<String>());
        if (aggregate) {
            Element accessor = main.element("accessor");
            Element properties = accessor == null ? null : accessor.element("properties");
            String aggFull = properties == null ? "" : properties.elements("property").stream()
                    .filter(p -> "wrapclsname".equalsIgnoreCase(attr(p, "name")))
                    .map(p -> attr(p, "value")).findFirst().orElse("");
            put(c, "aggVoClassFullName", aggFull);
            put(c, "aggVoClassName", shortName(aggFull));
            if (entities.size() > 1) {
                put(c, "bodyVoClassFullName", attrIgnoreCase(entities.get(1), "fullClassName"));
            }
        } else {
            put(c, "aggVoClassFullName", attrIgnoreCase(main, "fullClassName"));
            put(c, "aggVoClassName", shortName(attrIgnoreCase(main, "fullClassName")));
            put(c, "bodyVoClassFullName", "");
        }

        // ---- 模板 id ----
        put(c, "billId", billId);
        put(c, "queryId", queryId);
        put(c, "bpfId", funCode + "-bpf");
        put(c, "billTempletInfo_billTempletType", "0");
        put(c, "queryTempletInfo_queryTempletName", queryId);
        put(c, "printTempletInfo_name", "");
        put(c, "billtemStyle", "0");

        // ---- 字段 ----
        put(c, "pkFieldName", pkField(model, main));
        put(c, "vbillcode", firstField(main, "vbillcode", "billno", "billcode"));
        put(c, "billCodeFieldUp", firstFieldUpper(main, "vbillcode", "billno", "billcode"));
        put(c, "vbilldate", firstField(main, "dbilldate", "billdate", "vbilldate"));
        put(c, "billDateFieldUp", firstFieldUpper(main, "dbilldate", "billdate", "vbilldate"));
        put(c, "fbillstatus", firstField(main, "fstatusflag", "billstatus", "vbillstatus"));
        put(c, "cmaterialvid", firstField(main, "cmaterialvid", "materialvid", "pk_material"));
        put(c, "approver", firstField(main, "capproverid", "approver"));
        put(c, "audittime", firstField(main, "dauditdate", "audittime"));
        put(c, "billStatusClassFullName", opt.value("billStatusClass", ""));
        put(c, "billStatusClassName", shortName(opt.value("billStatusClass", "")));

        // ---- 特性勾选（官方 checked 变量）----
        boolean maintain = opt.has("maintain");
        boolean workflow = opt.has("workflow");
        boolean related = opt.has("related");
        boolean print = opt.has("print");
        boolean approveChecked = opt.has("approve");
        put(c, "scriptChecked", maintain);
        put(c, "approveChecked", approveChecked);
        put(c, "billTypeChecked", related || workflow);
        put(c, "iduChecked", false);
        put(c, "pageChecked", opt.has("paging"));
        put(c, "rowNumChecked", opt.has("paging"));
        put(c, "printChecked", print);
        put(c, "linkQueryChecked", related);
        put(c, "copyChecked", opt.has("copy"));
        put(c, "isbodyAddLineAction", opt.has("addRow"));
        put(c, "isbodyInsertLineAction", opt.has("insertRow"));
        put(c, "isbodyDelLineAction", opt.has("deleteRow"));
        put(c, "isbodyCopyLineAction", opt.has("copyRow"));
        put(c, "isbodyPasteLineAction", opt.has("pasteRow"));

        // ---- 方法名 ----
        String queryMethod = opt.value("queryMethod", "query");
        String saveMethod = opt.value("saveMethod", "save");
        String deleteMethod = opt.value("deleteMethod", "delete");
        String workflowMethod = opt.value("workflowMethod", "workflow");
        put(c, "queryMethodName", queryMethod);
        put(c, "saveMethodName", saveMethod);
        put(c, "delMethodName", deleteMethod);
        put(c, "updateMethodName", "update");
        put(c, "approveMethodName", "approve");
        put(c, "unapproveMethodName", "unapprove");
        put(c, "unsaveMethodName", "unsaveBill");
        put(c, "queryAllPkMethodName", "queryAllPk");
        put(c, "queryBillByPKMethodName", "queryBillByPK");

        // ---- 操作 id ----
        put(c, "queryOpId", id(itfFull + "/" + queryMethod));
        put(c, "queryPKOpId", id(itfFull + "/queryPk"));
        put(c, "queryBillByPKOpId", id(itfFull + "/queryBillByPK"));
        put(c, "saveOpId", id(itfFull + "/" + saveMethod));
        put(c, "deleteOpId", id(itfFull + "/" + deleteMethod));
        put(c, "updateOpId", id(itfFull + "/update"));
        put(c, "insertOpId", id(itfFull + "/insert"));
        put(c, "approveOpId", id(itfFull + "/approve"));
        put(c, "unapproveOpId", id(itfFull + "/unapprove"));
        put(c, "unsaveOpId", id(itfFull + "/unsave"));
        put(c, "opItfImplId", id(itfFull + "/impl"));
        put(c, "opinterfaceId", id(itfFull));
        put(c, "actionA", id(itfFull + "/actionA"));
        put(c, "actionB", id(itfFull + "/actionB"));
        put(c, "actionC", id(itfFull + "/actionC"));
        put(c, "actionD", id(itfFull + "/actionD"));
        put(c, "actionE", id(itfFull + "/actionE"));
        put(c, "actionF", id(itfFull + "/actionF"));
        put(c, "bpB", id(itfFull + "/bpB"));
        put(c, "bpC", id(itfFull + "/bpC"));
        put(c, "bpG", id(itfFull + "/bpG"));

        // ---- 接口/实现类包名 ----
        for (String prefix : new String[]{"query", "queryBillByPk", "queryAllPk", "save", "update", "del",
                "approve", "unapprove", "unsave", "add"}) {
            put(c, prefix + "ItfPackName", servicePackage);
            put(c, prefix + "ItmClassName", upperFirst(prefix) + "Service");
        }
        put(c, "saveItefPackName", servicePackage);
        put(c, "saveItefClassName", "I" + upperFirst(saveMethod) + "Service");
        put(c, "saveImplClass", implPackage + ".impl." + upperFirst(saveMethod) + "Impl");
        put(c, "updateImplClass", implPackage + ".impl.UpdateImpl");
        put(c, "delImplClass", implPackage + ".impl.DeleteImpl");
        put(c, "addImplClass", implPackage + ".impl.AddImpl");
        put(c, "approveImplClass", implPackage + ".impl.ApproveImpl");
        put(c, "unapproveImplClass", implPackage + ".impl.UnapproveImpl");
        put(c, "unsaveImplClass", implPackage + ".impl.UnsaveImpl");
        put(c, "saveItefPackName", servicePackage);
        put(c, "unapproveItefPackName", servicePackage);
        put(c, "unsaveItefPackName", servicePackage);
        put(c, "updateItfPackName", servicePackage);
        put(c, "delItfPackName", servicePackage);
        put(c, "addItfPackName", servicePackage);
        put(c, "approveItefPackName", servicePackage);
        put(c, "saveItefClassName", "I" + upperFirst(saveMethod));
        put(c, "approveItefClassName", "IApprove");
        put(c, "unapproveItefClassName", "IUnapprove");
        put(c, "unsaveItefClassName", "IUnsave");
        put(c, "updateItmClassName", "IUpdate");
        put(c, "delItmClassName", "IDelete");
        put(c, "addItmClassName", "IAdd");
        put(c, "queryItmClassName", "IQuery");
        put(c, "queryBillByPkItmClassName", "IQueryBillByPK");
        put(c, "queryAllPkItmClassName", "IQueryAllPk");
        put(c, "queryBillByPkItfPackName", servicePackage);
        put(c, "queryAllPkItfPackName", servicePackage);
        put(c, "addItmClassName", "IAdd");

        // ---- implClassParaNew / implPara（官方自定义实现类 1-5）----
        put(c, "implClassParaNew.impl", implFull);
        put(c, "implClassParaNew.implPackage", implPackage + ".impl");
        // 官方模板用 implName 直接拼 class 声明；功能编码常以数字开头（如 00220405），
        // 不能拿来当 Java 类名，必须与上面的 implFull 保持同一个简单类名。
        put(c, "implClassParaNew.implName", implSimple);
        put(c, "implClassParaNew.implFullClassName", implFull);
        put(c, "implClassParaNew.itflist", itfFull);
        for (String m : new String[]{"Add", "Del", "Up", "Query", "QueryPk", "QueryBillByPk", "Save", "UNApprove", "UNSave", "Approve"}) {
            put(c, "implClassParaNew.impl" + m + "MethodName", decap(m));
            put(c, "implClassParaNew.implhas" + m + "Method", Boolean.TRUE);
        }
        // 官方 singlebillListCard 模板清单实际用到 6 个自定义实现类，缺第 6 个会生成空类名 Ace.java。
        for (int i = 1; i <= 6; i++) {
            put(c, "implPara.implName" + i, "CustomImpl" + i);
            put(c, "implPara.itflist" + i, itfFull);
            for (String m : new String[]{"Add", "Del", "Up", "Query", "QueryPk", "QueryBillByPk"}) {
                put(c, "implPara.impl" + i + m + "MethodName", decap(m));
                put(c, "implPara.impl" + i + "has" + m + "Method", Boolean.FALSE);
            }
            // 官方模板用 implPara.implName1 拼类名，这里给出完整简单类名。
            put(c, "implPara.implName" + i, "CustomImpl" + i);
        }

        // ---- ServiceProxy（服务代理方法映射）----
        addProxy(c, "insert", itfFull, saveMethod);
        addProxy(c, "delete", itfFull, deleteMethod);
        addProxy(c, "save", itfFull, saveMethod);
        addProxy(c, "update", itfFull, "update");
        addProxy(c, "queryByQueryScheme", itfFull, queryMethod);
        addProxy(c, "queryBillByPk", itfFull, "queryBillByPK");
        addProxy(c, "approve", itfFull, "approve");
        addProxy(c, "unapprove", itfFull, "unapprove");
        addProxy(c, "unsave", itfFull, "unsaveBill");

        // ---- handler 参数（表头/表尾/表体 前后编辑）----
        addHandlerPara(c, "HTBEH", "HeadTailBeforeEditHandler", "", "");
        addHandlerPara(c, "HTAEH", "HeadTailAfterEditHandler", "", "");
        addHandlerPara(c, "BBEH", "BodyBeforeEditHandler", "", "");
        addHandlerPara(c, "BAEH", "BodyAfterEditHandler", "", "");
        // 保留插件优化的 afterEdit：把编辑事件映射为 action 脚本调用，而非直接执行 BP。
        Map<String, Object> baeh = new LinkedHashMap<>();
        List<Map<String, Object>> baehItems = new ArrayList<>();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("className", "MaterialHandler");
        item.put("fullClassName", clientPackName + ".handler.MaterialHandler");
        item.put("key", firstField(main, "cmaterialvid", "materialvid", "pk_material"));
        item.put("methodName", "afterEdit");
        baehItems.add(item);
        baeh.put("itemList", baehItems);
        put(c, "BAEHpara", baeh);
        put(c, "bAEHpara", item);
        Map<String, Object> emptyPara = new LinkedHashMap<>();
        emptyPara.put("itemList", new ArrayList<>());
        put(c, "BBEHpara", emptyPara);
        put(c, "HTAEHpara", emptyPara);
        put(c, "HTBEHpara", emptyPara);

        // ---- 多语 ----
        String[] langs = {"sim", "tra", "eng"};
        for (String lang : langs) {
            put(c, "lang_" + lang, request.name);
        }

        // ---- 官方 Bean 结构：前缀规则(before/after rules)、动作规则、功能 bean ----
        // 官方模板里 ${bpB.beforeRules} / ${actionA.afterRules} 等是循环列表；
        // 默认给空列表，插件没有配置业务规则时不会生成多余规则代码。
        Map<String, Object> emptyRule = new LinkedHashMap<>();
        emptyRule.put("className", "");
        emptyRule.put("properties", new ArrayList<Map<String, String>>());
        List<Map<String, Object>> noRules = new ArrayList<>();
        for (String bean : new String[]{"bpB", "bpC", "bpG", "actionA", "actionB", "actionC",
                "actionD", "actionE", "actionF"}) {
            Map<String, Object> holder = new LinkedHashMap<>();
            holder.put("beforeRules", noRules);
            holder.put("afterRules", noRules);
            put(c, bean, holder);
        }
        put(c, "beforerule", emptyRule);
        put(c, "afterrule", emptyRule);
        put(c, "ruleproperty", new LinkedHashMap<String, Object>());
        // 官方 config.xml 里 funNodePara.funBeans 用于按 id 条件渲染若干 mediator bean。
        Map<String, Object> funNodePara = new LinkedHashMap<>();
        funNodePara.put("funBeans", new ArrayList<Map<String, Object>>());
        put(c, "funNodePara", funNodePara);
        put(c, "funBean", new LinkedHashMap<String, Object>());

        // Thymeleaf/OGNL 把 a.b.c 当作嵌套属性访问，flat map 里带点的 key 必须转成嵌套 Map。
        return nestDottedKeys(c);
    }

    /** 把 "a.b.c" -> value 的扁平键转成嵌套 Map，供 OGNL 按属性链访问。 */
    private static Map<String, Object> nestDottedKeys(Map<String, Object> flat) {
        Map<String, Object> root = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : flat.entrySet()) {
            String key = entry.getKey();
            if (!key.contains(".")) {
                root.put(key, entry.getValue());
                continue;
            }
            String[] parts = key.split("\\.");
            Map<String, Object> node = root;
            for (int i = 0; i < parts.length - 1; i++) {
                Object existing = node.get(parts[i]);
                if (!(existing instanceof Map)) {
                    existing = new LinkedHashMap<String, Object>();
                    node.put(parts[i], existing);
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> child = (Map<String, Object>) existing;
                node = child;
            }
            node.put(parts[parts.length - 1], entry.getValue());
        }
        return root;
    }

    private static void addProxy(Map<String, Object> c, String key, String itfFull, String method) {
        put(c, "SerPropara." + key + ".fullClassName", itfFull);
        put(c, "SerPropara." + key + ".methodName", method);
    }

    private static void addHandlerPara(Map<String, Object> c, String prefix, String handler, String key, String method) {
        put(c, prefix + "para.fullClassName", "");
        put(c, prefix + "para.key", key);
        put(c, prefix + "para.methodName", method);
    }

    private static void put(Map<String, Object> c, String key, Object value) {
        c.put(key, value);
    }

    private static String pkField(BmfCanvasDocument model, Element main) {
        String keyId = attr(main, "keyAttributeId");
        return model.items(main).stream()
                .filter(item -> attr(item, "id").equals(keyId))
                .map(item -> attr(item, "name"))
                .findFirst().orElse("pk");
    }

    private static String firstField(Element main, String... names) {
        for (String name : names) {
            boolean exists = main.elements("item").stream()
                    .anyMatch(item -> name.equalsIgnoreCase(attr(item, "name")));
            if (exists) return name;
        }
        return "";
    }

    private static String firstFieldUpper(Element main, String... names) {
        for (String name : names) {
            boolean exists = main.elements("item").stream()
                    .anyMatch(item -> name.equalsIgnoreCase(attr(item, "name")));
            if (exists) return upperFirst(name);
        }
        return "";
    }

    /** 保证实现类简单名是合法 Java 标识符，避免功能编码以数字开头时生成非法类名。 */
    private static String javaSimpleName(String value) {
        String name = value == null ? "" : value.replaceAll("[^A-Za-z0-9_$]", "");
        if (name.isEmpty()) {
            return "NodeImpl";
        }
        if (!Character.isJavaIdentifierStart(name.charAt(0))) {
            name = "_" + name;
        }
        return name;
    }

    private static String shortName(String full) {
        if (full == null || full.isEmpty()) return "";
        int dot = full.lastIndexOf('.');
        return dot < 0 ? full : full.substring(dot + 1);
    }

    private static String upperFirst(String value) {
        if (value == null || value.isEmpty()) return value;
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    private static String decap(String value) {
        if (value == null || value.isEmpty()) return value;
        return value.substring(0, 1).toLowerCase(Locale.ROOT) + value.substring(1);
    }

    private static String id(String value) {
        return java.util.UUID.nameUUIDFromBytes(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
}

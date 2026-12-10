package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.publish.generate_ncc_pc.BmfLcdpFeatures;

import com.air.nc5dev.util.template.CodeTemplates;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPublish.literal;
import static com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPublish.recordId;
import static com.air.nc5dev.editor.bmf.publish.ncc.BmfLcdpPublish.upsert;

/**
 * 官方代码定制中 6 个原本灰色特性所对应的运行时预置数据。
 *
 * <p>数据来源：HOME 中 lcdp_codecreater 的官方 IScriptData VO 与 itemxml 节点
 * （{@code nc.codeplatform.framework.itemxml.ItemXmlNodeBuilder}）。这里只生成最终发布到
 * 目标库的 INSERT/UPDATE/DELETE SQL，不生成源码；源码骨架仍由 {@link BmfLcdpFeatures} 负责。
 *
 * <p>每个方法严格对应一个官方插件：
 * <ul>
 *   <li>OutExchangePlugin → xx_busiprodef / xi_billdefine</li>
 *   <li>FetchBillPlugin → pub_vochange / pub_vochange_b / bd_fwdbilltype / bd_billtype</li>
 *   <li>ControlScopePlugin → bd_mode_all / bd_mode_selected / bd_uniquerule / bd_uniquerule_item</li>
 *   <li>FIPlatformPlugin → fip_config / fip_billitem / fip_billregister / md_attr_power</li>
 *   <li>WorkFlowPlugin → 共享财务与审批流预置表</li>
 * </ul>
 */
public final class BmfLcdpFeatureSql {
    /** 官方 RuleTypeEnum：ASSIGN=1、MOVE=2、FORMULA=3。 */
    private static final String RULE_ASSIGN = "1";
    private static final String RULE_MOVE = "2";
    /** 官方 ControlScopePlugin#modeDefines。 */
    private static final String[] CONTROL_MODES = {
            "111", "211", "221", "222", "311", "321", "322", "331", "332", "333", "411", "441", "444",
            "555", "655", "665", "666", "777"
    };

    private BmfLcdpFeatureSql() {
    }

    public static List<BmfLcdpPublish.Registration> registrations(BmfLcdpPlan plan) {
        List<BmfLcdpPublish.Registration> result = new ArrayList<>();
        var features = plan.settings.features;
        if (!features.any()) {
            return result;
        }
        if (features.outExchange) {
            outExchange(plan, result);
        }
        if (features.fetchBill) {
            fetchBill(plan, result);
        }
        if (features.controlScope) {
            controlScope(plan, result);
        }
        if (features.fiPlatform) {
            fiPlatform(plan, result);
        }
        if (features.sharedWorkflow) {
            sharedWorkflow(plan, result);
        }
        return result;
    }

    // ------------------------------------------------------------------ 外部交换平台
    /** OutExchangePlugin#generateScript：业务插件定义 + 交换方案定义（BLOB）。 */
    private static void outExchange(BmfLcdpPlan plan, List<BmfLcdpPublish.Registration> result) {
        var settings = plan.settings;
        String billType = billType(plan);
        String pluginClass = settings.javaPackage() + "." + settings.code() + "PfxxPlugin";

        Map<String, String> definition = fields();
        definition.put("aamlevel", "0");
        definition.put("baseclassname", lit(plan, plan.head.voClass()));
        definition.put("billname", lit(plan, settings.name()));
        definition.put("billtype", lit(plan, billType));
        definition.put("locklevel", "3");
        definition.put("metadataid", lit(plan, plan.component));
        definition.put("modulename", lit(plan, settings.module()));
        definition.put("overwrite", lit(plan, "N"));
        definition.put("partialmodulename", lit(plan, settings.module()));
        definition.put("pluginclassname", lit(plan, pluginClass));
        result.add(upsert(plan, "xx_busiprodef", "pk_busiprodef",
                recordId(plan, "feature/outExchange/busiprodef"), definition));

        Map<String, String> scheme = fields();
        scheme.put("aamlevel", "0");
        scheme.put("billdefinedata", BmfLcdpPublish.blobLiteral(plan, billDefineXml(plan)));
        scheme.put("billtype", lit(plan, billType));
        scheme.put("exsystemcode", lit(plan, "~"));
        result.add(upsert(plan, "xi_billdefine", "pk_billdefine",
                recordId(plan, "feature/outExchange/billdefine"), scheme));
    }

    /** 官方通过 PFxx 文件服务保存的 BillDefination，这里以等价 XML 描述主实体与字段映射。 */
    private static String billDefineXml(BmfLcdpPlan plan) {
        var settings = plan.settings;
        StringBuilder xml = new StringBuilder("<billdefinition>\n")
                .append("  <billtype>").append(escapeXml(billType(plan))).append("</billtype>\n")
                .append("  <billname>").append(escapeXml(settings.name())).append("</billname>\n")
                .append("  <module>").append(escapeXml(settings.module())).append("</module>\n")
                .append("  <metadataid>").append(escapeXml(plan.component)).append("</metadataid>\n")
                .append("  <pluginclass>").append(escapeXml(settings.javaPackage() + "." + settings.code()
                        + "PfxxPlugin")).append("</pluginclass>\n")
                .append("  <fields>\n");
        for (String field : plan.head.columns().keySet()) {
            xml.append("    <field name=\"").append(escapeXml(field)).append("\" column=\"")
                    .append(plan.head.column(field)).append("\"/>\n");
        }
        return xml.append("  </fields>\n</billdefinition>").toString();
    }

    // ------------------------------------------------------------------ 拉单
    /** FetchBillPlugin → ExchangeCreateTool#createData：转换规则、明细规则、反向单据类型。 */
    private static void fetchBill(BmfLcdpPlan plan, List<BmfLcdpPublish.Registration> result) {
        var settings = plan.settings;
        String[] sources = settings.features.fetchSources.split(",");
        for (String source : sources) {
            String src = source.trim();
            if (src.isEmpty()) {
                continue;
            }
            String exchangeId = recordId(plan, "feature/fetch/vochange/" + src);
            Map<String, String> exchange = fields();
            exchange.put("src_billtype", lit(plan, src));
            exchange.put("src_systype", lit(plan, src));
            exchange.put("dest_billtype", lit(plan, settings.code()));
            exchange.put("dest_systype", lit(plan, settings.moduleCode().isBlank() ? settings.module()
                    : settings.moduleCode()));
            String actionClass = settings.javaPackage() + ".FetchTransAction";
            exchange.put("backclass", lit(plan, actionClass));
            exchange.put("frontclass", lit(plan, actionClass));
            exchange.put("src_transtype", lit(plan, "~"));
            exchange.put("dest_transtype", lit(plan, "~"));
            exchange.put("pk_group", lit(plan, "global00000000000000"));
            exchange.put("pk_busitype", lit(plan, "~"));
            result.add(upsert(plan, "pub_vochange", "pk_vochange", exchangeId, exchange));

            List<String[]> rules = fetchRules(plan, src);
            for (int index = 0; index < rules.size(); index++) {
                String[] rule = rules.get(index);
                Map<String, String> row = fields();
                row.put("pk_vochange", lit(plan, exchangeId));
                row.put("destfield", lit(plan, rule[0]));
                row.put("ruletype", rule[1]);
                if (rule.length > 2) {
                    row.put("srcfield", lit(plan, rule[2]));
                }
                result.add(upsert(plan, "pub_vochange_b", "pk_vochange_b",
                        recordId(plan, "feature/fetch/rule/" + src + "/" + index), row));
            }

            Map<String, String> forward = fields();
            forward.put("isbizflowbill", "'N'");
            forward.put("iscrossgrp", "'Y'");
            forward.put("pk_backbilltype", lit(plan, src));
            forward.put("pk_billtype", lit(plan, settings.code()));
            forward.put("pk_billtypeid", lit(plan, src));
            result.add(upsert(plan, "bd_fwdbilltype", "pk_fwdbilltype",
                    recordId(plan, "feature/fetch/forward/" + src), forward));
        }
        // 官方 ExchangeCreateTool#updateSrcForwardBillType：把当前单据类型追加到来源单据类型的 forwardbilltype。
        for (String source : sources(plan)) {
            result.add(new BmfLcdpPublish.Registration("bd_billtype", null,
                    List.of(forwardBillTypeSql(plan, source))));
        }
    }

    /** 官方 ExchangeCreateTool 在 IBDObject / IFlowBizItf / IMakeTime 上生成的字段映射。 */
    private static List<String[]> fetchRules(BmfLcdpPlan plan, String source) {
        List<String[]> rules = new ArrayList<>();
        addRule(rules, plan, "pk_org", RULE_MOVE, "pk_org");
        addRule(rules, plan, "pk_group", RULE_ASSIGN, "SYSGROUP");
        addRule(rules, plan, "billmaker", RULE_ASSIGN, "SYSOPERATOR");
        addRule(rules, plan, "billtype", RULE_ASSIGN, "DESTBILLTYPE");
        addRule(rules, plan, "approvestatus", RULE_ASSIGN, "-1");
        addRule(rules, plan, "srcbilltype", RULE_ASSIGN, source);
        addRule(rules, plan, "srcbillid", RULE_MOVE, plan.head.primaryKey());
        addRule(rules, plan, "maketime", RULE_ASSIGN, "SYSTIME");
        return rules;
    }

    private static void addRule(List<String[]> rules, BmfLcdpPlan plan, String name, String type, String data) {
        if (plan.head.hasField(name)) {
            rules.add(new String[]{plan.head.column(name), type, data});
        }
    }

    /** forwardbilltype 追加：按方言选择字符串包含与拼接写法，保留官方“已存在则不追加”的判断。 */
    private static String forwardBillTypeSql(BmfLcdpPlan plan, String source) {
        String code = lit(plan, plan.settings.code());
        String src = lit(plan, source);
        String contains;
        String append;
        switch (plan.dialect) {
            case SQLSERVER:
                contains = "CHARINDEX(" + code + ", COALESCE(forwardbilltype, '')) = 0";
                append = "CASE WHEN COALESCE(forwardbilltype, '') = '' THEN " + code
                        + " ELSE forwardbilltype + ',' + " + code + " END";
                break;
            case POSTGRESQL:
            case KINGBASE:
                contains = "POSITION(" + code + " IN COALESCE(forwardbilltype, '')) = 0";
                append = "CASE WHEN COALESCE(forwardbilltype, '') = '' THEN " + code
                        + " ELSE forwardbilltype || ',' || " + code + " END";
                break;
            case MYSQL:
                contains = "INSTR(COALESCE(forwardbilltype, ''), " + code + ") = 0";
                append = "CASE WHEN COALESCE(forwardbilltype, '') = '' THEN " + code
                        + " ELSE CONCAT(forwardbilltype, ',', " + code + ") END";
                break;
            default:
                contains = "INSTR(COALESCE(forwardbilltype, ''), " + code + ") = 0";
                append = "CASE WHEN COALESCE(forwardbilltype, '') = '' THEN " + code
                        + " ELSE forwardbilltype || ',' || " + code + " END";
        }
        return "-- 拉单：来源单据 " + source + " 的 forwardbilltype 追加当前单据类型\n"
                + "UPDATE bd_billtype SET forwardbilltype = " + append
                + " WHERE pk_billtypeid = " + src + " AND " + contains + ";";
    }

    // ------------------------------------------------------------------ 管控范围
    /** ControlScopePlugin#createSysMode / createDefSelectMode / registerUniqueRule。 */
    private static void controlScope(BmfLcdpPlan plan, List<BmfLcdpPublish.Registration> result) {
        for (String mode : CONTROL_MODES) {
            Map<String, String> row = fields();
            row.put("mdclassid", lit(plan, plan.component));
            row.put("managemode", mode.substring(0, 1));
            row.put("visiblescope", mode.substring(1, 2));
            row.put("uniquescope", mode.substring(2, 3));
            result.add(upsert(plan, "bd_mode_all", "pk_bdmode",
                    recordId(plan, "feature/controlScope/mode/" + mode), row));
        }
        String selected = plan.settings.features.controlMode;
        Map<String, String> row = fields();
        row.put("mdclassid", lit(plan, plan.component));
        row.put("managemode", selected.substring(0, 1));
        row.put("visiblescope", selected.substring(1, 2));
        row.put("uniquescope", selected.substring(2, 3));
        result.add(upsert(plan, "bd_mode_selected", "pk_bdmodeselected",
                recordId(plan, "feature/controlScope/selected"), row));

        // 官方为 code / name 各生成一条唯一规则以及规则字段明细。
        uniqueRule(plan, result, "code", "32002", plan.settings.codeField());
        uniqueRule(plan, result, "name", "32001", plan.settings.nameField());
    }

    private static void uniqueRule(BmfLcdpPlan plan, List<BmfLcdpPublish.Registration> result,
                                   String kind, String errorCode, String field) {
        String ruleId = recordId(plan, "feature/controlScope/unique/" + kind);
        Map<String, String> rule = fields();
        rule.put("errorcode", lit(plan, errorCode));
        rule.put("ischecknull", "'Y'");
        rule.put("isdefault", "'N'");
        rule.put("mdclassid", lit(plan, plan.component));
        rule.put("rulecontent", lit(plan, (field.isEmpty() ? kind : field) + "：不能为空"));
        result.add(upsert(plan, "bd_uniquerule", "pk_rule", ruleId, rule));

        Map<String, String> item = fields();
        item.put("pk_rule", lit(plan, ruleId));
        item.put("mdcolumnid", lit(plan, field.isEmpty() ? kind : field));
        item.put("mdcolumnname", lit(plan, field.isEmpty() ? kind : field));
        result.add(upsert(plan, "bd_uniquerule_item", "pk_ruleitem",
                recordId(plan, "feature/controlScope/uniqueItem/" + kind), item));
    }

    // ------------------------------------------------------------------ 会计平台
    /** FIPlatformPlugin：单据推凭证配置、属性权限、单据项目与单据登记。 */
    private static void fiPlatform(BmfLcdpPlan plan, List<BmfLcdpPublish.Registration> result) {
        var settings = plan.settings;
        String billType = billType(plan);
        Map<String, String> config = fields();
        config.put("pk_group", lit(plan, "GLOBLE00000000000000"));
        config.put("des_billtype", lit(plan, settings.code()));
        config.put("src_billtype", lit(plan, billType));
        config.put("generateflag", "2");
        config.put("generatemode", "0");
        config.put("issum", "'N'");
        config.put("pk_register", lit(plan, "~"));
        result.add(upsert(plan, "fip_config", "pk_config",
                recordId(plan, "feature/fi/config"), config));

        Map<String, String> power = fields();
        power.put("fullpath", lit(plan, plan.head.voClass()));
        power.put("beanid", lit(plan, plan.component));
        result.add(upsert(plan, "md_attr_power", "id",
                recordId(plan, "feature/fi/attrPower"), power));

        // 官方 mainItems(position=1) + slaveItems(position=2)。
        List<BmfLcdpPlan.Entity> entities = new ArrayList<>();
        entities.add(plan.head);
        entities.addAll(plan.bodies);
        for (int index = 0; index < entities.size(); index++) {
            var entity = entities.get(index);
            for (String field : entity.columns().keySet()) {
                Map<String, String> item = fields();
                item.put("pk_billtype", lit(plan, settings.code()));
                item.put("position", index == 0 ? "1" : "2");
                item.put("itemname", lit(plan, field));
                item.put("itemcode", lit(plan, entity.column(field)));
                result.add(upsert(plan, "fip_billitem", "pk_billitem",
                        recordId(plan, "feature/fi/billitem/" + entity.area() + "/" + field), item));
            }
        }

        String service = settings.javaPackage() + "." + settings.code() + "CoreService";
        Map<String, String> register = fields();
        register.put("billreflectclass", lit(plan, service));
        register.put("linksrcbillclass", lit(plan, service));
        register.put("previewvoucherclass", lit(plan, service));
        register.put("pk_billtype", lit(plan, settings.code()));
        register.put("modulecode", lit(plan, settings.module()));
        result.add(upsert(plan, "fip_billregister", "pk_billregister",
                recordId(plan, "feature/fi/billregister"), register));
    }

    // ------------------------------------------------------------------ 工作流（共享财务）
    /** WfBillTypeCreateTool#createData 与 MsgTemplateCreateTool#createData。 */
    private static void sharedWorkflow(BmfLcdpPlan plan, List<BmfLcdpPublish.Registration> result) {
        var settings = plan.settings;
        String billType = billType(plan);
        // bd_billtype2：官方插入两条 listener / 扩展场景记录，不做主键覆盖。
        insertOnly(result, "bd_billtype2", fields(
                "classname", lit(plan, "nccloud.ssctp.sscbd.listener.SSCWorkFlowChangeListener"),
                "classtype", "11",
                "pk_billtype", lit(plan, settings.code()),
                "pk_billtypeid", lit(plan, settings.code())));
        insertOnly(result, "bd_billtype2", fields(
                "classname", lit(plan, "nccloud.web.sscrp.es.RPExtendSence"),
                "classtype", "34",
                "code", lit(plan, "rpbill"),
                "pk_billtype", lit(plan, settings.code()),
                "pk_billtypeid", lit(plan, settings.code())));

        for (String[] action : new String[][]{
                {"START", "启动工作流", "1"}, {"RECALL", "收回工作流", "2"},
                {"SIGNAL", "驱动工作流", "3"}, {"ROLLBACK", "回退工作流", "4"}}) {
            Map<String, String> row = fields();
            row.put("actionnote", lit(plan, action[1]));
            row.put("action_type", action[2]);
            row.put("actiontype", lit(plan, action[0]));
            row.put("constrictflag", "'N'");
            row.put("controlflag", "'Y'");
            row.put("finishflag", "'Y'");
            row.put("actionstyle", lit(plan, "0"));
            row.put("pk_billtype", lit(plan, settings.code()));
            row.put("pk_billtypeid", lit(plan, settings.code()));
            result.add(upsert(plan, "pub_billaction", "pk_billaction",
                    recordId(plan, "feature/workflow/action/" + action[0]), row));

            Map<String, String> busi = fields();
            busi.put("actiontype", lit(plan, action[0]));
            busi.put("classname", lit(plan, "N_" + settings.code() + "_" + action[0]));
            busi.put("isbefore", "'N'");
            busi.put("pk_billtype", lit(plan, settings.code()));
            busi.put("pk_billtypeid", lit(plan, settings.code()));
            busi.put("pk_group", lit(plan, "~"));
            result.add(upsert(plan, "pub_busiclass", "pk_busiclass",
                    recordId(plan, "feature/workflow/busiclass/" + action[0]), busi));
        }

        Map<String, String> related = fields();
        related.put("appcode", lit(plan, settings.code() + "WF"));
        related.put("pagecode", lit(plan, settings.code() + "_WF"));
        related.put("pk_billtypecode", lit(plan, settings.code()));
        related.put("pk_billtypeid", lit(plan, settings.code()));
        related.put("sence", "10");
        related.put("priority", "0");
        result.add(upsert(plan, "bd_relatedapp", "pk_relatedapp",
                recordId(plan, "feature/workflow/relatedApp"), related));

        Map<String, String> share = fields();
        share.put("pk_billtype", lit(plan, settings.code()));
        share.put("billtypename", lit(plan, settings.name()));
        result.add(upsert(plan, "bd_sharebilltype", "pk_sharebilltype",
                recordId(plan, "feature/workflow/shareBillType"), share));

        Map<String, String> rpBusiclass = fields();
        rpBusiclass.put("billtypecode", lit(plan, settings.code()));
        rpBusiclass.put("billtypename", lit(plan, settings.name()));
        rpBusiclass.put("module", lit(plan, settings.module()));
        rpBusiclass.put("classpath", lit(plan, "../../../../" + settings.module() + "/" + settings.code() + "/"));
        result.add(upsert(plan, "sscrp_busiclass", "pk_busiclass",
                recordId(plan, "feature/workflow/rpBusiclass"), rpBusiclass));
        Map<String, String> rpBody = fields();
        rpBody.put("pk_busiclass", lit(plan, recordId(plan, "feature/workflow/rpBusiclass")));
        rpBody.put("billtypecode", lit(plan, settings.code()));
        result.add(upsert(plan, "sscrp_busiclass_b", "pk_busiclass_b",
                recordId(plan, "feature/workflow/rpBusiclassBody"), rpBody));

        String fieldMapId = recordId(plan, "feature/workflow/fieldMap");
        Map<String, String> fieldMap = fields();
        fieldMap.put("creator", lit(plan, "~"));
        fieldMap.put("modifier", lit(plan, "~"));
        fieldMap.put("pk_group", lit(plan, "~"));
        fieldMap.put("pk_org", lit(plan, "~"));
        fieldMap.put("src_billtype", lit(plan, settings.code()));
        result.add(upsert(plan, "sscrp_fieldmap", "pk_fieldmap", fieldMapId, fieldMap));

        int index = 0;
        for (String[] rule : workflowFieldRules(plan)) {
            Map<String, String> row = fields();
            row.put("pk_fieldmap", lit(plan, fieldMapId));
            row.put("destcode", lit(plan, rule[0]));
            row.put("destname", lit(plan, rule[1]));
            row.put("ruletype", RULE_MOVE);
            row.put("ruledata", lit(plan, rule[2]));
            row.put("rulename", lit(plan, rule[1]));
            row.put("pk_sscpublicfield", lit(plan, ""));
            row.put("rpcardshowflag", "'N'");
            row.put("taskcardshowflag", "'N'");
            row.put("rplistshowflag", "'N'");
            row.put("tasklistshowflag", "'N'");
            row.put("isdef", "'N'");
            result.add(upsert(plan, "sscrp_fieldmap_b", "pk_fieldmap_b",
                    recordId(plan, "feature/workflow/fieldMapRule/" + index++), row));
        }

        Map<String, String> age = fields();
        age.put("billtype", lit(plan, settings.code()));
        age.put("name", lit(plan, settings.name()));
        result.add(upsert(plan, "org_sscbusiunitclientage", "pk_busiclientage",
                recordId(plan, "feature/workflow/clientAge"), age));

        Map<String, String> gadget = fields();
        gadget.put("billtype", lit(plan, settings.code()));
        gadget.put("gadget_name", lit(plan, settings.name()));
        result.add(upsert(plan, "pub_workflowgadget", "pk_workflowgadget",
                recordId(plan, "feature/workflow/gadget"), gadget));
        Map<String, String> participant = fields();
        participant.put("billtype", lit(plan, settings.code()));
        result.add(upsert(plan, "pub_wf_participantex", "pk",
                recordId(plan, "feature/workflow/participant"), participant));
        Map<String, String> workitem = fields();
        workitem.put("billtype", lit(plan, settings.code()));
        workitem.put("pk_billtype", lit(plan, settings.code()));
        result.add(upsert(plan, "pub_workitemconfig", "pk_workitemconfig",
                recordId(plan, "feature/workflow/workitem"), workitem));

        Map<String, String> msgType = fields();
        msgType.put("tempcode", lit(plan, "WF_CODEFACTORY"));
        msgType.put("tempname", lit(plan, "代码定制工作流消息"));
        result.add(upsert(plan, "pub_msgtemp_type", "pk_msgtemp_type",
                recordId(plan, "feature/workflow/msgType"), msgType));
        Map<String, String> msg = fields();
        msg.put("tempcode", lit(plan, "WF_CODEFACTORY"));
        msg.put("tempname", lit(plan, settings.code() + "审批消息"));
        msg.put("billtype", lit(plan, settings.code()));
        msg.put("pk_msgtemp_type", lit(plan, recordId(plan, "feature/workflow/msgType")));
        result.add(upsert(plan, "pub_msgtemp", "pk_msgtemp",
                recordId(plan, "feature/workflow/msgTemplate"), msg));
    }

    /** 官方 createFieldMapRuleVOs 中 6 条固定目标字段的映射。 */
    private static List<String[]> workflowFieldRules(BmfLcdpPlan plan) {
        List<String[]> rules = new ArrayList<>();
        addWorkflowRule(rules, plan, "pk_org", "所属组织", "pk_org");
        addWorkflowRule(rules, plan, "billno", "单据编号", "billno");
        addWorkflowRule(rules, plan, "busiid", "来源单据主键", plan.head.primaryKey());
        addWorkflowRule(rules, plan, "billtypecode", "单据类型编码", "billtype");
        addWorkflowRule(rules, plan, "transtype", "交易类型编码", "transtype");
        addWorkflowRule(rules, plan, "billmaker", "制单人", "billmaker");
        return rules;
    }

    private static void addWorkflowRule(List<String[]> rules, BmfLcdpPlan plan,
                                        String dest, String label, String field) {
        String source = plan.head.hasField(field) ? field
                : ("billno".equals(dest) ? plan.settings.codeField() : plan.settings.nameField());
        rules.add(new String[]{dest, label, plan.head.hasField(source) ? plan.head.column(source) : source});
    }

    // ------------------------------------------------------------------ 公共工具
    private static String billType(BmfLcdpPlan plan) {
        return plan.settings.billType().isBlank() ? plan.settings.code() : plan.settings.billType();
    }

    private static String[] sources(BmfLcdpPlan plan) {
        String value = plan.settings.features.fetchSources;
        if (value == null || value.isBlank()) {
            return new String[0];
        }
        java.util.stream.Stream<String> stream = java.util.Arrays.stream(value.split(","))
                .map(String::trim).filter(source -> !source.isEmpty());
        return stream.toArray(String[]::new);
    }

    private static String lit(BmfLcdpPlan plan, String value) {
        return literal(plan, value == null ? "" : value);
    }

    private static Map<String, String> fields() {
        return new LinkedHashMap<>();
    }

    private static Map<String, String> fields(String... pairs) {
        Map<String, String> result = fields();
        for (int index = 0; index < pairs.length; index += 2) {
            result.put(pairs[index], pairs[index + 1]);
        }
        return result;
    }

    /** 无主键或同键多条的官方 ScriptDataCustom 记录，生成普通 INSERT 避免互相覆盖。 */
    private static void insertOnly(List<BmfLcdpPublish.Registration> result, String table,
                                   Map<String, String> fields) {
        Map<String, String> values = new LinkedHashMap<>(fields);
        String columns = String.join(", ", values.keySet());
        String data = String.join(", ", values.values());
        String sql = BmfLcdpTemplates.render("generate_ncc_pc", "sql/insert.sql",
                Map.of("table", table, "columns", columns, "values", data)).stripTrailing();
        result.add(new BmfLcdpPublish.Registration(table, null, List.of(sql)));
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}

package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Proxy;
import java.util.Comparator;
import java.util.Map;

import static com.air.nc5dev.editor.bmf.BmfTestSupport.*;

final class BmfLcdpGenerationTest {
    private static final String MODEL = String.join("\n",
                "<component id=\"component-1\" name=\"sample\" namespace=\"sample\" mainEntity=\"head\">",
                "  <celllist>",
                "    <entity id=\"head\" name=\"header\" tableName=\"sample_head\" keyAttributeId=\"pk\"",
                "            fullClassName=\"nc.vo.sample.HeadVO\">",
                "      <attributelist>",
                "        <attribute id=\"pk\" name=\"pk_head\" fieldName=\"pk_head\"/>",
                "        <attribute id=\"code\" name=\"code\" fieldName=\"vcode\"/>",
                "        <attribute id=\"name\" name=\"name\" fieldName=\"vname\"/>",
                "        <attribute id=\"pid\" name=\"pid\" fieldName=\"pk_parent\"/>",
                "        <attribute id=\"state\" name=\"enablestate\" fieldName=\"enablestate\" dataType=\"BS000010000100001004\"/>",
                "        <attribute id=\"group\" name=\"pk_group\" fieldName=\"pk_group\"/>",
                "        <attribute id=\"def\" name=\"vdef1\" fieldName=\"vdef1\" dataType=\"BS000010000100001056\"/>",
                "      </attributelist>",
                "      <accessor><properties><property name=\"wrapclsname\" value=\"nc.vo.sample.AggSampleVO\"/></properties></accessor>",
                "    </entity>",
                "    <entity id=\"body\" name=\"detail\" tableName=\"sample_body\" keyAttributeId=\"bpk\"",
                "            fullClassName=\"nc.vo.sample.BodyVO\">",
                "      <attributelist><attribute id=\"bpk\" name=\"pk_body\" fieldName=\"pk_body\"/></attributelist>",
                "    </entity>",
                "  </celllist>",
                "  <connectlist><AggregationRelation source=\"head\" target=\"body\"/></connectlist>",
                "</component>",
                "");

    public static void main(String[] args) throws Exception {
        var pc = BmfLcdpPlan.prepare(MODEL, settings(BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.MASTER_DETAIL),
                BmfDdlDialect.ORACLE);
        var grid = BmfLcdpPlan.prepare(MODEL, settings(BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.GRID),
                BmfDdlDialect.ORACLE);
        var treeGrid = BmfLcdpPlan.prepare(MODEL, settings(BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.TREE_GRID),
                BmfDdlDialect.ORACLE);
        var treeCard = BmfLcdpPlan.prepare(MODEL, settings(BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.TREE_CARD),
                BmfDdlDialect.ORACLE);
        var mobile = BmfLcdpPlan.prepare(MODEL, settings(BmfLcdpPlan.Kind.MOBILE, BmfLcdpPlan.Layout.MASTER_DETAIL),
                BmfDdlDialect.ORACLE);
        var reference = BmfLcdpPlan.prepare(MODEL, settings(BmfLcdpPlan.Kind.REFERENCE, BmfLcdpPlan.Layout.TREE_GRID),
                BmfDdlDialect.ORACLE);
        run("UPM 注册带主实体前缀的服务接口", () -> {
            String upm = file(pc, "META-INF/sample_header.upm");
            assertContains("接口写入 UPM", upm,
                    "<interface>nccloud.web.sample.demo.IHeaderCoreService</interface>");
            assertContains("实现类写入 UPM", upm,
                    "<implementation>nc.impl.sample.sample.header.HeaderCoreServiceImpl</implementation>");
            assertContains("接口类带主实体前缀", file(pc, "IHeaderCoreService.java"),
                    "public interface IHeaderCoreService");
            assertContains("实现类带主实体前缀", file(pc, "HeaderCoreServiceImpl.java"),
                    "public class HeaderCoreServiceImpl");
            assertTrue("ImportService 带主实体前缀", pc.files.containsKey(
                    "src/private/nc/impl/sample/sample/header/HeaderImportService.java"));
            assertTrue("TranslatorService 带主实体前缀", pc.files.containsKey(
                    "src/private/nc/impl/sample/sample/header/HeaderTranslatorService.java"));
            assertTrue("ExportService 带主实体前缀", pc.files.containsKey(
                    "src/private/nc/impl/sample/sample/header/HeaderExportService.java"));
        });
        run("数字开头的主实体名加固定 C 前缀", () -> {
            String numericModel = MODEL.replace("name=\"header\"", "name=\"00220151PfxxPlugin\"");
            var numeric = BmfLcdpPlan.prepare(numericModel,
                    settings(BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.MASTER_DETAIL),
                    BmfDdlDialect.ORACLE);
            assertEquals("数字开头实体名应补 C", "C00220151PfxxPlugin", BmfLcdpSources.servicePrefix(numeric));
            assertTrue("接口类名必须合法", file(numeric, "IC00220151PfxxPluginCoreService.java").contains(
                    "public interface IC00220151PfxxPluginCoreService"));
            assertTrue("实现类名必须合法", file(numeric, "C00220151PfxxPluginCoreServiceImpl.java").contains(
                    "public class C00220151PfxxPluginCoreServiceImpl"));
        });
        run("NCC 主键使用官方 20 位 OID 格式", () -> {
            String id = BmfLcdpPublish.recordId(pc, "app");
            assertTrue("OID 必须是 20 位：" + id, id.matches("[0-9A-Z]{20}"));
            assertTrue("OID 保留官方集团码并带插件签名：" + id, id.startsWith("0001TS05"));
            assertEquals("同一业务键生成稳定 OID", id, BmfLcdpPublish.recordId(pc, "app"));
            assertTrue("不同业务键必须生成不同 OID",
                    !id.equals(BmfLcdpPublish.recordId(pc, "page")));
        });
        run("Business flow validates metadata and emits both reference behavior and bill type registration", () -> {
            var options = new BmfLcdpPlan.PcOptions(BmfLcdpPlan.FunctionType.BUSINESS, "", "",
                    false, false, false, false, true, null, false, false, "", false, false, true);
            var settings = new BmfLcdpPlan.Settings(BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.MASTER_DETAIL,
                    "sample", "FLOW01", "Flow", "nccloud.web.sample.flow", "code", "name", "pid",
                    true, true, false, false, false, "", "", "", "", "FLOW01", options);
            String model = MODEL.replaceFirst("</attributelist>",
                    "<attribute id=\"busi\" name=\"busi_type\" fieldName=\"busi_type\" dataTypeStyle=\"REF\" "
                            + "dataType=\"7717f1a3-b777-454e-abb5-ef8705a0f0c2\"/>"
                            + "</attributelist><busimaps><busimap attrid=\"busi\" "
                            + "busiitfid=\"2fd714f0-b6b0-4aeb-906e-ead92767ce32\" "
                            + "busiitfattrid=\"aa80f66e-f1e3-47cd-818c-e3218b7e207e\"/></busimaps>");
            try {
                BmfLcdpPlan.prepare(model.replace("dataTypeStyle=\"REF\"", "dataTypeStyle=\"VALUE\""), settings,
                        BmfDdlDialect.ORACLE);
                throw new AssertionError("An invalid business type must stop generation");
            } catch (IllegalArgumentException error) {
                assertContains("points to the invalid field", error.getMessage(), "busi_type");
            }
            for (BmfDdlDialect dialect : BmfDdlDialect.values()) {
                var plan = BmfLcdpPlan.prepare(model, settings, dialect);
                assertContains("native business type filter", file(plan, "main/index.js"), "BusitypeSqlBuilder");
                assertContains("uses the mapped field", file(plan, "main/index.js"), "item.attrcode === \"busi_type\"");
                String sql = BmfLcdpPublish.registrationSql(plan);
                assertContains("marks the platform bill type", sql, "SET isbizflowbill = 'Y'");
                assertContains("restricts the update to its own component", sql, "AND component = ");
                assertEquals("shared bill type has no delete script", "", BmfLcdpPublish.deletionSql(plan));
            }
            assertTrue("unchecked pages do not include the business type filter",
                    !file(pc, "main/index.js").contains("BusitypeSqlBuilder"));
            var plan = BmfLcdpPlan.prepare(model, settings, BmfDdlDialect.POSTGRESQL);
            try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                 var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE bd_billtype (pk_billtypecode, component, isapprovebill, isbizflowbill, dr, istransaction)");
                statement.execute("INSERT INTO bd_billtype VALUES ('FLOW01', 'sample', 'Y', 'N', 0, 'N'), "
                        + "('FLOW01', 'sample', 'Y', 'N', 0, 'Y'), "
                        + "('FLOW01', 'other', 'Y', 'N', 0, 'N'), "
                        + "('FLOW01', 'sample', 'N', 'N', 0, 'N'), "
                        + "('FLOW01', 'sample', 'Y', 'N', 1, 'N')");
                for (String sql : BmfLcdpPublish.registrationStatements(plan)) {
                    statement.executeUpdate(sql);
                    statement.executeUpdate(sql);
                }
                try (var rows = statement.executeQuery("SELECT component, isapprovebill, dr FROM bd_billtype "
                        + "WHERE isbizflowbill = 'Y'")) {
                    assertTrue("existing bill type is enabled for business flow", rows.next());
                    assertEquals("component ownership is preserved", "sample", rows.getString(1));
                    assertEquals("only an approval-enabled type is updated", "Y", rows.getString(2));
                    assertEquals("soft-deleted bill types are left alone", 0, rows.getInt(3));
                    assertTrue("only one bill type is updated", !rows.next());
                }
                try (var rows = statement.executeQuery(
                        "SELECT COUNT(*) FROM bd_billtype WHERE istransaction = 'Y' AND isbizflowbill = 'Y'")) {
                    rows.next();
                    assertEquals("transaction types with same code are not updated", 0, rows.getInt(1));
                }
            }
        });
        run("PC binds head, detail and editable-list callbacks", () -> {
            assertContains("head callback", file(pc, "main/index.js"), "onAfterEvent: headAfterEvent");
            assertContains("detail callback", file(pc, "main/index.js"), "onAfterEvent: bodyAfterEvent");
            assertContains("list callback", file(grid, "main/index.js"), "onAfterEvent: listAfterEvent");
            assertContains("uses stable row identity", file(pc, "afterEdit.js"), "indexes.get(row.rowid)");
            assertContains("checks request revision", file(pc, "afterEdit.js"), "revision.get(page) === token");
            assertContains("uses stable rowid for native card updates", file(pc, "afterEdit.js"), "setValByKeyAndRowId(area, row.rowid");
            assertContains("navigation invalidates outstanding edits", file(pc, "main/index.js"), "invalidateAfterEdit(this.props)");
            assertContains("registered head Action", file(pc, "config/action/HeadAfterEditAction.xml"),
                    "sample.DEMO1.HeadAfterEditAction");
            assertContains("registered body authorization", file(pc, "config/authorize/BodyAfterEditAction.xml"),
                    "sample.DEMO1.BodyAfterEditAction");
            assertContains("event DTO is generated under the VO package", file(pc, "nc/vo/sample/dto/HeadEventDTO.java"),
                    "package nc.vo.sample.dto;");
            assertContains("Action deserializes the typed DTO", file(pc, "AfterEditSupport.java"),
                    "JSON.parseObject(request.read(), HeadEventDTO.class)");
            assertNotContains("no JSONObject in Action support", file(pc, "AfterEditSupport.java"), "JSONObject");
            assertContains("editable-list Action", file(grid, "ListAfterEditAction.java"), "request, \"list\"");
        });
        run("PC list and card load use separate actions, while tree pages register a tree action", () -> {
            assertContains("main list binds the row double-click", file(pc, "main/index.js"), "onRowDoubleClick:");
            assertContains("double-click reads native flat records as well as wrapped rows", file(pc, "main/index.js"),
                    "record.values || record.value || record");
            assertContains("master detail requests its aggregate", file(pc, "LoadPcBillAction.java"),
                    "queryBillOfVOByPK(nc.vo.sample.AggSampleVO.class");
            assertContains("list performs the platform permission check", file(pc, "ListPcBillAction.java"),
                    "checkDataPermission(APP_CODE");
            assertTrue("plain grid has no tree Action",
                    grid.files.keySet().stream().noneMatch(path -> path.endsWith("LoadPcTreeAction.java")));
            assertContains("tree table requests children of the selected node", file(treeGrid, "ListPcBillAction.java"),
                    "pk_parent");
            assertContains("tree card uses the selected node", file(treeCard, "main/index.js"), "const cardOnly = true");
            assertContains("tree Action returns parent keys", file(treeCard, "LoadPcTreeAction.java"),
                    "row.getAttributeValue(\"pid\")");
        });
        run("Mobile binds events through pageModel", () ->
                assertContains("mobile callback bindings", file(mobile, "mobile_sample/sample/DEMO1/card/index.js"),
                        "pageModel.component.setAttribute("));
        run("Tree-grid produces both NC reference Actions and escapes the registration label", () -> {
            // 官方 RefCodeGenerator TREEGRID 生成 TreeGridRefTreeAction + TreeGridRefGridAction 双 Action。
            assertContains("tree Action parent field", file(reference, "TreeGridRefTreeAction.java"), "pk_");
            assertContains("grid Action code field", file(reference, "TreeGridRefGridAction.java"), "vcode");
            assertContains("tree endpoint", file(reference, "refer/index.js"), "TreeGridRefTreeAction.do");
            assertContains("registration literal", BmfLcdpPublish.registrationSql(reference), "'Demo O''R'");
        });
        run("Desktop registration uses the same page code as the generated page", () -> {
            var registered = BmfLcdpPlan.prepare(MODEL, new BmfLcdpPlan.Settings(
                    BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.MASTER_DETAIL, "sample", "DEMO1", "Demo O'R",
                    "nccloud.web.sample.demo", "", "", "", true, true, false, false, false,
                    "1088", "GROUP123", "GLOBLE00000000000000", "PARENT08", "",
                    new BmfLcdpPlan.PcOptions(BmfLcdpPlan.FunctionType.MANAGEMENT, "MENU09", "独立菜单名称")),
                    BmfDdlDialect.POSTGRESQL);
            String sql = BmfLcdpPublish.registrationSql(registered);
            assertContains("registered application", sql, "INSERT INTO sm_appregister");
            assertContains("registered default page", sql, "INSERT INTO sm_apppage");
            assertContains("registered page template", sql, "INSERT INTO pub_page_templet");
            assertContains("registered list used by the React entry", sql, "code = 'header_list'");
            assertContains("registered table for the child entity", sql, "code = 'detail'");
            assertContains("registered BMF attributes", sql, "INSERT INTO pub_form_property");
            assertContains("registered menu", sql, "INSERT INTO sm_appmenuitem");
            assertContains("menu can differ from the application", sql, "menuitemcode = 'MENU09'");
            assertContains("registers the selected function type", sql, "funtype = 1");
            assertContains("matches front page code", sql, "'" + BmfLcdpSources.pageCode(registered) + "'");
            assertContains("matches front path", sql, "/nccloud/resources/sample/sample/DEMO1/main/index.html");
        });
        var bill = BmfLcdpPlan.prepare(MODEL, new BmfLcdpPlan.Settings(
                BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.MASTER_DETAIL, "sample", "DEMO1", "单据案例",
                "nccloud.web.sample.demo", "", "", "", true, true, true, false, false,
                "", "", "", "", "20", new BmfLcdpPlan.PcOptions(BmfLcdpPlan.FunctionType.BUSINESS,
                        "", "", true, true)), BmfDdlDialect.ORACLE);
        var legacy = BmfLcdpPlan.prepare(MODEL, bill.settings, BmfDdlDialect.ORACLE, true);
        var featured = BmfLcdpPlan.prepare(MODEL, new BmfLcdpPlan.Settings(
                BmfLcdpPlan.Kind.DESKTOP, BmfLcdpPlan.Layout.MASTER_DETAIL, "sample", "DEMOFEATURES", "单据定制",
                "nccloud.web.sample.features", "code", "name", "pid", true, true, true, false, false,
                "1088", "GROUP123", "GLOBLE00000000000000", "PARENT08", "20",
                new BmfLcdpPlan.PcOptions(BmfLcdpPlan.FunctionType.BUSINESS, "", "", true, true, true, true, true,
                        BmfLcdpPlan.Layout.TREE_GRID, true, true, "DEFCATEGORY", true, true)),
                BmfDdlDialect.ORACLE);
        run("PC options bind list detail, reports and approval to the corresponding runtime dependencies", () -> {
            String front = file(featured, "main/index.js");
            assertContains("list selection loads child details", front, "selectedChange: this.loadListDetails");
            assertContains("child query ignores stale responses", front, "revision === this.detailRequest");
            assertContains("list and card render their configured reports", front, "'card_embed' : 'list_embed'");
            assertContains("approval retries the original operation with assignment", front,
                    "this.flow(assignment.operation, { ...assignment.input, assign })");
            assertContains("registers native workflow dependencies", file(featured, "main/config.json"),
                    "uap/common/components/approvalTrans");
            assertContains("registers the native report external", file(featured, "main/config.json"),
                    "\"embedGraphic\": \"embedGraphic\"");
            assertContains("filters buttons returned by the platform", front, "this.state.allowedButtons.has(code)");
            assertContains("registers the application buttons", BmfLcdpPublish.registrationSql(featured),
                    "INSERT INTO sm_appbutnregister");
            assertContains("registers the approval detail button", BmfLcdpPublish.registrationSql(featured), "'ApproveDetail'");
            assertContains("archive reference generates the requested tree-grid", file(featured, "refer/index.js"),
                    "refType: 'gridTree'");
            assertContains("registers the generated archive reference", BmfLcdpPublish.registrationSql(featured), "'DEMOFEATURES_REF'");
            assertContains("persists only the archive status column", file(featured, "EnableArchiveAction.java"),
                    "new String[]{STATUS_FIELD}");
            assertContains("archive status action rejects stale selections", file(featured, "DisableArchiveAction.java"),
                    "input.ts.equals");
            assertContains("registers the enable archive button", BmfLcdpPublish.registrationSql(featured), "'Enable'");
            assertContains("registers the native rule", BmfLcdpPublish.registrationSql(featured), "INSERT INTO pub_bcr_rulebase");
            assertContains("registers the serial component", BmfLcdpPublish.registrationSql(featured), "BillCodePureDigitalSNGenerator");
            assertContains("registers the selected definition group", BmfLcdpPublish.registrationSql(featured),
                    "parent_id = 'DEFCATEGORY'");
            assertContains("binds the custom group to the BMF entity", BmfLcdpPublish.registrationSql(featured),
                    "INSERT INTO bd_userdefruleref");
            assertContains("renders the native custom property type", BmfLcdpPublish.registrationSql(featured), "datatype = 56");
            assertTrue("BillNumbering 类已彻底移除",
                    featured.files.keySet().stream().noneMatch(path -> path.endsWith("BillNumbering.java")));
            String numbering = file(featured, "BillActionSupport4Client.java");
            assertContains("only unnumbered new bills take a number", numbering, "currentCode != null");
            assertContains("uses the platform number allocator", numbering, "getBillCode_RequiresNew(\"DEMOFEATURES\"");
            assertContains("releases a number on failure", numbering, "manager.commitWhileFailed()");
            assertContains("client number allocator uses ServiceLocator", numbering,
                    "ServiceLocator.find(IBillcodeManage.class)");
            assertNotContains("client lookup never uses NCLocator", numbering, "NCLocator");
            assertNotContains("unselected number rule is absent", file(bill, "BillActionSupport4Client.java"),
                    "saveWithNumbering");
            String api = file(featured, "BillOpenApiResource.java");
            assertContains("native OpenAPI resource declaration", file(featured, "sample_DEMOFEATURES.rest"),
                    "nccloud.web.sample.features.BillOpenApiResource");
            assertContains("OpenAPI keeps BPF and numbering on save", api, "saveWithNumbering(bill, value -> process(\"SAVEBASE\"");
            assertNotContains("OpenAPI never uses NCLocator", api, "NCLocator");
            assertContains("OpenAPI prevents changes to undeclared fields", api, "known.size() != values.size()");
            assertContains("OpenAPI checks ownership of child rows", api, "existing.remove(entry.pk)");
            assertContains("OpenAPI scopes bill lookup to the calling group", api,
                    "currentGroup().equals(bill.getParentVO().getAttributeValue(\"pk_group\"))");
            assertContains("spreadsheet feature exposes an import button", front, "Excel 导入");
            assertContains("spreadsheet feature registers an export button", BmfLcdpPublish.registrationSql(featured), "'Export'");
            assertContains("imports through the bill save script entry", file(featured, "BillSpreadsheetAction.java"),
                    "BillActionSupport4Client.save(record)");
            assertContains("groups child rows by the workbook link", file(featured, "BillSpreadsheetAction.java"),
                    "children.getOrDefault(entry.getKey()");
            assertNotContains("unchecked spreadsheet is omitted", file(bill, "main/index.js"), "Excel 导入");
            assertNotContains("unselected features are omitted", file(bill, "main/index.js"), "loadListDetails =");
        });
        run("Early NCC uses the native Action interface when the code platform base class is absent", () -> {
            assertContains("legacy list action", file(legacy, "ListPcBillAction.java"), "extends LegacyPageAction");
            assertContains("legacy save action", file(legacy, "SaveBillAction.java"), "extends LegacyPageAction");
            assertContains("native print action", file(legacy, "PrintBillAction.java"), "extends AbstractPrintAction");
            assertContains("native action interface", file(legacy, "LegacyPageAction.java"), "implements ICommonAction");
        });
        run("Bill-feature actions use SAVEBASE and SAVE through PF", () -> {
            String support = file(bill, "BillActionSupport4Client.java");
            assertContains("uses configured bill type", support, "BILL_TYPE = \"20\"");
            assertContains("new and changed bills save through SAVEBASE", support, "SAVE = \"SAVEBASE\"");
            assertContains("submit uses the registered workflow action", support, "SUBMIT = \"SAVE\"");
            assertContains("withdraws using the default action", support, "WITHDRAW = \"UNSAVE\"");
            assertContains("approves using the registered action", support, "APPROVE = \"APPROVE\"");
            assertContains("unapproves using the registered action", support, "UNAPPROVE = \"UNAPPROVE\"");
            assertNotContains("omits optional revise and discard actions", support, "SAVEREVISE");
            assertNotContains("omits optional revise and discard actions", support, "REVISEDELETE");
            assertNotContains("omits optional revise and discard actions", support, "DISCARD");
            assertContains("uses PF dispatch", support, "ServiceLocator.find(IPFBusiAction.class).processAction");
            assertContains("submit reloads the saved aggregate", support, "queryBillOfVOByPK");
            assertContains("submit checks stale clients", support, "item.getValue().equals(timestamp.toString())");
            assertContains("save maps request into an aggregate", file(bill, "SaveBillAction.java"),
                    "fromExtBillCard(param.getBillCard())");
            assertContains("submit Action registered", file(bill, "config/authorize/SubmitBillAction.xml"),
                    "sample.DEMO1.SubmitBillAction");
            assertEquals("authorization uses the wildcard and keeps the app code as a comment", String.join("\n",
                        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
                        "<authorizes>",
                        "    <authorize>",
                        "        <appcode>*</appcode> <!-- DEMO1 -->",
                        "        <actions>",
                        "            <action>sample.DEMO1.ApproveBillAction</action>",
                        "        </actions>",
                        "    </authorize>",
                        "</authorizes>",
                        ""), file(bill, "config/authorize/ApproveBillAction.xml"));
            assertContains("Action definition is indented", file(bill, "config/action/ApproveBillAction.xml"),
                    "<actions>\n    <action>\n        <name>sample.DEMO1.ApproveBillAction</name>");
            assertContains("frontend calls the generated submit API", file(bill, "billActions.js"), "SubmitBillAction.do");
            assertContains("attachments use the platform uploader", file(bill, "main/index.js"),
                    "uap/common/components/NCUploader");
            assertContains("attachment dependency is exported", file(bill, "main/config.json"),
                    "uap/common/components/NCUploader");
            assertContains("printing uses the platform print Action", file(bill, "PrintBillAction.java"),
                    "extends AbstractPrintAction");
            assertContains("printing supplies a metadata data source", file(bill, "PrintService.java"),
                    "implements IMetaDataDataSource");
            assertTrue("other pages do not include unchecked printing",
                    pc.files.keySet().stream().noneMatch(path -> path.endsWith("PrintBillAction.java")));
            assertTrue("reference templates have no PF support",
                    reference.files.keySet().stream().noneMatch(path -> path.endsWith("BillActionSupport.java")
                            || path.endsWith("BillActionSupport4Client.java")));
        });
        run("All supported databases use standard registration DML", () -> {
            for (BmfDdlDialect dialect : BmfDdlDialect.values()) {
                var plan = BmfLcdpPlan.prepare(MODEL,
                        settings(BmfLcdpPlan.Kind.REFERENCE, BmfLcdpPlan.Layout.TREE_GRID), dialect);
                String sql = BmfLcdpPublish.registrationSql(plan);
                assertContains(dialect.label(), sql, "UPDATE bd_refinfo");
                assertContains(dialect.label(), sql, "INSERT INTO bd_refinfo");
                assertNotContains(dialect.label(), sql, "TO_CHAR(SYSDATE");
                assertEquals(dialect.label(), dialect == BmfDdlDialect.ORACLE || dialect == BmfDdlDialect.DM,
                        sql.contains("FROM dual"));
                var pcFeaturePlan = BmfLcdpPlan.prepare(MODEL, featured.settings, dialect);
                String pcSql = BmfLcdpPublish.registrationSql(pcFeaturePlan);
                assertContains(dialect.label(), pcSql, "INSERT INTO pub_bcr_elem");
                assertContains(dialect.label(), pcSql, "INSERT INTO bd_userdefruleref");
                assertEquals(dialect.label(), dialect == BmfDdlDialect.ORACLE || dialect == BmfDdlDialect.DM,
                        pcSql.contains("FROM dual"));
            }
        });
        run("Standard DML is repeatable and transactionally reversible", () -> {
            var plan = BmfLcdpPlan.prepare(MODEL, reference.settings, BmfDdlDialect.POSTGRESQL);
            try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                 var statement = connection.createStatement()) {
                statement.execute(String.join("\n",
                            "CREATE TABLE bd_refinfo (",
                            "    pk_refinfo varchar(20) PRIMARY KEY, code varchar(50), name varchar(50),",
                            "    modulename varchar(50), refpath varchar(255), reftype integer,",
                            "    istreelazyload char(1), resid varchar(50), dr integer, ts char(19),",
                            "    refclass varchar(200), refsystem varchar(100), residpath varchar(100),",
                            "    metadatanamespace varchar(100), metadatatypename varchar(100)",
                            ")",
                            ""));
                statement.execute(String.join("\n",
                            "CREATE TABLE cfy_ref_config (",
                            "    pk_config varchar(20) PRIMARY KEY, code varchar(50), name varchar(50),",
                            "    module varchar(50), componentid varchar(50), type integer,",
                            "    pk_bd_refinfo varchar(20), ref_order integer, buildrtype integer,",
                            "    config_json BLOB, creator varchar(20), creationtime char(19),",
                            "    dr integer, ts char(19)",
                            ")",
                            ""));
                connection.setAutoCommit(false);
                for (String sql : BmfLcdpPublish.registrationStatements(plan)) {
                    statement.executeUpdate(sql);
                }
                connection.commit();
                for (String sql : BmfLcdpPublish.registrationStatements(plan)) {
                    statement.executeUpdate(sql);
                }
                statement.executeUpdate("UPDATE bd_refinfo SET name = 'uncommitted'");
                connection.rollback();
                try (var rows = statement.executeQuery("SELECT name FROM bd_refinfo")) {
                    assertTrue("registration exists", rows.next());
                    assertEquals("rollback restored original name", "Demo O'R", rows.getString(1));
                    assertTrue("no duplicate registration", !rows.next());
                }
                statement.executeUpdate("INSERT INTO bd_refinfo (pk_refinfo, code) VALUES ('other', 'unrelated')");
                connection.commit();
                for (String sql : BmfLcdpPublish.deletionSql(plan).split("\n")) {
                    if (sql.startsWith("DELETE FROM ")) {
                        statement.executeUpdate(sql);
                    }
                }
                try (var rows = statement.executeQuery("SELECT code FROM bd_refinfo")) {
                    assertTrue("only the generated record was deleted", rows.next());
                    assertEquals("unrelated registration retained", "unrelated", rows.getString(1));
                    assertTrue("generated record removed", !rows.next());
                }
                connection.rollback();
            }
        });
        run("Reads the selected official PC history JSON without changing the database", () -> {
            try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                 var ddl = connection.createStatement()) {
                ddl.execute("CREATE TABLE cfy_history (pk_history varchar(20), componentid varchar(50), history_data BLOB, dr integer)");
                try (var insert = connection.prepareStatement("INSERT INTO cfy_history VALUES (?, ?, ?, 0)")) {
                    insert.setString(1, "history1");
                    insert.setString(2, featured.component);
                    insert.setBytes(3, "{\"base_config\":{\"appname\":\"示例\"},\"unknown\":true}"
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    insert.executeUpdate();
                }
                String history = BmfLcdpPublish.officialDesktopHistoryConfig(connection, featured.component, "history1");
                assertContains("preserves Chinese labels", history, "示例");
                assertContains("preserves unknown keys in the JSON viewer", history, "\"unknown\"");
                try {
                    BmfLcdpPublish.officialDesktopHistoryConfig(connection, "other-component", "history1");
                    throw new AssertionError("expected the history to be scoped to the selected component");
                } catch (java.sql.SQLException expected) {
                    assertContains("other components are excluded", expected.getMessage(), "发布记录");
                }
            }
        });
        run("Reads application category and parent menu for a new application based on a published one", () -> {
            try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                 var sql = connection.createStatement()) {
                sql.execute("CREATE TABLE sm_appregister (pk_appregister TEXT, code TEXT, name TEXT, own_module TEXT, "
                        + "parent_id TEXT, orgtypecode TEXT, funtype INTEGER, mdid TEXT, apptype INTEGER, dr INTEGER)");
                sql.execute("CREATE TABLE sm_appmenuitem (appid TEXT, parentcode TEXT, menuitemcode TEXT, "
                        + "menuitemname TEXT, dr INTEGER)");
                sql.execute("INSERT INTO sm_appregister VALUES ('pk', 'DEMO1', '请购单', '3000', 'category', 'org', 1, "
                        + "'component-1', 1, 0)");
                sql.execute("INSERT INTO sm_appmenuitem VALUES ('pk', 'PARENT01', 'MENU01', '请购单维护', 0)");
                var existing = BmfLcdpPublish.publishedApplication(connection, "component-1", "demo1");
                assertEquals("base application name", "请购单", existing.name);
                assertEquals("function type", BmfLcdpPlan.FunctionType.MANAGEMENT, existing.functionType);
                assertEquals("single parent menu", "PARENT01", existing.menuParent);
                assertEquals("single menu code", "MENU01", existing.menuCode);
                assertEquals("single menu name", "请购单维护", existing.menuName);
                sql.execute("INSERT INTO sm_appmenuitem VALUES ('pk', 'PARENT02', 'MENU02', '请购单列表', 0)");
                assertEquals("multiple parents leave the choice blank", null,
                        BmfLcdpPublish.publishedApplication(connection, "component-1", "demo1").menuParent);
                assertEquals("multiple menus leave code blank", null,
                        BmfLcdpPublish.publishedApplication(connection, "component-1", "demo1").menuCode);
            }
        });
        run("Configuration references search by code, name and path and select from the default menu", () -> {
            try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                 var sql = connection.createStatement()) {
                sql.execute("CREATE TABLE sm_appregister (pk_appregister TEXT, code TEXT, name TEXT, own_module TEXT, "
                        + "parent_id TEXT, mdid TEXT, apptype INTEGER, dr INTEGER)");
                sql.execute("CREATE TABLE dap_dapsystem (moduleid TEXT, systypecode TEXT, systypename TEXT, "
                        + "parentcode TEXT, resid TEXT, def1 TEXT, islightmodule CHAR(1), dr INTEGER)");
                sql.execute("CREATE TABLE sm_appmenuitem (pk_menuitem TEXT, menuitemcode TEXT, menuitemname TEXT, "
                        + "pk_menu TEXT, parentcode TEXT, dr INTEGER)");
                sql.execute("CREATE TABLE sm_appmenureg (pk_menu TEXT, isdefault TEXT, dr INTEGER)");
                sql.execute("CREATE TABLE bd_userdefrule (pk_userdefrule TEXT, code TEXT, name TEXT, parent_id TEXT, dr INTEGER)");
                sql.execute("CREATE TABLE org_orgtype (pk_orgtype TEXT, name TEXT, dr INTEGER)");
                sql.execute("INSERT INTO dap_dapsystem VALUES "
                        + "('10','RIA','应用平台','~','M10',NULL,'Y',0),"
                        + "('0022','RIASM','系统管理','10','M0022',NULL,'Y',0)");
                sql.execute("INSERT INTO sm_appregister VALUES ('root','MD','建模平台','00',NULL,NULL,0,0),"
                        + "('category','002201','预警平台','0022','0022',NULL,0,0),"
                        + "('app','00220150','请购单','0022','category','component-1',1,0)");
                sql.execute("INSERT INTO sm_appmenureg VALUES ('main','Y',0),('alternate','N',0)");
                sql.execute("INSERT INTO sm_appmenuitem VALUES ('root','10','供应链','main',NULL,0),"
                        + "('child','100006','业务初始化','main','10',0),('dup','100006','旧位置','alternate',NULL,0)");
                sql.execute("INSERT INTO bd_userdefrule VALUES ('defs','DF','开发档案',NULL,0),('child','C','子项','defs',0)");
                sql.execute("INSERT INTO org_orgtype VALUES ('BUSINESSUNIT00000000','业务单元',0)");
                var categories = BmfLcdpReferences.load(connection, BmfLcdpReferences.Kind.APP_CATEGORY, "");
                var category = BmfLcdpReferences.search(categories, "预警平台").get(0);
                assertEquals("category persists the code, not the primary key", "002201", category.value);
                assertEquals("category carries the owning module code", "0022", category.scope);
                assertEquals("category path walks dap_dapsystem then sm_appregister",
                        "应用平台 / 系统管理 / 预警平台", category.path);
                var menus = BmfLcdpReferences.load(connection, BmfLcdpReferences.Kind.PARENT_MENU, "");
                var menu = BmfLcdpReferences.search(menus, "供应链 100006").get(0);
                assertEquals("menu persists the item code", "100006", menu.value);
                assertEquals("menu displays the parent path", "供应链 / 业务初始化", menu.path);
                assertTrue("non-default menu is excluded", BmfLcdpReferences.search(menus, "旧位置").isEmpty());
                try (var location = connection.prepareStatement(BmfLcdpTemplates.render("parent-menu-location.sql", Map.of("code", "?")))) {
                    location.setString(1, menu.value);
                    try (var locations = location.executeQuery()) {
                        assertTrue("selected menu is resolved", locations.next());
                        assertEquals("registration uses the default menu", "main", locations.getString(1));
                        assertTrue("other menu with same item code is ignored", !locations.next());
                    }
                }
                assertEquals("configured org type labels are available", "业务单元",
                        BmfLcdpReferences.load(connection, BmfLcdpReferences.Kind.ORG_TYPE, "").get(0).name);
                assertEquals("only top-level custom categories can be selected", 1,
                        BmfLcdpReferences.load(connection, BmfLcdpReferences.Kind.USER_DEF_CATEGORY, "").size());
                assertEquals("published app reference filters by current BMF", "00220150",
                        BmfLcdpReferences.load(connection, BmfLcdpReferences.Kind.PUBLISHED_APP, "component-1").get(0).value);
            }
        });
        run("Offline publishing preserves custom rules and reloads module history", () -> {
            Path root = Files.createTempDirectory("lcdp-test-").toRealPath();
            try {
                Path frontend = Files.createDirectory(root.resolve("frontend"));
                var unavailableSource = new com.air.nc5dev.vo.NCDataSourceVO();
                unavailableSource.setDatabaseUrl("jdbc:unsupported:test");
                try {
                    BmfLcdpPublish.publish(root, frontend, reference, unavailableSource, false, progress());
                    throw new AssertionError("Invalid database type must stop publishing");
                } catch (IllegalStateException error) {
                    assertContains("indicates preflight failure", error.getMessage(), "校验发布失败");
                }
                assertTrue("preflight does not create the script directory", !Files.exists(root.resolve("script")));
                assertTrue("preflight does not write generated files", !Files.exists(frontend.resolve("hotwebs")));
                var first = BmfLcdpPublish.publish(root, frontend, reference, null, false,
                        progress());
                assertEquals("module script parent", root.resolve("script"), first.getParent());
                assertTrue("timestamp within module",
                        first.getFileName().toString().matches("[0-9]{4}_[0-9]{2}_[0-9]{2}_[0-9]{2}_[0-9]{2}_[0-9]{2}"));
                assertTrue("registration SQL was exported", Files.isRegularFile(first.resolve("02-register.sql")));
                assertTrue("reference source is written under the frontend root",
                        Files.isRegularFile(frontend.resolve(BmfLcdpSources.frontRoot(reference) + "index.js")));
                var records = BmfLcdpPublish.history(root, BmfLcdpPlan.Kind.REFERENCE, reference.component);
                assertEquals("restores options", reference.settings, records.get(0).settings());
                assertEquals("no database execution", "待执行", records.get(0).state());
                String extension = pc.extensions.keySet().stream().filter(path -> path.endsWith("afterEditRules.js"))
                        .findFirst().orElseThrow();
                Path custom = root.resolve(extension);
                Files.createDirectories(custom.getParent());
                Files.writeString(custom, "export const rules = 'kept';");
                BmfLcdpPublish.publish(root, root, pc, null, true, progress());
                assertEquals("keeps extension", "export const rules = 'kept';", Files.readString(custom));
                assertEquals("history is separated by kind", 1,
                        BmfLcdpPublish.history(root, BmfLcdpPlan.Kind.DESKTOP, pc.component).size());
                assertTrue("history is separated by component",
                        BmfLcdpPublish.history(root, BmfLcdpPlan.Kind.DESKTOP, "other-component").isEmpty());
                Path featureRun = BmfLcdpPublish.publish(root, frontend, featured, null, false, progress());
                assertEquals("restores selected PC plugins", featured.settings,
                        BmfLcdpPublish.history(root, BmfLcdpPlan.Kind.DESKTOP, featured.component).get(0).settings());
                assertContains("exports buttons with the page template", Files.readString(featureRun.resolve("02-register.sql")),
                        "INSERT INTO sm_appbutnregister");
            } finally {
                try (var paths = Files.walk(root)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).collect(java.util.stream.Collectors.toList())) {
                        Files.delete(path);
                    }
                }
            }
        });
        if (args.length == 1) {
            dump(Path.of(args[0]).resolve("desktop"), pc);
            dump(Path.of(args[0]).resolve("grid"), grid);
            dump(Path.of(args[0]).resolve("treeGrid"), treeGrid);
            dump(Path.of(args[0]).resolve("treeCard"), treeCard);
            dump(Path.of(args[0]).resolve("reference"), reference);
            dump(Path.of(args[0]).resolve("mobile"), mobile);
            dump(Path.of(args[0]).resolve("bill"), bill);
            dump(Path.of(args[0]).resolve("legacy"), legacy);
            dump(Path.of(args[0]).resolve("featured"), featured);
            dump(Path.of(args[0]).resolve("featured-legacy"),
                    BmfLcdpPlan.prepare(MODEL, featured.settings, BmfDdlDialect.ORACLE, true));
        }
    }

    private static BmfLcdpPlan.Settings settings(BmfLcdpPlan.Kind kind, BmfLcdpPlan.Layout layout) {
        return new BmfLcdpPlan.Settings(kind, layout, "sample", "DEMO1", "Demo O'R", "nccloud.web.sample.demo",
                "code", "name", "pid", true, true, false, false, false, "", "", "", "", "");
    }

    private static com.intellij.openapi.progress.ProgressIndicator progress() {
        Class<com.intellij.openapi.progress.ProgressIndicator> type = com.intellij.openapi.progress.ProgressIndicator.class;
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> null));
    }

    private static String file(BmfLcdpPlan plan, String suffix) {
        return plan.files.entrySet().stream().filter(entry -> entry.getKey().endsWith(suffix))
                .map(Map.Entry::getValue).findFirst().orElseThrow();
    }

    private static void dump(Path root, BmfLcdpPlan plan) throws Exception {
        for (var files : java.util.List.of(plan.files, plan.extensions)) {
            for (var file : files.entrySet()) {
                Path target = root.resolve(file.getKey());
                Files.createDirectories(target.getParent());
                Files.writeString(target, file.getValue());
            }
        }
        String registrations = BmfLcdpPublish.registrationSql(plan);
        if (!registrations.isBlank()) {
            Files.writeString(root.resolve("02-register.sql"), registrations);
        }
    }
}

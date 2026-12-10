package com.air.nc5dev.editor.bmf.publish.nc6;

import com.air.nc5dev.editor.bmf.publish.generate_nc6.BmfSwingNodePlan;
import com.air.nc5dev.editor.bmf.publish.generate_nc6.BmfSwingNodePublish;
import com.air.nc5dev.editor.bmf.publish.generate_nc6.BmfSwingPublishOptions;
import com.air.nc5dev.editor.bmf.publish.generate_nc6.BmfSwingWorkflow;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;

import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.editor.database.DatabaseDialect;
import com.air.nc5dev.editor.database.DatabaseTableBackup;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProcessCanceledException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static com.air.nc5dev.editor.bmf.BmfTestSupport.*;

final class BmfSwingNodePublishTest {
    private static final String BMF = "<component id=\"widget-component\" name=\"widget\" namespace=\"demo\" mainEntity=\"head\">"
            + "<celllist><entity id=\"head\" name=\"widget\" displayName=\"部件\" fullClassName=\"nc.vo.demo.WidgetVO\""
            + " tableName=\"demo_widget\" keyAttributeId=\"pk\"><attributelist>"
            + "<attribute id=\"pk\" name=\"pk_widget\" fieldName=\"pk_widget\" displayName=\"主键\"/>"
            + "</attributelist></entity></celllist><connectlist/></component>";

    public static void main(String[] args) throws Exception {
        run("预览使用注册及代码共享的模板 ID", BmfSwingNodePublishTest::verifyPlan);
        run("六类数据源使用对应的 JDBC 驱动", BmfSwingNodePublishTest::verifyDrivers);
        run("六类数据库使用相同的标准注册流程", BmfSwingNodePublishTest::verifyDatabaseDialects);
        run("删除脚本覆盖本次注册的主键并按依赖逆序输出", BmfSwingNodePublishTest::verifyDeleteScript);
        run("受影响表按时间及序号备份且复制全部列和数据", BmfSwingNodePublishTest::verifyBackup);
        run("官方模板输出路径与 UPM 实现类", BmfSwingNodePublishTest::verifyOfficialOutputPaths);
        run("NC6 主键使用官方 20 位 OID 格式", BmfSwingNodePublishTest::verifyNc6Oid);
        run("档案与树卡生成对应维护和设计资源", BmfSwingNodePublishTest::verifyExtraNodeTypes);
        run("主子表计划包含子表页签和聚合查询", BmfSwingNodePublishTest::verifyMasterDetail);
        run("主子表卡片绑定 NC65 编辑事件和模板字段", BmfSwingNodePublishTest::verifyEditHandlers);
        run("Spring、UPM 和 BPF 使用分行缩进格式", BmfSwingNodePublishTest::verifyXmlFormatting);
        run("冲突时保留已有文件", BmfSwingNodePublishTest::verifyConflicts);
        run("SQL 失败回滚并保留 Oracle 错误", BmfSwingNodePublishTest::verifyRollback);
        run("取消时回滚已经执行的注册 SQL", BmfSwingNodePublishTest::verifyCancellation);
        run("流程动作状态字段取业务接口属性映射", BmfSwingNodePublishTest::verifyWorkflowStatusMapping);
        run("重发时先清理同主键注册并替换已生成文件", BmfSwingNodePublishTest::verifyReplace);
        run("提交超时时保留待核对文件", BmfSwingNodePublishTest::verifyUncertainCommit);
        if (args.length != 0) {
            BmfSwingNodePublish.apply(plan(), Path.of(args[0]), null, progress());
            if (args.length > 1) BmfSwingNodePublish.apply(masterDetailPlan(), Path.of(args[1]), null, progress());
        }
    }

    private static BmfSwingNodePlan plan() throws Exception {
        return plan(null);
    }

    private static BmfSwingNodePlan plan(BmfDdlDialect dialect) throws Exception {
        return BmfSwingNodePlan.prepare(BmfCanvasDocument.read(BMF),
                new BmfSwingNodePlan.Request(BmfSwingNodePlan.Kind.SINGLE_BILL, "DEMO01", "部件 O'R",
                        "demo", "9901", "", "", "", "", "nc.demo.widget"), dialect);
    }

    private static BmfSwingNodePlan masterDetailPlan() throws Exception {
        String source = BMF.replace("</attributelist></entity>",
                "<attribute id=\"lines\" name=\"lines\" dataType=\"child\" dataTypeStyle=\"ARRAY\"/>"
                        + "</attributelist><accessor><properties>"
                        + "<property name=\"wrapclsname\" value=\"nc.vo.demo.AggWidgetVO\"/>"
                        + "</properties></accessor></entity>"
                        + "<entity id=\"child\" name=\"line\" displayName=\"明细\" fullClassName=\"nc.vo.demo.LineVO\""
                        + " tableName=\"demo_line\" keyAttributeId=\"linePk\"><attributelist>"
                        + "<attribute id=\"linePk\" name=\"pk_line\" fieldName=\"pk_line\"/>"
                        + "<attribute id=\"qty\" name=\"nquantity\" fieldName=\"nquantity\" dataType=\"BS000010000100001031\"/>"
                        + "<attribute id=\"price\" name=\"nprice\" fieldName=\"nprice\" dataType=\"BS000010000100001031\"/>"
                        + "<attribute id=\"amt\" name=\"namount\" fieldName=\"namount\" dataType=\"BS000010000100001031\"/>"
                        + "<attribute id=\"date\" name=\"editedat\" fieldName=\"editedat\" dataType=\"BS000010000100001034\""
                        + " isReadOnly=\"true\"/>"
                        + "</attributelist></entity>")
                .replace("<connectlist/>", "<connectlist><AggregationRelation source=\"head\" target=\"child\"/></connectlist>");
        return BmfSwingNodePlan.prepare(BmfCanvasDocument.read(source),
                new BmfSwingNodePlan.Request(BmfSwingNodePlan.Kind.MASTER_DETAIL, "DEMO02", "部件单据",
                        "demo", "9901", "", "", "", "", "nc.demo.widget"), null);
    }

    private static void verifyMasterDetail() throws Exception {
        BmfSwingNodePlan plan = masterDetailPlan();
        String script = plan.files.get("script/DEMO02/register.sql");
        assertContains("子表字段从聚合属性访问", script, "'lines.pk_line'");
        assertContains("聚合 VO 暴露子表列表",
                plan.files.get("src/public/nc/vo/demo/AggWidgetVO.java"), "getLineVOList()");
        assertContains("官方维护代理按主键加载单据",
                plan.files.get("src/client/nc/demo/widget/client/ace/serviceproxy/AceWidgetVOMaintainProxy.java"),
                "queryBillByPK");
    }

    private static void verifyEditHandlers() throws Exception {
        BmfSwingNodePlan plan = masterDetailPlan();
        // 官方模板按事件类型拆成 4 个 AceXxxEditHandler，由 funnode 统一注册；
        // 插件的编辑后事件优化（MaterialHandler.afterEdit）仍保留在 BAEHpara 中。
        String client = "src/client/nc/demo/widget/client/ace/handler/";
        String headAfter = plan.files.get(client + "AceHeadTailAfterEditHandler.java");
        String headBefore = plan.files.get(client + "AceHeadTailBeforeEditHandler.java");
        String bodyBefore = plan.files.get(client + "AceBodyBeforeEditHandler.java");
        String bodyAfter = plan.files.get(client + "AceBodyAfterEditHandler.java");
        assertContains("表头编辑后事件", headAfter, "CardHeadTailAfterEditEvent");
        assertContains("表头编辑前事件", headBefore, "CardHeadTailBeforeEditEvent");
        assertContains("表体编辑前事件", bodyBefore, "CardBodyBeforeEditEvent");
        assertContains("表体编辑后事件", bodyAfter, "CardBodyAfterEditEvent");
        assertContains("编辑事件在 funnode 注册", plan.files.get("client/ace.client.DEMO02.funnode"),
                "AceBodyAfterEditHandler.java");
        assertEquals("表头位置", 0, editField(plan, "pk_widget").columns.get("pos"));
        assertEquals("明细位置", 1, editField(plan, "pk_line").columns.get("pos"));
        assertEquals("主键只读", 0, editField(plan, "pk_line").columns.get("editflag"));
        assertEquals("数量可编辑", 1, editField(plan, "nquantity").columns.get("editflag"));
        assertEquals("派生金额只读", 0, editField(plan, "namount").columns.get("editflag"));
        assertEquals("保留元数据只读设置", 0, editField(plan, "editedat").columns.get("editflag"));
        assertEquals("NC65 日期时间控件类型", 15, editField(plan, "editedat").columns.get("datatype"));
    }

    private static BmfSwingNodePlan.Row editField(BmfSwingNodePlan plan, String field) {
        return plan.rows.stream().filter(row -> row.table.equals("pub_billtemplet_b")
                && field.equals(row.columns.get("itemkey"))).findFirst().orElseThrow();
    }

    private static void verifyXmlFormatting() throws Exception {
        BmfSwingNodePlan plan = masterDetailPlan();
        String spring = plan.files.get("src/client/nc/demo/widget/client/ace/view/WidgetVO_config.xml");
        assertContains("官方 Spring xsd", spring, "spring-beans.xsd");
        assertContains("Spring Bean 分行缩进", spring, "\n    <bean id=\"context\"");
        assertContains("UPM 公有接口缩进", plan.files.get("META-INF/DEMO02.upm"), "\n\t<public>");
        assertContains("BPF 操作定义缩进", plan.files.get("METADATA/DEMO02.bpf"), "\n            <operationlist>");
    }

    private static void verifyPlan() throws Exception {
        BmfSwingNodePlan plan = plan();
        String script = plan.files.get("script/DEMO01/register.sql");
        assertContains("预览 SQL 转义单引号", script, "'部件 O''R'");
        assertContains("生成模板字段", script, "INSERT INTO pub_billtemplet_b");
        assertContains("生成查询条件", script, "INSERT INTO pub_query_condition");
        String templateId = (String) plan.rows.stream().filter(row -> row.table.equals("pub_billtemplet"))
                .findFirst().orElseThrow().columns.get("pk_billtemplet");
        // 官方 1:1 模板的输出名是 ${clientPackName}.ace.view.${entityName}_config.xml，
        // 不再有旧插件自研的 client/node-config.xml；注册模板 ID 由 register.sql 与 rows 共享。
        assertContains("注册脚本沿用模板 ID", script, templateId);
        String config = plan.files.get("src/client/nc/demo/widget/client/ace/view/WidgetVO_config.xml");
        assertContains("生成官方 Ace 界面配置", config, "id=\"maintainProxy\"");
        assertTrue("生成公共 VO", plan.files.containsKey("src/public/nc/vo/demo/WidgetVO.java"));
    }

    private static void verifyDrivers() throws Exception {
        checkDriver(BmfDdlDialect.ORACLE, "jdbc:oracle:thin:@//localhost:1521/example");
        checkDriver(BmfDdlDialect.SQLSERVER, "jdbc:sqlserver://localhost:1433;databaseName=example");
        checkDriver(BmfDdlDialect.POSTGRESQL, "jdbc:postgresql://localhost:5432/example");
        checkDriver(BmfDdlDialect.DM, "jdbc:dm://localhost:5236");
        checkDriver(BmfDdlDialect.KINGBASE, "jdbc:kingbase8://localhost:54321/example");
        checkDriver(BmfDdlDialect.KINGBASE, "jdbc:kingbase9://localhost:54321/example");
        checkDriver(BmfDdlDialect.MYSQL, "jdbc:mysql://localhost:3306/example");
    }

    private static void checkDriver(BmfDdlDialect dialect, String url) throws Exception {
        assertEquals("从 URL 识别类型", dialect, BmfDdlDialect.detect(url));
        String className = DatabaseConnections.driverClass(dialect.databaseDialect(), url);
        Driver driver = (Driver) Class.forName(className).getDeclaredConstructor().newInstance();
        assertTrue(className + " 接受 " + url, driver.acceptsURL(DatabaseConnections.connectionUrl(dialect.databaseDialect(), url)));
    }

    private static void verifyDatabaseDialects() throws Exception {
        verifyDialect(BmfDdlDialect.ORACLE, "Oracle");
        verifyDialect(BmfDdlDialect.SQLSERVER, "Microsoft SQL Server");
        verifyDialect(BmfDdlDialect.POSTGRESQL, "PostgreSQL");
        verifyDialect(BmfDdlDialect.DM, "DM DBMS");
        verifyDialect(BmfDdlDialect.KINGBASE, "KingbaseES");
        verifyDialect(BmfDdlDialect.MYSQL, "MySQL");
        String script = plan(BmfDdlDialect.SQLSERVER).files.get("script/DEMO01/register.sql");
        assertContains("SQL Server 中文使用 Unicode 字面量", script, "N'部件 O''R'");
    }

    private static void verifyDialect(BmfDdlDialect dialect, String product) throws Exception {
        inTemporaryDirectory(root -> {
            FakeDatabase database = new FakeDatabase(product, 0, false);
            BmfSwingNodePlan plan = plan(dialect);
            BmfSwingNodePublish.apply(plan, root, database.connection(), progress());
            assertTrue(product + " 执行所有语句并提交",
                    database.committed.get() && database.inserts.get() == plan.rows.size());
        });
    }

    private static void verifyDeleteScript() throws Exception {
        for (BmfDdlDialect dialect : BmfDdlDialect.values()) {
            BmfSwingNodePlan withMenu = BmfSwingNodePlan.prepare(BmfCanvasDocument.read(BMF),
                    new BmfSwingNodePlan.Request(BmfSwingNodePlan.Kind.SINGLE_BILL, "DEMO01", "部件",
                            "demo", "9901", "", "", "DEMO01M", "PARENT", "nc.demo.widget"), dialect);
            String script = verifyDeleteTargets(withMenu);
            assertContains("菜单按编码和官方菜单组下钻", script, "menuitemcode = ");
            assertContains("菜单包含官方 pk_menu 常量", script, "pk_menu = ");
            assertNotContains("无菜单时不生成菜单删除", verifyDeleteTargets(plan(dialect)), "sm_menuitemreg");
        }
        String master = verifyDeleteTargets(masterDetailPlan());
        assertContains("主子表字段纳入删除脚本", master, "DELETE FROM pub_billtemplet_b WHERE ");
        assertContains("字段按单据模板下钻", master,
                "pk_billtemplet IN (SELECT pk_billtemplet FROM pub_billtemplet WHERE nodecode = ");
    }

    private static void verifyBackup() throws Exception {
        Class.forName("org.sqlite.JDBC");
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             var statements = connection.createStatement()) {
            statements.executeUpdate("CREATE TABLE registry (pk TEXT, label TEXT)");
            statements.executeUpdate("INSERT INTO registry VALUES ('p1', 'test')");
            List<String> backups = new ArrayList<>();
            DatabaseTableBackup.copy(connection, DatabaseDialect.POSTGRESQL,
                    List.of("registry", "registry"), backups, progress());
            assertEquals("同一张表只备份一次", 1, backups.size());
            assertTrue("表名含时间戳和编号", backups.get(0).matches("registry_[0-9]{14}_1"));
            try (var rows = statements.executeQuery("SELECT pk, label FROM " + backups.get(0))) {
                assertTrue("备份含数据", rows.next());
                assertEquals("备份主键字段", "p1", rows.getString(1));
                assertEquals("备份业务字段", "test", rows.getString(2));
            }
            List<String> next = new ArrayList<>();
            DatabaseTableBackup.copy(connection, DatabaseDialect.POSTGRESQL, List.of("registry"), next, progress());
            assertTrue("重名备份分配新编号", !backups.equals(next));
            try {
                DatabaseTableBackup.copy(connection, DatabaseDialect.POSTGRESQL, List.of("absent"), next, progress());
                throw new AssertionError("不存在的表须报错");
            } catch (SQLException error) {
                assertContains("展示失败的表名", error.getMessage(), "absent");
            }
        }
    }

    private static void verifyNc6Oid() {
        String id = BmfSwingNodePlan.key("node", "resource");
        assertTrue("OID 必须是 20 位：" + id, id.matches("[0-9A-Z]{20}"));
        assertTrue("OID 保留官方集团码并带插件签名：" + id, id.startsWith("0001TS05"));
        assertEquals("同一业务键生成稳定 OID", id, BmfSwingNodePlan.key("node", "resource"));
        assertTrue("不同业务键必须生成不同 OID",
                !id.equals(BmfSwingNodePlan.key("node", "other")));
    }

    private static void verifyOfficialOutputPaths() throws Exception {
        BmfSwingNodePlan plan = plan();
        String impl = "nc.demo.widget.service.impl.WidgetVOImpl";
        assertContains("UPM 必须写入接口实现类", plan.files.get("META-INF/DEMO01.upm"),
                "<implementation>" + impl + "</implementation>");
        assertContains("Service 配置必须写入同一实现类", plan.files.get("service/ace.service.DEMO01.service"),
                "value=\"" + impl + "\"");
        assertContains("实现类类名合法且与文件一致",
                plan.files.get("src/private/nc/demo/widget/service/impl/WidgetVOImpl.java"),
                "public class WidgetVOImpl");
        assertTrue("第 6 个自定义实现类不能缺失", plan.files.containsKey(
                "src/private/nc/demo/widget/service/ace/AceCustomImpl6.java"));
        assertTrue("不能生成空类名 Ace.java", !plan.files.containsKey(
                "src/private/nc/demo/widget/service/ace/Ace.java"));
        for (String path : plan.files.keySet()) {
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            assertTrue("生成路径不能使用字面量包名：" + path,
                    !path.startsWith("src/") || !fileName.matches(".*\\.[A-Za-z]\\w*\\.java"));
        }
    }

    private static void verifyExtraNodeTypes() throws Exception {
        String source = BMF.replace("</attributelist>", "<attribute id=\"pid\" name=\"pid\" fieldName=\"pid\"/>"
                + "<attribute id=\"name\" name=\"name\" fieldName=\"name\"/>"
                + "<attribute id=\"status\" name=\"fstatusflag\" fieldName=\"fstatusflag\" dataType=\"BS000010000100001004\"/>"
                + "</attributelist>"
                + "<busimaps><busimap attrid=\"status\" busiitfid=\"2fd714f0-b6b0-4aeb-906e-ead92767ce32\""
                + " busiitfattrid=\"0d045cc9-c178-489d-abbf-17c997e3b790\"/></busimaps>");
        var options = new BmfSwingPublishOptions(Map.of("interface", "IWidgetTree", "queryMethod", "find",
                "billType", "DEMO33"), Set.of("maintain", "design", "billRegistration", "workflow", "print"));
        for (BmfSwingNodePlan.Kind kind : List.of(BmfSwingNodePlan.Kind.ARCHIVE, BmfSwingNodePlan.Kind.TREE_CARD)) {
            var request = new BmfSwingNodePlan.Request(kind, "DEMO03", "档案", "demo", "9901",
                    "", "", "", "", "nc.demo.widget", options);
            var plan = BmfSwingNodePlan.prepare(BmfCanvasDocument.read(source), request, BmfDdlDialect.ORACLE);
            String config = plan.files.get("src/client/nc/demo/widget/client/ace/view/WidgetVO_config.xml");
            assertContains("官方设计配置", config, "id=\"templateContainer\"");
            if (kind == BmfSwingNodePlan.Kind.TREE_CARD) {
                assertContains("树卡生成维护数据模型", config, "ace.maintain.AceWidgetVODataManager");
            } else {
                assertNotContains("档案使用单据模型", config, "ace.maintain.AceWidgetVODataManager");
            }
            assertContains("自定义接口类名", plan.files.get("src/public/nc/demo/widget/service/IWidgetTree.java"),
                    "interface IWidgetTree");
            assertContains("生成可选注册", plan.files.get("script/DEMO03/register.sql"), "INSERT INTO bd_billtype");
            String delete = plan.files.get(BmfSwingNodePlan.scriptPath(request, "delete.sql"));
            assertContains("单据类型按业务编码反查", delete,
                    "DELETE FROM bd_billtype WHERE pk_billtypeid IN (SELECT pk_billtypeid");
            assertContains("单据类型排除交易类型", delete, "COALESCE(istransaction, 'N') = 'N'");
            assertContains("生成 UIF2 设计资源",
                    plan.files.get("uif2model/ace.uif2model.DEMO03.uif2model"), "uif2element");
            assertContains("官方固定生成 BPF", plan.files.get("METADATA/DEMO03.bpf"), "<operationlist>");
        }
    }

    private static String verifyDeleteTargets(BmfSwingNodePlan plan) {
        String script = plan.files.get(BmfSwingNodePlan.scriptPath(plan.request, "delete.sql"));
        List<String> statements = script.lines().filter(line -> line.startsWith("DELETE FROM "))
                .collect(java.util.stream.Collectors.toList());
        List<String> tables = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (int index = plan.rows.size() - 1; index >= 0; index--) {
            if (seen.add(plan.rows.get(index).table)) tables.add(plan.rows.get(index).table);
        }
        assertEquals("按表去重：每张注册表仅一条删除语句", tables.size(), statements.size());
        for (int index = 0; index < statements.size(); index++) {
            String table = tables.get(index);
            BmfSwingNodePlan.Row row = plan.rows.stream().filter(item -> item.table.equals(table))
                    .findFirst().orElseThrow();
            assertContains("按依赖逆序删除 " + table, statements.get(index), "DELETE FROM " + table + " WHERE ");
            assertContains("按业务编码反查真实主键 " + table, statements.get(index),
                    "IN (SELECT " + row.primaryKey + " FROM (SELECT " + row.primaryKey + " AS "
                            + row.primaryKey + " FROM " + table + " WHERE ");
        }
        for (BmfSwingNodePlan.Row row : plan.rows) {
            assertNotContains("删除脚本不得使用本地 OID：" + row.id, script, row.id);
        }
        assertContains("功能注册使用唯一功能编码", script, "funcode = ");
        assertContains("查询模板按功能节点下钻", script,
                "node_code = ");
        assertContains("多语资源按模块和资源编码定位", script, "resmodule = ");
        String register = plan.files.get(BmfSwingNodePlan.scriptPath(plan.request, "register.sql"));
        assertNotContains("注册脚本独立", register, "DELETE FROM ");
        return script;
    }

    private static void verifyConflicts() throws Exception {
        inTemporaryDirectory(root -> {
            Path existing = root.resolve("META-INF/DEMO01.upm");
            Files.createDirectories(existing.getParent());
            Files.writeString(existing, "用户文件");
            try {
                BmfSwingNodePublish.apply(plan(), root, null, progress());
                throw new AssertionError("应拒绝覆盖");
            } catch (java.io.IOException error) {
                assertContains("错误定位冲突文件", error.getMessage(), "DEMO01.upm");
            }
            assertEquals("保留原内容", "用户文件", Files.readString(existing));
        });
    }

    private static void verifyRollback() throws Exception {
        inTemporaryDirectory(root -> {
            FakeDatabase oracle = new FakeDatabase("Oracle", 3, false);
            try {
                BmfSwingNodePublish.apply(plan(), root, oracle.connection(), progress());
                throw new AssertionError("应传递注册错误");
            } catch (SQLException error) {
                assertEquals("保留 Oracle 码", 942, error.getErrorCode());
                assertContains("定位第 3 条", error.getMessage(), "第 3 条");
            }
            assertTrue("回滚事务", oracle.rolledBack.get());
            assertTrue("失败时没有提交", !oracle.committed.get());
            try (var children = Files.list(root)) {
                assertEquals("清理临时文件", 0L, children.count());
            }
        });
    }

    private static void verifyWorkflowStatusMapping() throws Exception {
        String bmf = BMF.replace("</attributelist></entity>",
                "<attribute id=\"status\" name=\"vbillstatus2\" displayName=\"单据状态\"/>"
                        + "</attributelist><busimaps><busimap attrid=\"status\" "
                        + "busiitfid=\"2fd714f0-b6b0-4aeb-906e-ead92767ce32\" "
                        + "busiitfattrid=\"0d045cc9-c178-489d-abbf-17c997e3b790\"/></busimaps></entity>");
        BmfCanvasDocument document = BmfCanvasDocument.read(bmf);
        Map<String, String> files = new java.util.LinkedHashMap<>();
        var request = new BmfSwingNodePlan.Request(BmfSwingNodePlan.Kind.SINGLE_BILL, "DEMO01", "部件",
                "demo", "9901", "", "", "", "", "nc.demo.widget",
                new BmfSwingPublishOptions(Map.of("billType", "DEMO01"),
                        Set.of("workflow", "billRegistration", "maintain")));
        BmfSwingWorkflow.generate(files, request, document, document.mainEntity(),
                "nc.demo.widget.service.IWidgetService", "nc.vo.demo.WidgetVO", false);
        String action = files.get("src/private/nc/bs/pub/action/N_DEMO01_APPROVE.java");
        assertTrue("生成流程审批动作", action != null);
        assertContains("状态字段取自审批状态的映射", action, "\"vbillstatus2\"");
    }

    private static void verifyCommit() throws Exception {
        inTemporaryDirectory(root -> {
            FakeDatabase oracle = new FakeDatabase("Oracle", 0, false);
            BmfSwingNodePlan plan = plan();
            BmfSwingNodePublish.apply(plan, root, oracle.connection(), progress());
            assertTrue("注册全部提交", oracle.committed.get() && oracle.inserts.get() == plan.rows.size());
            assertEquals("脚本和预览一致", plan.files.get("script/DEMO01/register.sql"),
                    Files.readString(root.resolve("script/DEMO01/register.sql")));
            assertEquals("删除脚本和预览一致", plan.files.get("script/DEMO01/delete.sql"),
                    Files.readString(root.resolve("script/DEMO01/delete.sql")));
        });
    }

    private static void verifyCancellation() throws Exception {
        inTemporaryDirectory(root -> {
            FakeDatabase oracle = new FakeDatabase("Oracle", 0, false);
            ProgressIndicator cancelAfterInsert = proxy(ProgressIndicator.class, (object, method, args) -> {
                if ("checkCanceled".equals(method.getName()) && oracle.inserts.get() > 0) {
                    throw new ProcessCanceledException();
                }
                return null;
            });
            try {
                BmfSwingNodePublish.apply(plan(), root, oracle.connection(), cancelAfterInsert);
                throw new AssertionError("应传播取消信号");
            } catch (ProcessCanceledException expected) {
                assertTrue("取消后回滚事务", oracle.rolledBack.get() && !oracle.committed.get());
                try (var children = Files.list(root)) {
                    assertEquals("取消后清理临时文件", 0L, children.count());
                }
            }
        });
    }

    private static void verifyUncertainCommit() throws Exception {
        inTemporaryDirectory(root -> {
            FakeDatabase oracle = new FakeDatabase("Oracle", 0, true);
            try {
                BmfSwingNodePublish.apply(plan(), root, oracle.connection(), progress());
                throw new AssertionError("提交故障应报告待核对");
            } catch (SQLException error) {
                assertContains("提交结果明确待核对", error.getMessage(), "提交结果待核对");
            }
            assertTrue("生成文件还在", Files.isRegularFile(root.resolve("script/DEMO01/register.sql")));
        });
    }

    private interface DirectoryCheck {
        void run(Path root) throws Exception;
    }

    private static void inTemporaryDirectory(DirectoryCheck check) throws Exception {
        Path root = Files.createTempDirectory("nc-swing-publish-test");
        try {
            check.run(root);
        } finally {
            try (var files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }

    private static final class FakeDatabase {
        private final AtomicInteger inserts = new AtomicInteger();
        private final AtomicBoolean committed = new AtomicBoolean();
        private final AtomicBoolean rolledBack = new AtomicBoolean();
        private final int failAt;
        private final boolean failCommit;
        private final String product;

        private FakeDatabase(String product, int failAt, boolean failCommit) {
            this.product = product;
            this.failAt = failAt;
            this.failCommit = failCommit;
        }

        private Connection connection() {
            return proxy(Connection.class, (object, method, args) -> {
                switch (method.getName()) {
                    case "getMetaData":
                        return proxy(DatabaseMetaData.class, (db, call, params) -> product);
                    case "prepareStatement":
                        return statement((String) args[0]);
                    case "commit":
                        if (failCommit) throw new SQLException("连接中断", "08006", 17002);
                        committed.set(true);
                        return null;
                    case "rollback":
                        rolledBack.set(true);
                        return null;
                    default:
                        return null;
                }
            });
        }

        private PreparedStatement statement(String sql) {
            assertNotContains("使用通用 SQL 查重", sql, "ROWNUM");
            return proxy(PreparedStatement.class, (object, method, args) -> {
                switch (method.getName()) {
                    case "executeQuery":
                        return proxy(ResultSet.class, (rows, call, params) ->
                                "next".equals(call.getName()) ? sql.contains("md_component") : null);
                    case "executeUpdate":
                        if (inserts.incrementAndGet() == failAt) throw new SQLException("missing object", "42000", 942);
                        return 1;
                    default:
                        return null;
                }
            });
        }
    }

    private static ProgressIndicator progress() {
        return proxy(ProgressIndicator.class, (object, method, args) -> null);
    }

    private static void verifyReplace() throws Exception {
        inTemporaryDirectory(root -> {
            BmfSwingNodePlan plan = plan(BmfDdlDialect.ORACLE);
            BmfSwingNodePublish.apply(plan, root, null, progress());
            Path known = root.resolve("script/DEMO01/register.sql");
            Files.writeString(known, "旧脚本");
            FakeDatabase failed = new FakeDatabase("Oracle", plan.rows.size() + 1, false);
            try {
                BmfSwingNodePublish.apply(plan, root, failed.connection(), false, true, new ArrayList<>(), progress());
                throw new AssertionError("重发注册失败应回滚");
            } catch (SQLException error) {
                assertTrue("删除也在同一事务中回滚", failed.rolledBack.get());
                assertEquals("旧文件可继续使用", "旧脚本", Files.readString(known));
            }
            FakeDatabase ok = new FakeDatabase("Oracle", 0, false);
            BmfSwingNodePublish.apply(plan, root, ok.connection(), false, true, new ArrayList<>(), progress());
            int deleteStatements = (int) plan.rows.stream().map(row -> row.table).distinct().count();
            assertEquals("重发按表清理旧注册，再逐条插入新注册",
                    deleteStatements + plan.rows.size(), ok.inserts.get());
            assertEquals("文件和当前计划一致", plan.files.get("script/DEMO01/register.sql"), Files.readString(known));
            assertTrue("新注册提交", ok.committed.get());
        });
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}

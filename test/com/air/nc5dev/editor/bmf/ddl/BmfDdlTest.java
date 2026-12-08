package com.air.nc5dev.editor.bmf.ddl;

import com.air.nc5dev.editor.bmf.BmfTestSupport;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.editor.bmf.generation.BmfCanvasCodeGeneration;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 建表脚本与增量升级的回归用例：方言类型、dr/ts 标准列、索引、ADD/MODIFY 生成。 <br>
 * 直接 main 运行，不依赖 JUnit：<br>
 * {@code java -cp out/production/idea_plugin_ncdevplugin com.air.nc5dev.editor.bmf.ddl.BmfDdlTest}
 */
public final class BmfDdlTest {
    /** 一个最小可用的 BmfTestSupport.BMF：主键 + 普通字段 + 指向本实体的引用字段。 */
    public static void main(String[] args) throws Exception {
        BmfTestSupport.run("Oracle 建表脚本包含标准列、主键、注释与索引", BmfDdlTest::oracleScript);
        BmfTestSupport.run("人大金仓方言替换类型写法", BmfDdlTest::kingbaseScript);
        BmfTestSupport.run("MySQL 列注释内联、表注释走建表选项", BmfDdlTest::mysqlScript);
        BmfTestSupport.run("SQL Server 注释走扩展属性", BmfDdlTest::sqlServerScript);
        BmfTestSupport.run("PostgreSQL 方言替换类型写法", BmfDdlTest::postgreScript);
        BmfTestSupport.run("从 JDBC 链接推断方言", BmfDdlTest::detectDialect);
        BmfTestSupport.run("从驱动产品名推断方言", BmfDdlTest::detectProduct);
        BmfTestSupport.run("增量升级只生成 ADD / MODIFY", BmfDdlTest::incremental);
        BmfTestSupport.run("默认精度差异不生成 MODIFY", BmfDdlTest::typeTolerance);
        BmfTestSupport.run("模型声明 dr 时按标准列覆盖并给出说明", BmfDdlTest::standardColumnOverride);
        System.out.println("全部通过");
    }

    private static void oracleScript() throws Exception {
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(BmfTestSupport.BMF), BmfDdlDialect.ORACLE);
        String script = plan.script();
        BmfTestSupport.assertContains("建表语句", script, "CREATE TABLE t_test (");
        BmfTestSupport.assertContains("主键", script, "PRIMARY KEY (pk_test)");
        BmfTestSupport.assertContains("dr 标准列", script, "dr NUMBER(1) DEFAULT 0");
        BmfTestSupport.assertContains("ts 标准列", script, "ts VARCHAR2(19)");
        BmfTestSupport.assertContains("列注释", script, "COMMENT ON COLUMN t_test.fname IS '名称'");
        BmfTestSupport.assertContains("表注释", script, "COMMENT ON TABLE t_test IS '测试实体'");
        BmfTestSupport.assertContains("引用列索引", script, "CREATE INDEX IDX_T_TEST_REF_ID ON t_test (ref_id)");
        BmfTestSupport.assertNotContains("主键不重复建索引", script, "IDX_T_TEST_PK_TEST");
    }

    private static void kingbaseScript() throws Exception {
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(BmfTestSupport.BMF), BmfDdlDialect.KINGBASE);
        String script = plan.script();
        BmfTestSupport.assertContains("ts 方言化", script, "ts VARCHAR(19)");
        BmfTestSupport.assertContains("dr 方言化", script, "dr NUMERIC(1) DEFAULT 0");
        BmfTestSupport.assertNotContains("不应残留 VARCHAR2", script, "VARCHAR2");
        BmfTestSupport.assertContains("标题标注方言", script, "目标方言：人大金仓");
    }

    private static void mysqlScript() throws Exception {
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(BmfTestSupport.BMF), BmfDdlDialect.MYSQL);
        String script = plan.script();
        BmfTestSupport.assertContains("类型方言化", script, "ts VARCHAR(19)");
        BmfTestSupport.assertContains("数值方言化", script, "dr DECIMAL(1) DEFAULT 0");
        BmfTestSupport.assertContains("列注释内联", script, "fname VARCHAR(50) COMMENT '名称'");
        BmfTestSupport.assertContains("表注释走建表选项", script, "\n)\nCOMMENT = '测试实体'");
        BmfTestSupport.assertNotContains("不生成 COMMENT ON", script, "COMMENT ON ");
        BmfTestSupport.assertNotContains("不应残留 VARCHAR2", script, "VARCHAR2");
    }

    private static void sqlServerScript() throws Exception {
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(BmfTestSupport.BMF), BmfDdlDialect.SQLSERVER);
        String script = plan.script();
        BmfTestSupport.assertContains("字符串方言化", script, "ts NVARCHAR(19)");
        BmfTestSupport.assertContains("数值方言化", script, "dr DECIMAL(1) DEFAULT 0");
        BmfTestSupport.assertContains("列注释走扩展属性", script,
                "@value=N'名称', @level0type=N'SCHEMA', @level0name=N'dbo', @level1type=N'TABLE', @level1name=N't_test', "
                        + "@level2type=N'COLUMN', @level2name=N'fname'");
        BmfTestSupport.assertNotContains("不生成 COMMENT ON", script, "COMMENT ON ");
    }

    private static void postgreScript() throws Exception {
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(BmfTestSupport.BMF), BmfDdlDialect.POSTGRESQL);
        String script = plan.script();
        BmfTestSupport.assertContains("类型方言化", script, "ts VARCHAR(19)");
        BmfTestSupport.assertContains("数值方言化", script, "dr NUMERIC(1) DEFAULT 0");
        BmfTestSupport.assertContains("保留 COMMENT ON", script, "COMMENT ON COLUMN t_test.fname IS '名称'");
        BmfTestSupport.assertNotContains("不应残留 VARCHAR2", script, "VARCHAR2");
    }

    private static void detectDialect() {
        BmfTestSupport.assertEquals("Oracle", BmfDdlDialect.ORACLE,
                BmfDdlDialect.detect("jdbc:oracle:thin:@127.0.0.1:1521:orcl"));
        BmfTestSupport.assertEquals("MySQL", BmfDdlDialect.MYSQL,
                BmfDdlDialect.detect("jdbc:mysql://127.0.0.1:3306/db"));
        BmfTestSupport.assertEquals("SQL Server", BmfDdlDialect.SQLSERVER,
                BmfDdlDialect.detect("jdbc:sqlserver://127.0.0.1:1433;databaseName=db"));
        BmfTestSupport.assertEquals("达梦", BmfDdlDialect.DM, BmfDdlDialect.detect("jdbc:dm://127.0.0.1:5236"));
        BmfTestSupport.assertEquals("人大金仓", BmfDdlDialect.KINGBASE,
                BmfDdlDialect.detect("jdbc:kingbase8://127.0.0.1:54321/db"));
        BmfTestSupport.assertEquals("PostgreSQL", BmfDdlDialect.POSTGRESQL,
                BmfDdlDialect.detect("jdbc:postgresql://127.0.0.1:5432/db"));
        BmfTestSupport.assertEquals("无法识别时返回 null", null, BmfDdlDialect.detect("jdbc:unknown://x"));
    }

    private static void detectProduct() {
        BmfTestSupport.assertEquals("Oracle 驱动", BmfDdlDialect.ORACLE,
                BmfDdlDialect.detectProduct("Oracle"));
        BmfTestSupport.assertEquals("MySQL 驱动", BmfDdlDialect.MYSQL,
                BmfDdlDialect.detectProduct("MySQL"));
        BmfTestSupport.assertEquals("MariaDB 驱动", BmfDdlDialect.MYSQL,
                BmfDdlDialect.detectProduct("MariaDB"));
        BmfTestSupport.assertEquals("SQL Server 驱动", BmfDdlDialect.SQLSERVER,
                BmfDdlDialect.detectProduct("Microsoft SQL Server"));
        BmfTestSupport.assertEquals("达梦驱动", BmfDdlDialect.DM,
                BmfDdlDialect.detectProduct("DM DBMS"));
        BmfTestSupport.assertEquals("金仓驱动", BmfDdlDialect.KINGBASE,
                BmfDdlDialect.detectProduct("KingbaseES"));
        BmfTestSupport.assertEquals("PostgreSQL 驱动", BmfDdlDialect.POSTGRESQL,
                BmfDdlDialect.detectProduct("PostgreSQL"));
        BmfTestSupport.assertEquals("未知产品返回 null", null, BmfDdlDialect.detectProduct("Something"));
    }

    private static void incremental() throws Exception {
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(BmfTestSupport.BMF), BmfDdlDialect.ORACLE);
        BmfDdlPlan.Table table = plan.table("t_test");
        Map<String, BmfDdlDiff.DbColumn> existing = new LinkedHashMap<>();
        existing.put("PK_TEST", new BmfDdlDiff.DbColumn("CHAR(20)", true));
        // 数据库里是 NOT NULL，模型是可空：应生成取消 NOT NULL 的 MODIFY。
        existing.put("FNAME", new BmfDdlDiff.DbColumn("VARCHAR2(50)", true));
        existing.put("LEGACY_COL", new BmfDdlDiff.DbColumn("VARCHAR2(10)", true));
        BmfDdlDiff.Result result = BmfDdlDiff.alter(table, BmfDdlDialect.ORACLE, existing);
        String script = String.join(";\n", result.statements);
        BmfTestSupport.assertContains("新增引用列", script, "ALTER TABLE t_test ADD (ref_id CHAR(20))");
        BmfTestSupport.assertContains("新增 dr", script, "ALTER TABLE t_test ADD (dr NUMBER(1) DEFAULT 0)");
        BmfTestSupport.assertContains("取消 NOT NULL 必须显式写 NULL", script,
                "ALTER TABLE t_test MODIFY (fname VARCHAR2(50) NULL)");
        BmfTestSupport.assertNotContains("主键无差异不生成 MODIFY", script, "MODIFY (pk_test");
        BmfTestSupport.assertTrue("库中多出列只报告不删除", result.extra.contains("LEGACY_COL"));
        BmfTestSupport.assertTrue("不应包含 DROP", !script.toUpperCase().contains("DROP"));
    }

    private static void typeTolerance() {
        BmfDdlPlan plan = new BmfDdlPlan(BmfDdlDialect.ORACLE);
        BmfDdlPlan.Table table = plan.addTable("t_test", "");
        table.addColumn(new BmfDdlPlan.Column("c1", "NUMBER", false, ""), "");
        table.addColumn(new BmfDdlPlan.Column("c2", "VARCHAR2(20)", false, ""), "");
        Map<String, BmfDdlDiff.DbColumn> existing = new LinkedHashMap<>();
        // 数据库给了默认精度，模型没写精度：视为同一列，不能反复生成 MODIFY。
        existing.put("C1", new BmfDdlDiff.DbColumn("NUMBER(22,0)", false));
        existing.put("C2", new BmfDdlDiff.DbColumn("VARCHAR2(20)", false));
        BmfDdlDiff.Result result = BmfDdlDiff.alter(table, BmfDdlDialect.ORACLE, existing);
        BmfTestSupport.assertTrue("默认精度差异不产生 MODIFY", result.statements.isEmpty());
    }

    private static void standardColumnOverride() throws Exception {
        String xml = BmfTestSupport.BMF.replace("<attribute id=\"f2\" name=\"fname\"",
                "<attribute id=\"f9\" name=\"dr\" displayName=\"删除标志\" fieldName=\"dr\" "
                        + "dataType=\"BS000010000100001004\" fieldType=\"varchar\" length=\"10\"/><attribute id=\"f2\" "
                        + "name=\"fname\"");
        BmfDdlPlan plan = BmfCanvasCodeGeneration.ddlPlan(BmfCanvasDocument.read(xml), BmfDdlDialect.ORACLE);
        String script = plan.script();
        BmfTestSupport.assertContains("覆盖说明", script, "t_test.dr 已按 NC 标准列输出");
        // 模型里的 dr 是 VARCHAR(10)，必须被标准列顶掉，不能同时出现两列。
        BmfTestSupport.assertNotContains("不输出模型 dr 定义", script, "dr VARCHAR2(10)");
        BmfTestSupport.assertEquals("标准列说明条数", 1, plan.notes().size());
    }
}

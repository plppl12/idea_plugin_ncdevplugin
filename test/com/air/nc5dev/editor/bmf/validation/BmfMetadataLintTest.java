package com.air.nc5dev.editor.bmf.validation;

import com.air.nc5dev.editor.bmf.BmfTestSupport;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;

import org.dom4j.Element;

import java.util.List;

/**
 * 元数据体检的回归用例：建表/Java 生成问题能报出来，可修复项能真的修掉。 <br>
 * 直接 main 运行，不依赖 JUnit。
 */
public final class BmfMetadataLintTest {
    private static final String BROKEN = "<component id=\"c1\" name=\"test\" version=\"1\"><celllist>"
            + "<entity id=\"e1\" name=\"test\" displayName=\"测试实体\" tableName=\"t_test\" "
            + "fullClassName=\"a.b.TestVO\" isCreateSQL=\"true\" keyAttributeId=\"f1\"><attributelist>"
            + "<attribute id=\"f1\" name=\"pk_test\" displayName=\"主键\" fieldName=\"pk_test\" "
            + "dataType=\"BS000010000100001051\" fieldType=\"char\" length=\"20\" isKey=\"true\"/>"
            + "<attribute id=\"f2\" name=\"fname\" displayName=\"名称\" fieldName=\"fname\" "
            + "dataType=\"BS000010000100001001\" fieldType=\"varchar\" length=\"50\"/>"
            + "<attribute id=\"f3\" name=\"fname2\" displayName=\"重名列\" fieldName=\"fname\" "
            + "dataType=\"BS000010000100001001\" fieldType=\"varchar\" length=\"50\"/>"
            + "<attribute id=\"f4\" name=\"dateField\" displayName=\"保留字列\" fieldName=\"date\" "
            + "dataType=\"BS000010000100001001\" fieldType=\"varchar\" length=\"20\"/>"
            + "<attribute id=\"f5\" name=\"weird\" displayName=\"怪类型\" fieldName=\"weird_col\" "
            + "dataType=\"BS000010000100001001\" fieldType=\"weird\" length=\"20\"/>"
            + "<attribute id=\"f6\" name=\"tableName\" displayName=\"冲突字段\" fieldName=\"table_name\" "
            + "dataType=\"BS000010000100001001\" fieldType=\"varchar\" length=\"20\"/>"
            + "<attribute id=\"f7\" name=\"dr\" displayName=\"删除标志\" fieldName=\"dr\" "
            + "dataType=\"BS000010000100001004\" fieldType=\"varchar\" length=\"10\"/>"
            + "</attributelist></entity>"
            + "<entity id=\"e2\" name=\"test2\" displayName=\"重复表\" tableName=\"t_test\" "
            + "fullClassName=\"a.b.Test2VO\" isCreateSQL=\"true\"><attributelist>"
            + "<attribute id=\"g1\" name=\"pk\" displayName=\"主键\" fieldName=\"pk\" "
            + "dataType=\"BS000010000100001051\" fieldType=\"char\" length=\"20\"/></attributelist></entity>"
            + "<entity id=\"e3\" name=\"test3\" displayName=\"无表名\" tableName=\"\" "
            + "fullClassName=\"a.b.Test3VO\" isCreateSQL=\"true\"/>"
            + "</celllist></component>";

    public static void main(String[] args) throws Exception {
        BmfTestSupport.run("干净的模型没有体检问题", BmfMetadataLintTest::clean);
        BmfTestSupport.run("建表相关问题全部报出", BmfMetadataLintTest::broken);
        BmfTestSupport.run("未设置主键可一键修复", BmfMetadataLintTest::fixMissingKey);
        System.out.println("全部通过");
    }

    private static void clean() throws Exception {
        List<BmfMetadataLint.Issue> issues = BmfMetadataLint.check(BmfCanvasDocument.read(BmfTestSupport.BMF));
        BmfTestSupport.assertTrue("干净模型应无问题，实际：" + messages(issues), issues.isEmpty());
    }

    private static void broken() throws Exception {
        List<BmfMetadataLint.Issue> issues = BmfMetadataLint.check(BmfCanvasDocument.read(BROKEN));
        String text = messages(issues);
        BmfTestSupport.assertContains("表名重复", text, "表名 t_test 与实体 测试实体 重复");
        BmfTestSupport.assertContains("未设置表名", text, "未设置表名");
        BmfTestSupport.assertContains("列名重复", text, "物理列名 fname 在同一张表里重复");
        BmfTestSupport.assertContains("Oracle 保留字", text, "列名 date 是 Oracle 保留字");
        BmfTestSupport.assertContains("字段类型无法映射", text, "无法映射字段类型");
        BmfTestSupport.assertContains("标准列占用", text, "字段占用了 NC 标准列 dr");
        BmfTestSupport.assertContains("SuperVO 方法冲突", text, "与 SuperVO 已有方法冲突");
        BmfTestSupport.assertContains("未设置主键", text, "未设置主键");
        BmfTestSupport.assertTrue("应同时有错误和建议",
                issues.stream().anyMatch(issue -> issue.severity == BmfMetadataLint.Severity.ERROR)
                        && issues.stream().anyMatch(issue -> issue.severity == BmfMetadataLint.Severity.WARN));
    }

    private static void fixMissingKey() throws Exception {
        BmfCanvasDocument model = BmfCanvasDocument.read(BROKEN);
        Element entity = model.nodes().stream().filter(node -> "e2".equals(attr(node, "id"))).findFirst()
                .orElseThrow(AssertionError::new);
        BmfTestSupport.assertTrue("修复前没有主键", attr(entity, "keyAttributeId").isEmpty());
        BmfMetadataLint.check(model).stream()
                .filter(issue -> issue.fixable() && issue.node == entity)
                .findFirst().orElseThrow(() -> new AssertionError("未找到可修复的主键问题")).fix.run();
        BmfTestSupport.assertEquals("主键已指向唯一字段", "g1", attr(entity, "keyAttributeId"));
        BmfTestSupport.assertTrue("主键字段已标记 isKey",
                model.items(entity).stream().anyMatch(field -> "true".equals(attr(field, "isKey"))));
    }

    private static String messages(List<BmfMetadataLint.Issue> issues) {
        StringBuilder text = new StringBuilder();
        for (BmfMetadataLint.Issue issue : issues) text.append(issue.message).append('\n');
        return text.toString();
    }

    private static String attr(Element element, String name) {
        return BmfCanvasDocument.attr(element, name);
    }
}

package com.air.nc5dev.editor.bmf;

/**
 * 极简断言工具：不引入 JUnit 依赖，直接用 main 运行。 <br>
 * Minimal assertions so the checks run as plain main() methods without a JUnit dependency.
 */
public final class BmfTestSupport {
    public static final String BMF = "<component id=\"c1\" name=\"test\" displayName=\"测试组件\" version=\"1\" "
            + "mainEntity=\"e1\"><celllist><entity id=\"e1\" name=\"test\" displayName=\"测试实体\" tableName=\"t_test\" "
            + "fullClassName=\"a.b.TestVO\" isCreateSQL=\"true\" keyAttributeId=\"f1\"><attributelist>"
            + "<attribute id=\"f1\" name=\"pk_test\" displayName=\"主键\" fieldName=\"pk_test\" "
            + "dataType=\"BS000010000100001051\" fieldType=\"char\" length=\"20\" isKey=\"true\"/>"
            + "<attribute id=\"f2\" name=\"fname\" displayName=\"名称\" fieldName=\"fname\" "
            + "dataType=\"BS000010000100001001\" fieldType=\"varchar\" length=\"50\" isNullable=\"true\"/>"
            + "<attribute id=\"f3\" name=\"ref\" displayName=\"引用\" fieldName=\"ref_id\" dataType=\"e1\" "
            + "dataTypeStyle=\"REF\" fieldType=\"char\" length=\"20\" isNullable=\"true\"/>"
            + "</attributelist></entity></celllist></component>";

    private BmfTestSupport() {
    }

    public static void assertTrue(String message, boolean condition) {
        if (!condition) throw new AssertionError(message);
    }

    public static void assertContains(String message, String text, String expected) {
        if (text == null || !text.contains(expected)) {
            throw new AssertionError(message + "：期望包含 [" + expected + "]，实际：\n" + text);
        }
    }

    public static void assertNotContains(String message, String text, String unexpected) {
        if (text != null && text.contains(unexpected)) {
            throw new AssertionError(message + "：不应包含 [" + unexpected + "]，实际：\n" + text);
        }
    }

    public static void assertEquals(String message, Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + "：期望 " + expected + "，实际 " + actual);
        }
    }

    /** 允许用例抛受检异常（读取 XML、JDBC 等）。 */
    public interface Check {
        void run() throws Exception;
    }

    /** 汇总多个用例的结果，任一失败即以非 0 退出码结束。 */
    public static void run(String name, Check test) {
        try {
            test.run();
            System.out.println("PASS  " + name);
        } catch (AssertionError error) {
            System.out.println("FAIL  " + name + " → " + error.getMessage());
            throw error;
        } catch (Exception error) {
            System.out.println("ERROR " + name + " → " + error);
            throw new AssertionError(name + " 抛出异常：" + error, error);
        }
    }
}

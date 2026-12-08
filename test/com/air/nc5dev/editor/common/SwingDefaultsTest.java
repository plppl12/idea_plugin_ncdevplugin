package com.air.nc5dev.editor.common;

import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static com.air.nc5dev.editor.bmf.BmfTestSupport.assertEquals;
import static com.air.nc5dev.editor.bmf.BmfTestSupport.assertTrue;
import static com.air.nc5dev.editor.bmf.BmfTestSupport.run;

/** 纯 main 回归：复现主题缺 ScrollBarUI 时 JComboBox 弹层的构造崩溃。 */
final class SwingDefaultsTest {
    public static void main(String[] args) throws Exception {
        run("主题缺 ScrollBarUI 时仍能构造 JScrollPane 弹层组件", () -> SwingUtilities.invokeAndWait(
                SwingDefaultsTest::scrollBarFallback));
        run("不覆盖现有主题提供的 UI 委托", () -> SwingUtilities.invokeAndWait(
                SwingDefaultsTest::existingThemePreserved));
    }

    private static void scrollBarFallback() {
        String key = "ScrollBarUI";
        UIDefaults theme = UIManager.getLookAndFeelDefaults();
        Object original = theme.get(key);
        theme.remove(key);
        try {
            assertTrue("模拟主题缺少滚动条 UI", UIManager.get(key) == null);
            ByteArrayOutputStream errors = new ByteArrayOutputStream();
            PrintStream previous = System.err;
            try (PrintStream capture = new PrintStream(errors)) {
                System.setErr(capture);
                SwingDefaults.install();
                new JScrollPane(new JTable(1, 1));
                assertEquals("Swing 未报告缺少 ComponentUI", 0, errors.size());
            } finally {
                System.setErr(previous);
            }
        } finally {
            if (original != null) {
                theme.put(key, original);
            }
            UIManager.put(key, null);
        }
    }

    private static void existingThemePreserved() {
        String key = "ProgressBarUI";
        UIDefaults theme = UIManager.getLookAndFeelDefaults();
        Object original = theme.get(key);
        assertTrue("测试主题提供原生 ProgressBarUI", original != null);
        SwingDefaults.install();
        assertEquals("现有主题委托不被覆盖", original, theme.get(key));
    }
}

package com.air.nc5dev.editor.bmf.canvas;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;

import javax.swing.DefaultListModel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicListUI;
import javax.swing.plaf.basic.BasicProgressBarUI;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.air.nc5dev.editor.bmf.BmfTestSupport.assertEquals;
import static com.air.nc5dev.editor.bmf.BmfTestSupport.assertTrue;
import static com.air.nc5dev.editor.bmf.BmfTestSupport.run;

final class BmfEditorStartupTest {
    public static void main(String[] args) throws Exception {
        run("未初始化或正在关闭的工程禁止提交 BMF PSI", BmfEditorStartupTest::projectLifecycle);
        run("缺少进度条 UI 时可回退且保留现有主题配置", () -> SwingUtilities.invokeAndWait(
                BmfEditorStartupTest::progressBarFallback));
        run("ListUI 在异步加载期间缺失时仍能直接构造 BMF 目录", () -> SwingUtilities.invokeAndWait(
                BmfEditorStartupTest::outlineFallback));
    }

    private static void projectLifecycle() {
        AtomicBoolean initialized = new AtomicBoolean();
        AtomicBoolean disposed = new AtomicBoolean();
        Map<Key<?>, Object> data = new HashMap<>();
        Project project = (Project) Proxy.newProxyInstance(Project.class.getClassLoader(), new Class<?>[]{Project.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isInitialized":
                            return initialized.get();
                        case "isDisposed":
                            return disposed.get();
                        case "isDefault":
                            return false;
                        case "getUserData":
                            return data.get(args[0]);
                        case "putUserData":
                            data.put((Key<?>) args[0], args[1]);
                            return null;
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        assertTrue("项目恢复页签时服务未就绪", !BmfFileEditorProvider.canUseProjectServices(project));
        initialized.set(true);
        assertTrue("项目初始化后可以使用 PSI", BmfFileEditorProvider.canUseProjectServices(project));
        new BmfFileEditorProvider.UnsavedCloseGuard().projectClosing(project);
        assertTrue("关闭事件立即停止更新", !BmfFileEditorProvider.canUseProjectServices(project));
        data.clear();
        disposed.set(true);
        assertTrue("已释放的项目拒绝异步回调", !BmfFileEditorProvider.canUseProjectServices(project));
    }

    private static void progressBarFallback() {
        String key = "ProgressBarUI";
        UIDefaults theme = UIManager.getLookAndFeelDefaults();
        Object original = theme.get(key);
        BmfCanvasPanel.ensureSwingUiKeys();
        assertEquals("现有主题保持原来的进度条 UI", original, theme.get(key));
        theme.remove(key);
        try {
            assertTrue("模拟主题缺少进度条 UI", UIManager.get(key) == null);
            BmfCanvasPanel.ensureSwingUiKeys();
            assertTrue("缺键后仍能创建进度条", new JProgressBar().getUI() instanceof BasicProgressBarUI);
        } finally {
            UIManager.put(key, null);
            if (original != null) {
                theme.put(key, original);
            }
        }
    }

    private static void outlineFallback() {
        String key = "ListUI";
        UIDefaults theme = UIManager.getLookAndFeelDefaults();
        Object original = theme.get(key);
        assertTrue("测试主题提供原生 ListUI", original != null);
        Class<?> nativeUi = new javax.swing.JList<>().getUI().getClass();
        BmfCanvasPanel.ensureSwingUiKeys();

        DefaultListModel<String> model = new DefaultListModel<>();
        model.addElement("采购订单");
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        PrintStream previous = System.err;
        theme.remove(key);
        try (PrintStream capture = new PrintStream(errors)) {
            System.setErr(capture);
            assertTrue("模拟加载回调前主题暂时缺少 ListUI", UIManager.get(key) == null);
            var outline = BmfCanvasPanel.createOutlineList(model);
            assertEquals("直接安装 Swing 基础 ListUI", BasicListUI.class, outline.getUI().getClass());
            assertEquals("保留目录模型", model, outline.getModel());
            assertEquals("Swing 未报告缺少 ComponentUI", 0, errors.size());
            theme.put(key, original);
            outline.updateUI();
            assertEquals("主题恢复时重新使用原生 ListUI", nativeUi, outline.getUI().getClass());
        } finally {
            System.setErr(previous);
            theme.put(key, original);
        }
    }
}

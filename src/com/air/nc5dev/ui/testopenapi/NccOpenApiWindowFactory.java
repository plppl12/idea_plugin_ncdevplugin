package com.air.nc5dev.ui.testopenapi;

import com.air.nc5dev.ui.ToolWindowFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;

/**
 * 把「NCC OpenAPI 测试」挂到右侧工具窗口里，和弹框入口共用同一套界面逻辑。
 * <br>
 * 复用的是 {@link NccOpenApiDialog#getMainPanel()}：每个入口各自 new 一个实例，
 * 所以工具窗口和弹框的输入、配置互不干扰。
 */
public class NccOpenApiWindowFactory extends ToolWindowFactory {
    public static final String TAB_NAME = "NCC OpenAPI 测试";

    @Override
    public void createToolWindowContent(Project project, ToolWindow toolWindow) {
        NccOpenApiDialog view = new NccOpenApiDialog(project);
        ContentFactory contentFactory = ContentFactory.SERVICE.getInstance();
        Content content = contentFactory.createContent(view.getMainPanel(), TAB_NAME, false);
        // 关闭页签时释放对话框持有的 rootPane 等资源。
        content.setDisposer(view::dispose);
        toolWindow.getContentManager().addContent(content);
    }
}

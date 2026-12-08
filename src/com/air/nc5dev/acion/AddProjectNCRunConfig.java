package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;

/**
 * 生成默认的2个NC运行配置，一个服务端，一个客户端(如果已经有了会跳过)，生成默认文件夹和xml
 */
public class AddProjectNCRunConfig extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) {
        if (!ProjectNCConfigUtil.hasSetNCHOME()) {
            ProjectUtil.warnNotification("未配置NC HOME 无法执行此操作！ ", e.getProject());
            return;
        }

        // 建目录、写配置文件、部署到 NC HOME 都在后台线程跑，界面显示进度条不卡死
        IdeaProjectGenerateUtil.generateRunMenuWithProgress(e.getProject());
    }
}

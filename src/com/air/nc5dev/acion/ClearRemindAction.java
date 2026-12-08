package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.RemindUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;

public class ClearRemindAction extends AbstractIdeaAction {

    @Override
    protected void doHandler(AnActionEvent e) {
        String desc = RemindUtil.describe();
        boolean running = RemindUtil.isRunning();

        // 取消调度 + 收掉已经弹出的提醒气泡
        RemindUtil.clear();

        if (running || desc != null) {
            LogUtil.infoAndHide("已清空久坐提醒" + (desc == null ? "" : "（原来是：" + desc + "）"));
        } else {
            LogUtil.infoAndHide("当前没有设置久坐提醒。");
        }
    }
}

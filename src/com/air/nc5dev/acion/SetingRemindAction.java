package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.ui.SetingRemindDialog;
import com.intellij.openapi.actionSystem.AnActionEvent;

public class SetingRemindAction extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) {
        SetingRemindDialog dialog = new SetingRemindDialog(e);
        // DialogWrapper 点「设置提醒」时会自己回调 onOK()，这里不能再手动调一次，
        // 否则提醒会被设置两遍（旧代码就是重复调用，等于每次都在重置计时）。
        dialog.showAndGet();
    }
}

package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;

/** IDE 启动（项目打开）时先补一次 Swing UI 委托，避免插件对话框首次构造就崩。 */
public final class SwingDefaultsInstaller implements StartupActivity.DumbAware {
    @Override
    public void runActivity(Project project) {
        SwingDefaults.install();
    }
}

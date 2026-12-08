package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;

/**
 * 重新配置整个项目 NC 结构：生成所有模块的目录、配置文件、部署到 NC HOME，并配置依赖和源码文件夹。 <br>
 * 全流程带进度条、后台执行，不会卡界面。
 */
public class ReConfigProjectAction extends AbstractIdeaAction {

    @Override
    protected void doHandler(AnActionEvent e) {
        Project project = e.getProject();
        ProjectUtil.setProject(project);
        ProjectNCConfigUtil.initConfigFile(project);
        if (StringUtil.isBlank(ProjectNCConfigUtil.getNCHomePath())) {
            ProjectUtil.warnNotification("未配置 NC HOME，无法重新配置项目结构！", project);
            return;
        }

        int re = Messages.showYesNoDialog("是否自动生成整个项目的结构和NC默认文件夹?"
                , "询问", Messages.getQuestionIcon());
        if (re != Messages.OK) {
            return;
        }

        IdeaProjectGenerateUtil.reConfigModuleStructures(project, null);
    }
}

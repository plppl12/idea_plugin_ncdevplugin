package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.ApplicationLibraryUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.LangDataKeys;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;

/**
 * 重新配置模块结构：在模块上右键只配置该模块，在其它地方点击配置整个项目所有模块。 <br>
 * 全部模块处理都带进度条、后台执行，不会卡界面。
 */
public class ReConfigModuleAction extends AbstractIdeaAction {

    @Override
    protected void doHandler(AnActionEvent e) {
        Project project = e.getProject();
        ProjectUtil.setProject(project);
        ProjectNCConfigUtil.initConfigFile(project);
        if (StringUtil.isBlank(ProjectNCConfigUtil.getNCHomePath())) {
            ProjectUtil.warnNotification("未配置 NC HOME，无法重新配置模块结构！", project);
            return;
        }

        Module module = LangDataKeys.MODULE.getData(e.getDataContext());

        String target = module == null ? "整个项目的所有模块"
                : "只针对：" + module.getName() + " 模块";
        String detail = module == null ? "（在某个模块上右键点击，可以只配置那一个模块）"
                : module.getModuleFilePath();

        int re = Messages.showYesNoDialog(String.format("是否确定重新配置 %s 的依赖结构和源码文件夹?\n%s", target, detail)
                , "询问", Messages.getQuestionIcon());
        if (re != Messages.OK) {
            return;
        }

        // 进度框标题里也会带上「只针对：xxx」，跑完 console 里再提示一次
        IdeaProjectGenerateUtil.reConfigModuleStructures(project, module);
    }

    /**
     * 配置单个模块（不带进度、由调用方控制线程） <br>
     * 保留给确实需要在 EDT 里同步配置单个模块的老流程用。
     *
     * @param module 模块
     */
    public static void setModuel(Module module) {
        IdeaProjectGenerateUtil.generateSrcDir4Modules(module);
        ApplicationLibraryUtil.addLibs2Module(module);
        //设置模块 源文件结构 ModulesStructureConfigurable
        IdeaProjectGenerateUtil.setModuleStructureConfigurable(module);
    }
}

package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;

import java.io.File;

/**
 * 打开 NC 数据源配置文件：NCHOME/ierp/bin/prop.xml <br>
 * 用 IDEA 自己的 XML 编辑器打开（语法高亮、结构视图、校验都能用），不再弹资源管理器。 <br>
 * 路径支持「项目配置里自定义的 prop.xml 相对路径」，没配置时用默认的 ierp/bin/prop.xml。
 */
public class OpenNCDataConfigFileAction extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) {
        Project project = null == e.getProject() ? ProjectUtil.getDefaultProject() : e.getProject();

        String ncHome = ProjectNCConfigUtil.getNCHomePath(project);
        if (StringUtil.isEmpty(ncHome)) {
            LogUtil.error("未配置NC HOME");
            return;
        }

        String propPath = ProjectNCConfigUtil.getConfigValue(project
                , ProjectNCConfigUtil.KEY_PROJECT_NC_CONFIG_PROP_PATH
                , NCPropXmlUtil.DEFUAL_NC_PROP_PATH);
        if (StringUtil.isEmpty(propPath)) {
            propPath = NCPropXmlUtil.DEFUAL_NC_PROP_PATH;
        }

        File config = new File(new File(ncHome), propPath);

        if (!config.isFile()) {
            LogUtil.error("没找到 NC 数据源配置文件：" + config.getPath() + " ，请检查 NC HOME 配置是否正确");
            return;
        }

        // .xml 文件会由 IDEA 自动用 XML 编辑器打开
        if (!ProjectUtil.openInEditor(project, config)) {
            LogUtil.error("无法用 IDEA 编辑器打开：" + config.getPath() + " ，已尝试用系统默认程序打开");
        }
    }
}

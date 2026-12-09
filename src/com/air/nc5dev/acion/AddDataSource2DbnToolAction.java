package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.service.ui.IMeassgeConsole;
import com.air.nc5dev.util.ExceptionUtil;
import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.util.jdbc.DatasourceConfigUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.ui.Messages;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * 一键添加 数据库连接到 database插件里
 */
public class AddDataSource2DbnToolAction extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) throws IOException {
        if (e.getProject() == null) {
            return;
        }
        File ncHome = ProjectNCConfigUtil.getNCHome();
        if (!ncHome.isDirectory()) {
            ProjectUtil.warnNotification("未配置NC HOME 无法执行此操作！ ", e.getProject());
            return;
        }

        String basePath = e.getProject().getBasePath();
        NCPropXmlUtil.loadConfFromFile(ProjectNCConfigUtil.getNCHomePath(e.getProject()));
        List<NCDataSourceVO> dataSourceVOS = NCPropXmlUtil.getDataSourceVOS(e.getProject());
        if (dataSourceVOS == null || dataSourceVOS.isEmpty()) {
            ProjectUtil.warnNotification("没有找到 NC 配置的数据源，请检查 NC HOME 的 prop.xml！", e.getProject());
            return;
        }

        int updateClassPath = Messages.showYesNoDialog(
                "操作前一定要在IDEA数据源database里面手工随便新增几个数据源!乱写都可以，才可以点击此按钮!是否继续?"
                , "询问", Messages.getQuestionIcon());
        if (updateClassPath != Messages.OK) {
            return;
        }

        try {
            // 不再需要先手工建几个连接：写盘后会主动打开 Database 面板触发加载
            int added = DatasourceConfigUtil.addDatabaseToolLinks(e.getProject(), basePath, dataSourceVOS);

            e.getProject().getBaseDir().refresh(false, true);

            if (added <= 0) {
                LogUtil.infoAndHide("没有需要新增的数据源，同名连接已存在。");
            } else {
                LogUtil.infoAndHide("已添加 " + added + " 个数据库连接。"
                        + "如果右侧 Database 面板里还没看到，请点开一次 Database 面板，或重启 IDEA 后即可看到"
                        + "（密码在连接的“备注”里）。");
            }
        } catch (Throwable e1) {
            //不要弹框报错！
            try {
                IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, e.getProject());
                service.getConsoleView().print(ExceptionUtil.getExcptionDetall(e1) + "\n",
                        ConsoleViewContentType.ERROR_OUTPUT);
            } catch (Throwable ex) {
            }
        }
    }
}

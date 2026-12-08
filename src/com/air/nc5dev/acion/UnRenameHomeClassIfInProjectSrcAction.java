package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.intellij.openapi.actionSystem.AnActionEvent;

/**
 * 回滚：把 HOME 里被改名的 class/java 文件（*.idea_plugin_rename）还原回原名 <br>
 * 打开窗口就列出全部可回滚文件（原文件名 / 变更后文件名 / 路径），只处理用户勾选的那些。 <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2023/11/10 0010 16:17
 * @project
 * @Version
 */
public class UnRenameHomeClassIfInProjectSrcAction extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) {
        // 与重命名共用同一套「扫描文件清单 + 勾选执行 + 部署暂停」逻辑
        RenameHomeClassIfInProjectSrcAction.openAndRun(e.getProject(), true);
    }

    @Override
    public boolean showConform() {
        return false;
    }
}

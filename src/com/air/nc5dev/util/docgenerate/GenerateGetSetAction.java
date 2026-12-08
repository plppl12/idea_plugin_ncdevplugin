package com.air.nc5dev.util.docgenerate;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.intellij.openapi.actionSystem.AnActionEvent;

/**
 * @author xiaobiao
 * @version 2020/9/26
 */
public class GenerateGetSetAction extends AbstractIdeaAction {

    @Override
    protected void doHandler(AnActionEvent e) {
        PsiUtil.showDialog(e, EnumMethodType.ALL);
    }

}

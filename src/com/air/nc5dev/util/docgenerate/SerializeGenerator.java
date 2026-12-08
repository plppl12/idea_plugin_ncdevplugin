package com.air.nc5dev.util.docgenerate;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.intellij.openapi.actionSystem.AnActionEvent;

/**
 * 生成 serialVersionUID。
 * <p>
 * 以前继承 BaseGenerateAction（CodeInsightAction），没有编辑器上下文时 action 会被隐藏，
 * 从项目树右键进来点了没反应；现在改成普通 action，类由 PsiUtil 统一识别。
 *
 * @author Beeant
 * @version 2020/6/6
 */
public class SerializeGenerator extends AbstractIdeaAction {

    @Override
    protected void doHandler(AnActionEvent e) {
        SerializeGeneratorHandler.generate(e);
    }
}

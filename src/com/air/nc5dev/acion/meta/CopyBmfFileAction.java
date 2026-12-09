package com.air.nc5dev.acion.meta;

import com.air.nc5dev.acion.CopyMateFile2NewFileAction;
import com.air.nc5dev.editor.bmf.canvas.BmfFileEditorProvider;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.File;

/**
 * Project 窗口里 .bmf 文件右键的「复制 BMF 文件」入口。 <br>
 * 和 BPF 的复制入口一样只对对应文件类型可见；点击后直接对右键的那个文件执行原有的元数据 BMF 复制功能，
 * 不再要求重新选源文件。
 */
public final class CopyBmfFileAction extends DumbAwareAction {
    @Override
    public void update(@NotNull AnActionEvent event) {
        VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
        boolean visible = event.getProject() != null && BmfFileEditorProvider.isBmf(file);
        event.getPresentation().setVisible(visible);
        // 和 BPF 复制入口一致：目录不可写时仍显示菜单项，但置灰。
        event.getPresentation().setEnabled(visible && isLocalWritableBmf(file));
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (event.getProject() == null || !isLocalWritableBmf(file)) return;
        ProjectUtil.setProject(event.getProject());
        CopyMateFile2NewFileAction.copyToFile(new File(file.getPath()).toPath());
    }

    private static boolean isLocalWritableBmf(VirtualFile file) {
        return BmfFileEditorProvider.isBmf(file) && file.isInLocalFileSystem()
                && file.getParent() != null && file.getParent().isWritable();
    }
}

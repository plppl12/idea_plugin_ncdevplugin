package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.util.FilePickUtil;
import com.air.nc5dev.util.IoUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;

import java.io.File;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 把一个NC元数据文件复制成新的文件且重置里面的各种id等        <br>
 * <br>
 * <br>
 * <br>
 *
 * @author air Email: 209308343@qq.com
 * @date 2020/4/1 0001 22:03
 * @Param
 * @return
 */
public class CopyMateFile2NewFileAction extends AbstractIdeaAction {

    @Override
    protected void doHandler(AnActionEvent e) {
        //选择路径
        File start = new File(ProjectUtil.getDefaultProject().getBasePath() + File.separatorChar + "patchers");
        Path old = FilePickUtil.chooseFile(null, "选择要复制的元数据文件:", start, "只能选择.bmf文件",
                // 右键是对某个 bmf 文件点击时，选择框默认定位并选中它。
                // Preselect the right-clicked bmf file when invoked from the Project tree.
                chooser -> preselectInvokedBmf(chooser, e), "bmf");
        if (old == null) return;
        copyToFile(old);
    }

    /**
     * 执行元数据 BMF 复制：重置内部各种 id 后写出副本。 <br>
     * 菜单入口和 Project 窗口右键入口共用这一段逻辑。
     */
    public static void copyToFile(Path old) {
        //选择 保存位置（默认同目录下的 xxx_new_时间戳.bmf）
        String name = old.getFileName().toString();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".bmf") ? name.substring(0, name.length() - 4) : name;
        Path newFile = old.resolveSibling(base + "_new_" + System.currentTimeMillis() + ".bmf");
        // 保存框点取消时保持原有行为：仍按默认文件名生成副本。
        Path chosen = FilePickUtil.chooseSaveFile(null, "选择保存位置:", newFile.toFile(), "BMF 元数据文件", "bmf");
        if (chosen != null) newFile = chosen;

        try {
            IoUtil.copyNCMateFile(old.toFile(), newFile.toFile());
            LogUtil.info("生成成功： " + newFile);
            IoUtil.tryOpenFileExpolor(newFile.toFile());
        } catch (Throwable iae) {
            LogUtil.error("复制元数据失败：" + newFile, iae);
        }
    }
}

package com.air.nc5dev.acion;

import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.ui.rename.NcHomeClassRenameOptionsDialog;
import com.air.nc5dev.util.NcHomeClassRenames;
import com.air.nc5dev.util.NcHomeClientDeployment;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 根据工程里的src java源码， 重命名掉 home中的class文件 <br>
 * 打开窗口就列出所有命中的文件（原文件名 / 变更后文件名 / 路径），只处理用户勾选的那些。 <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2023/11/10 0010 16:17
 * @project
 * @Version
 */
public class RenameHomeClassIfInProjectSrcAction extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) {
        openAndRun(e.getProject(), false);
    }

    /**
     * 打开文件清单窗口，用户勾选后执行。重命名和回滚共用。
     *
     * @param project 项目
     * @param restore true 表示回滚
     */
    static void openAndRun(Project project, boolean restore) {
        NcHomeClassRenameOptionsDialog dialog = new NcHomeClassRenameOptionsDialog(project, restore);
        Consumer<List<NcHomeClassRenames.Item>> onConfirmed = selected -> {
            if (selected.isEmpty()) {
                LogUtil.infoAndHide("没有勾选任何文件，未执行任何操作。");
                return;
            }
            apply(project, restore, selected);
        };
        dialog.setOnConfirmed(onConfirmed);
        // 非模态窗口：show() 立即返回，点「执行」时通过回调触发真正处理。
        dialog.show();
    }

    /**
     * 执行勾选的文件（后台线程 + 进度条，期间暂停 NC HOME 客户端部署）
     *
     * @param project  项目
     * @param restore  true 表示回滚
     * @param selected 勾选的文件
     */
    private static void apply(Project project, boolean restore, List<NcHomeClassRenames.Item> selected) {
        File home = ProjectNCConfigUtil.getNCHome(project);
        String operation = restore ? "回滚 HOME 文件重命名" : "重命名 HOME 文件";

        if (home == null || !home.isDirectory()) {
            LogUtil.error("找不到有效的 NC HOME：" + home);
            return;
        }

        ProgressManager.getInstance().run(new Task.Backgroundable(project, operation, true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(false);
                indicator.setFraction(0D);
                indicator.setText(operation + " · " + selected.size() + " 项");

                final int total = Math.max(1, selected.size());
                final int[] done = {0};

                try (NcHomeClientDeployment.Lease ignored = NcHomeClientDeployment.pause(home,
                        indicator::checkCanceled)) {
                    int changed = NcHomeClassRenames.apply(selected, indicator::checkCanceled, file -> {
                        indicator.setText2(file.toString());
                        indicator.setFraction(Math.min(1D, ++done[0] / (double) total));
                    }, error -> LogUtil.error(error.getMessage(), error));

                    LogUtil.info(operation + "完成 · 成功 " + changed + " 项 · 失败 "
                            + (selected.size() - changed) + " 项");
                } catch (IOException e) {
                    LogUtil.error(operation + "停止：" + e.getMessage(), e);
                }
            }
        });
    }

    public static List<File> getAll(File src, String s) {
        File[] fs = src.listFiles();
        ArrayList<File> ff = new ArrayList<>();
        if (fs == null) {
            return ff;
        }

        for (File f : fs) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(s)) {
                ff.add(f);
                continue;
            }

            if (f.isDirectory()) {
                ff.addAll(getAll(f, s));
            }
        }
        return ff;
    }

    @Override
    public boolean showConform() {
        return false;
    }
}

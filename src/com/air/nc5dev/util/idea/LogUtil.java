package com.air.nc5dev.util.idea;

import com.air.nc5dev.service.ui.IMeassgeConsole;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.openapi.diagnostic.Logger;

import java.util.function.Consumer;

/**
 * 消息日志 console 工具方法 <br/>
 * <br/>
 * <br/>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2020/11/8 8:49
 * @project
 * @Version
 */
public class LogUtil {
    public static final Logger LOGGER = Logger.getInstance(LogUtil.class);

    /**
     * 任务级日志镜像：导出补丁等长时间任务运行时，把信息日志同步回灌到步骤进度窗。
     * 只在任务执行期间设置，结束后必须清空，避免污染其他功能。
     */
    private static volatile Consumer<String> mirrorSink;

    public static void setMirrorSink(Consumer<String> sink) {
        mirrorSink = sink;
    }

    private static void mirror(String msg) {
        Consumer<String> sink = mirrorSink;
        if (sink == null || msg == null || msg.isEmpty()) return;
        try {
            sink.accept(msg);
        } catch (Throwable ignored) {
            // 日志镜像失败不能影响主流程。
        }
    }


    public static void debug(String msg) {
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.debug("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for msg: " + msg);
            return;
        }

        service.debug(msg);
    }

    public static boolean debugEnabled() {
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.debug("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for debugEnabled ");
            return true;
        }

        return service.debugEnabled();
    }

    public static void info(String msg) {
        mirror(msg);
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.info("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for msg: " + msg);
            return;
        }

        service.info(msg);
    }

    public static void output(String msg) {
        mirror(msg);
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.info("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for msg: " + msg);
            return;
        }

        service.output(msg);
    }

    public static void infoAndHide(String msg) {
        mirror(msg);
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.info("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for msg: " + msg);
            return;
        }

        service.infoAndHide(msg);
    }

    public static void error(String msg) {
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.error("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for msg: " + msg);
            return;
        }

        service.error(msg);
    }

    public static void error(String msg, Throwable t) {
        error(msg, t, false);
    }

    public static void error(String msg, Throwable t, boolean showDig) {
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.debug("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for msg: " + msg, t);
            return;
        }

        service.error(msg, t, showDig);
    }

    public static void clear() {
        IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
        if (service == null) {
            LOGGER.debug("com.air.nc5dev.util.idea.ProjectUtil.getService(java.lang.Class<T>) null for clear");
            return;
        }

        service.clear();
    }

    /**
     * 尝试发个提醒到 自定义的日志console里面，如果出错直接忽略
     *
     * @param info
     */
    public static void tryInfo(String info) {
        try {
            IMeassgeConsole service = ProjectUtil.getService(IMeassgeConsole.class, ProjectUtil.getDefaultProject());
            service.getConsoleView().print(info + "\n", ConsoleViewContentType.NORMAL_OUTPUT);
        } catch (Throwable e) {
        }
    }
}

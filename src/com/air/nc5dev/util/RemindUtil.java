package com.air.nc5dev.util;

import com.air.nc5dev.util.idea.ProjectUtil;
import com.intellij.notification.Notification;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.notification.Notifications;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 定时提醒（久坐提示）工具类。 <br>
 * <br>
 * 以前的实现有三个硬伤： <br>
 * 1. 用 {@link java.util.Timer} 直接在定时线程里 {@code JOptionPane.showConfirmDialog}，Swing 不在 EDT 上跑，
 * 经常弹不出来 / 弹出来被主窗口挡住 / 点完 IDEA 卡一下； <br>
 * 2. 弹框是模态的，用户不点它就永远卡在定时线程里，后面再也不会提醒； <br>
 * 3. {@link #clear()} 只 cancel 了 Timer，已经弹出的对话框关不掉，也停不掉正在阻塞的那个任务。 <br>
 * 现在改成：调度用守护线程池；到点在 EDT 上发 IDEA 原生通知（可「知道了」/「停止提醒」），不阻塞、可关闭。
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2021/1/29 0029 18:48
 */
public class RemindUtil {
    /**
     * 复用插件已经注册过的通知分组（plugin.xml 里 displayType=STICKY_BALLOON）
     */
    private static final String NOTIFICATION_GROUP = "com.air.nc5dev.tool.plugin.nc5devtool";

    /**
     * 单线程守护调度器：IDEA 退出不会因为非守护线程卡住
     */
    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "nc5dev-remind");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static TaskVO current;
    private static ScheduledFuture<?> future;
    /**
     * 当前还挂在右下角的提醒，清空时要一起收掉
     */
    private static Notification showing;
    private static Project project;

    private RemindUtil() {
    }

    /**
     * 是否有正在跑的提醒
     */
    public static synchronized boolean isRunning() {
        return future != null && !future.isDone() && !future.isCancelled();
    }

    /**
     * 当前提醒的文字描述，没有提醒时返回 null
     */
    public static synchronized String describe() {
        if (current == null) {
            return null;
        }
        return current.describe();
    }

    /**
     * 清空提醒：取消调度 + 收掉已经弹出的通知
     */
    public static synchronized void clear() {
        if (future != null) {
            future.cancel(false);
            future = null;
        }
        current = null;
        expireShowing();
    }

    /**
     * 设置提醒（覆盖之前的）
     *
     * @param loop  true 循环提醒，false 只提醒一次
     * @param time  时长
     * @param unit  单位
     * @param title 标题
     * @param msg   内容
     */
    public static synchronized void add(boolean loop, long time, TimeUnit unit, String title, String msg) {
        add(TaskVO.builder()
                .loop(loop)
                .time(time)
                .unit(unit)
                .title(title)
                .msg(msg)
                .build());
    }

    /**
     * 设置提醒（覆盖之前的）
     *
     * @param vo 提醒配置
     */
    public static synchronized void add(final TaskVO vo) {
        if (vo == null || vo.getUnit() == null) {
            return;
        }

        // 先停掉旧的调度和旧的通知，避免叠加
        if (future != null) {
            future.cancel(false);
            future = null;
        }
        expireShowing();

        current = vo;
        project = ProjectUtil.getDefaultProject();

        long delay = vo.getUnit().toMillis(vo.getTime());
        if (delay <= 0) {
            delay = 1L;
        }

        try {
            if (vo.isLoop()) {
                // 用 fixedDelay 而不是 fixedRate：两次提醒之间重新计时，不会因为界面卡顿堆积一堆任务
                future = SCHEDULER.scheduleWithFixedDelay(RemindUtil::fire, delay, delay, TimeUnit.MILLISECONDS);
            } else {
                future = SCHEDULER.schedule(RemindUtil::fire, delay, TimeUnit.MILLISECONDS);
            }
        } catch (Throwable e) {
            current = null;
            future = null;
        }
    }

    /**
     * 到点：把「弹通知」丢回 EDT，定时线程立刻返回，不会被模态框卡住
     */
    private static void fire() {
        final TaskVO vo;
        final Project targetProject;

        synchronized (RemindUtil.class) {
            vo = current;
            targetProject = project;
            if (vo != null && !vo.isLoop()) {
                // 一次性提醒：到点就不再调度，状态也清掉
                future = null;
                current = null;
            }
        }

        if (vo == null) {
            return;
        }

        ApplicationManager.getApplication().invokeLater(() -> show(vo, targetProject));
    }

    /**
     * 在 EDT 上弹 IDEA 原生通知
     */
    private static void show(@NotNull TaskVO vo, Project targetProject) {
        try {
            expireShowing();

            Notification notification = NotificationGroupManager.getInstance()
                    .getNotificationGroup(NOTIFICATION_GROUP)
                    .createNotification(vo.getTitle(), vo.getMsg(), NotificationType.INFORMATION);

            notification.addAction(new NotificationAction("知道了") {
                @Override
                public void actionPerformed(@NotNull AnActionEvent e, @NotNull Notification n) {
                    n.expire();
                }
            });
            notification.addAction(new NotificationAction("停止提醒") {
                @Override
                public void actionPerformed(@NotNull AnActionEvent e, @NotNull Notification n) {
                    n.expire();
                    clear();
                }
            });

            showing = notification;

            if (targetProject == null) {
                Notifications.Bus.notify(notification);
            } else {
                Notifications.Bus.notify(notification, targetProject);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 收掉当前还挂着的提醒（通知的 expire 要在 EDT 上做）
     */
    private static void expireShowing() {
        final Notification old = showing;
        showing = null;
        if (old == null) {
            return;
        }
        ApplicationManager.getApplication().invokeLater(old::expire);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TaskVO {
        boolean loop;
        long time;
        TimeUnit unit;
        String title;
        String msg;

        /**
         * 人话描述当前提醒
         */
        public String describe() {
            String unitName = unitName(unit);
            return loop ? "每隔 " + time + " " + unitName + "提醒一次"
                    : time + " " + unitName + "后提醒一次";
        }

        private static String unitName(TimeUnit unit) {
            if (unit == null) {
                return "";
            }
            switch (unit) {
                case SECONDS:
                    return "秒";
                case MINUTES:
                    return "分钟";
                case HOURS:
                    return "小时";
                case DAYS:
                    return "天";
                default:
                    return unit.name();
            }
        }
    }
}

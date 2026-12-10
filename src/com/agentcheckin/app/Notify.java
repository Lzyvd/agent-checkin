package com.agentcheckin.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * 通知：三个渠道（自动签到服务 / 签到完成 / 签到提醒），各自能被单独关掉。
 *
 * <p>总开关在设置里，关掉后连渠道都不发；子开关只管自己那一路。
 * Android 13 起还要用户授予 POST_NOTIFICATIONS，没授权时这里一律静默返回。
 */
public final class Notify {

    public static final String CH_SERVICE = "service";
    public static final String CH_DONE = "done";
    public static final String CH_REMIND = "remind";

    public static final int ID_SERVICE = 1100;
    private static final int ID_DONE = 1101;
    private static final int ID_REMIND = 1102;

    private Notify() {
    }

    /** 渠道只需要建一次；名字跟着创建时的语言走，切语言后不重建，避免清掉用户的渠道设置。 */
    public static void ensure(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null) {
            return;
        }
        make(nm, CH_SERVICE, Lang.s("自动签到服务"), NotificationManager.IMPORTANCE_LOW);
        make(nm, CH_DONE, Lang.s("签到完成"), NotificationManager.IMPORTANCE_DEFAULT);
        make(nm, CH_REMIND, Lang.s("签到提醒"), NotificationManager.IMPORTANCE_DEFAULT);
    }

    private static void make(NotificationManager nm, String id, String name, int importance) {
        if (nm.getNotificationChannel(id) != null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(id, name, importance);
        ch.setShowBadge(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(ch);
    }

    private static NotificationManager nm(Context c) {
        return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    /** 系统层面是否允许发通知（含 Android 13 的运行时权限）。 */
    public static boolean allowed(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null || !nm.areNotificationsEnabled()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    /** 总开关 + 系统权限。 */
    public static boolean enabled(Context c) {
        return Store.prefs(c).getBoolean(Store.K_NOTIFY_ON, true) && allowed(c);
    }

    public static boolean doneOn(Context c) {
        return enabled(c) && Store.prefs(c).getBoolean(Store.K_NOTIFY_DONE, true);
    }

    public static boolean remindOn(Context c) {
        return enabled(c) && Store.prefs(c).getBoolean(Store.K_NOTIFY_REMIND, true);
    }

    public static void done(Context c, String title, String text) {
        if (!doneOn(c)) {
            return;
        }
        post(c, CH_DONE, ID_DONE, title, text, false);
    }

    public static void remind(Context c, String title, String text) {
        if (!remindOn(c)) {
            return;
        }
        post(c, CH_REMIND, ID_REMIND, title, text, false);
    }

    /** 前台服务的常驻通知，不受开关影响：系统要求有它才能跑。 */
    public static Notification service(Context c, String text) {
        ensure(c);
        return build(c, CH_SERVICE, Lang.s("Agent 签到"), text, true);
    }

    /** 关掉通知时收掉已发出的完成 / 提醒，常驻通知留着（服务还在跑）。 */
    public static void clear(Context c) {
        NotificationManager nm = nm(c);
        if (nm == null) {
            return;
        }
        nm.cancel(ID_DONE);
        nm.cancel(ID_REMIND);
    }

    private static void post(Context c, String ch, int id, String title, String text, boolean ongoing) {
        NotificationManager nm = nm(c);
        if (nm == null) {
            return;
        }
        try {
            nm.notify(id, build(c, ch, title, text, ongoing));
        } catch (Exception ignored) {
            // 没权限时部分 ROM 会抛异常，通知不是关键路径，吞掉
        }
    }

    private static Notification build(Context c, String ch, String title, String text, boolean ongoing) {
        Intent it = new Intent(c, MainActivity.class);
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, ongoing ? 1 : 2, it,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, ch)
                .setSmallIcon(R.drawable.ic_stat_checkin)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(!ongoing)
                .setOngoing(ongoing)
                .setShowWhen(false);
        if (ongoing) {
            b.setPriority(Notification.PRIORITY_LOW);
        }
        return b.build();
    }
}

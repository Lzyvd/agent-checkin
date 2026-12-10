package com.agentcheckin.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.List;

/**
 * 定时调度：每天固定时间跑一次自动签到，另有一条独立的「签到提醒」闹钟。
 *
 * <p>两条闹钟都是「单次 + 触发后由接收器重排下一次」，比 setRepeating 更省电，
 * 也不会被系统在打盹模式下悄悄降频。Android 12 起精确闹钟要用户授权，
 * 没授权就退回 setAndAllowWhileIdle（可能偏差几分钟，但一定会响）。
 */
public final class Auto {

    public static final String ACTION_AUTO = "com.agentcheckin.app.action.AUTO";
    public static final String ACTION_REMIND = "com.agentcheckin.app.action.REMIND";

    private static final int RC_AUTO = 2101;
    private static final int RC_REMIND = 2102;

    private Auto() {
    }

    public static boolean on(Context c) {
        return Store.prefs(c).getBoolean(Store.K_AUTO_ON, false);
    }

    public static String time(Context c) {
        return Store.prefs(c).getString(Store.K_AUTO_TIME, "08:30");
    }

    public static String remindTime(Context c) {
        return Store.prefs(c).getString(Store.K_REMIND_TIME, "09:30");
    }

    public static boolean boot(Context c) {
        return Store.prefs(c).getBoolean(Store.K_BOOT, false);
    }

    public static boolean resident(Context c) {
        return Store.prefs(c).getBoolean(Store.K_RESIDENT, false);
    }

    /** 重新排两条闹钟；开关关掉的会被取消。改动设置、开机、每次启动都调一次。 */
    public static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent auto = pi(c, RC_AUTO, ACTION_AUTO);
        am.cancel(auto);
        if (on(c)) {
            set(am, next(time(c)), auto);
        }

        PendingIntent rem = pi(c, RC_REMIND, ACTION_REMIND);
        am.cancel(rem);
        if (Notify.remindOn(c)) {
            set(am, next(remindTime(c)), rem);
        }
    }

    private static void set(AlarmManager am, long at, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Exception e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } catch (Exception ignored) {
            }
        }
    }

    private static PendingIntent pi(Context c, int rc, String action) {
        Intent it = new Intent(c, AlarmReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, rc, it,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 今天的这个时刻已经过了就排到明天。 */
    public static long next(String hhmm) {
        int[] hm = parse(hhmm);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hm[0]);
        cal.set(Calendar.MINUTE, hm[1]);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 5000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    public static int[] parse(String hhmm) {
        try {
            String[] p = (hhmm == null ? "" : hhmm.trim()).split(":");
            int h = Integer.parseInt(p[0]);
            int m = Integer.parseInt(p[1]);
            if (h < 0 || h > 23) {
                h = 8;
            }
            if (m < 0 || m > 59) {
                m = 30;
            }
            return new int[]{h, m};
        } catch (Exception e) {
            return new int[]{8, 30};
        }
    }

    public static String fmt(int h, int m) {
        return String.format(java.util.Locale.US, "%02d:%02d", h, m);
    }

    /** 起服务：优先前台服务，系统不让起就悄悄放弃（闹钟下一次还会再来）。 */
    public static void start(Context c, String action) {
        Intent it = new Intent(c, AutoService.class).setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(it);
            } else {
                c.startService(it);
            }
        } catch (Exception ignored) {
        }
    }

    /** 今天还有「已登录但没签到」的平台吗。 */
    public static boolean hasPending(Context c) {
        List<Service> list = Store.services(c);
        for (Service s : list) {
            if (Store.hasCred(c, s.key()) && !s.doneToday()) {
                return true;
            }
        }
        return false;
    }

    public static int pendingCount(Context c) {
        int n = 0;
        for (Service s : Store.services(c)) {
            if (Store.hasCred(c, s.key()) && !s.doneToday()) {
                n++;
            }
        }
        return n;
    }
}

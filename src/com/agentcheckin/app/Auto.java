package com.agentcheckin.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import java.util.Calendar;
import java.util.List;

/**
 * 定时调度：每天固定时间跑一次自动签到，另有一条独立的「签到提醒」闹钟。
 *
 * <p>三条腿一起保证「不打开 App 也能在后台签完」：
 * 1. AlarmManager 闹钟到点唤醒（Android 12+ 有精确闹钟权限时准点，没有则退回
 *    setAndAllowWhileIdle，可能延迟，但一定会响）；
 * 2. 闹钟广播里先试着起前台服务 {@link AutoService}（有通知、进度可见），
 *    起不来或被系统拦下就交给 {@link AutoJobService}（JobScheduler）立即接手；
 * 3. JobScheduler 还挂了一条每 6 小时的周期兜底任务：只要今天过了签到时间、
 *    还有没签的平台、且今天这一轮还没跑过，就补跑一次。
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

    /** 精确闹钟权限：Android 12+ 需要用户在系统设置里允许；更低版本默认允许。 */
    public static boolean exactOk(Context c) {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            return am == null || am.canScheduleExactAlarms();
        } catch (Exception e) {
            return false;
        }
    }

    /** 是否已加入电池优化白名单（后台不被省电策略限制）。 */
    public static boolean batteryOk(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    /** 重新排两条闹钟和周期兜底任务；开关关掉的会被取消。改设置、开机、每次启动都调一次。 */
    public static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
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
        AutoJobService.syncDaily(c);
        if (!on(c)) {
            AutoJobService.cancelRun(c);
            // 关掉自动签到后不再保留常驻前台服务
            try {
                c.stopService(new Intent(c, AutoService.class));
            } catch (Exception ignored) {
            }
        }
    }

    private static void set(AlarmManager am, long at, PendingIntent pi) {
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception e) {
            // 没有精确闹钟权限（Android 12+）或 ROM 拒绝：退到非精确，至少保证今天会响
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

    /**
     * 今天这一轮是否该跑了：今天的签到时间已经过了，而最近一次自动跑完早于今天的到点时刻。
     * 今天还没到点时一律 false（哪怕从未跑过），避免周期任务提前把今天的签掉。
     */
    public static boolean dueNow(Context c) {
        int[] hm = parse(time(c));
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hm[0]);
        cal.set(Calendar.MINUTE, hm[1]);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long todayAt = cal.getTimeInMillis();
        if (System.currentTimeMillis() < todayAt) {
            return false;
        }
        return Store.prefs(c).getLong(Store.K_AUTO_LAST, 0L) < todayAt;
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

    /**
     * 起前台服务。系统不允许（Android 12+ 后台启动限制）时会抛异常，返回 false，
     * 调用方应改走 {@link AutoJobService#runSoon(Context, long)}。
     */
    public static boolean start(Context c, String action) {
        if (AutoService.ACTION_KEEP.equals(action) && !on(c)) {
            return false;
        }
        Intent it = new Intent(c, AutoService.class).setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(it);
            } else {
                c.startService(it);
            }
            return true;
        } catch (Exception e) {
            return false;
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

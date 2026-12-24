package com.agentcheckin.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 定时闹钟到点：排下一次，然后立刻跑自动签到；或者发一条「还没签到」的提醒。
 *
 * <p>签到不把鸡蛋放一个篮子：先试着起前台服务（有进度通知），
 * 同时排一个 JobScheduler 一次性作业——前台服务正常时它到点发现已经签完（或还在跑）就空转结束；
 * 前台服务被系统拦下、起不来或中途被杀时，由它把剩下的签完。
 * receiver 里只做调度，不直接跑网络，避免广播超时被系统掐掉。
 */
public class AlarmReceiver extends BroadcastReceiver {

    /** 前台服务看门狗：闹钟后 90 秒还没签完/没跑起来，由作业接手。 */
    private static final long WATCHDOG_MS = 90 * 1000L;

    @Override
    public void onReceive(Context c, Intent intent) {
        final String action = intent == null || intent.getAction() == null ? "" : intent.getAction();
        Lang.init(c);
        Notify.ensure(c);

        if (Auto.ACTION_REMIND.equals(action)) {
            int n = Auto.pendingCount(c);
            if (n > 0) {
                Notify.remind(c, Lang.s("今天还没签完"),
                        Lang.f("还有 %d 个平台没签到，点一下就能领今天的额度。", n));
            }
            Auto.schedule(c);
            return;
        }

        if (Auto.ACTION_AUTO.equals(action) && Auto.on(c)) {
            Auto.schedule(c);
            boolean fg = Auto.start(c, AutoService.ACTION_RUN);
            AutoJobService.runSoon(c, fg ? WATCHDOG_MS : 0L);
        }
    }
}

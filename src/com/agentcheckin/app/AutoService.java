package com.agentcheckin.app;

import android.content.Intent;
import android.os.IBinder;

/**
 * 前台服务版自动签到（进度通知 + 常驻）。
 *
 * <p>只是后台通道之一，真正的执行逻辑在 {@link AutoRunner}；
 * 系统不让从后台起前台服务、或服务被杀时，{@link AutoJobService} 会接手补签。
 */
public class AutoService extends android.app.Service implements AutoRunner.Callback {

    public static final String ACTION_RUN = "com.agentcheckin.app.action.RUN";
    public static final String ACTION_KEEP = "com.agentcheckin.app.action.KEEP";

    private AutoRunner runner;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Ui.init(this);
        Lang.init(this);
        Notify.ensure(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : intent.getAction();
        boolean busy = runner != null && runner.isRunning();
        // startForegroundService 要求 5 秒内必须进前台；已经在跑时不重复调，免得盖掉进度通知
        if (!busy) {
            try {
                startForeground(Notify.ID_SERVICE, Notify.service(this, Lang.s("自动签到准备中…")));
            } catch (Exception e) {
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        if (ACTION_RUN.equals(action)) {
            // 本服务自己已经在跑这一轮：重复的 RUN（闹钟重投等）别打断，也别把服务停掉
            if (busy) {
                return START_REDELIVER_INTENT;
            }
            if (runner == null) {
                runner = new AutoRunner(this);
            }
            boolean started;
            try {
                started = runner.start(this);
            } catch (Exception e) {
                runner = null;
                stopSelf();
                return START_NOT_STICKY;
            }
            if (!started && AutoRunner.RUNNING) {
                // 别的执行器（JobScheduler）正在跑：常驻模式保留服务并恢复常驻通知，否则别占着通知
                runner = null;
                if (Auto.on(this) && (Auto.resident(this) || Auto.boot(this))) {
                    try {
                        startForeground(Notify.ID_SERVICE,
                                Notify.service(this, Lang.s("后台常驻中，到点自动签到")));
                    } catch (Exception ignored) {
                    }
                    return START_STICKY;
                }
                stopSelf();
            }
            // 被杀后让系统把这次 RUN 意图重投，接着把剩下的签完
            return started ? START_REDELIVER_INTENT : START_NOT_STICKY;
        }
        // KEEP / 系统重启重投：只在开着自动签到且仍需要常驻时才留着
        if (busy) {
            return START_STICKY;
        }
        if (!Auto.on(this) || (!Auto.resident(this) && !Auto.boot(this))) {
            stopSelf();
        }
        return START_STICKY;
    }

    private void quit() {
        runner = null;
        if (Auto.on(this) && (Auto.resident(this) || Auto.boot(this))) {
            try {
                startForeground(Notify.ID_SERVICE,
                        Notify.service(this, Lang.s("后台常驻中，到点自动签到")));
            } catch (Exception ignored) {
            }
            return;
        }
        stopSelf();
    }

    // ---------- AutoRunner.Callback ----------

    @Override
    public void onStart(Service s, int index, int total) {
        try {
            startForeground(Notify.ID_SERVICE, Notify.service(this,
                    Lang.f("正在签到 %d/%d · %s", index > total ? total : index, total, s.name)));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onResult(Service s, int status, String msg) {
    }

    @Override
    public void onFinish(int ok, int total, boolean timeout) {
        if (timeout) {
            Notify.done(this, Lang.s("自动签到超时"),
                    Lang.f("已完成 %d/%d，剩下的没有返回结果，已停止。", ok, total));
        } else {
            Notify.done(this, Lang.s("自动签到完成"),
                    Lang.f("%d/%d 个平台已签到，点开查看今天的结果。", ok, total));
        }
        quit();
    }

    @Override
    public void onNothing() {
        Notify.done(this, Lang.s("自动签到"), Lang.s("今天已经全部签完"));
        quit();
    }

    @Override
    public void onDestroy() {
        if (runner != null) {
            runner.stop();
            runner = null;
        }
        super.onDestroy();
    }
}

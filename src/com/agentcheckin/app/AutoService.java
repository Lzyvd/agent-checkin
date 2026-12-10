package com.agentcheckin.app;

import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * 后台签到执行器。
 *
 * <p>前台服务：系统允许它在后台活着跑 WebView 与网络请求，代价是必须挂一条常驻通知。
 * 定时闹钟触发时以 ACTION_RUN 起来跑一次，跑完就退；用户在设置里开了「后台常驻」
 * 或「开机自启」时以 ACTION_KEEP 起来长期驻留，闹钟到点直接在同一个进程里干活。
 */
public class AutoService extends android.app.Service implements CheckinEngine.Listener {

    public static final String ACTION_RUN = "com.agentcheckin.app.action.RUN";
    public static final String ACTION_KEEP = "com.agentcheckin.app.action.KEEP";

    /** 兜底：页面签到最长等 32 秒 × 账号数，超过这个总时长就收工，别把服务挂着。 */
    private static final long TIMEOUT = 8 * 60 * 1000L;

    /** 后台是否正在跑批量签到，前台首页据此避免两个引擎同时动 WebView 的 Cookie。 */
    public static volatile boolean RUNNING;

    private final Handler h = new Handler(Looper.getMainLooper());
    private CheckinEngine engine;
    private boolean running;
    private int total;
    private int ok;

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
        try {
            startForeground(Notify.ID_SERVICE, Notify.service(this, Lang.s("自动签到准备中…")));
        } catch (Exception e) {
            // 后台被系统拒绝起前台服务，直接收摊，等下一次闹钟
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent == null ? "" : intent.getAction();
        if (ACTION_RUN.equals(action)) {
            runBatch();
            return START_NOT_STICKY;
        }
        if (!Auto.resident(this) && !Auto.boot(this)) {
            stopSelf();
        }
        return START_STICKY;
    }

    private void runBatch() {
        if (running) {
            return;
        }
        final List<Service> todo = new ArrayList<>();
        for (Service s : Store.services(this)) {
            if (!Store.hasCred(this, s.key()) || s.doneToday()) {
                continue;
            }
            todo.add(s);
        }
        if (todo.isEmpty()) {
            Notify.done(this, Lang.s("自动签到"), Lang.s("今天已经全部签完"));
            quit();
            return;
        }
        if (engine == null) {
            engine = new CheckinEngine(this);
        }
        running = true;
        RUNNING = true;
        total = todo.size();
        ok = 0;
        h.postDelayed(this::timeout, TIMEOUT);
        int delay = Math.max(200, Store.prefs(this).getInt(Store.K_DELAY, 2) * 250);
        engine.run(todo, delay, this);
    }

    private void timeout() {
        if (!running) {
            return;
        }
        running = false;
        Notify.done(this, Lang.s("自动签到超时"),
                Lang.f("已完成 %d/%d，剩下的没有返回结果，已停止。", ok, total));
        quit();
    }

    /**
     * 有活干完了：常驻模式继续待着（下一条通知会覆盖这条），否则退出。
     */
    private void quit() {
        running = false;
        RUNNING = false;
        if (Auto.resident(this) || Auto.boot(this)) {
            try {
                startForeground(Notify.ID_SERVICE,
                        Notify.service(this, Lang.s("后台常驻中，到点自动签到")));
            } catch (Exception ignored) {
            }
            return;
        }
        stopSelf();
    }

    // ---------- 签到回调（都在主线程） ----------

    @Override
    public void onStart(Service s) {
        try {
            startForeground(Notify.ID_SERVICE, Notify.service(this,
                    Lang.f("正在签到 %d/%d · %s", ok + 1 > total ? total : ok + 1, total, s.name)));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onResult(Service s, int status, String msg) {
        if (status == Service.ST_OK || status == Service.ST_ALREADY) {
            ok++;
        }
    }

    @Override
    public void onDone(int okCount, int tt) {
        h.removeCallbacksAndMessages(null);
        running = false;
        ok = okCount;
        total = tt;
        Notify.done(this, Lang.s("自动签到完成"),
                Lang.f("%d/%d 个平台已签到，点开查看今天的结果。", okCount, tt));
        quit();
    }

    @Override
    public void onDestroy() {
        RUNNING = false;
        running = false;
        h.removeCallbacksAndMessages(null);
        if (engine != null) {
            engine.destroy();
            engine = null;
        }
        super.onDestroy();
    }
}

package com.agentcheckin.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * 后台批量签到执行器：把「挑出今天还没签的平台 → 顺序跑 → 收尾」这段共用逻辑抽出来。
 *
 * <p>前台服务 {@link AutoService} 和系统作业 {@link AutoJobService} 都经由这里跑，
 * 共用 {@link #RUNNING} 标志，保证同一时刻只有一份在动 WebView 的 Cookie。
 * 不管 App 在不在前台，只要这个类能实例化就能把签到跑完。
 */
public final class AutoRunner implements CheckinEngine.Listener {

    public interface Callback {
        /** index 从 1 开始。 */
        void onStart(Service s, int index, int total);

        void onResult(Service s, int status, String msg);

        /** 跑完了（可能一个都没签成）。timeout=true 表示被兜底超时掐断。 */
        void onFinish(int ok, int total, boolean timeout);

        /** 没有待签平台，什么也没干。 */
        void onNothing();
    }

    /** 任意执行器正在批量签到（主线程读写）。 */
    public static volatile boolean RUNNING;

    private static final long TIMEOUT = 8 * 60 * 1000L;

    private final Context c;
    private final Handler h = new Handler(Looper.getMainLooper());
    private CheckinEngine engine;
    private Callback cb;
    private int total;
    private int ok;
    private int seen;
    private boolean running;

    public AutoRunner(Context c) {
        this.c = c;
    }

    public boolean isRunning() {
        return running;
    }

    /**
     * 开跑。
     *
     * @return true 表示已启动，结果走 {@link Callback#onFinish}；
     * false 表示没跑：要么没有待签平台（已同步回调 onNothing），要么已有任务在跑。
     */
    public boolean start(Callback callback) {
        if (running || RUNNING) {
            return false;
        }
        final List<Service> todo = new ArrayList<>();
        for (Service s : Store.services(c)) {
            if (!Store.hasCred(c, s.key()) || s.doneToday()) {
                continue;
            }
            todo.add(s);
        }
        if (todo.isEmpty()) {
            if (callback != null) {
                callback.onNothing();
            }
            return false;
        }
        cb = callback;
        total = todo.size();
        ok = 0;
        seen = 0;
        running = true;
        RUNNING = true;
        try {
            engine = new CheckinEngine(c);
        } catch (Exception e) {
            // WebView 起不来（极少见）：别把 RUNNING 卡死
            running = false;
            RUNNING = false;
            cb = null;
            if (callback != null) {
                callback.onFinish(0, total, true);
            }
            return false;
        }
        h.postDelayed(this::timedOut, TIMEOUT);
        int delay = Math.max(200, Store.prefs(c).getInt(Store.K_DELAY, 2) * 250);
        try {
            engine.run(todo, delay, this);
        } catch (Exception e) {
            // 起跑就炸：把互斥标志复位，否则之后的自动签到会被永远拦住
            h.removeCallbacksAndMessages(null);
            running = false;
            RUNNING = false;
            cb = null;
            try {
                engine.destroy();
            } catch (Exception ignored) {
            }
            engine = null;
            if (callback != null) {
                callback.onFinish(0, total, true);
            }
            return false;
        }
        return true;
    }

    /** 被系统收回 / 页面销毁：直接停掉，不记录本次尝试。 */
    public void stop() {
        if (!running && engine == null) {
            return;
        }
        h.removeCallbacksAndMessages(null);
        running = false;
        RUNNING = false;
        cb = null;
        if (engine != null) {
            engine.destroy();
            engine = null;
        }
    }

    private void timedOut() {
        if (!running) {
            return;
        }
        finish(true);
    }

    private void finish(boolean timeout) {
        if (!running) {
            return;
        }
        h.removeCallbacksAndMessages(null);
        running = false;
        RUNNING = false;
        if (engine != null) {
            engine.destroy();
            engine = null;
        }
        // 记下本次自动尝试，供周期兜底任务判断「今天的点是不是已经跑过」
        Store.prefs(c).edit().putLong(Store.K_AUTO_LAST, System.currentTimeMillis()).apply();
        Callback call = cb;
        cb = null;
        if (call != null) {
            call.onFinish(ok, total, timeout);
        }
    }

    // ---------- CheckinEngine.Listener（都在主线程） ----------

    @Override
    public void onStart(Service s) {
        seen++;
        if (cb != null) {
            cb.onStart(s, seen, total);
        }
    }

    @Override
    public void onResult(Service s, int status, String msg) {
        if (cb != null) {
            cb.onResult(s, status, msg);
        }
    }

    @Override
    public void onDone(int okCount, int tt) {
        ok = okCount;
        total = tt;
        finish(false);
    }
}

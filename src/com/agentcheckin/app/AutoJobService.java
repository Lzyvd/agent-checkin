package com.agentcheckin.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * 后台自动签到的可靠通道：JobScheduler。
 *
 * <p>为什么不只用前台服务：Android 12 起，应用在后台时不允许随便
 * startForegroundService（会抛 ForegroundServiceStartNotAllowedException），
 * 而 AlarmManager 的精确闹钟广播、开机广播的豁免并不在每个 ROM 上都放行。
 * JobScheduler 是系统级的后台执行器：到点由系统拉起进程、执行期间系统持有唤醒锁，
 * 不依赖前台服务豁免，也不需要通知权限。闹钟到点时它会立刻接手；
 * 平时还有一条周期任务（每 6 小时）兜底：只要今天的自动签到时间已过、
 * 还有没签的平台且今天这次还没跑过，就补跑一次。
 */
public class AutoJobService extends JobService implements AutoRunner.Callback {

    /** 一次性：闹钟触发 / 兜底接力。 */
    public static final int JOB_RUN = 3101;
    /** 周期性兜底：今天到点后若还没跑过就补跑。 */
    public static final int JOB_DAILY = 3102;

    private static final long PERIOD = 6 * 60 * 60 * 1000L;
    private static final long FLEX = 30 * 60 * 1000L;

    private AutoRunner runner;
    private JobParameters params;
    private int jobId;

    /** 立刻（或延迟 delayMs 后）跑一次一次性作业；同一 ID 重复调度会覆盖旧的。 */
    public static void runSoon(Context c, long delayMs) {
        JobScheduler js = js(c);
        if (js == null) {
            return;
        }
        try {
            JobInfo ji = new JobInfo.Builder(JOB_RUN, new ComponentName(c, AutoJobService.class))
                    .setMinimumLatency(Math.max(0L, delayMs))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(ji);
        } catch (Exception ignored) {
        }
    }

    /** 按「定时自动签到」开关同步周期兜底任务。 */
    public static void syncDaily(Context c) {
        JobScheduler js = js(c);
        if (js == null) {
            return;
        }
        try {
            if (Auto.on(c)) {
                // 已经在排了就别重排：重复 schedule 会重置周期，甚至打断正在跑的周期任务
                if (js.getPendingJob(JOB_DAILY) != null) {
                    return;
                }
                JobInfo ji = new JobInfo.Builder(JOB_DAILY, new ComponentName(c, AutoJobService.class))
                        .setPeriodic(PERIOD, FLEX)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .build();
                js.schedule(ji);
            } else {
                js.cancel(JOB_DAILY);
            }
        } catch (Exception ignored) {
        }
    }

    /** 关掉自动签到时把挂起的一次性作业也撤掉。 */
    public static void cancelRun(Context c) {
        JobScheduler js = js(c);
        if (js != null) {
            try {
                js.cancel(JOB_RUN);
            } catch (Exception ignored) {
            }
        }
    }

    private static JobScheduler js(Context c) {
        try {
            return (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Ui.init(this);
        Lang.init(this);
        Notify.ensure(this);
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        jobId = p.getJobId();
        // 已有任务在跑（前台服务或另一个作业）：这次直接收工，别抢 WebView
        if (AutoRunner.RUNNING) {
            return false;
        }
        if (!Auto.on(this)) {
            return false;
        }
        // 周期兜底：今天的签到时间还没到，或者今天已经跑过一轮 / 已经全签完，就不动
        if (jobId == JOB_DAILY && !Auto.dueNow(this)) {
            return false;
        }
        if (jobId == JOB_DAILY && !Auto.hasPending(this)) {
            return false;
        }
        if (runner == null) {
            runner = new AutoRunner(this);
        }
        boolean started;
        try {
            started = runner.start(this);
        } catch (Exception e) {
            started = false;
        }
        if (!started) {
            return false;
        }
        // 从这一刻起 onFinish / onNothing 负责 jobFinished
        params = p;
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        // 系统收回（超时 / 约束变化 / 进程压力）：停掉当前执行，稍后自动重试剩余平台
        if (runner != null) {
            runner.stop();
            runner = null;
        }
        params = null;
        final int id = p == null ? jobId : p.getJobId();
        if (id == JOB_RUN && Auto.on(this) && Auto.hasPending(this) && !hasPendingRun()) {
            runSoon(this, 10 * 60 * 1000L);
        }
        return false;
    }

    /** 是否已经有一个等待执行的一次性接力任务（避免被替换时又推迟 10 分钟）。 */
    private boolean hasPendingRun() {
        JobScheduler js = js(this);
        try {
            return js != null && js.getPendingJob(JOB_RUN) != null;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void onDestroy() {
        if (runner != null) {
            runner.stop();
            runner = null;
        }
        params = null;
        super.onDestroy();
    }

    private void done() {
        if (params != null) {
            JobParameters p = params;
            params = null;
            try {
                jobFinished(p, false);
            } catch (Exception ignored) {
            }
        }
    }

    // ---------- AutoRunner.Callback（都在主线程） ----------

    @Override
    public void onStart(Service s, int index, int total) {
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
        runner = null;
        done();
    }

    @Override
    public void onNothing() {
        runner = null;
        done();
    }
}

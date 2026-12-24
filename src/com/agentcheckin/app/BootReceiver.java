package com.agentcheckin.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 开机 / 应用更新后把闹钟、周期兜底任务补回来，并按「开机自启」开关拉起常驻服务。
 *
 * <p>闹钟不会跨重启保留，所以只要开着自动签到（或签到提醒）就必须重排，否则重启一次就失效了。
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent intent) {
        if (intent == null) {
            return;
        }
        final String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        Lang.init(c);
        Notify.ensure(c);
        // schedule 内部会按两个开关分别排闹钟 / 取消，并同步周期兜底任务
        Auto.schedule(c);
        if (Auto.on(c) && Auto.boot(c)) {
            // 开机广播下允许起前台服务；起不来也不影响后续闹钟与兜底作业
            Auto.start(c, AutoService.ACTION_KEEP);
        }
    }
}

package com.agentcheckin.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 开机 / 应用更新后把闹钟补回来，并按「开机自启」开关决定是否把常驻服务拉起来。
 *
 * <p>闹钟不会跨重启保留，所以只要开着自动签到就必须重排，否则重启一次就失效了。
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
        if (Auto.on(c)) {
            Auto.schedule(c);
        }
        if (Auto.boot(c)) {
            Auto.start(c, AutoService.ACTION_KEEP);
        }
    }
}

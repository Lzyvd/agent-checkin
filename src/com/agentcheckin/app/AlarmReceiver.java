package com.agentcheckin.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 定时闹钟到点：跑一次自动签到，或者发一条「还没签到」的提醒，然后把明天排上。 */
public class AlarmReceiver extends BroadcastReceiver {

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
            Auto.start(c, AutoService.ACTION_RUN);
            Auto.schedule(c);
        }
    }
}

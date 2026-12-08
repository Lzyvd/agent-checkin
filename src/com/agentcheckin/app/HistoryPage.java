package com.agentcheckin.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/** 签到记录：按天分组的时间线，每条带上当天到账的积分。 */
public class HistoryPage {

    private final Activity act;
    private final Theme t;
    private final View view;
    private final LinearLayout body;
    private final Runnable onCleared;

    public HistoryPage(Activity act, Theme t, Runnable onCleared) {
        this.act = act;
        this.t = t;
        this.onCleared = onCleared;

        LinearLayout root = Ui.column(act);
        LinearLayout bar = Ui.row(act);
        Ui.pad(bar, 20, 16, 12, 6);
        bar.addView(Ui.text(act, Lang.s("签到记录"), 28, t.onSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(Widgets.button(act, t, Lang.s("清空"), Widgets.TEXT, true, v -> confirmClear()));
        root.addView(bar);

        ScrollView sc = new ScrollView(act);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipToPadding(false);
        body = Ui.column(act);
        Ui.pad(body, 16, 10, 16, 100);
        sc.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        this.view = root;
        build();
    }

    public View view() {
        return view;
    }

    private void confirmClear() {
        Sheets.alert(act, t, Lang.s("清空全部记录？"),
                Lang.s("只删除本机保存的签到日志，不影响各平台账号。"),
                Lang.s("清空"), () -> {
                    Store.clearHistory(act);
                    build();
                    if (onCleared != null) {
                        onCleared.run();
                    }
                }, Lang.s("取消"), null);
    }

    private void build() {
        body.removeAllViews();
        JSONArray arr = Store.history(act);
        if (arr.length() == 0) {
            body.addView(emptyState());
            return;
        }

        String lastDay = "";
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            long ts = o.optLong("t", 0);
            String day = dayLabel(ts);
            if (!day.equals(lastDay)) {
                TextView h = Ui.text(act, day, 12, t.primary, true);
                h.setPadding(Ui.dp(4), Ui.dp(i == 0 ? 2 : 18), 0, Ui.dp(8));
                body.addView(h);
                lastDay = day;
            }
            body.addView(row(o, ts), cardParams());
        }
        body.addView(footer());
    }

    private View emptyState() {
        LinearLayout box = Ui.column(act);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, Ui.dp(90), 0, 0);
        LinearLayout circle = new LinearLayout(act);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(Ui.circle(t.sContainer));
        circle.addView(Ui.icon(act, R.drawable.ic_history, t.onSurfaceVariant, 26));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(72), Ui.dp(72));
        box.addView(circle, clp);
        TextView a = Ui.text(act, Lang.s("还没有签到记录"), 15, t.onSurface, true);
        a.setGravity(Gravity.CENTER);
        a.setPadding(0, Ui.dp(18), 0, 0);
        box.addView(a);
        TextView b = Ui.text(act, Lang.s("在首页点「签到」，结果会自动记在这里"), 12,
                t.onSurfaceVariant, false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, Ui.dp(8), 0, 0);
        box.addView(b);
        return box;
    }

    private View row(JSONObject o, long ts) {
        LinearLayout card = Ui.row(act);
        card.setBackground(Ui.round(t.sContainer, 16));
        Ui.pad(card, 16, 14, 16, 14);

        int st = o.optInt("st", Service.ST_NONE);
        int dotColor;
        String state;
        if (st == Service.ST_OK || st == Service.ST_ALREADY) {
            dotColor = t.primary;
            state = Lang.s("成功");
        } else if (st == Service.ST_LOGIN) {
            dotColor = t.outline;
            state = Lang.s("需登录");
        } else {
            dotColor = t.error;
            state = Lang.s("未完成");
        }

        View dot = new View(act);
        dot.setBackground(Ui.circle(dotColor));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8));
        dlp.rightMargin = Ui.dp(12);
        card.addView(dot, dlp);

        LinearLayout col = Ui.column(act);
        col.addView(Ui.text(act, o.optString("name", "—"), 14, t.onSurface, true));
        String msg = o.optString("msg", "");
        TextView sub = Ui.text(act, state + (msg.length() > 0 ? " · " + msg : ""), 11.5f,
                t.onSurfaceVariant, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = Ui.match();
        slp.topMargin = Ui.dp(3);
        col.addView(sub, slp);
        card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int cr = Math.max(0, o.optInt("cr", 0));
        if (cr > 0) {
            TextView plus = Ui.text(act, "+" + cr, 13, t.primary, true);
            plus.setPadding(Ui.dp(8), 0, 0, 0);
            card.addView(plus);
        }
        TextView time = Ui.text(act, hhmm(ts), 11.5f, t.onSurfaceVariant, false);
        time.setPadding(Ui.dp(8), 0, 0, 0);
        card.addView(time);
        return card;
    }

    private View footer() {
        TextView v = Ui.text(act, Lang.s("最多保留最近 200 条"), 11, t.onSurfaceVariant, false);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, Ui.dp(20), 0, 0);
        return v;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = Ui.match();
        lp.bottomMargin = Ui.dp(8);
        return lp;
    }

    private static String hhmm(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return String.format("%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private static String dayLabel(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        String base = Lang.monthDay(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH));
        if (Store.isToday(ts)) {
            return Lang.s("今天") + " · " + base;
        }
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (y.get(Calendar.YEAR) == c.get(Calendar.YEAR) && y.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) {
            return Lang.s("昨天") + " · " + base;
        }
        return base;
    }
}

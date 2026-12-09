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

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 日历：一眼看出这个月哪天签了、哪天漏了。
 * 每个日期下面一排小圆点，对应各平台当天的结果；长按（或点击）弹出当日明细与积分。
 */
public class CalendarPage {

    private final Activity act;
    private final Theme t;
    private final View view;
    private final LinearLayout body;
    private final LinearLayout calBox;
    private final TextView monthLabel;
    private final TextView statLabel;

    private int year;
    private int month;   // 1..12

    /** 本月数据，进页面时一次算好，避免每个格子都去读一遍存档。 */
    private final List<Service> services = new ArrayList<>();
    private final Map<Integer, Map<String, JSONObject>> byDay = new HashMap<>();
    private final Map<Integer, Integer> dayCredit = new HashMap<>();
    private final Set<Integer> signedDays = new HashSet<>();

    public CalendarPage(Activity act, Theme t) {
        this.act = act;
        this.t = t;
        Calendar now = Calendar.getInstance();
        year = now.get(Calendar.YEAR);
        month = now.get(Calendar.MONTH) + 1;

        LinearLayout root = Ui.column(act);

        LinearLayout bar = Ui.row(act);
        Ui.pad(bar, 20, 16, 12, 6);
        bar.addView(Ui.text(act, Lang.s("签到日历"), 28, t.onSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bar);

        LinearLayout nav = Ui.row(act);
        Ui.pad(nav, 16, 2, 16, 8);
        monthLabel = Ui.text(act, "", 16, t.onSurface, true);
        nav.addView(monthLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View prev = Widgets.iconButton(act, t, R.drawable.ic_chevron_right, t.onSurfaceVariant,
                Lang.s("上一月"), v -> shift(-1));
        prev.setRotation(180f);
        nav.addView(prev);
        nav.addView(Widgets.iconButton(act, t, R.drawable.ic_chevron_right, t.onSurfaceVariant,
                Lang.s("下一月"), v -> shift(1)));
        root.addView(nav);

        ScrollView sc = new ScrollView(act);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipToPadding(false);
        body = Ui.column(act);
        Ui.pad(body, 16, 2, 16, 100);
        sc.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        statLabel = Ui.text(act, "", 12.5f, t.primary, true);
        statLabel.setPadding(Ui.dp(6), Ui.dp(4), 0, Ui.dp(10));
        body.addView(statLabel);

        calBox = Ui.column(act);
        body.addView(calBox);

        this.view = root;
        rebuild();
    }

    public View view() {
        return view;
    }

    private boolean switching;

    private void shift(final int delta) {
        if (switching) {
            return;
        }
        switching = true;
        month += delta;
        if (month > 12) {
            month = 1;
            year++;
        } else if (month < 1) {
            month = 12;
            year--;
        }
        // 半月历整块朝翻页方向退场，重建后再从另一侧滑入
        if (!Anim.on(act)) {
            rebuild();
            switching = false;
            return;
        }
        Anim.monthSwitch(body, delta, () -> {
            rebuild();
            Anim.monthLabel(monthLabel, delta);
            body.postDelayed(() -> switching = false, 240);
        });
    }

    /** 把本月历史读一遍：每天每平台最后一次结果 + 当天积分合计。 */
    private void loadData() {
        services.clear();
        services.addAll(Store.services(act));
        byDay.clear();
        dayCredit.clear();
        signedDays.clear();

        JSONArray arr = Store.history(act);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Calendar k = Calendar.getInstance();
            k.setTimeInMillis(o.optLong("t", 0));
            if (k.get(Calendar.YEAR) != year || k.get(Calendar.MONTH) + 1 != month) {
                continue;
            }
            int d = k.get(Calendar.DAY_OF_MONTH);
            Map<String, JSONObject> m = byDay.get(d);
            if (m == null) {
                m = new HashMap<>();
                byDay.put(d, m);
            }
            // 老记录没有实例键，退回平台 id；多账号时用 k 区分
            m.put(o.optString("k", o.optString("id", "")), o);
            int st = o.optInt("st", Service.ST_NONE);
            if (st == Service.ST_OK || st == Service.ST_ALREADY) {
                signedDays.add(d);
                int cr = Math.max(0, o.optInt("cr", 0));
                Integer old = dayCredit.get(d);
                dayCredit.put(d, (old == null ? 0 : old) + cr);
            }
        }
    }

    private void rebuild() {
        loadData();
        monthLabel.setText(Lang.monthTitle(year, month));
        body.removeAllViews();

        int days = daysInMonth(year, month);
        int credit = 0;
        for (int d = 1; d <= days; d++) {
            Integer v = dayCredit.get(d);
            credit += v == null ? 0 : v;
        }
        String stat = Lang.f("本月签到 %d 天", signedDays.size());
        if (credit > 0) {
            stat += " · " + Lang.f("累计 %s 积分", String.valueOf(credit));
        }
        statLabel.setText(stat);
        body.addView(statLabel);
        body.addView(calBox);

        calBox.removeAllViews();
        calBox.setBackground(Ui.round(t.sContainer, 24));
        Ui.pad(calBox, 10, 12, 10, 12);

        // 星期表头：周一开始
        LinearLayout head = Ui.row(act);
        for (int i = 0; i < 7; i++) {
            int dow = i + 2 > 7 ? 1 : i + 2;   // 2=周一 … 7=周六, 1=周日
            TextView w = Ui.text(act, Lang.weekdayShort(dow), 11, t.onSurfaceVariant, true);
            w.setGravity(Gravity.CENTER);
            head.addView(w, new LinearLayout.LayoutParams(0, Ui.dp(24), 1f));
        }
        calBox.addView(head);

        Calendar first = Calendar.getInstance();
        first.set(year, month - 1, 1);
        int offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7;  // 周一起始
        int rows = (int) Math.ceil((offset + days) / 7.0);

        int day = 1;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = Ui.row(act);
            for (int c = 0; c < 7; c++) {
                View cell;
                if (r == 0 && c < offset || day > days) {
                    cell = new View(act);
                } else {
                    cell = dayCell(day);
                    day++;
                }
                row.addView(cell, new LinearLayout.LayoutParams(0, Ui.dp(50), 1f));
            }
            LinearLayout.LayoutParams rlp = Ui.match();
            rlp.topMargin = Ui.dp(2);
            calBox.addView(row, rlp);
        }

        TextView hint = Ui.text(act, Lang.s("长按日期查看当日明细"), 11.5f, t.onSurfaceVariant, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(12), 0, 0);
        body.addView(hint);

        body.addView(todayCard());
    }

    private View dayCell(final int d) {
        LinearLayout box = Ui.column(act);
        box.setGravity(Gravity.CENTER);
        Ui.pad(box, 0, 3, 0, 3);

        Calendar now = Calendar.getInstance();
        boolean thisMonth = now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) + 1 == month;
        boolean isToday = thisMonth && now.get(Calendar.DAY_OF_MONTH) == d;
        boolean future = thisMonth && d > now.get(Calendar.DAY_OF_MONTH);
        boolean signed = signedDays.contains(d);

        TextView num = Ui.text(act, String.valueOf(d), 13,
                signed ? t.onPrimaryContainer : (future ? Ui.alpha(t.onSurface, 0.38f) : t.onSurface),
                signed || isToday);
        num.setGravity(Gravity.CENTER);
        box.addView(num);

        if (!future) {
            LinearLayout dots = Ui.row(act);
            dots.setGravity(Gravity.CENTER);
            Map<String, JSONObject> state = byDay.get(d);
            for (Service s : services) {
                View dot = new View(act);
                JSONObject hit = state == null ? null : state.get(s.key());
                int color;
                if (hit == null) {
                    color = Ui.alpha(t.outlineVariant, 0.55f);
                } else {
                    int st = hit.optInt("st", Service.ST_NONE);
                    color = (st == Service.ST_OK || st == Service.ST_ALREADY)
                            ? (signed ? t.onPrimaryContainer : t.primary)
                            : Ui.alpha(t.error, 0.65f);
                }
                dot.setBackground(Ui.circle(color));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(4), Ui.dp(4));
                lp.leftMargin = Ui.dp(1);
                lp.rightMargin = Ui.dp(1);
                dots.addView(dot, lp);
            }
            LinearLayout.LayoutParams dlp = Ui.wrap();
            dlp.topMargin = Ui.dp(3);
            box.addView(dots, dlp);
        }

        android.graphics.drawable.GradientDrawable bg;
        if (isToday) {
            bg = Ui.roundStroke(signed ? t.primaryContainer : 0x00000000, 14, t.primary, 1.2f);
        } else if (signed) {
            bg = Ui.round(t.primaryContainer, 14);
        } else {
            bg = Ui.round(0x00000000, 14);
        }
        box.setBackground(Ui.ripple(bg, Ui.alpha(t.onSurface, 0.10f)));

        box.setOnClickListener(v -> showDay(d));
        box.setOnLongClickListener(v -> {
            showDay(d);
            return true;
        });
        return box;
    }

    /** 今天这一天的摘要，省得每次都要点进去。 */
    private View todayCard() {
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.YEAR) != year || now.get(Calendar.MONTH) + 1 != month) {
            return new View(act);
        }
        int d = now.get(Calendar.DAY_OF_MONTH);
        Map<String, JSONObject> state = byDay.get(d);
        Integer total = dayCredit.get(d);

        LinearLayout card = Ui.column(act);
        card.setBackground(Ui.round(t.sContainer, 20));
        Ui.pad(card, 18, 16, 18, 16);
        LinearLayout.LayoutParams lp = Ui.match();
        lp.topMargin = Ui.dp(16);
        card.setLayoutParams(lp);

        card.addView(Ui.text(act, Lang.s("今天"), 12, t.primary, true));
        TextView head = Ui.text(act, total == null
                        ? Lang.s("今天还没有签到")
                        : Lang.f("今天到账 %s 积分", String.valueOf(total)),
                15, t.onSurface, true);
        head.setPadding(0, Ui.dp(5), 0, 0);
        card.addView(head);

        if (state != null) {
            for (Service s : services) {
                JSONObject hit = state.get(s.key());
                if (hit == null) {
                    continue;
                }
                int st = hit.optInt("st", Service.ST_NONE);
                LinearLayout row = Ui.row(act);
                row.setPadding(0, Ui.dp(10), 0, 0);
                int iconRes = Repo.iconFor(s.id);
                if (iconRes != 0) {
                    row.addView(Ui.image(act, iconRes, 22));
                }
                String label = s.slot().length() > 0 ? s.name + " · " + s.slot() : s.name;
                TextView nm = Ui.text(act, label, 12.5f, t.onSurface, false);
                LinearLayout.LayoutParams nlp = Ui.wrap();
                nlp.leftMargin = Ui.dp(10);
                row.addView(nm, nlp);
                int cr = Math.max(0, hit.optInt("cr", 0));
                String rightText = cr > 0 ? "+" + cr : stateText(st);
                TextView right = Ui.text(act, rightText, 12,
                        st == Service.ST_OK || st == Service.ST_ALREADY ? t.primary : t.error, true);
                right.setGravity(Gravity.END);
                row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(row);
            }
        }
        return card;
    }

    private String stateText(int st) {
        if (st == Service.ST_OK) {
            return Lang.s("签到成功");
        }
        if (st == Service.ST_ALREADY) {
            return Lang.s("今日已签");
        }
        if (st == Service.ST_LOGIN) {
            return Lang.s("需登录");
        }
        return Lang.s("未完成");
    }

    /** 某一天的完整明细。 */
    private void showDay(int d) {
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) + 1 == month
                && d > now.get(Calendar.DAY_OF_MONTH)) {
            return;
        }
        Calendar k = Calendar.getInstance();
        k.set(year, month - 1, d);
        Map<String, JSONObject> state = byDay.get(d);
        Integer total = dayCredit.get(d);

        LinearLayout panel = Ui.column(act);
        panel.addView(Ui.text(act, Lang.fullDate(year, month, d, k.get(Calendar.DAY_OF_WEEK)),
                20, t.onSurface, true));

        TextView sub = Ui.text(act, state == null ? Lang.s("当天没有签到记录")
                        : Lang.f("当日共 %s 积分", String.valueOf(total == null ? 0 : total)),
                12.5f, state == null ? t.onSurfaceVariant : t.primary, false);
        sub.setPadding(0, Ui.dp(6), 0, 0);
        panel.addView(sub);

        if (state == null) {
            TextView tip = Ui.text(act, Lang.s("在首页点「签到」，结果会自动记在这里"),
                    11.5f, t.onSurfaceVariant, false);
            tip.setPadding(0, Ui.dp(16), 0, 0);
            panel.addView(tip);
        } else {
            for (Service s : services) {
                JSONObject hit = state.get(s.key());
                if (hit == null) {
                    continue;
                }
                int st = hit.optInt("st", Service.ST_NONE);
                int cr = Math.max(0, hit.optInt("cr", 0));

                LinearLayout row = Ui.row(act);
                Ui.pad(row, 0, 12, 0, 12);
                LinearLayout.LayoutParams rlp = Ui.match();
                rlp.topMargin = Ui.dp(10);

                int iconRes = Repo.iconFor(s.id);
                if (iconRes != 0) {
                    row.addView(Ui.image(act, iconRes, 34));
                } else {
                    row.addView(Widgets.monoAvatar(act, t, s.mono, s.color, 34));
                }

                LinearLayout col = Ui.column(act);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = Ui.dp(12);
                col.addView(Ui.text(act, s.name, 14, t.onSurface, true));
                String msg = hit.optString("msg", "");
                TextView line = Ui.text(act, stateText(st) + (msg.length() > 0 ? " · " + msg : ""),
                        11, t.onSurfaceVariant, false);
                line.setSingleLine(true);
                line.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams llp = Ui.match();
                llp.topMargin = Ui.dp(2);
                col.addView(line, llp);
                row.addView(col, clp);

                LinearLayout right = Ui.column(act);
                right.setGravity(Gravity.END);
                if (cr > 0) {
                    right.addView(Ui.text(act, "+" + cr, 14, t.primary, true));
                }
                right.addView(Ui.text(act, hhmm(hit.optLong("t", 0)), 10.5f, t.onSurfaceVariant, false));
                row.addView(right);

                panel.addView(row, rlp);
            }
        }

        Sheets.panel(act, t, panel);
    }

    private static int daysInMonth(int y, int m) {
        Calendar c = Calendar.getInstance();
        c.set(y, m - 1, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    private static String hhmm(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return String.format("%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }
}

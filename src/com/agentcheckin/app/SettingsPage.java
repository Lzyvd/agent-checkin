package com.agentcheckin.app;

import android.app.Activity;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 设置：外观（配色 / 深色 / 纯黑 / 语言）、签到行为、本地数据。 */
public class SettingsPage {

    public interface Callback {
        void onChange();

        void toast(String msg);

        /** 申请通知权限（Android 13+ 需要运行时授权）。 */
        void requestNotifyPermission();

        /** 自动化相关的开关变了，需要重排闹钟 / 起停服务。 */
        void onSettingsChanged();
    }

    private final Activity act;
    private final Theme t;
    private final Callback cb;
    private final View view;
    private final LinearLayout body;
    private final ScrollView scroll;
    /** 会随开关 / 选择变化的行副标题，局部更新用，不再整页重建。 */
    private TextView autoSub, autoTimeSub, remindSub, delaySub;

    public SettingsPage(Activity act, Theme t, Callback cb) {
        this.act = act;
        this.t = t;
        this.cb = cb;

        LinearLayout root = Ui.column(act);
        LinearLayout bar = Ui.row(act);
        Ui.pad(bar, 20, 16, 20, 6);
        bar.addView(Ui.text(act, Lang.s("设置"), 28, t.onSurface, true));
        root.addView(bar);

        ScrollView sc = new ScrollView(act);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipToPadding(false);
        body = Ui.column(act);
        Ui.pad(body, 16, 12, 16, 100);
        sc.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        this.scroll = sc;
        this.view = root;
        build();
    }

    public View view() {
        return view;
    }

    private SharedPreferences sp() {
        return Store.prefs(act);
    }

    /**
     * 重排整页（主题 / 语言切换、外部状态变化时）。
     *
     * <p>开关点击不再走这里：整页重建会把开关的滑动动画连视图一起删掉，
     * 表现就是最后几帧卡住、关闭时像没动画。现在开关只更新受影响的副标题。
     */
    private void build() {
        final int keepY = scroll != null ? scroll.getScrollY() : 0;
        autoSub = null;
        autoTimeSub = null;
        remindSub = null;
        delaySub = null;
        body.removeAllViews();

        // 外观
        LinearLayout look = Ui.column(act);
        look.addView(Widgets.listItem(act, t, R.drawable.ic_palette, Lang.s("配色方案"),
                Theme.paletteName(sp().getInt(Store.K_PALETTE, 0)),
                trailingDot(), v -> pickPalette()));
        look.addView(Widgets.divider(act, t));
        look.addView(Widgets.listItem(act, t, R.drawable.ic_bolt,
                Lang.s("深色模式"), darkName(sp().getInt(Store.K_DARK, 0)), chevron(), v -> pickDark()));
        look.addView(Widgets.divider(act, t));
        look.addView(Widgets.listItem(act, t, R.drawable.ic_info,
                Lang.s("语言"), langName(sp().getInt(Store.K_LANG, Lang.SYSTEM)), chevron(),
                v -> pickLang()));
        look.addView(Widgets.divider(act, t));
        M3Switch asw = new M3Switch(act);
        asw.setColors(t.primary, t.sHighest, t.outline, t.onPrimary, t.outline);
        asw.setChecked(Anim.enabled(act), false);
        asw.setOnClickListener(v -> {
            M3Switch s = (M3Switch) v;
            boolean on = !s.isChecked();
            // 先改开关再改设置：否则「关闭 → 开启」时 setChecked 读到的还是关闭态，直接跳到终点
            Anim.setEnabled(act, on);
            s.setChecked(on);
            if (cb != null) {
                cb.toast(on ? Lang.s("已开启动画") : Lang.s("已关闭动画"));
            }
        });
        look.addView(Widgets.listItem(act, t, R.drawable.ic_motion, Lang.s("界面动画"),
                Lang.s("板块切换、翻月与弹层"), asw, null));
        body.addView(group(Lang.s("外观"), look));

        // 通知
        body.addView(group(Lang.s("通知"), notifyGroup()));

        // 自动签到
        body.addView(group(Lang.s("自动签到"), autoGroup()));

        // 签到
        LinearLayout engine = Ui.column(act);
        final TextView[] dsub = new TextView[1];
        engine.addView(Widgets.listItem(act, t, R.drawable.ic_list_check, Lang.s("一键签到间隔"),
                Lang.f("%d 秒", sp().getInt(Store.K_DELAY, 2)), chevron(),
                v -> pickDelay(), dsub));
        delaySub = dsub[0];
        engine.addView(Widgets.divider(act, t));

        M3Switch sw = new M3Switch(act);
        sw.setColors(t.primary, t.sHighest, t.outline, t.onPrimary, t.outline);
        sw.setChecked(sp().getBoolean(Store.K_AUTO, true), false);
        sw.setOnClickListener(v -> {
            M3Switch s = (M3Switch) v;
            s.setChecked(!s.isChecked());
            sp().edit().putBoolean(Store.K_AUTO, s.isChecked()).apply();
        });
        engine.addView(Widgets.listItem(act, t, R.drawable.ic_bolt, Lang.s("打开时提示签到"),
                Lang.s("启动后在首页显示今日未签数量"), sw, null));
        body.addView(group(Lang.s("签到行为"), engine));

        // 数据
        LinearLayout data = Ui.column(act);
        data.addView(Widgets.listItem(act, t, R.drawable.ic_cookie, Lang.s("清除登录状态"),
                Lang.s("退出全部平台的网页登录"), chevron(), v -> confirmCookies()));
        data.addView(Widgets.divider(act, t));
        data.addView(Widgets.listItem(act, t, R.drawable.ic_delete, Lang.s("清空签到记录"),
                Lang.s("只删除本机日志"), chevron(), v -> confirmHistory()));
        body.addView(group(Lang.s("数据与隐私"), data));

        // 关于
        LinearLayout about = Ui.column(act);
        about.addView(gitRow());
        about.addView(Widgets.divider(act, t));
        about.addView(Widgets.listItem(act, t, R.drawable.ic_github,
                Lang.s("没有想要的平台？告诉我"),
                Lang.s("在 GitHub Issues 里提一个需求"), chevron(),
                v -> openUrl(Update.ISSUES_URL)));
        about.addView(Widgets.divider(act, t));
        about.addView(Widgets.listItem(act, t, R.drawable.ic_info, Lang.s("关于 Agent 签到"),
                Lang.f("v%s · 纯本地 · 无第三方库", MainActivity.VERSION), chevron(), v -> showAbout()));
        about.addView(Widgets.divider(act, t));
        about.addView(Widgets.listItem(act, t, R.drawable.ic_shield, Lang.s("为什么能免登录签到"),
                null, chevron(), v -> showExplain()));
        body.addView(group(Lang.s("关于"), about));

        TextView foot = Ui.text(act, Lang.s(
                "本应用不含任何服务端，签到请求由手机直接发往各平台官方域名。\n"
                        + "Cookie 与令牌只保存在本机，不上传第三方；卸载应用即清除。"),
                11, t.onSurfaceVariant, false);
        foot.setLineSpacing(Ui.dp(4), 1f);
        foot.setPadding(Ui.dp(6), Ui.dp(4), Ui.dp(6), 0);
        body.addView(foot);
        if (keepY > 0) {
            scroll.post(() -> scroll.scrollTo(0, keepY));
        }
    }


    // ---------- 通知 ----------

    private LinearLayout notifyGroup() {
        LinearLayout box = Ui.column(act);
        final boolean sys = Notify.allowed(act);
        final boolean master = sp().getBoolean(Store.K_NOTIFY_ON, true) && sys;

        M3Switch ms = new M3Switch(act);
        ms.setColors(t.primary, t.sHighest, t.outline, t.onPrimary, t.outline);
        ms.setChecked(master, false);
        ms.setOnClickListener(v -> toggleNotify((M3Switch) v));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_info, Lang.s("允许通知"),
                sys ? Lang.s("签到完成与每日提醒") : Lang.s("未授予通知权限 · 点一下申请"),
                ms, null));
        box.addView(Widgets.divider(act, t));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_check_circle, Lang.s("签到完成通知"),
                Lang.s("跑完后推一条结果，含成功数量"),
                toggle(Store.K_NOTIFY_DONE, true, null), null));
        box.addView(Widgets.divider(act, t));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_calendar, Lang.s("签到提醒"),
                Lang.s("到点提醒还没签完的平台"),
                toggle(Store.K_NOTIFY_REMIND, true, null), null));
        box.addView(Widgets.divider(act, t));
        final TextView[] rsub = new TextView[1];
        box.addView(Widgets.listItem(act, t, R.drawable.ic_history, Lang.s("提醒时间"),
                Auto.remindTime(act), chevron(),
                v -> pickTime(Store.K_REMIND_TIME, Auto.remindTime(act)), rsub));
        remindSub = rsub[0];
        return box;
    }

    private void toggleNotify(M3Switch sw) {
        if (!Notify.allowed(act)) {
            if (cb != null) {
                cb.requestNotifyPermission();
            }
            return;
        }
        boolean on = !sp().getBoolean(Store.K_NOTIFY_ON, true);
        sw.setChecked(on);
        sp().edit().putBoolean(Store.K_NOTIFY_ON, on).apply();
        if (!on) {
            Notify.clear(act);
        }
        if (cb != null) {
            cb.onSettingsChanged();
            cb.toast(on ? Lang.s("通知已开启") : Lang.s("通知已关闭"));
        }
    }

    // ---------- 自动签到 ----------

    private LinearLayout autoGroup() {
        LinearLayout box = Ui.column(act);
        final TextView[] asub = new TextView[1];
        box.addView(Widgets.listItem(act, t, R.drawable.ic_bolt, Lang.s("定时自动签到"),
                autoDesc(), toggle(Store.K_AUTO_ON, false, null), null, asub));
        autoSub = asub[0];
        box.addView(Widgets.divider(act, t));
        final TextView[] tsub = new TextView[1];
        box.addView(Widgets.listItem(act, t, R.drawable.ic_history, Lang.s("签到时间"),
                Auto.time(act), chevron(), v -> pickTime(Store.K_AUTO_TIME, Auto.time(act)), tsub));
        autoTimeSub = tsub[0];
        box.addView(Widgets.divider(act, t));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_shield, Lang.s("开机自启动"),
                Lang.s("重启后补排闹钟，只用于自动签到，可以不开启"),
                toggle(Store.K_BOOT, false, this::applyService), null));
        box.addView(Widgets.divider(act, t));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_motion, Lang.s("后台常驻"),
                Lang.s("常驻一条低优先级通知，到点更准时；只用于自动签到，可以不开启"),
                toggle(Store.K_RESIDENT, false, this::applyService), null));
        // ---- 后台运行保障：系统层的两道门，不打开 App 也能签到的关键 ----
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            final boolean ex = Auto.exactOk(act);
            box.addView(Widgets.divider(act, t));
            box.addView(Widgets.listItem(act, t, R.drawable.ic_calendar, Lang.s("精确闹钟"),
                    ex ? Lang.s("已允许 · 可以准点触发")
                            : Lang.s("未允许 · 系统可能延迟触发，点此开启"),
                    chevron(), v -> openExactAlarm()));
        }
        final boolean bat = Auto.batteryOk(act);
        box.addView(Widgets.divider(act, t));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_shield, Lang.s("忽略电池优化"),
                bat ? Lang.s("已忽略 · 后台不会被省电策略限制")
                        : Lang.s("未忽略 · 省电与待机可能延迟或拦截，点此设置"),
                chevron(), v -> openBattery()));
        box.addView(Widgets.divider(act, t));
        box.addView(Widgets.listItem(act, t, R.drawable.ic_settings, Lang.s("系统自启动管理"),
                Lang.s("小米 / 华为 / OPPO / vivo 等需在系统里允许自启动，否则可能收不到定时"),
                chevron(), v -> openAppDetails()));
        return box;
    }

    private void openExactAlarm() {
        try {
            Intent it = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + act.getPackageName()));
            act.startActivity(it);
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void openBattery() {
        try {
            Intent it = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + act.getPackageName()));
            act.startActivity(it);
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void openAppDetails() {
        try {
            act.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + act.getPackageName())));
        } catch (Exception ignored) {
        }
    }

    private String autoDesc() {
        return Auto.on(act) ? Lang.f("每天 %s 自动跑一遍", Auto.time(act))
                : Lang.s("关闭时只能手动点签到");
    }

    /** 开关切换：写存储 → 追加动作 → 通知宿主重排闹钟 → 局部刷新说明文字。 */
    private M3Switch toggle(final String key, boolean def, final Runnable after) {
        M3Switch sw = new M3Switch(act);
        sw.setColors(t.primary, t.sHighest, t.outline, t.onPrimary, t.outline);
        sw.setChecked(sp().getBoolean(key, def), false);
        sw.setOnClickListener(v -> {
            M3Switch x = (M3Switch) v;
            x.setChecked(!x.isChecked());
            sp().edit().putBoolean(key, x.isChecked()).apply();
            if (after != null) {
                after.run();
            }
            if (cb != null) {
                cb.onSettingsChanged();
            }
            if (Store.K_AUTO_ON.equals(key) && autoSub != null) {
                Anim.textSwap(autoSub, autoDesc());
            }
        });
        return sw;
    }

    private void applyService() {
        if (Auto.on(act) && (Auto.resident(act) || Auto.boot(act))) {
            Auto.start(act, AutoService.ACTION_KEEP);
        } else {
            act.stopService(new Intent(act, AutoService.class));
        }
    }

    private void pickTime(final String key, String cur) {
        int[] hm = Auto.parse(cur);
        TimePickerDialog dlg = new TimePickerDialog(act, (view, h, m) -> {
            sp().edit().putString(key, Auto.fmt(h, m)).apply();
            if (cb != null) {
                cb.onSettingsChanged();
            }
            if (Store.K_AUTO_TIME.equals(key)) {
                if (autoSub != null) {
                    Anim.textSwap(autoSub, autoDesc());
                }
                if (autoTimeSub != null) {
                    Anim.textSwap(autoTimeSub, Auto.time(act));
                }
            } else if (Store.K_REMIND_TIME.equals(key) && remindSub != null) {
                Anim.textSwap(remindSub, Auto.remindTime(act));
            }
        }, hm[0], hm[1], true);
        dlg.show();
    }

    private View group(String title, LinearLayout card) {
        LinearLayout box = Ui.column(act);
        TextView lb = Ui.text(act, title, 12, t.primary, true);
        lb.setPadding(Ui.dp(6), 0, 0, Ui.dp(8));
        box.addView(lb);
        card.setBackground(Ui.round(t.sContainer, 20));
        card.setClipToOutline(true);
        box.addView(card, Ui.match());
        LinearLayout.LayoutParams lp = Ui.match();
        lp.bottomMargin = Ui.dp(22);
        box.setLayoutParams(lp);
        return box;
    }

    private View chevron() {
        return Ui.icon(act, R.drawable.ic_chevron_right, t.onSurfaceVariant, 20);
    }

    /** 列表行尾：当前方案的三色小样 + 箭头，一眼就能看出用的是哪套色。 */
    private View trailingDot() {
        LinearLayout row = Ui.row(act);
        int[] colors = Theme.paletteSwatches(sp().getInt(Store.K_PALETTE, 0), t.dark);
        for (int i = 0; i < colors.length; i++) {
            View dot = new View(act);
            dot.setBackground(Ui.roundStroke(colors[i], 6, Ui.alpha(t.onSurface, 0.18f), 0.8f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(12), Ui.dp(12));
            lp.leftMargin = Ui.dp(i == 0 ? 0 : 4);
            row.addView(dot, lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
        lp.leftMargin = Ui.dp(10);
        row.addView(Ui.icon(act, R.drawable.ic_chevron_right, t.onSurfaceVariant, 20), lp);
        return row;
    }

    private void pickPalette() {
        String[] items = new String[Theme.PALETTES];
        int[][] swatches = new int[Theme.PALETTES][];
        for (int i = 0; i < items.length; i++) {
            items[i] = Theme.paletteName(i);
            swatches[i] = Theme.paletteSwatches(i, t.dark);
        }
        Sheets.sheetSwatch(act, t, Lang.s("配色方案"), items, swatches, i -> {
            sp().edit().putInt(Store.K_PALETTE, i).apply();
            Theme.invalidate();
            if (cb != null) {
                cb.onChange();
            }
        });
    }

    private String darkName(int v) {
        if (v == Theme.DARK_LIGHT) {
            return Lang.s("浅色");
        }
        if (v == Theme.DARK_DARK) {
            return Lang.s("深色");
        }
        if (v == Theme.DARK_OLED) {
            return Lang.s("纯黑（OLED）");
        }
        return Lang.s("跟随系统");
    }

    private void pickDark() {
        String[] items = {Lang.s("跟随系统"), Lang.s("浅色"), Lang.s("深色"), Lang.s("纯黑（OLED）")};
        Sheets.sheet(act, t, Lang.s("深色模式"), items, null, i -> {
            sp().edit().putInt(Store.K_DARK, i).apply();
            Theme.invalidate();
            if (cb != null) {
                cb.onChange();
            }
        });
    }

    private String langName(int v) {
        if (v == Lang.ZH) {
            return Lang.s("简体中文");
        }
        if (v == Lang.TW) {
            return Lang.s("繁體中文");
        }
        if (v == Lang.EN) {
            return "English";
        }
        return Lang.s("跟随系统");
    }

    private void pickLang() {
        String[] items = {Lang.s("跟随系统"), Lang.s("简体中文"), Lang.s("繁體中文"), "English"};
        Sheets.sheet(act, t, Lang.s("语言"), items, null, i -> {
            sp().edit().putInt(Store.K_LANG, i).apply();
            Lang.init(i);
            Theme.invalidate();
            if (cb != null) {
                cb.onChange();
            }
        });
    }

    private void pickDelay() {
        final int[] vals = {1, 2, 3, 5};
        String[] items = {Lang.s("1 秒（最快）"), Lang.s("2 秒"), Lang.s("3 秒"), Lang.s("5 秒（更稳）")};
        Sheets.sheet(act, t, Lang.s("每个平台之间的间隔"), items, null, i -> {
            sp().edit().putInt(Store.K_DELAY, vals[i]).apply();
            if (delaySub != null) {
                Anim.textSwap(delaySub, Lang.f("%d 秒", vals[i]));
            }
        });
    }

    private void confirmCookies() {
        Sheets.alert(act, t, Lang.s("清除登录状态？"),
                Lang.s("所有平台都需要重新登录。签到记录会保留。"),
                Lang.s("清除"), () -> {
                    CookieManager cm = CookieManager.getInstance();
                    cm.removeAllCookies(null);
                    cm.flush();
                    WebStorage.getInstance().deleteAllData();
                    Store.clearAllCred(act);
                    if (cb != null) {
                        cb.toast(Lang.s("已清除登录状态"));
                    }
                }, Lang.s("取消"), null);
    }

    private void confirmHistory() {
        Sheets.alert(act, t, Lang.s("清空签到记录？"), Lang.s("只删除本机保存的日志。"),
                Lang.s("清空"), () -> {
                    Store.clearHistory(act);
                    if (cb != null) {
                        cb.toast(Lang.s("记录已清空"));
                    }
                }, Lang.s("取消"), null);
    }

    private void showAbout() {
        Sheets.alert(act, t, Lang.s("Agent 签到"),
                "v" + MainActivity.VERSION + "\n\n"
                        + Lang.s("把各家 Agent 平台的每日签到收进一个入口：登录一次并保存登录状态，"
                        + "之后点「签到」直接调用各平台官方接口。") + "\n\n"
                        + "GNU GPL v3.0 · Copyright © 2026 Lzyvd",
                Lang.s("好"), null, null, null);
    }

    /** 仓库地址 + 检查更新按钮。 */
    private View gitRow() {
        LinearLayout row = Ui.row(act);
        Ui.pad(row, 16, 12, 12, 12);
        row.setMinimumHeight(Ui.dp(68));
        row.setBackground(Ui.ripple(Ui.round(0x00000000, 0), Ui.alpha(t.onSurface, 0.10f)));

        row.addView(Ui.icon(act, R.drawable.ic_github, t.onSurfaceVariant, 22),
                new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));

        LinearLayout col = Ui.column(act);
        col.setPadding(Ui.dp(16), 0, 0, 0);
        col.addView(Ui.text(act, Lang.s("GitHub 仓库"), 15.5f, t.onSurface, false));
        TextView url = Ui.text(act, "github.com/" + Update.REPO, 12, t.onSurfaceVariant, false);
        url.setSingleLine(true);
        url.setEllipsize(android.text.TextUtils.TruncateAt.END);
        url.setPadding(0, Ui.dp(3), 0, 0);
        col.addView(url);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = Widgets.button(act, t, Lang.s("检查更新"), Widgets.TONAL, true, v -> checkUpdate());
        btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        Ui.pad(btn, 14, 0, 14, 0);
        btn.setMinWidth(Ui.dp(76));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(36));
        blp.leftMargin = Ui.dp(8);
        row.addView(btn, blp);

        row.setOnClickListener(v -> openUrl(Update.REPO_URL));
        return row;
    }

    private void checkUpdate() {
        if (cb != null) {
            cb.toast(Lang.s("正在检查更新…"));
        }
        Update.check((hasNew, tag, notes, url, err) -> {
            if (err != null && err.length() > 0) {
                Sheets.alert(act, t, Lang.s("检查失败"),
                        err + Lang.s("\n\n可以直接打开仓库查看最新版本。"),
                        Lang.s("打开 GitHub"), () -> openUrl(Update.REPO_URL), Lang.s("取消"), null);
                return;
            }
            if (!hasNew) {
                Sheets.alert(act, t, Lang.s("已是最新版本"),
                        Lang.f("当前 v%s，没有找到更新的发布版本。", MainActivity.VERSION),
                        Lang.s("好"), null, null, null);
                return;
            }
            String body = notes == null ? "" : notes.trim();
            if (body.length() > 320) {
                body = body.substring(0, 320) + "…";
            }
            String msg = body.length() > 0 ? body : Lang.s("有新版本可用。");
            Sheets.alert(act, t, Lang.f("发现新版本 %s", tag),
                    msg + Lang.s("\n\n当前版本 v") + MainActivity.VERSION,
                    Lang.s("前往下载"), () -> openUrl(url), Lang.s("稍后"), null);
        });
    }

    private void openUrl(String url) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(it);
        } catch (Exception e) {
            if (cb != null) {
                cb.toast(Lang.s("没有可用的浏览器"));
            }
        }
    }

    private void showExplain() {
        Sheets.alert(act, t, Lang.s("登录状态留在本机"),
                Lang.s("第一次使用某个平台时，点卡片进入登录页正常登录，然后按右上角「保存」。"
                        + "保存下来的是系统 WebView 的 Cookie 与页面里的登录令牌，只写在本机。\n\n"
                        + "点「签到」时，这些凭据只发回该平台自己的域名，不经过任何第三方服务器。"),
                Lang.s("明白了"), null, null, null);
    }
}

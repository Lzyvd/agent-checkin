package com.agentcheckin.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 设置：外观、签到行为、本地数据。 */
public class SettingsPage {

    public interface Callback {
        void onChange();

        void toast(String msg);
    }

    private final Activity act;
    private final Theme t;
    private final Callback cb;
    private final View view;
    private final LinearLayout body;

    public SettingsPage(Activity act, Theme t, Callback cb) {
        this.act = act;
        this.t = t;
        this.cb = cb;

        LinearLayout root = Ui.column(act);
        LinearLayout bar = Ui.row(act);
        Ui.pad(bar, 20, 16, 20, 6);
        bar.addView(Ui.text(act, "设置", 28, t.onSurface, true));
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

        this.view = root;
        build();
    }

    public View view() {
        return view;
    }

    private SharedPreferences sp() {
        return Store.prefs(act);
    }

    private void build() {
        body.removeAllViews();

        // 外观
        LinearLayout look = Ui.column(act);
        look.addView(Widgets.listItem(act, t, R.drawable.ic_palette, "配色方案",
                Theme.PALETTE_NAMES[Math.max(0, Math.min(3, sp().getInt(Store.K_PALETTE, 0)))],
                trailingDot(), v -> pickPalette()));
        look.addView(Widgets.divider(act, t));
        look.addView(Widgets.listItem(act, t, R.drawable.ic_bolt,
                "深色模式", darkName(sp().getInt(Store.K_DARK, 0)), chevron(), v -> pickDark()));
        body.addView(group("外观", look));

        // 签到
        LinearLayout engine = Ui.column(act);
        engine.addView(Widgets.listItem(act, t, R.drawable.ic_list_check, "一键签到间隔",
                sp().getInt(Store.K_DELAY, 2) + " 秒", chevron(), v -> pickDelay()));
        engine.addView(Widgets.divider(act, t));

        M3Switch sw = new M3Switch(act);
        sw.setColors(t.primary, t.sHighest, t.outline, t.onPrimary, t.outline);
        sw.setChecked(sp().getBoolean(Store.K_AUTO, true), false);
        sw.setOnClickListener(v -> {
            M3Switch s = (M3Switch) v;
            s.setChecked(!s.isChecked());
            sp().edit().putBoolean(Store.K_AUTO, s.isChecked()).apply();
        });
        engine.addView(Widgets.listItem(act, t, R.drawable.ic_bolt, "打开时提示签到",
                "启动后在首页显示今日未签数量", sw, null));
        body.addView(group("签到行为", engine));

        // 数据
        LinearLayout data = Ui.column(act);
        data.addView(Widgets.listItem(act, t, R.drawable.ic_cookie, "清除登录状态",
                "退出全部平台的网页登录", chevron(), v -> confirmCookies()));
        data.addView(Widgets.divider(act, t));
        data.addView(Widgets.listItem(act, t, R.drawable.ic_delete, "清空签到记录",
                "只删除本机日志", chevron(), v -> confirmHistory()));
        body.addView(group("数据与隐私", data));

        // 关于
        LinearLayout about = Ui.column(act);
        about.addView(gitRow());
        about.addView(Widgets.divider(act, t));
        about.addView(Widgets.listItem(act, t, R.drawable.ic_info, "关于 Agent 签到",
                "v" + MainActivity.VERSION + " · 纯本地 · 无第三方库", chevron(), v -> showAbout()));
        about.addView(Widgets.divider(act, t));
        about.addView(Widgets.listItem(act, t, R.drawable.ic_shield, "为什么能免登录签到",
                null, chevron(), v -> showExplain()));
        body.addView(group("关于", about));

        TextView foot = Ui.text(act,
                "本应用不含任何服务端，签到请求由手机直接发往各平台官方域名。\n"
                        + "Cookie 与令牌只保存在本机，不上传第三方；卸载应用即清除。",
                11, t.onSurfaceVariant, false);
        foot.setLineSpacing(Ui.dp(4), 1f);
        foot.setPadding(Ui.dp(6), Ui.dp(4), Ui.dp(6), 0);
        body.addView(foot);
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

    private View trailingDot() {
        LinearLayout row = Ui.row(act);
        View dot = new View(act);
        dot.setBackground(Ui.circle(t.primary));
        row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(12), Ui.dp(12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
        lp.leftMargin = Ui.dp(8);
        row.addView(Ui.icon(act, R.drawable.ic_chevron_right, t.onSurfaceVariant, 20), lp);
        return row;
    }

    private void pickPalette() {
        final int cur = sp().getInt(Store.K_PALETTE, 0);
        Sheets.sheet(act, t, "配色方案", Theme.PALETTE_NAMES, null, i -> {
            sp().edit().putInt(Store.K_PALETTE, i).apply();
            Theme.invalidate();
            if (cb != null) {
                cb.onChange();
            }
        });
    }

    private String darkName(int v) {
        if (v == 1) {
            return "浅色";
        }
        if (v == 2) {
            return "深色";
        }
        return "跟随系统";
    }

    private void pickDark() {
        String[] items = {"跟随系统", "浅色", "深色"};
        Sheets.sheet(act, t, "深色模式", items, null, i -> {
            sp().edit().putInt(Store.K_DARK, i).apply();
            Theme.invalidate();
            if (cb != null) {
                cb.onChange();
            }
        });
    }

    private void pickDelay() {
        final int[] vals = {1, 2, 3, 5};
        String[] items = {"1 秒（最快）", "2 秒", "3 秒", "5 秒（更稳）"};
        Sheets.sheet(act, t, "每个平台之间的间隔", items, null, i -> {
            sp().edit().putInt(Store.K_DELAY, vals[i]).apply();
            build();
        });
    }

    private void confirmCookies() {
        Sheets.alert(act, t, "清除登录状态？",
                "所有平台都需要重新登录。签到记录会保留。",
                "清除", () -> {
                    CookieManager cm = CookieManager.getInstance();
                    cm.removeAllCookies(null);
                    cm.flush();
                    WebStorage.getInstance().deleteAllData();
                    Store.clearAllCred(act);
                    if (cb != null) {
                        cb.toast("已清除登录状态");
                    }
                }, "取消", null);
    }

    private void confirmHistory() {
        Sheets.alert(act, t, "清空签到记录？", "只删除本机保存的日志。",
                "清空", () -> {
                    Store.clearHistory(act);
                    if (cb != null) {
                        cb.toast("记录已清空");
                    }
                }, "取消", null);
    }

    private void showAbout() {
        Sheets.alert(act, t, "Agent 签到",
                "版本 " + MainActivity.VERSION + "\n\n"
                        + "把各家 Agent 平台的每日签到收进一个入口：登录一次并保存登录状态，"
                        + "之后点「签到」直接调用各平台官方接口。\n\n"
                        + "体积不到 1 MB，无广告、无账号体系、无网络请求中转。\n\n"
                        + "许可证：GNU GPL v3.0\nCopyright © 2026 Lzyvd",
                "好", null, null, null);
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
        col.addView(Ui.text(act, "GitHub 仓库", 15.5f, t.onSurface, false));
        TextView url = Ui.text(act, "github.com/" + Update.REPO, 12, t.onSurfaceVariant, false);
        url.setSingleLine(true);
        url.setEllipsize(android.text.TextUtils.TruncateAt.END);
        url.setPadding(0, Ui.dp(3), 0, 0);
        col.addView(url);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = Widgets.button(act, t, "检查更新", Widgets.TONAL, true, v -> checkUpdate());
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
            cb.toast("正在检查更新…");
        }
        Update.check((hasNew, tag, notes, url, err) -> {
            if (err != null && err.length() > 0) {
                Sheets.alert(act, t, "检查失败", err + "\n\n可以直接打开仓库查看最新版本。",
                        "打开 GitHub", () -> openUrl(Update.REPO_URL), "取消", null);
                return;
            }
            if (!hasNew) {
                Sheets.alert(act, t, "已是最新版本",
                        "当前 v" + MainActivity.VERSION + "，没有找到更新的发布版本。",
                        "好", null, null, null);
                return;
            }
            String body = notes == null ? "" : notes.trim();
            if (body.length() > 320) {
                body = body.substring(0, 320) + "…";
            }
            String msg = body.length() > 0 ? body : "有新版本可用。";
            Sheets.alert(act, t, "发现新版本 " + tag,
                    msg + "\n\n当前版本 v" + MainActivity.VERSION,
                    "前往下载", () -> openUrl(url), "稍后", null);
        });
    }

    private void openUrl(String url) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(it);
        } catch (Exception e) {
            if (cb != null) {
                cb.toast("没有可用的浏览器");
            }
        }
    }

    private void showExplain() {
        Sheets.alert(act, t, "登录状态留在本机",
                "第一次使用某个平台时，点卡片进入登录页正常登录，然后按右上角「保存」。"
                        + "保存下来的是系统 WebView 的 Cookie 与页面里的登录令牌，只写在本机。\n\n"
                        + "点「签到」时，这些凭据只发回该平台自己的域名，不经过任何第三方服务器。",
                "明白了", null, null, null);
    }
}

package com.agentcheckin.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.LinkedHashSet;

/** 登录页：用户自己登录一次，App 只读取 WebView 里的 Cookie / 页面存储，不发往任何第三方。 */
public class CheckinWebActivity extends Activity {

    public static final String EXTRA_ID = "id";
    public static final String EXTRA_AUTO = "auto";
    public static final String EXTRA_SAVED = "saved";

    private Theme t;
    private Service s;
    private WebView web;
    private ProgressBar bar;
    private TextView tip;
    private TextView saveBtn;
    private boolean busy;
    private boolean saved;
    private boolean autoCaptured;
    private boolean pendingWebCheck;
    /** MiniMax 页面会自动轮询登录令牌，命中后自动保存并签到。 */
    private int mmTries;
    private final Handler h = new Handler(Looper.getMainLooper());
    /** 用同一个 Runnable 实例，才能被 removeCallbacks 真正取消。 */
    private final Runnable mmProbe = this::probeMm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Lang.init(this);
        Theme.invalidate();
        t = Theme.get(this);

        s = Store.findByKey(this, getIntent().getStringExtra(EXTRA_ID));
        if (s == null) {
            finish();
            return;
        }

        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(t.surface));
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(t.oled ? 0xFF000000 : 0);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!t.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);

        buildUi();
        web.loadUrl(s.loginUrl);
        Cred old = Store.cred(this, s.key());
        if (old.valid()) {
            tip.setText(Lang.f("已保存过登录状态（%s）。重新登录后点「保存登录状态」即可覆盖。",
                    Store.prettyTime(old.ts)));
        } else if (s.inst > 0) {
            // 同一平台的第二个账号共用浏览器存储，必须真的登进去再保存
            tip.setText(Lang.s("这是新增的账号，请先登录该账号再保存。"));
        }
    }

    private void buildUi() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(t.surface);
        root.setPadding(0, Ui.statusBarHeight(this), 0, 0);

        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(2), Ui.dp(4), Ui.dp(10), Ui.dp(4));
        top.addView(Widgets.iconButton(this, t, R.drawable.ic_back, t.onSurface,
                Lang.s("返回"), v -> closePage()));

        int iconRes = Repo.iconFor(s.id);
        if (iconRes != 0) {
            ImageView icon = Ui.image(this, iconRes, 30);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(30), Ui.dp(30));
            ilp.leftMargin = Ui.dp(2);
            ilp.rightMargin = Ui.dp(10);
            top.addView(icon, ilp);
        }

        LinearLayout col = Ui.column(this);
        String title = s.slot().length() > 0 ? s.name + " · " + s.slot() : s.name;
        TextView name = Ui.text(this, title, 15.5f, t.onSurface, true);
        TextView host = Ui.text(this, hostOf(s.loginUrl), 11, t.onSurfaceVariant, false);
        col.addView(name);
        col.addView(host);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(6);
        top.addView(col, clp);

        saveBtn = Widgets.button(this, t, Lang.s("保存"), Widgets.FILLED, true, v -> save());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(38));
        top.addView(saveBtn, blp);
        top.addView(Widgets.iconButton(this, t, R.drawable.ic_more, t.onSurface,
                Lang.s("更多"), v -> showMenu()));
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(60)));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setIndeterminateTintList(ColorStateList.valueOf(t.primary));
        bar.setVisibility(View.INVISIBLE);
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(3)));

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setSupportZoom(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        web.setBackgroundColor(t.dark ? 0xFF141218 : 0xFFFFFFFF);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                bar.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE);
            }
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                try {
                    // 尽早挂钩子：页面自己发请求时会把 Authorization 记下来，保存时一并带走
                    view.evaluateJavascript(Repo.HOOK_JS, null);
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                bar.setVisibility(View.INVISIBLE);
                if (pendingWebCheck) {
                    pendingWebCheck = false;
                    h.postDelayed(CheckinWebActivity.this::doWebCheck, 900);
                    return;
                }
                if (!saved && !busy) {
                    Cred old = Store.cred(CheckinWebActivity.this, s.key());
                    if (!old.valid()) {
                        tip.setText(Lang.s("还没保存过。登录成功后点右上角「保存」，之后就能一键签到。"));
                    }
                }
                if ("minimax".equals(s.id) && !saved) {
                    // 登录回到 agent.minimax.cn 后令牌才出现，这里自动等着捡
                    mmTries = 0;
                    h.removeCallbacks(mmProbe);
                    h.postDelayed(mmProbe, 1200);
                }
            }
        });

        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = Ui.row(this);
        bottom.setBackgroundColor(t.sContainer);
        bottom.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12) + Ui.navBarHeight(this));
        tip = Ui.text(this, Lang.s("在下方页面完成登录 → 点右上角「保存」→ 自动签到"),
                11.5f, t.onSurfaceVariant, false);
        tip.setMaxLines(3);
        bottom.addView(tip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bottom);

        setContentView(root);
    }

    private void save() {
        if (busy) {
            return;
        }
        busy = true;
        saveBtn.setEnabled(false);
        saveBtn.setAlpha(0.6f);
        tip.setText(Lang.s("正在读取 Cookie 与页面存储…"));

        web.evaluateJavascript(Repo.STORAGE_JS, value -> {
            JSONObject o = parse(value);
            JSONObject kv = o == null ? new JSONObject() : o.optJSONObject("kv");
            String hk = o == null ? "" : o.optString("hk", "");
            Cred c = new Cred();
            c.cookie = cookiesFor(s.loginUrl, s.apiHost);
            c.ts = System.currentTimeMillis();
            if (kv != null) {
                c.kv = kv;
            }
            if (hk.length() > 12 && hk.length() < 4096) {
                try {
                    c.kv.put("__ac_token", hk);
                } catch (Exception ignored) {
                }
            }
            if ("minimax".equals(s.id)) {
                // MiniMax 的令牌不一定能在通用存储里取准，这里再用固定键名读一次
                web.evaluateJavascript(Repo.MM_CRED_JS, mm -> {
                    mergeMinimax(c, parse(mm));
                    finishSave(c);
                });
            } else {
                finishSave(c);
            }
        });
    }

    /** 保存收尾：判空、落盘、立刻签到。 */
    private void finishSave(Cred c) {
        boolean mm = "minimax".equals(s.id);
        String dn = c.displayName();
        c.account = dn.length() > 0 ? dn : guessAccount(c);
        boolean empty = c.cookie.length() == 0 && c.kv.length() == 0;
        if (mm && c.kv.optString("mm_token", "").length() == 0) {
            // 没有令牌就一定签不了，不写「已登录」的假状态
            String url = web == null ? null : web.getUrl();
            if (url != null && url.indexOf("account.minimax") >= 0) {
                resetSave(Lang.s("请先在页面里完成登录（扫码或手机号），登录成功后再点「保存」。"));
            } else {
                resetSave(Lang.s("没读到 MiniMax 登录令牌，请回登录页重新登录并保存"));
            }
            return;
        }
        if (empty) {
            resetSave(Lang.s("还没读到登录状态：请先在页面里完成登录（扫码或手机号），再点保存。"));
            return;
        }
        Store.saveCred(this, s.key(), c);
        CookieManager.getInstance().flush();
        saved = true;
        h.postDelayed(this::runNow, 260);
    }

    private void resetSave(String msg) {
        busy = false;
        saveBtn.setEnabled(true);
        saveBtn.setAlpha(1f);
        tip.setText(msg);
    }

    /**
     * 把 MiniMax 页面里读到的令牌 / 用户 ID / 昵称写进凭据。
     * 用固定的 mm_ 前缀，之后按 id 取，不会被页面里别的键干扰。
     */
    private void mergeMinimax(Cred c, JSONObject m) {
        if (m == null) {
            return;
        }
        String token = m.optString("token", "").trim();
        if (token.length() < 16) {
            return;
        }
        try {
            c.kv.put("mm_token", token);
            String uid = m.optString("uid", "").trim();
            if (uid.length() > 0 && !"0".equals(uid)) {
                c.kv.put("mm_uid", uid);
            }
            String ticket = m.optString("ticket", "").trim();
            if (ticket.length() > 0) {
                c.kv.put("mm_ticket", ticket);
            }
            String name = m.optString("name", "").trim();
            if (name.length() > 0) {
                c.kv.put("mm_name", name);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * MiniMax 登录成功后会把令牌写进 localStorage 的 _token。
     * 这里在页面加载完成后轮询几次，读到就自动保存并签到，用户不用再点「保存」。
     */
    private void probeMm() {
        if (web == null || saved || busy) {
            return;
        }
        String url = web.getUrl();
        if (url == null || url.indexOf("agent.minimax.cn") < 0) {
            return;
        }
        web.evaluateJavascript(Repo.MM_CRED_JS, value -> {
            if (web == null || saved || busy) {
                return;
            }
            JSONObject m = parse(value);
            String token = m == null ? "" : m.optString("token", "").trim();
            if (token.length() >= 16) {
                Cred old = Store.cred(this, s.key());
                if (token.equals(old.kv.optString("mm_token", ""))) {
                    return;
                }
                autoSaveMm(m, !old.valid());
                return;
            }
            if (++mmTries <= 24) {
                h.postDelayed(mmProbe, 1500);
            }
        });
    }

    private void autoSaveMm(JSONObject m, boolean first) {
        busy = true;
        Cred c = new Cred();
        c.cookie = cookiesFor(s.loginUrl, s.apiHost);
        c.ts = System.currentTimeMillis();
        mergeMinimax(c, m);
        String name = m.optString("name", "").trim();
        c.account = name.length() > 0 ? name : "";
        Store.saveCred(this, s.key(), c);
        CookieManager.getInstance().flush();
        saved = true;
        saveBtn.setEnabled(false);
        saveBtn.setAlpha(0.6f);
        if (!first) {
            // 只是令牌刷新：静默更新，别把正在看页面的人弹出去
            busy = false;
            tip.setText(Lang.s("登录状态已更新"));
            return;
        }
        autoCaptured = true;
        tip.setText(Lang.s("已自动读取登录状态，正在签到…"));
        h.postDelayed(this::runNow, 200);
    }

    /** 保存完立刻跑一次签到，用户不用再回首页点一次。 */
    private void runNow() {
        if (Api.visitOnly(s)) {
            tip.setText(Lang.s("已保存。回到首页点「签到」即可打开页面领取。"));
            h.postDelayed(() -> closeWithAuto(true), 700);
            return;
        }
        if ("workbuddy".equals(s.id)) {
            tip.setText(Lang.s("已保存，正在核对登录状态…"));
            String url = web.getUrl();
            if (url == null || url.indexOf("workbuddy.cn") < 0) {
                pendingWebCheck = true;
                web.loadUrl("https://www.workbuddy.cn/");
                h.postDelayed(() -> {
                    if (pendingWebCheck) {
                        pendingWebCheck = false;
                        tip.setText(Lang.s("页面没能加载出来，请检查网络后重新打开这个平台。"));
                        busy = false;
                        saveBtn.setEnabled(true);
                        saveBtn.setAlpha(1f);
                    }
                }, 20000);
            } else {
                h.postDelayed(this::doWebCheck, 300);
            }
            return;
        }
        if (!autoCaptured) {
            tip.setText(Lang.s("已保存，正在签到…"));
        }
        final Cred c = Store.cred(this, s.key());
        new Thread(() -> {
            final Api.Out out = Api.run(s, c, true);
            Profile p = Api.profile(s, c);
            if (!p.empty()) {
                Store.saveProfile(this, s.key(), p);
            }
            h.post(() -> {
                s.lastStatus = out.status;
                s.lastTime = System.currentTimeMillis();
                s.lastMsg = out.msg;
                s.lastCredit = out.credit;
                Store.updateService(this, s);
                Store.addHistory(this, s, out.status, out.msg, out.credit);
                tip.setText(Lang.f("已保存 · %s", out.msg));
                h.postDelayed(() -> closeWithAuto(false), 900);
            });
        }).start();
    }

    /** WorkBuddy：借当前页面自己的登录态调签到接口。 */
    private void doWebCheck() {
        tip.setText(Lang.s("正在签到…"));
        WebCheckin.start(web, true, (status, msg, name, credit, earn) -> {
            Profile p = Store.profile(this, s.key());
            if (name != null && name.length() > 0) {
                p.name = name;
            }
            if (credit != null && credit.length() > 0) {
                p.credit = credit;
                p.unit = "积分";
            }
            p.ts = System.currentTimeMillis();
            if (!p.empty()) {
                Store.saveProfile(this, s.key(), p);
            }
            s.lastStatus = status;
            s.lastTime = System.currentTimeMillis();
            s.lastMsg = msg == null ? "" : msg;
            s.lastCredit = Math.max(0, earn);
            Store.updateService(this, s);
            Store.addHistory(this, s, status, msg, earn);
            tip.setText(Lang.f("已保存 · %s", msg));
            h.postDelayed(() -> closeWithAuto(false), 1100);
        });
    }

    private void closeWithAuto(boolean auto) {
        Intent data = new Intent();
        data.putExtra(EXTRA_ID, s.key());
        data.putExtra(EXTRA_AUTO, auto);
        setResult(RESULT_OK, data);
        finish();
    }

    private String cookiesFor(String... urls) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        CookieManager cm = CookieManager.getInstance();
        for (String u : urls) {
            if (u == null || u.length() == 0) {
                continue;
            }
            try {
                String c = cm.getCookie(u);
                if (c == null) {
                    continue;
                }
                for (String p : c.split(";")) {
                    String x = p.trim();
                    if (x.length() > 0) {
                        set.add(x);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String x : set) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(x);
        }
        return sb.toString();
    }

    private String guessAccount(Cred c) {
        String mail = c.find("email", "account", "userName", "nickname");
        if (mail.length() > 0 && mail.length() < 60) {
            return mail;
        }
        return "";
    }

    private void showMenu() {
        String[] items = {Lang.s("重新加载页面"), Lang.s("清除这个平台的登录状态"),
                Lang.s("清除全部登录状态")};
        int[] icons = {R.drawable.ic_refresh, R.drawable.ic_cookie, R.drawable.ic_delete};
        Sheets.sheet(this, t, s.name, items, icons, i -> {
            if (i == 0) {
                web.reload();
            } else if (i == 1) {
                Sheets.alert(this, t, Lang.s("清除登录状态？"),
                        Lang.s("会删除已保存的 Cookie 快照，下次需要重新登录。"),
                        Lang.s("清除"), () -> {
                            Store.clearCred(this, s.key());
                            s.lastStatus = Service.ST_NONE;
                            s.lastTime = 0L;
                            Store.updateService(this, s);
                            tip.setText(Lang.s("已清除该平台的登录状态"));
                        }, Lang.s("取消"), null);
            } else {
                Sheets.alert(this, t, Lang.s("清除全部登录状态？"),
                        Lang.s("所有平台都需要重新登录一次。"),
                        Lang.s("清除"), () -> {
                            Store.clearAllCred(this);
                            CookieManager cm = CookieManager.getInstance();
                            cm.removeAllCookies(null);
                            cm.flush();
                            tip.setText(Lang.s("已清除全部登录状态"));
                        }, Lang.s("取消"), null);
            }
        });
    }

    private static String hostOf(String url) {
        if (url == null) {
            return "";
        }
        try {
            String h = Uri.parse(url).getHost();
            return h == null ? "" : h;
        } catch (Exception e) {
            return "";
        }
    }

    private void closePage() {
        setResult(saved ? RESULT_OK : RESULT_CANCELED);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
        if (web != null) {
            web.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (web != null) {
            ViewGroup p = (ViewGroup) web.getParent();
            if (p != null) {
                p.removeView(web);
            }
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private static JSONObject parse(String raw) {
        if (raw == null || raw.length() == 0 || "null".equals(raw)) {
            return null;
        }
        try {
            Object v = new JSONTokener(raw).nextValue();
            String json = (v instanceof String) ? (String) v : raw;
            return new JSONObject(json);
        } catch (Exception e) {
            return null;
        }
    }
}

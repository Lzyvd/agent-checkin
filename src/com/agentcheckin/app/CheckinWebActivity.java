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

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

/** 登录页：用户自己登录一次，App 只读取 WebView 里的 Cookie / 页面存储，不发往任何第三方。 */
public class CheckinWebActivity extends Activity {

    public static final String EXTRA_ID = "id";
    public static final String EXTRA_AUTO = "auto";
    public static final String EXTRA_SAVED = "saved";
    /** true 表示「新建账号」：开一个完全干净的、未登录的页面。 */
    public static final String EXTRA_FRESH = "fresh";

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
    /** 这个页面是否从零开始（新建账号，或本来就没存过登录状态）。 */
    private boolean fresh;
    /** 用户是不是点了「增加账户」进来的。 */
    private boolean requestedFresh;
    /** 存储快照是否已经写回页面；只做一次，避免 reload 死循环。 */
    private boolean restored;
    /** MiniMax 页面会自动轮询登录令牌，命中后自动保存并签到。 */
    private int mmTries;
    private final Handler h = new Handler(Looper.getMainLooper());
    /** 用同一个 Runnable 实例，才能被 removeCallbacks 真正取消。 */
    private final Runnable mmProbe = this::probeMm;
    /** 打开时读到的旧凭据，用来回填 Cookie 与页面存储。 */
    private Cred snap = new Cred();
    /**
     * 这次会话里页面跳过的所有域。
     *
     * <p>登录一般要跳到 SSO（account. / login. / 第三方认证），真正决定登录态的那几个
     * Cookie 往往就挂在这些域上。以前保存时只按登录页那几个固定地址取，跳转域的
     * Cookie 全漏了，切回这个账号就变成未登录。这里把走过的域都记下来，保存时一起抓。
     */
    private final LinkedHashSet<String> visited = new LinkedHashSet<>();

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
        snap = Store.cred(this, s.key());
        requestedFresh = getIntent().getBooleanExtra(EXTRA_FRESH, false);
        // 没有存过登录状态时，一律当新账号处理：先清干净，免得把上一个号的号带进来
        fresh = requestedFresh || !snap.valid();
        startSession();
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

            /**
             * 平台常把登录页放在 window.open 里（一键登录、OAuth 都是这个套路）。
             * 不接管的话点下去没有任何反应，表现就是「登录按钮点不动」。
             * 这里把新窗口的地址直接在当前 WebView 打开，登录流程就能继续往下走。
             */
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                                          boolean isUserGesture, android.os.Message resultMsg) {
                WebView.HitTestResult r = view.getHitTestResult();
                String data = r == null ? null : r.getExtra();
                if (data != null && data.startsWith("http")) {
                    view.loadUrl(data);
                    return false;
                }
                final WebView tmp = new WebView(view.getContext());
                tmp.getSettings().setJavaScriptEnabled(true);
                tmp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        if (url != null && url.startsWith("http")) {
                            view.loadUrl(url);
                        }
                        tmp.destroy();
                        return true;
                    }
                });
                WebView.WebViewTransport tr = (WebView.WebViewTransport) resultMsg.obj;
                tr.setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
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
                String hv = Sessions.host(url);
                if (hv.length() > 0) {
                    visited.add(hv);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url != null && !url.startsWith("http")
                        && !url.startsWith("about:") && !url.startsWith("javascript:")) {
                    // weixin:// alipays:// mqqapi:// 这些在 WebView 里唤不起对应 App，
                    // 不放行会直接报 ERR_UNKNOWN_URL_SCHEME，看着像「点了没反应」
                    if (tip != null) {
                        tip.setText(Lang.s("这个登录方式要跳转到别的 App，内嵌页面打不开。请改用手机号 + 验证码登录。"));
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                bar.setVisibility(View.INVISIBLE);
                if (!restored && Sessions.sameSite(url, s.loginUrl)) {
                    // 页面已经把 JS 跑起来了，这里把保存过的 localStorage 写回去再刷一次
                    restored = true;
                    applyStorage();
                }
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

    /**
     * 打开这个账号的会话：先把 WebView 的 Cookie 全部清掉，再按需回填这个账号的快照。
     *
     * 这样做的好处：每个账号的 Cookie 都是自己的，互不覆盖；
     * 新建账号时清完就是干净的未登录页面，不会把上一个号带进去。
     */
    private void startSession() {
        busy = true;
        if (saveBtn != null) {
            saveBtn.setAlpha(0.6f);
        }
        tip.setText(fresh ? Lang.s("正在打开一个未登录的页面…")
                : Lang.s("正在恢复这个账号的登录状态…"));

        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        // 清空是异步的，必须等回调，否则回填的 Cookie 会被随后的清理一起抹掉
        CookieJar.clear(() -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (!fresh) {
                CookieJar.fill(snap, sessionUrls());
            }
            // 别的平台已保存的登录态也铺回来，各平台域名不同，可以同时在线
            CookieJar.fillOthers(CheckinWebActivity.this, s);
            CookieJar.flush();
            busy = false;
            if (saveBtn != null) {
                saveBtn.setAlpha(1f);
            }
            // setCookie 是异步写库的，稍等一下再发第一次请求，免得开头几个请求不带 Cookie
            h.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && web != null) {
                    web.loadUrl(s.loginUrl);
                }
            }, 80);
            if (fresh) {
                tip.setText(requestedFresh
                        ? Lang.s("这是新的空白页面，登录好这个账号再点「保存」。")
                        : Lang.s("还没有保存过登录状态，请在页面里登录。"));
            } else {
                tip.setText(Lang.f("已载入这个账号的登录状态（%s），可直接保存或更换。",
                        Store.prettyTime(snap.ts)));
            }
        }));
    }

    /**
     * 把页面存储写回 WebView。
     * 页面本身已经跑过一遍 JS，所以写完要刷一次，让它带着登录态重新初始化。
     */
    private void applyStorage() {
        final String js = Sessions.restoreJs(snap, fresh);
        try {
            web.evaluateJavascript(js, v -> {
                if (!fresh && !busy && tip != null && !saved) {
                    tip.setText(Lang.s("登录状态已载入，可直接签到或更换账号。"));
                }
            });
        } catch (Exception ignored) {
        }
    }

    /** 把当前 WebView 的 Cookie 按域名快照下来，一个账号存一份。 */
    private JSONArray snapshotJar() {
        return CookieJar.snapshot(sessionUrls());
    }

    /**
     * 需要取 / 回填 Cookie 的地址：登录页、签到页、接口域名，
     * 再加上主域与常见子域（SSO 一般挂在 account. 或 www. 上）。
     */
    private List<String> sessionUrls() {
        LinkedHashSet<String> set = new LinkedHashSet<>(
                Sessions.urls(s.loginUrl, s.checkinUrl, s.apiHost));
        for (String h : visited) {
            if (h.length() > 0) {
                set.add("https://" + h + "/");
            }
        }
        return new ArrayList<>(set);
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
            c.jar = snapshotJar();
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
        boolean empty = c.cookie.length() == 0 && c.kv.length() == 0 && c.jar.length() == 0;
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
            // 页面里另一个位置的令牌（user_detail_agent.token），签到时按 exp 挑新的用
            String alt = m.optString("token2", "").trim();
            if (alt.length() >= 16) {
                c.kv.put("mm_token_alt", alt);
            } else {
                c.kv.remove("mm_token_alt");
            }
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
            String uid = m == null ? "" : m.optString("uid", "").trim();
            // 只认「已拿到用户 ID」的页面：登录跳到一半时 _token 可能还是上一个会话的旧值，
            // 存下来就会出现「刚登录完就提示失效」。
            if (token.length() >= 16 && uid.length() > 0 && !"0".equals(uid)) {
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
        c.jar = snapshotJar();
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
        String[] items = {Lang.s("查看登录状态"), Lang.s("重新载入这个账号的登录状态"),
                Lang.s("重新加载页面"), Lang.s("清除这个账号的登录状态")};
        int[] icons = {R.drawable.ic_cookie, R.drawable.ic_shield, R.drawable.ic_refresh,
                R.drawable.ic_delete};
        Sheets.sheet(this, t, s.name, items, icons, i -> {
            if (i == 0) {
                showSession();
            } else if (i == 1) {
                // 页面被登出或跳到别处时，重新按快照铺一遍
                restored = false;
                startSession();
            } else if (i == 2) {
                web.reload();
            } else {
                Sheets.alert(this, t, Lang.s("清除这个账号的登录状态？"),
                        Lang.s("会删除已保存的 Cookie 与页面存储，下次需要重新登录。"),
                        Lang.s("清除"), () -> {
                            Store.clearCred(this, s.key());
                            snap = new Cred();
                            s.lastStatus = Service.ST_NONE;
                            s.lastTime = 0L;
                            Store.updateService(this, s);
                            tip.setText(Lang.s("已清除这个账号的登录状态"));
                        }, Lang.s("取消"), null);
            }
        });
    }

    /** 展示这个账号存下来的 Cookie，可复制（方便核对是不是同一个号）。 */
    private void showSession() {
        Cred c = Store.cred(this, s.key());
        LinearLayout box = Ui.column(this);

        box.addView(Ui.text(this, Lang.s("Cookie 与页面存储"), 16, t.onSurface, true));
        TextView meta = Ui.text(this, Lang.f("保存于 %s", Store.prettyTime(c.ts)),
                11.5f, t.onSurfaceVariant, false);
        meta.setPadding(0, Ui.dp(4), 0, Ui.dp(10));
        box.addView(meta);

        final StringBuilder raw = new StringBuilder();
        if (c.jar != null && c.jar.length() > 0) {
            for (int i = 0; i < c.jar.length(); i++) {
                JSONObject o = c.jar.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                raw.append(o.optString("u", "")).append('\n')
                        .append(o.optString("c", "")).append("\n\n");
            }
        } else if (c.cookie.length() > 0) {
            raw.append(c.cookie);
        }
        if (raw.length() == 0) {
            raw.append(Lang.s("这个账号还没有保存 Cookie。"));
        }

        TextView tv = Ui.text(this, raw.toString().trim(), 11, t.onSurfaceVariant, false);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setLineSpacing(Ui.dp(3), 1f);
        tv.setMaxLines(14);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(12));
        tv.setBackground(Ui.round(t.sContainer, 14));
        box.addView(tv, Ui.match());

        int ls = 0;
        java.util.Iterator<String> it = c.kv.keys();
        while (it.hasNext()) {
            if (it.next().startsWith("L:")) {
                ls++;
            }
        }
        TextView note = Ui.text(this, Lang.f("页面存储 %d 项 · 签到只在本机读取，不会上传", ls),
                11, t.onSurfaceVariant, false);
        note.setPadding(0, Ui.dp(10), 0, 0);
        box.addView(note);

        LinearLayout bar = Ui.row(this);
        bar.setGravity(android.view.Gravity.END);
        bar.setPadding(0, Ui.dp(12), 0, 0);
        bar.addView(Widgets.button(this, t, Lang.s("复制"), Widgets.TONAL, true, v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("cookie", raw.toString().trim()));
            tip.setText(Lang.s("已复制到剪贴板"));
        }));
        box.addView(bar);

        Sheets.panel(this, t, box);
    }

    private static String hostOf(String url) {
        return Sessions.host(url);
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

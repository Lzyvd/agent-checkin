package com.agentcheckin.app;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONTokener;

/** 内嵌页面：登录、校准签到页、手动兜底。 */
public class CheckinWebActivity extends Activity {

    public static final String EXTRA_ID = "id";
    public static final String EXTRA_AUTO = "auto";

    private Theme t;
    private Service s;
    private WebView web;
    private ProgressBar bar;
    private TextView tipText;
    private TextView tipAction;
    private boolean autoMode;
    private String lastAutoUrl;
    private int autoRuns;
    private boolean finishedOk;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Theme.invalidate();
        t = Theme.get(this);

        String id = getIntent().getStringExtra(EXTRA_ID);
        s = Store.find(this, id);
        if (s == null) {
            finish();
            return;
        }
        autoMode = getIntent().getBooleanExtra(EXTRA_AUTO, false);

        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!t.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);

        buildUi();
        String url = s.checkinUrl != null && s.checkinUrl.length() > 0 ? s.checkinUrl : s.loginUrl;
        web.loadUrl(url);
        if (autoMode) {
            tipText.setText("正在尝试自动签到，页面加载完成后会自动点击");
        }
    }

    private void buildUi() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(t.surface);
        root.setPadding(0, Ui.statusBarHeight(this), 0, 0);

        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(2), Ui.dp(4), Ui.dp(2), Ui.dp(4));
        top.addView(Widgets.iconButton(this, t, R.drawable.ic_back, t.onSurface, "返回", v -> closePage()));

        LinearLayout col = Ui.column(this);
        TextView name = Ui.text(this, s.name, 16, t.onSurface, true);
        TextView host = Ui.text(this, hostOf(s.checkinUrl), 11, t.onSurfaceVariant, false);
        col.addView(name);
        col.addView(host);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(6);
        top.addView(col, clp);

        top.addView(Widgets.iconButton(this, t, R.drawable.ic_more, t.onSurface, "更多", v -> showMenu()));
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
                if (p >= 100) {
                    bar.setVisibility(View.INVISIBLE);
                } else {
                    bar.setVisibility(View.VISIBLE);
                }
            }
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                bar.setVisibility(View.INVISIBLE);
                // 登录成功会跳转一次页面，这里允许自动重试，最多 3 次
                if (autoMode && !finishedOk && autoRuns < 3 && url != null && !url.equals(lastAutoUrl)) {
                    lastAutoUrl = url;
                    autoRuns++;
                    h.postDelayed(() -> runScript(false), 1200);
                }
            }
        });

        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout tip = Ui.row(this);
        tip.setBackgroundColor(t.sContainer);
        Ui.pad(tip, 16, 10, 8, 10);
        tipText = Ui.text(this, "登录后点右上角「运行签到脚本」，或直接在页面里手动签到", 11.5f,
                t.onSurfaceVariant, false);
        tipText.setMaxLines(2);
        tip.addView(tipText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tipAction = Widgets.button(this, t, "标记已签", Widgets.TONAL, true, v -> markOk("已手动标记为今日已签"));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(36));
        alp.leftMargin = Ui.dp(10);
        tip.addView(tipAction, alp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tip.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(8), Ui.dp(10) + Ui.navBarHeight(this));
        root.addView(tip, tlp);

        setContentView(root);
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

    private void runScript(boolean manual) {
        if (finishedOk) {
            return;
        }
        String js = (s.action == null || s.action.trim().isEmpty()) ? Repo.GENERIC_ACTION : s.action;
        tipText.setText("正在页面中查找签到按钮…");
        web.evaluateJavascript(js, value -> {
            boolean clicked = false;
            JSONObject o = parse(value);
            if (o != null) {
                clicked = o.optBoolean("c", false);
            }
            if (!clicked && manual) {
                tipText.setText("没找到签到按钮，请在页面里手动点一下，再按「标记已签」");
            }
            h.postDelayed(this::verify, 1700);
        });
    }

    private void verify() {
        web.evaluateJavascript(Repo.VERIFY_JS, value -> {
            JSONObject o = parse(value);
            String st = o == null ? "ERR" : o.optString("s", "ERR");
            if ("OK".equals(st)) {
                String m = o.optString("m", "已签到");
                markOk("检测到「" + m + "」，已记入今日记录");
            } else if ("LOGIN".equals(st)) {
                tipText.setText("还没有登录：请先在页面里登录，然后点右上角运行签到");
            } else {
                tipText.setText("未检测到签到结果。若页面已显示签到成功，请按「标记已签」");
            }
        });
    }

    private void markOk(String msg) {
        if (!finishedOk) {
            s.lastStatus = Service.ST_OK;
            s.lastTime = System.currentTimeMillis();
            Store.updateService(this, s);
            Store.addHistory(this, s, Service.ST_OK, msg);
            finishedOk = true;
        }
        tipText.setText(msg);
        tipAction.setText("完成");
        tipAction.setOnClickListener(v -> closePage());
        CookieManager.getInstance().flush();
    }

    private void showMenu() {
        String[] items = {"运行签到脚本", "用当前页作为签到页", "编辑签到脚本", "重新加载页面", "清除本站登录状态"};
        int[] icons = {R.drawable.ic_bolt, R.drawable.ic_bookmark, R.drawable.ic_edit,
                R.drawable.ic_refresh, R.drawable.ic_cookie};
        Sheets.sheet(this, t, s.name, items, icons, i -> {
            if (i == 0) {
                runScript(true);
            } else if (i == 1) {
                String u = web.getUrl();
                if (u != null && u.startsWith("http")) {
                    s.checkinUrl = u;
                    Store.updateService(this, s);
                    tipText.setText("已把当前页设为签到页，下次会直接打开这里");
                }
            } else if (i == 2) {
                Sheets.input(this, t, "签到脚本", "返回 JSON，例如 JSON.stringify({c:true})",
                        s.action, "保存", txt -> {
                            if (txt != null && txt.trim().length() > 0) {
                                s.action = txt;
                                Store.updateService(this, s);
                                tipText.setText("脚本已保存");
                            }
                        });
            } else if (i == 3) {
                web.reload();
            } else {
                Sheets.alert(this, t, "清除登录状态？", "该操作会让所有平台退出网页登录。",
                        "清除", () -> {
                            CookieManager cm = CookieManager.getInstance();
                            cm.removeAllCookies(null);
                            cm.flush();
                            web.reload();
                            tipText.setText("已清除登录状态");
                        }, "取消", null);
            }
        });
    }

    private void closePage() {
        setResult(RESULT_OK);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        setResult(RESULT_OK);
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

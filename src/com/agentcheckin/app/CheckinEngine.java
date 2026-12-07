package com.agentcheckin.app;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

/**
 * 隐藏 WebView 里复用已登录的 Cookie，按顺序把签到脚本打进目标页面。
 * 全程只在本机执行，不经过任何中转服务器。
 */
public class CheckinEngine {

    public interface Listener {
        void onStart(Service s);

        void onResult(Service s, int status, String msg);

        void onDone(int okCount, int total);
    }

    private final Activity act;
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final List<Service> queue = new ArrayList<>();
    private int idx;
    private int okCount;
    private boolean clicked;
    private Service current;
    private Listener listener;
    private int gapMs = 1200;

    private final Runnable timeoutR = () -> deliver(Service.ST_FAIL, "加载超时");

    private final Runnable verifyR = () -> {
        if (current == null) {
            return;
        }
        web.evaluateJavascript(Repo.VERIFY_JS, value -> {
            JSONObject o = parse(value);
            String s = o == null ? "ERR" : o.optString("s", "ERR");
            String m = o == null ? "" : o.optString("m", "");
            if ("OK".equals(s)) {
                deliver(Service.ST_OK, m.length() > 0 ? m : "签到成功");
            } else if ("LOGIN".equals(s)) {
                deliver(Service.ST_LOGIN, "需要登录");
            } else if (clicked) {
                deliver(Service.ST_OK, "已触发签到");
            } else {
                deliver(Service.ST_FAIL, "未找到签到入口");
            }
        });
    };

    private final Runnable actionR = () -> {
        if (current == null) {
            return;
        }
        String js = (current.action == null || current.action.trim().isEmpty())
                ? Repo.GENERIC_ACTION : current.action;
        web.evaluateJavascript(js, value -> {
            clicked = false;
            JSONObject o = parse(value);
            if (o != null) {
                clicked = o.optBoolean("c", false);
            }
            h.removeCallbacks(verifyR);
            h.postDelayed(verifyR, 1800);
        });
    };

    public CheckinEngine(Activity act) {
        this.act = act;
        this.web = new WebView(act);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadsImagesAutomatically(false);
        s.setBlockNetworkImage(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setUserAgentString(s.getUserAgentString());
        web.setBackgroundColor(0x00000000);
        web.setLayoutParams(new ViewGroup.LayoutParams(Ui.dp(360), Ui.dp(640)));
        web.setAlpha(0.01f);
        web.setClickable(false);
        web.setFocusable(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                h.removeCallbacks(actionR);
                h.postDelayed(actionR, 1400);
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                h.removeCallbacks(actionR);
                deliver(Service.ST_FAIL, "网络错误");
            }
        });
    }

    public boolean isBusy() {
        return current != null || idx < queue.size();
    }

    public WebView getView() {
        return web;
    }

    public void run(List<Service> list, int delayMs, Listener l) {
        cancel();
        queue.clear();
        for (Service s : list) {
            queue.add(s);
        }
        idx = 0;
        okCount = 0;
        listener = l;
        gapMs = Math.max(400, delayMs);
        loadNext();
    }

    public void cancel() {
        h.removeCallbacksAndMessages(null);
        web.stopLoading();
        queue.clear();
        idx = 0;
        current = null;
        listener = null;
    }

    public void destroy() {
        cancel();
        try {
            web.destroy();
        } catch (Exception ignored) {
        }
    }

    private void loadNext() {
        if (idx >= queue.size()) {
            int ok = okCount;
            int total = queue.size();
            current = null;
            if (listener != null) {
                listener.onDone(ok, total);
            }
            return;
        }
        current = queue.get(idx);
        clicked = false;
        h.removeCallbacks(timeoutR);
        h.postDelayed(timeoutR, 26000);
        if (listener != null) {
            listener.onStart(current);
        }
        try {
            web.stopLoading();
            if (current.checkinUrl == null || current.checkinUrl.trim().isEmpty()) {
                deliver(Service.ST_FAIL, "未设置签到页");
                return;
            }
            web.loadUrl(current.checkinUrl);
        } catch (Exception e) {
            deliver(Service.ST_FAIL, "无法打开页面");
        }
    }

    private void deliver(int status, String msg) {
        h.removeCallbacks(timeoutR);
        h.removeCallbacks(actionR);
        h.removeCallbacks(verifyR);
        if (current == null) {
            return;
        }
        Service s = current;
        s.lastStatus = status;
        s.lastTime = System.currentTimeMillis();
        Store.updateService(act, s);
        Store.addHistory(act, s, status, msg);
        if (status == Service.ST_OK || status == Service.ST_ALREADY) {
            okCount++;
        }
        if (listener != null) {
            listener.onResult(s, status, msg);
        }
        idx++;
        Service next = idx < queue.size() ? queue.get(idx) : null;
        if (next == null) {
            current = null;
            if (listener != null) {
                listener.onDone(okCount, queue.size());
            }
            return;
        }
        h.postDelayed(this::loadNext, gapMs);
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

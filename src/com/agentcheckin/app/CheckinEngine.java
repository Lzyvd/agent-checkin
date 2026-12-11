package com.agentcheckin.app;

import android.content.Context;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 签到执行器。
 * · 有直连接口的平台：后台线程带 Cookie / 令牌调官方 API，几十毫秒出结果；
 * · WorkBuddy：隐藏 WebView 停在官网，用页面自己的登录态执行签到脚本。
 */
public class CheckinEngine {

    public interface Listener {
        void onStart(Service s);

        void onResult(Service s, int status, String msg);

        void onDone(int okCount, int total);
    }

    private final Context act;
    private final WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    private final List<Service> queue = new ArrayList<>();
    private int idx;
    private int okCount;
    private Service current;
    private Listener listener;
    private int gapMs = 600;
    private boolean clicked;
    private boolean webStarted;
    /** 这个账号的页面签到脚本是否已经跑过，防止刷新兜底时重复执行。 */
    private boolean webRan;
    private boolean cancelled;

    public CheckinEngine(Context act) {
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
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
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
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                try {
                    // 页面加载一开始就挂上钩子，登录令牌随页面自己的请求一起被记下来
                    view.evaluateJavascript(Repo.HOOK_JS, null);
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (current == null) {
                    return;
                }
                if ("workbuddy".equals(current.id)) {
                    if (webStarted) {
                        return;
                    }
                    webStarted = true;
                    final Service s = current;
                    // localStorage / sessionStorage 是按域共享的，上一个账号留下的键会被这个账号读到，
                    // 所以先把页面存储整块换成这个账号自己的，再跑签到脚本。
                    applyStorage(s, () -> h.postDelayed(() -> {
                        if (current == s) {
                            runWebCheckin();
                        }
                    }, 1200));
                    return;
                }
                if (!Api.visitOnly(current)) {
                    return;
                }
                h.postDelayed(() -> {
                    if (current != null) {
                        web.evaluateJavascript(Repo.CLICK_JS, v -> {
                            JSONObject o = parse(v);
                            clicked = o != null && o.optBoolean("c", false);
                            h.postDelayed(CheckinEngine.this::verifyVisit, 1800);
                        });
                    }
                }, 4500);
            }
        });
    }

    public ViewGroup getView() {
        return web;
    }

    public boolean isBusy() {
        return current != null || idx < queue.size();
    }

    public void run(List<Service> list, int delayMs, Listener l) {
        cancel();
        cancelled = false;
        queue.clear();
        queue.addAll(list);
        idx = 0;
        okCount = 0;
        listener = l;
        gapMs = Math.max(200, delayMs);
        step();
    }

    public void cancel() {
        cancelled = true;
        h.removeCallbacksAndMessages(null);
        web.stopLoading();
        queue.clear();
        idx = 0;
        current = null;
        listener = null;
    }

    public void destroy() {
        cancel();
        pool.shutdownNow();
        try {
            web.destroy();
        } catch (Exception ignored) {
        }
    }

    /** 单个平台，给「卡片上的签到按钮」用。 */
    public void runOne(Service s, Listener l) {
        List<Service> one = new ArrayList<>();
        one.add(s);
        run(one, 0, l);
    }

    private void step() {
        if (cancelled) {
            return;
        }
        if (idx >= queue.size()) {
            finished();
            return;
        }
        current = queue.get(idx);
        clicked = false;
        webStarted = false;
        webRan = false;
        if (listener != null) {
            listener.onStart(current);
        }
        final Service s = current;
        if ("workbuddy".equals(s.id)) {
            webPage(s);
        } else if (Api.visitOnly(s)) {
            visit(s);
        } else {
            pool.execute(() -> {
                final Cred c = Store.cred(act, s.key());
                final Api.Out out = Api.run(s, c, true);
                Profile p = Api.profile(s, c);
                if (!p.empty()) {
                    Store.saveProfile(act, s.key(), p);
                }
                h.post(() -> {
                    if (!cancelled && current == s) {
                        deliver(out.status, out.msg, out.credit);
                    }
                });
            });
        }
    }

    // ---------- WorkBuddy：页面内签到 ----------

    private void webPage(final Service s) {
        h.postDelayed(() -> withSession(s, () -> {
            try {
                web.stopLoading();
                web.loadUrl("https://www.workbuddy.cn/");
            } catch (Exception e) {
                deliver(Service.ST_FAIL, Lang.s("页面打不开"), 0);
            }
        }), 120);
        h.postDelayed(() -> {
            if (current == s) {
                deliver(Service.ST_FAIL, Lang.s("页面加载超时，请检查网络"), 0);
            }
        }, 32000);
    }

    private void runWebCheckin() {
        final Service s = current;
        if (s == null || webRan) {
            return;
        }
        webRan = true;
        WebCheckin.start(web, true, (status, msg, name, credit, earn) -> {
            if (cancelled || current != s) {
                return;
            }
            Profile p = Store.profile(act, s.key());
            if (name != null && name.length() > 0) {
                p.name = name;
            }
            if (credit != null && credit.length() > 0) {
                p.credit = credit;
                p.unit = "积分";
            }
            p.ts = System.currentTimeMillis();
            if (!p.empty()) {
                Store.saveProfile(act, s.key(), p);
            }
            deliver(status, msg, earn);
        });
    }

    /**
     * 把这个账号保存的页面存储写回 WebView。
     *
     * 写回后如果和页面现有内容不一致，脚本会返回 1 并触发一次 reload；
     * 这里把 webStarted 放回 false，等刷新完的 onPageFinished 再走一遍
     * （第二次比对已经一致，不会再刷，直接往下签到）。
     */
    private void applyStorage(final Service s, final Runnable then) {
        if (current != s) {
            return;
        }
        try {
            web.evaluateJavascript(Sessions.restoreJs(Store.cred(act, s.key()), false), v -> {
                if (cancelled || current != s) {
                    return;
                }
                boolean reload = v != null && v.replace("\"", "").trim().equals("1");
                if (!reload) {
                    then.run();
                    return;
                }
                webStarted = false;
                h.postDelayed(() -> {
                    if (current != s) {
                        return;
                    }
                    try {
                        web.reload();
                    } catch (Exception e) {
                        then.run();
                    }
                }, 60);
                // 兜底：万一刷新没有回到 onPageFinished，也不要干等到超时
                h.postDelayed(() -> {
                    if (current == s && !webRan) {
                        runWebCheckin();
                    }
                }, 12000);
            });
        } catch (Exception e) {
            then.run();
        }
    }

    /**
     * 在加载页面前把这个账号的 Cookie 铺好。
     *
     * 每个账号的 Cookie 是分开存的，而 WebView 里只有一份；
     * 上一步可能刚清过会话，不铺回去就会以未登录状态打开。
     */
    private void withSession(final Service s, final Runnable then) {
        if (current != s) {
            return;
        }
        final Cred c = Store.cred(act, s.key());
        final java.util.List<String> urls = Sessions.urls(s.loginUrl, s.checkinUrl, s.apiHost);
        // 清空的回调不一定在主线程，统一转回来再动 WebView
        CookieJar.clear(() -> h.post(() -> {
            if (current != s) {
                return;
            }
            CookieJar.fill(c, urls);
            // 其它平台已经登录过的也留着，跑完这个号不会把别的平台踢下线
            CookieJar.fillOthers(act, s);
            CookieJar.flush();
            // setCookie 是异步写库的，稍等一下再发请求
            h.postDelayed(then, 80);
        }));
    }

    // ---------- 访问型平台 ----------

    private void visit(Service s) {
        if (s.checkinUrl == null || s.checkinUrl.length() == 0) {
            deliver(Service.ST_FAIL, Lang.s("没有配置页面地址"), 0);
            return;
        }
        h.postDelayed(() -> withSession(s, () -> {
            try {
                web.stopLoading();
                web.loadUrl(s.checkinUrl);
            } catch (Exception e) {
                deliver(Service.ST_FAIL, Lang.s("页面打不开"), 0);
            }
        }), 120);
        h.postDelayed(() -> {
            if (current == s) {
                verifyVisit();
            }
        }, 26000);
    }

    private void verifyVisit() {
        if (current == null) {
            return;
        }
        final Service s = current;
        web.evaluateJavascript(Repo.PROFILE_JS, pv -> {
            JSONObject po = parse(pv);
            if (po != null) {
                Profile p = Store.profile(act, s.key());
                String nm = po.optString("name", "");
                String cr = po.optString("credit", "");
                if (nm.length() > 0) {
                    p.name = nm;
                }
                if (cr.length() > 0) {
                    p.credit = cr;
                    p.unit = "积分";
                }
                p.ts = System.currentTimeMillis();
                Store.saveProfile(act, s.key(), p);
            }
            verifyPage(s);
        });
    }

    private void verifyPage(final Service s) {
        web.evaluateJavascript(Repo.VERIFY_JS, value -> {
            JSONObject o = parse(value);
            String st = o == null ? "ERR" : o.optString("s", "ERR");
            String m = o == null ? "" : o.optString("m", "");
            if ("OK".equals(st)) {
                deliver(Service.ST_OK, m.length() > 0
                        ? Lang.s("页面确认：") + m : Lang.s("页面已确认签到"), 0);
                return;
            }
            if ("LOGIN".equals(st)) {
                deliver(Service.ST_LOGIN, Lang.s("登录已失效，请重新登录"), 0);
                return;
            }
            if (clicked) {
                deliver(Service.ST_OK, Lang.s("已在页面触发签到"), 0);
            } else {
                deliver(Service.ST_FAIL, Lang.s("网页端没有签到入口，需在桌面端签到"), 0);
            }
        });
    }

    // ---------- 结果 ----------

    private void deliver(int status, String msg, int credit) {
        if (current == null) {
            return;
        }
        Service s = current;
        s.lastStatus = status;
        s.lastTime = System.currentTimeMillis();
        s.lastMsg = msg == null ? "" : msg;
        s.lastCredit = Math.max(0, credit);
        Store.updateService(act, s);
        Store.addHistory(act, s, status, msg, credit);
        if (status == Service.ST_OK || status == Service.ST_ALREADY) {
            okCount++;
        }
        if (listener != null) {
            listener.onResult(s, status, msg);
        }
        current = null;
        idx++;
        if (idx >= queue.size()) {
            finished();
        } else {
            h.postDelayed(this::step, gapMs);
        }
    }

    private void finished() {
        current = null;
        if (listener != null) {
            listener.onDone(okCount, queue.size());
        }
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

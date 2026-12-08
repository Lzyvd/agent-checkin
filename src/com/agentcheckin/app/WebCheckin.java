package com.agentcheckin.app;

import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;

import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * 在页面里跑签到脚本，再把结果拿回来。
 * 好处：请求由页面自己发出，Cookie、Bearer、签名头全都是站点原生那一套，不用在原生侧复现。
 */
public final class WebCheckin {

    public interface Cb {
        void onDone(int status, String msg, String name, String credit);
    }

    private static final int STEP_MS = 400;
    private static final int MAX_TRIES = 30;   // 约 12 秒

    private WebCheckin() {
    }

    /** web 必须已经停在该平台的页面上。 */
    public static void start(final WebView web, final boolean claim, final Cb cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        try {
            web.evaluateJavascript("try{window.__acr='';}catch(e){}", null);
            web.evaluateJavascript(Repo.wbScript(claim), null);
        } catch (Exception e) {
            cb.onDone(Service.ST_FAIL, "页面脚本执行失败", "", "");
            return;
        }
        poll(web, h, 0, cb);
    }

    private static void poll(final WebView web, final Handler h, final int n, final Cb cb) {
        if (n > MAX_TRIES) {
            cb.onDone(Service.ST_FAIL, "页面没有响应，请检查网络后重试", "", "");
            return;
        }
        h.postDelayed(() -> {
            try {
                web.evaluateJavascript("(function(){try{return window.__acr||'';}catch(e){return '';}})();",
                        v -> {
                            String raw = unquote(v);
                            if (raw.length() == 0) {
                                poll(web, h, n + 1, cb);
                                return;
                            }
                            JSONObject o = json(raw);
                            String s = o == null ? "" : o.optString("s", "");
                            String m = o == null ? "" : o.optString("m", "");
                            String name = o == null ? "" : o.optString("name", "");
                            String credit = o == null ? "" : o.optString("credit", "");
                            if ("ok".equals(s)) {
                                cb.onDone(Service.ST_OK,
                                        m.length() > 0 ? m : "签到成功", name, credit);
                            } else if ("already".equals(s)) {
                                cb.onDone(Service.ST_ALREADY,
                                        m.length() > 0 ? m : "今日已签到", name, credit);
                            } else if ("login".equals(s)) {
                                cb.onDone(Service.ST_LOGIN,
                                        m.length() > 0 ? m : "登录已失效，请重新登录", name, credit);
                            } else {
                                cb.onDone(Service.ST_FAIL,
                                        m.length() > 0 ? m : "签到失败", name, credit);
                            }
                        });
            } catch (Exception e) {
                cb.onDone(Service.ST_FAIL, "页面已关闭", "", "");
            }
        }, n == 0 ? 350 : STEP_MS);
    }

    /** evaluateJavascript 回传的是 JSON 字符串字面量，拆一层引号。 */
    private static String unquote(String raw) {
        if (raw == null || raw.length() == 0 || "null".equals(raw)) {
            return "";
        }
        try {
            Object v = new JSONTokener(raw).nextValue();
            return v instanceof String ? (String) v : raw;
        } catch (Exception e) {
            return raw;
        }
    }

    private static JSONObject json(String raw) {
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return null;
        }
    }
}

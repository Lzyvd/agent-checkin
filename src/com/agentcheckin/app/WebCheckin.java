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
        /**
         * @param status 见 {@link Service}
         * @param msg    已按当前语言拼好的结果文案
         * @param name   页面读到的昵称，可能为空
         * @param credit 账户剩余额度，可能为空
         * @param earn   本次到账积分，0 表示平台没返回
         */
        void onDone(int status, String msg, String name, String credit, int earn);
    }

    private static final int STEP_MS = 400;
    private static final int MAX_TRIES = 30;   // 约 12 秒

    private WebCheckin() {
    }

    /** web 必须已经停在该平台的页面上。 */
    public static void start(final WebView web, final boolean claim, final Cb cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        try {
            // 先挂 hook：页面自己发请求时会带上 Authorization，签到脚本才有令牌可用
            web.evaluateJavascript(Repo.HOOK_JS, null);
            web.evaluateJavascript("try{window.__acr='';}catch(e){}", null);
            web.evaluateJavascript(Repo.wbScript(claim), null);
        } catch (Exception e) {
            cb.onDone(Service.ST_FAIL, Lang.s("页面脚本执行失败"), "", "", 0);
            return;
        }
        poll(web, h, 0, cb);
    }

    private static void poll(final WebView web, final Handler h, final int n, final Cb cb) {
        if (n > MAX_TRIES) {
            cb.onDone(Service.ST_FAIL, Lang.s("页面没有响应，请检查网络后重试"), "", "", 0);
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
                            String why = o == null ? "" : o.optString("why", "");
                            String name = o == null ? "" : o.optString("name", "");
                            String credit = o == null ? "" : o.optString("credit", "");
                            int got = o == null ? 0 : o.optInt("got", 0);
                            int code = o == null ? 0 : o.optInt("code", 0);
                            int status;
                            String msg;
                            if ("ok".equals(s)) {
                                status = Service.ST_OK;
                                msg = got > 0
                                        ? Lang.f("签到成功，到账 %d 积分", got)
                                        : Lang.s("签到成功");
                            } else if ("already".equals(s)) {
                                status = Service.ST_ALREADY;
                                msg = Lang.s("今日已签到");
                            } else if ("login".equals(s)) {
                                status = Service.ST_LOGIN;
                                msg = "expired".equals(why)
                                        ? Lang.s("登录已失效，请重新登录 WorkBuddy")
                                        : Lang.s("没读到 WorkBuddy 的登录凭据，请在网页里确认已登录后重新保存");
                            } else {
                                status = Service.ST_FAIL;
                                if ("404".equals(why)) {
                                    msg = Lang.s("签到接口不存在（HTTP 404）");
                                } else if ("http".equals(why)) {
                                    msg = Lang.f("领取返回异常（HTTP %s）", code);
                                } else if ("code".equals(why)) {
                                    msg = Lang.f("领取失败 code=%d", code);
                                } else if ("net".equals(why)) {
                                    msg = Lang.s("领取请求失败，请检查网络");
                                } else {
                                    msg = Lang.s("页面脚本执行失败");
                                }
                            }
                            cb.onDone(status, msg, name, credit, got);
                        });
            } catch (Exception e) {
                cb.onDone(Service.ST_FAIL, Lang.s("页面已关闭"), "", "", 0);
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

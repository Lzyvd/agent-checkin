package com.agentcheckin.app;

import android.content.Context;
import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.List;

/**
 * WebView 的 Cookie 快照与回填。
 *
 * 多账号共存的关键就在这里：Cookie 是全局一份的，想按账号分开，
 * 只能存的时候按域拆开、用的时候先清空再铺回这个账号的那一份。
 */
public final class CookieJar {

    private CookieJar() {
    }

    /** 把当前 CookieManager 里这些地址的 Cookie 读出来，{u,c} 成对保存。 */
    public static JSONArray snapshot(List<String> urls) {
        JSONArray arr = new JSONArray();
        CookieManager cm = CookieManager.getInstance();
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        for (String u : urls) {
            try {
                String c = cm.getCookie(u);
                if (c != null && c.trim().length() > 0) {
                    map.put(u, c.trim());
                }
            } catch (Exception ignored) {
            }
        }
        for (java.util.Map.Entry<String, String> e : map.entrySet()) {
            try {
                JSONObject o = new JSONObject();
                o.put("u", e.getKey());
                o.put("c", e.getValue());
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        return arr;
    }

    /**
     * 把快照写回 CookieManager。
     * 老存档没有 jar 时，退化成把合并后的 Cookie 串按每个地址各写一次。
     */
    public static void fill(Cred c, List<String> urls) {
        if (c == null) {
            return;
        }
        CookieManager cm = CookieManager.getInstance();
        boolean any = false;
        if (c.jar != null && c.jar.length() > 0) {
            for (int i = 0; i < c.jar.length(); i++) {
                JSONObject o = c.jar.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String u = o.optString("u", "");
                String v = o.optString("c", "");
                if (u.length() == 0 || v.length() == 0) {
                    continue;
                }
                try {
                    cm.setCookie(u, v);
                    any = true;
                } catch (Exception ignored) {
                }
            }
        }
        if (!any && c.cookie.length() > 0) {
            for (String u : urls) {
                try {
                    cm.setCookie(u, c.cookie);
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * 清空之后，把「其它平台」已保存账号的 Cookie 一起铺回来。
     *
     * <p>WebView 的 Cookie 全局只有一份，之前每次打开页面都 removeAllCookies()，
     * 结果三个平台只能有一个在线：切到 Trae，WorkBuddy 的会话就被清掉了。
     * 它们的域名本来就不冲突，没有理由互相踢，这里把别家的那一份补回来。
     *
     * <p>同平台的其它账号不铺：Cookie 同名会互相覆盖，同平台仍然只能一个在线。
     */
    public static void fillOthers(Context c, Service cur) {
        if (c == null || cur == null) {
            return;
        }
        for (Service o : Store.services(c)) {
            if (o.key().equals(cur.key()) || o.id.equals(cur.id)) {
                continue;
            }
            Cred x = Store.cred(c, o.key());
            if (x == null || !x.valid()) {
                continue;
            }
            fill(x, Sessions.urls(o.loginUrl, o.checkinUrl, o.apiHost));
        }
    }

    /** 清空这个 App 的 WebView Cookie，清完再执行 after。 */
    public static void clear(final Runnable after) {
        final CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.removeAllCookies(done -> {
            if (after != null) {
                after.run();
            }
        });
    }

    public static void flush() {
        CookieManager.getInstance().flush();
    }
}

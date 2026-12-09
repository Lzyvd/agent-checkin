package com.agentcheckin.app;

import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 多账号会话隔离的纯逻辑部分：域名判断、Cookie 取样地址、页面存储回填脚本。
 *
 * 这里不碰 Android API，方便在电脑上直接跑用例验证。
 */
public final class Sessions {

    private Sessions() {
    }

    /** 取主机名，失败返回空串。 */
    public static String host(String url) {
        if (url == null || url.length() == 0) {
            return "";
        }
        try {
            String h = URI.create(url.trim()).getHost();
            return h == null ? "" : h;
        } catch (Exception e) {
            return "";
        }
    }

    /** 取主域：agent.minimax.cn → minimax.cn，兼容 com.cn / co.uk 这类两段后缀。 */
    public static String rootOf(String host) {
        if (host == null || host.length() == 0) {
            return "";
        }
        String[] p = host.split("\\.");
        if (p.length < 2) {
            return host;
        }
        int n = 2;
        if (p.length >= 3) {
            String last2 = p[p.length - 2] + "." + p[p.length - 1];
            if ("com.cn".equals(last2) || "net.cn".equals(last2) || "org.cn".equals(last2)
                    || "co.uk".equals(last2) || "co.jp".equals(last2) || "com.au".equals(last2)) {
                n = 3;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = p.length - n; i < p.length; i++) {
            if (sb.length() > 0) {
                sb.append('.');
            }
            sb.append(p[i]);
        }
        return sb.toString();
    }

    /** 是不是同一个站点（允许 www. / account. 这类子域跳转）。 */
    public static boolean sameSite(String a, String b) {
        String ha = host(a);
        String hb = host(b);
        if (ha.length() == 0 || hb.length() == 0) {
            return false;
        }
        return ha.equals(hb) || rootOf(ha).equals(rootOf(hb));
    }

    /**
     * 需要取 / 回填 Cookie 的地址：登录页、签到页、接口域名，
     * 再加上主域与常见子域（SSO 一般挂在 account. 或 www. 上）。
     */
    public static List<String> urls(String loginUrl, String checkinUrl, String apiHost) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        addUrl(set, loginUrl);
        addUrl(set, checkinUrl);
        addUrl(set, apiHost);
        String h = host(loginUrl);
        if (h.length() > 0) {
            addUrl(set, "https://" + h + "/");
            String root = rootOf(h);
            if (root.length() > 0 && !root.equals(h)) {
                addUrl(set, "https://" + root + "/");
                addUrl(set, "https://www." + root + "/");
                addUrl(set, "https://account." + root + "/");
            }
        }
        return new ArrayList<>(set);
    }

    private static void addUrl(Collection<String> set, String u) {
        if (u == null) {
            return;
        }
        String x = u.trim();
        if (x.length() == 0) {
            return;
        }
        if (!x.startsWith("http")) {
            x = "https://" + x;
        }
        set.add(x);
        String h = host(x);
        if (h.length() > 0) {
            // Cookie 的 path 默认是 /，补一个根地址才不会漏
            set.add("https://" + h + "/");
        }
    }

    /**
     * 生成「把快照写回页面」的脚本。
     *
     * 恢复时先看页面存储是否已经和快照一致：一致就什么都不做，避免多余的一次刷新；
     * 不一致就整块清空再写入 —— 只覆盖同名键的话，上一个账号留下的别的键会混进来。
     * fresh=true 时反过来：清空，保证新建账号打开的是真正未登录的页面。
     */
    public static String restoreJs(Cred c, boolean fresh) {
        JSONObject data = new JSONObject();
        JSONObject ls = new JSONObject();
        JSONObject ss = new JSONObject();
        try {
            if (!fresh && c != null) {
                java.util.Iterator<String> it = c.kv.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    String v = c.kv.optString(k, "");
                    if (v.length() == 0) {
                        continue;
                    }
                    if (k.startsWith("L:") && k.length() > 2) {
                        ls.put(k.substring(2), v);
                    } else if (k.startsWith("S:") && k.length() > 2) {
                        ss.put(k.substring(2), v);
                    }
                }
            }
            data.put("ls", ls);
            data.put("ss", ss);
            data.put("clean", fresh);
        } catch (Exception ignored) {
        }
        return "(function(){var d=" + data.toString() + ";"
                + "function same(){try{var a=0,b=0;"
                + "for(var k in d.ls){if(localStorage.getItem(k)!==d.ls[k])return false;a++;}"
                + "for(var k in d.ss){if(sessionStorage.getItem(k)!==d.ss[k])return false;b++;}"
                + "return localStorage.length===a&&sessionStorage.length===b;"
                + "}catch(e){return false;}}"
                + "var n=0;try{"
                + "if(d.clean){"
                + "n=(localStorage.length||sessionStorage.length)?1:0;"
                + "localStorage.clear();sessionStorage.clear();"
                + "}else if(!same()){"
                + "n=(localStorage.length||sessionStorage.length)?1:0;"
                + "localStorage.clear();sessionStorage.clear();"
                + "for(var k in d.ls){localStorage.setItem(k,d.ls[k]);n=1;}"
                + "for(var k in d.ss){sessionStorage.setItem(k,d.ss[k]);n=1;}"
                + "}"
                + "}catch(e){}"
                + "if(n){setTimeout(function(){location.reload();},40);}"
                + "return n;})();";
    }
}

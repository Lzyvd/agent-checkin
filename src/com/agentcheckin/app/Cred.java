package com.agentcheckin.app;

import org.json.JSONObject;

/** 一次登录态快照：Cookie 全量 + 页面里的 localStorage/sessionStorage 键值。只存本机。 */
public class Cred {

    /**
     * 合并后的一串 Cookie，只用于展示与老存档兼容。
     * 真正回填用的是下面的 jar：按域名分开存，才能把 Cookie 写到正确的域上。
     */
    public String cookie = "";
    /** Cookie 快照：[{"u":"https://a.com/","c":"k=v; k2=v2"}]，一个账号一份。 */
    public org.json.JSONArray jar = new org.json.JSONArray();
    public String account = "";
    public long ts = 0L;
    public JSONObject kv = new JSONObject();

    public Cred() {
    }

    public boolean valid() {
        // jar 是真正用来回填的 Cookie；只看 cookie/kv 会把「只存到域名 Cookie」的账号误判成未登录
        return ts > 0 && (cookie.length() > 0 || kv.length() > 0 || jar.length() > 0);
    }

    public int ageDays() {
        if (ts <= 0) {
            return 999;
        }
        return (int) ((System.currentTimeMillis() - ts) / 86400000L);
    }

    /** 按 key 精确或包含匹配取值；值本身是 JSON 时会继续往里找一层。 */
    public String find(String... keys) {
        for (String k : keys) {
            String v = raw(k);
            if (v != null && v.length() > 0) {
                return v;
            }
        }
        for (String k : keys) {
            String lk = k.toLowerCase();
            java.util.Iterator<String> it = kv.keys();
            while (it.hasNext()) {
                String key = it.next();
                if (key.toLowerCase().contains(lk)) {
                    String v = kv.optString(key, "");
                    if (v.length() > 0) {
                        return v;
                    }
                }
            }
        }
        for (String k : keys) {
            java.util.Iterator<String> it = kv.keys();
            while (it.hasNext()) {
                String key = it.next();
                String v = kv.optString(key, "");
                if (v.startsWith("{")) {
                    String deep = scan(v, k, 0);
                    if (deep.length() > 0) {
                        return deep;
                    }
                }
            }
        }
        return "";
    }

    /** 在 JSON 文本里递归找目标键（最多 4 层）。 */
    private static String scan(String json, String key, int depth) {
        if (depth > 4 || json == null || json.length() == 0) {
            return "";
        }
        try {
            JSONObject o = new JSONObject(json);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.equalsIgnoreCase(key)
                        || k.toLowerCase().contains(key.toLowerCase())) {
                    Object v = o.opt(k);
                    if (v instanceof String && ((String) v).length() > 0) {
                        return (String) v;
                    }
                }
            }
            it = o.keys();
            while (it.hasNext()) {
                Object v = o.opt(it.next());
                if (v instanceof JSONObject) {
                    String r = scan(v.toString(), key, depth + 1);
                    if (r.length() > 0) {
                        return r;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String raw(String k) {
        String v = kv.optString(k, "");
        if (v.startsWith("L:") || v.startsWith("S:")) {
            v = v.substring(2);
        }
        return v;
    }

    /** 从全部值里找一个最像令牌的字符串（JWT 优先，其次长度 >= 24 的串）。 */
    public String anyToken() {
        String jwt = null;
        String longOne = null;
        java.util.Iterator<String> it = kv.keys();
        while (it.hasNext()) {
            String k = it.next();
            String v = kv.optString(k, "");
            if (v.length() > 8000) {
                continue;
            }
            if (v.startsWith("eyJ") && v.indexOf('.') > 20) {
                if (jwt == null || v.length() > jwt.length()) {
                    jwt = v;
                }
            } else if (v.length() >= 24 && v.length() <= 4096
                    && v.matches("[A-Za-z0-9._\\-]+")
                    && k.toLowerCase().matches(".*(token|auth|jwt|ticket|session|credential).*")) {
                if (longOne == null || v.length() > longOne.length()) {
                    longOne = v;
                }
            }
        }
        if (jwt != null) {
            return jwt;
        }
        return longOne == null ? "" : longOne;
    }

    /**
     * 从页面存储里推断「这个人叫什么」。
     * 顺序：常见昵称键 → 嵌套 JSON → JWT 载荷里的 email/name → 保存时记下的 account。
     */
    public String displayName() {
        String[] keys = {"nickname", "nickName", "displayName", "display_name",
                "username", "userName", "user_name", "preferred_username",
                "accountName", "account_name", "email", "mail",
                "mobile", "phone", "uin", "account"};
        for (String k : keys) {
            String v = valueOf(k);
            if (looksLikeName(v)) {
                return trim(v);
            }
        }
        String jwt = jwtName();
        if (looksLikeName(jwt)) {
            return trim(jwt);
        }
        if (looksLikeName(account)) {
            return trim(account);
        }
        return "";
    }

    /** 精确键名优先，其次是 JSON 文本里的同名键。 */
    private String valueOf(String key) {
        java.util.Iterator<String> it = kv.keys();
        while (it.hasNext()) {
            String k = it.next();
            String bare = k.length() > 2 && (k.charAt(0) == 'L' || k.charAt(0) == 'S')
                    && k.charAt(1) == ':' ? k.substring(2) : k;
            if (!bare.equalsIgnoreCase(key)) {
                continue;
            }
            String v = kv.optString(k, "");
            if (v.length() > 0 && v.charAt(0) != '{' && v.charAt(0) != '[') {
                return v;
            }
        }
        it = kv.keys();
        while (it.hasNext()) {
            String v = kv.optString(it.next(), "");
            if (v.startsWith("{")) {
                String deep = scanExact(v, key, 0);
                if (deep.length() > 0) {
                    return deep;
                }
            }
        }
        return "";
    }

    private static String scanExact(String json, String key, int depth) {
        if (depth > 4 || json == null || json.length() == 0) {
            return "";
        }
        try {
            JSONObject o = new JSONObject(json);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.equalsIgnoreCase(key)) {
                    Object v = o.opt(k);
                    if (v instanceof String || v instanceof Number) {
                        String s = String.valueOf(v);
                        if (s.length() > 0 && !"null".equalsIgnoreCase(s)) {
                            return s;
                        }
                    }
                }
            }
            it = o.keys();
            while (it.hasNext()) {
                Object v = o.opt(it.next());
                if (v instanceof JSONObject) {
                    String r = scanExact(v.toString(), key, depth + 1);
                    if (r.length() > 0) {
                        return r;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /** 很多平台把 JWT 直接放在 localStorage，载荷里通常有 email / name。 */
    private String jwtName() {
        java.util.Iterator<String> it = kv.keys();
        while (it.hasNext()) {
            String v = kv.optString(it.next(), "");
            if (v.length() < 24 || !v.startsWith("eyJ") || v.indexOf('.') < 20) {
                continue;
            }
            String claims = jwtPayload(v);
            if (claims == null) {
                continue;
            }
            for (String k : new String[]{"email", "preferred_username", "name", "nickname", "username"}) {
                String hit = scanExact(claims, k, 0);
                if (looksLikeName(hit)) {
                    return hit;
                }
            }
        }
        return "";
    }

    private static String jwtPayload(String token) {
        try {
            int a = token.indexOf('.');
            int b = token.indexOf('.', a + 1);
            if (a < 0 || b < 0) {
                return null;
            }
            String part = token.substring(a + 1, b);
            byte[] raw = android.util.Base64.decode(part,
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING
                            | android.util.Base64.NO_WRAP);
            String json = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
            return json.startsWith("{") ? json : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean looksLikeName(String v) {
        if (v == null) {
            return false;
        }
        String s = v.trim();
        if (s.length() < 2 || s.length() > 64) {
            return false;
        }
        String lower = s.toLowerCase();
        if (lower.equals("null") || lower.equals("undefined") || lower.equals("true")
                || lower.equals("false") || s.startsWith("{") || s.startsWith("[")
                || s.startsWith("http") || s.contains("<") || s.contains("。")) {
            return false;
        }
        return true;
    }

    private static String trim(String v) {
        String s = v == null ? "" : v.trim();
        return s.length() > 64 ? s.substring(0, 64) : s;
    }

    /** 取嵌套 JSON 里的字段，例如 {"user":{"id":1}} 取 user.id。 */
    public String deep(String jsonKey, String path) {
        try {
            JSONObject o = new JSONObject(kv.optString(jsonKey, "{}"));
            String[] parts = path.split("\\.");
            Object cur = o;
            for (String p : parts) {
                if (!(cur instanceof JSONObject)) {
                    return "";
                }
                cur = ((JSONObject) cur).opt(p);
            }
            return cur == null ? "" : String.valueOf(cur);
        } catch (Exception e) {
            return "";
        }
    }

    public String toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("cookie", cookie);
            o.put("account", account);
            if (jar != null && jar.length() > 0) {
                o.put("jar", jar);
            }
            o.put("ts", ts);
            o.put("kv", kv);
        } catch (Exception ignored) {
        }
        return o.toString();
    }

    public static Cred fromJson(String raw) {
        Cred c = new Cred();
        if (raw == null || raw.length() == 0) {
            return c;
        }
        try {
            JSONObject o = new JSONObject(raw);
            c.cookie = o.optString("cookie", "");
            org.json.JSONArray jar = o.optJSONArray("jar");
            if (jar != null) {
                c.jar = jar;
            }
            c.account = o.optString("account", "");
            c.ts = o.optLong("ts", 0L);
            JSONObject kv = o.optJSONObject("kv");
            if (kv != null) {
                c.kv = kv;
            }
        } catch (Exception ignored) {
        }
        return c;
    }
}

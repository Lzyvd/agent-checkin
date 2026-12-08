package com.agentcheckin.app;

import org.json.JSONObject;

/** 一次登录态快照：Cookie 全量 + 页面里的 localStorage/sessionStorage 键值。只存本机。 */
public class Cred {

    public String cookie = "";
    public String account = "";
    public long ts = 0L;
    public JSONObject kv = new JSONObject();

    public Cred() {
    }

    public boolean valid() {
        return ts > 0 && (cookie.length() > 0 || kv.length() > 0);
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

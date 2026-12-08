package com.agentcheckin.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 各平台的签到协议。全部是本机直连官方域名：
 * 只把用户自己登录得到的 Cookie / 令牌发回给该平台，没有第三方服务器参与。
 *
 * 接口来源（2026-12 实测）：
 *  · WorkBuddy  POST copilot.tencent.com/v2/billing/meter/{checkin-activity-status,daily-checkin}
 *  · Trae       POST api.trae.cn/trae/api/v2/ug/checkin_credits/{status,claim}
 *  · Qoder      GET  openapi.qoder.com.cn/sash/api/v1/me/campaigns + POST /{id}/claim
 *  · MiniMax    GET|POST agent.minimax.cn/minimax-cloud/api/v1/signin/{status,claim}（MD5 签名）
 *  · 千问办公 / 豆包工作：没有可直连的领取接口，签到动作就是「打开页面」，由页面自身完成发放
 */
public final class Api {

    public static class Out {
        public final int status;
        public final String msg;

        Out(int status, String msg) {
            this.status = status;
            this.msg = msg;
        }
    }

    private static Out ok(String m) {
        return new Out(Service.ST_OK, m);
    }

    private static Out already(String m) {
        return new Out(Service.ST_ALREADY, m);
    }

    private static Out fail(String m) {
        return new Out(Service.ST_FAIL, m);
    }

    private static Out login(String m) {
        return new Out(Service.ST_LOGIN, m);
    }

    private Api() {
    }

    /** 平台是否只能靠「访问页面」完成。 */
    public static boolean visitOnly(Service s) {
        return s == null || s.mode == null || !"api".equals(s.mode);
    }

    public static Out run(Service s, Cred c, boolean claim) {
        if (c == null || !c.valid()) {
            return login("未保存登录状态");
        }
        if ("trae".equals(s.id)) {
            return trae(s, c, claim);
        }
        if ("qoder".equals(s.id)) {
            return qoder(s, c, claim);
        }
        if ("workbuddy".equals(s.id)) {
            return workbuddy(s, c, claim);
        }
        if ("minimax".equals(s.id)) {
            return minimax(s, c, claim);
        }
        return fail("该平台没有直连接口");
    }

    // ---------------- Trae ----------------

    private static Out trae(Service s, Cred c, boolean claim) {
        String token = c.find("Cloud-IDE-Token", "cloud-ide-token", "accessToken", "token");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        Map<String, String> h = Http.head();
        if (token.length() > 0) {
            h.put("Authorization", "Cloud-IDE-JWT " + token);
        }
        h.put("X-User-Region", "CN");
        h.put("Content-Type", "application/json");
        h.put("Origin", "https://www.trae.cn");
        h.put("Referer", "https://www.trae.cn/");

        Http.R r = Http.req(s.apiHost + "/trae/api/v2/ug/checkin_credits/status",
                "POST", c.cookie, h, "{}");
        if (r.code == -1) {
            return fail("网络不通：" + r.body);
        }
        JSONObject j = r.json();
        if (j == null) {
            return fail("接口返回异常（HTTP " + r.code + "）");
        }
        int code = j.optInt("code", -1);
        if (r.code == 401 || r.code == 403 || code == 1001) {
            return login(token.length() == 0
                    ? "没读到 Trae 登录令牌，请回登录页重新登录并保存"
                    : "登录已失效，请重新登录 Trae");
        }
        if (code != 0) {
            return fail(j.optString("message", "接口返回 code=" + code));
        }
        if (!j.optBoolean("enable", true)) {
            return fail("Trae 当前没有开放签到活动");
        }
        int credits = j.optInt("credits", -1);
        String tail = credits >= 0 ? "（当前 " + credits + " 积分）" : "";
        if (j.optBoolean("checked_in", false)) {
            return already("今日已签到" + tail);
        }
        if (!claim) {
            return new Out(Service.ST_NONE, "今日未签" + tail);
        }
        Http.R r2 = Http.req(s.apiHost + "/trae/api/v2/ug/checkin_credits/claim",
                "POST", c.cookie, h, "{}");
        JSONObject j2 = r2.json();
        if (j2 == null) {
            return fail("领取返回异常（HTTP " + r2.code + "）");
        }
        if (j2.optInt("code", -1) == 0) {
            JSONObject d = j2.optJSONObject("data");
            int got = d == null ? -1 : d.optInt("credits", -1);
            return ok(got > 0 ? "签到成功，到账 " + got + " 积分" : "签到成功" + tail);
        }
        return fail(j2.optString("message", "领取失败"));
    }

    // ---------------- Qoder ----------------

    private static Out qoder(Service s, Cred c, boolean claim) {
        String token = c.find("token", "access_token", "Authorization");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        // 网页版走同源 Cookie 鉴权；桌面端接口走 openapi + Bearer。两个都试。
        String[] hosts = {"https://qoder.com", "https://openapi.qoder.com.cn"};
        Http.R r = null;
        JSONObject j = null;
        String base = "";
        for (int i = 0; i < hosts.length; i++) {
            Map<String, String> h = Http.head();
            h.put("Cosy-ClientType", "10");
            h.put("Cosy-Version", "0.3.4");
            h.put("Origin", "https://qoder.com");
            h.put("Referer", "https://qoder.com/");
            if (i == 1 && token.length() > 0) {
                h.put("Authorization", "Bearer " + token);
            }
            r = Http.req(hosts[i] + "/sash/api/v1/me/campaigns", "GET", c.cookie, h, null);
            if (r.code == 200) {
                j = r.json();
                if (j != null) {
                    base = hosts[i];
                    break;
                }
            }
            if (r.code != 401 && r.code != 403 && r.code != 404) {
                break;
            }
        }
        if (j == null) {
            if (r != null && (r.code == 401 || r.code == 403)) {
                return login("Qoder 登录已失效，请回登录页重新登录并保存");
            }
            return fail("接口返回异常（HTTP " + (r == null ? "-" : r.code) + "）");
        }
        JSONArray arr = j.optJSONArray("campaigns");
        if (arr == null) {
            JSONObject d = j.optJSONObject("data");
            arr = d == null ? null : d.optJSONArray("campaigns");
        }
        if (arr == null) {
            return fail("Qoder 未返回活动列表");
        }
        int claimable = 0;
        int claimed = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String st = o.optString("claimStatus", "");
            String type = o.optString("actionType", "");
            if ("CLAIMED".equals(st)) {
                claimed++;
            }
            if ("CLAIMABLE".equals(st) && (type.length() == 0 || "CLAIM_BENEFIT".equals(type))) {
                claimable++;
                if (claim) {
                    Map<String, String> h = Http.head();
                    h.put("Cosy-ClientType", "10");
                    h.put("Cosy-Version", "0.3.4");
                    h.put("Origin", "https://qoder.com");
                    h.put("Referer", "https://qoder.com/");
                    if ("https://openapi.qoder.com.cn".equals(base) && token.length() > 0) {
                        h.put("Authorization", "Bearer " + token);
                    }
                    Http.R rc = Http.req(base + "/sash/api/v1/me/campaigns/"
                            + o.optString("campaignId") + "/claim", "POST", c.cookie, h, "");
                    JSONObject jc = rc.json();
                    if (jc != null && "CLAIMED".equals(jc.optString("status"))) {
                        JSONObject b = jc.optJSONObject("benefit");
                        int amt = b == null ? 0 : b.optInt("amount", 0);
                        boolean replayed = jc.optBoolean("replayed", false);
                        return replayed
                                ? already("今日已领取" + (amt > 0 ? "（" + amt + " Credits）" : ""))
                                : ok("签到成功" + (amt > 0 ? "，到账 " + amt + " Credits" : ""));
                    }
                }
            }
        }
        if (claimable == 0) {
            return claimed > 0 ? already("今日已签到") : fail("当前没有可领取的活动");
        }
        return new Out(Service.ST_NONE, "有 " + claimable + " 项可领取");
    }

    // ---------------- WorkBuddy ----------------

    private static Out workbuddy(Service s, Cred c, boolean claim) {
        String token = c.find("accessToken", "access_token", "token");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        String uid = c.find("userId", "user_id", "uid");
        if (uid.length() == 0) {
            uid = c.deep("user", "id");
        }
        String domain = c.find("domain");

        // 网页版走同源 /billing/meter/*（Cookie 鉴权），桌面端走 copilot.tencent.com + Bearer。
        String[][] hosts = {
                {"https://www.workbuddy.cn", "/billing/meter/"},
                {"https://copilot.tencent.com", "/v2/billing/meter/"},
                {"https://copilot.tencent.com", "/billing/meter/"}
        };
        Http.R r = null;
        JSONObject j = null;
        String base = "";
        String prefix = "";
        for (String[] hh : hosts) {
            Map<String, String> h = heads(token, uid, domain, hh[0]);
            r = Http.req(hh[0] + hh[1] + "checkin-status", "POST", c.cookie, h, "{}");
            if (r.code == 200) {
                j = r.json();
                if (j != null) {
                    base = hh[0];
                    prefix = hh[1];
                    break;
                }
            }
            if (r.code != 401 && r.code != 403 && r.code != 404) {
                break;
            }
        }
        if (j == null) {
            if (r != null && (r.code == 401 || r.code == 403)) {
                return login("WorkBuddy 登录已失效，请回登录页重新登录并保存");
            }
            return fail("接口返回异常（HTTP " + (r == null ? "-" : r.code) + "）");
        }
        if (j.optInt("code", 0) != 0) {
            return fail(j.optString("msg", "接口返回 code=" + j.optInt("code", -1)));
        }
        JSONObject d = j.optJSONObject("data");
        if (d == null) {
            d = j;
        }
        if (d.has("active") && !d.optBoolean("active", true)) {
            return fail("WorkBuddy 签到活动未开启");
        }
        int today = d.optInt("today_credit", d.optInt("todayCredits", 0));
        int streak = d.optInt("streak_days", d.optInt("streakDays", 0));
        String tail = today > 0 ? "（今日 " + today + " 积分" : "";
        if (streak > 0) {
            tail += (today > 0 ? "，" : "（") + "连签 " + streak + " 天";
        }
        tail = tail.length() > 0 ? tail + "）" : "";
        boolean done = d.optBoolean("today_checked_in", d.optBoolean("todayCheckedIn", false));
        if (done) {
            return already("今日已签到" + tail);
        }
        if (!claim) {
            return new Out(Service.ST_NONE, "今日未签" + tail);
        }
        Map<String, String> h2 = heads(token, uid, domain, base);
        Http.R r2 = Http.req(base + prefix + "daily-checkin", "POST", c.cookie, h2, "{}");
        JSONObject j2 = r2.json();
        if (j2 == null) {
            return fail("领取返回异常（HTTP " + r2.code + "）");
        }
        int code2 = j2.optInt("code", -1);
        if (code2 == 10001 || j2.optString("msg", "").contains("已签")) {
            return already("今日已签到");
        }
        if (code2 == 0) {
            JSONObject d2 = j2.optJSONObject("data");
            int got = d2 == null ? 0 : d2.optInt("credit", d2.optInt("today_credit", 0));
            return ok(got > 0 ? "签到成功，到账 " + got + " 积分" : "签到成功" + tail);
        }
        return fail(j2.optString("msg", "领取失败 code=" + code2));
    }

    private static Map<String, String> heads(String token, String uid, String domain, String origin) {
        Map<String, String> h = Http.head();
        if (token.length() > 0) {
            h.put("Authorization", "Bearer " + token);
        }
        h.put("Content-Type", "application/json");
        h.put("User-Agent", "WorkBuddy");
        h.put("Origin", origin);
        h.put("Referer", origin + "/");
        if (uid.length() > 0) {
            h.put("X-User-Id", uid);
            h.put("X-Enterprise-Id", uid);
            h.put("X-Tenant-Id", uid);
        }
        h.put("X-Domain", domain.length() > 0 ? domain : "workbuddy.cn");
        return h;
    }

    // ---------------- MiniMax ----------------

    private static Out minimax(Service s, Cred c, boolean claim) {
        String token = c.find("token", "access_token", "accessToken");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        String uid = c.find("user_id", "userId", "realUserID", "uid");
        if (uid.length() == 0) {
            uid = "0";
        }
        Http.R r = signed(s.apiHost, "/minimax-cloud/api/v1/signin/status", token, uid,
                c.cookie, "GET", null);
        if (r.code == -1) {
            return fail("网络不通：" + r.body);
        }
        if (r.code == 401 || r.code == 403) {
            return login(token.length() == 0
                    ? "没读到 MiniMax 登录令牌，请回登录页重新登录并保存"
                    : "登录已失效，请重新登录 MiniMax");
        }
        JSONObject j = r.json();
        if (j == null) {
            return fail("接口返回异常（HTTP " + r.code + "）");
        }
        JSONObject base = j.optJSONObject("base_resp");
        int sc = base == null ? 0 : base.optInt("status_code", 0);
        if (r.code == 401 || r.code == 403 || sc == 1022100011) {
            return login("登录已失效，请重新登录 MiniMax");
        }
        if (r.code == 400) {
            return login(token.length() == 0
                    ? "没读到 MiniMax 登录令牌，请回登录页重新登录并保存"
                    : "签名未被接受，请回登录页重新登录一次");
        }
        JSONObject data = j.optJSONObject("data");
        if (data == null) {
            return fail(base == null ? "接口无数据" : base.optString("status_msg", "接口无数据"));
        }
        JSONArray days = data.optJSONArray("days");
        JSONObject today = null;
        if (days != null) {
            for (int i = 0; i < days.length(); i++) {
                JSONObject d = days.optJSONObject(i);
                if (d != null && d.optBoolean("is_today", false)) {
                    today = d;
                    break;
                }
            }
        }
        if (today == null) {
            return fail("MiniMax 签到面板没有今日项（活动可能未开启）");
        }
        int pts = today.optInt("points", 0);
        int day = today.optInt("day_no", 0);
        String tail = "（第 " + day + " 天 · " + pts + " 积分）";
        int st = today.optInt("status", 0);
        if (st == 3) {
            return already("今日已签到" + tail);
        }
        if (st != 2) {
            return fail("今日不可领取" + tail);
        }
        if (!claim) {
            return new Out(Service.ST_NONE, "今日可领" + tail);
        }
        Http.R r2 = signed(s.apiHost, "/minimax-cloud/api/v1/signin/claim", token, uid,
                c.cookie, "POST", "{}");
        JSONObject j2 = r2.json();
        if (j2 == null) {
            return fail("领取返回异常（HTTP " + r2.code + "）");
        }
        JSONObject base2 = j2.optJSONObject("base_resp");
        if (r2.code == 401 || (base2 != null && base2.optInt("status_code", 0) == 1022100011)) {
            return login("登录已失效，请重新登录 MiniMax");
        }
        JSONObject d2 = j2.optJSONObject("data");
        int cr = d2 == null ? 0 : d2.optInt("claim_result", 0);
        if (cr == 1) {
            int got = d2.optInt("points", pts);
            return ok("签到成功，到账 " + got + " 积分");
        }
        if (cr == 2) {
            return already("今日已签到");
        }
        return fail(base2 == null ? "领取失败" : base2.optString("status_msg", "领取失败"));
    }

    /** 复刻 MiniMax 客户端的 MD5 签名协议。 */
    private static Http.R signed(String host, String path, String token, String uid,
                                 String cookie, String method, String body) {
        long ms = System.currentTimeMillis();
        long sec = ms / 1000L;
        String b = body == null ? "" : body;
        StringBuilder qs = new StringBuilder();
        add(qs, "device_platform", "web");
        add(qs, "biz_id", "3");
        add(qs, "app_id", "3001");
        add(qs, "version_code", "22201");
        add(qs, "unix", String.valueOf(ms));
        add(qs, "timezone_offset", "480");
        add(qs, "timezone_id", "Asia/Shanghai");
        add(qs, "sys_language", "zh");
        add(qs, "lang", "zh");
        add(qs, "uuid", "null");
        add(qs, "device_id", "48372915");
        add(qs, "os_name", "macOS");
        add(qs, "browser_name", "Chrome");
        add(qs, "browser_language", "zh-CN");
        add(qs, "browser_platform", "MacIntel");
        add(qs, "user_id", uid);
        add(qs, "op_ticket", "undefined");
        add(qs, "screen_width", "1512");
        add(qs, "screen_height", "982");
        add(qs, "unix", String.valueOf(ms));
        add(qs, "token", token);
        String full = path + "?" + qs;

        String yy = md5(quote(full) + b + md5(String.valueOf(ms)) + "ooui");
        String xsig = md5(sec + "I*7Cf%WZ#S&%1RlZJ&C2" + b);

        Map<String, String> h = Http.head();
        if (token.length() > 0) {
            h.put("Authorization", "Bearer " + token);
        }
        h.put("Content-Type", "application/json");
        h.put("x-timestamp", String.valueOf(sec));
        h.put("x-signature", xsig);
        h.put("yy", yy);
        h.put("Origin", host);
        h.put("Referer", host + "/");
        return Http.req(host + full, method, cookie, h, body);
    }

    private static void add(StringBuilder sb, String k, String v) {
        if (sb.length() > 0) {
            sb.append('&');
        }
        sb.append(k).append('=').append(enc(v));
    }

    private static String enc(String v) {
        // 与 Python urllib.parse.urlencode 的 quote_plus(safe="") 对齐：
        // 仅保留字母数字与 _.-~，空格转 +，其余按 UTF-8 百分号编码。
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '.' || c == '-' || c == '~') {
                sb.append(c);
            } else if (c == ' ') {
                sb.append('+');
            } else {
                byte[] bs = String.valueOf(c).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                for (byte x : bs) {
                    sb.append('%').append(String.format("%02X", x & 0xFF));
                }
            }
        }
        return sb.toString();
    }

    /** 等价于 Python 的 urllib.parse.quote(full)：保留 / 与 unreserved。 */
    private static String quote(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~' || c == '/') {
                sb.append(c);
            } else {
                byte[] bs = String.valueOf(c).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                for (byte x : bs) {
                    sb.append('%').append(String.format("%02X", x & 0xFF));
                }
            }
        }
        return sb.toString();
    }

    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) {
                sb.append(String.format("%02x", x & 0xFF));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** MiniMax 之外的平台在接口失败时的兜底：用页面里的 JS 发同源请求。 */
    public static Map<String, String> baseHead() {
        return new LinkedHashMap<>();
    }
}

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
 *  · Qoder      GET  {qoder.com|qoder.cn}/sash/api/v1/me/campaigns + POST /{id}/claim
 *              国际版兜底 openapi.qoder.sh，国内版兜底 openapi.qoder.com.cn（仅会员可领）
 *  · MiniMax    GET|POST agent.minimax.cn/minimax-cloud/api/v1/signin/{status,claim}（MD5 签名）
 *  · 千问办公 / 豆包工作：没有可直连的领取接口，签到动作就是「打开页面」，由页面自身完成发放
 */
public final class Api {

    public static class Out {
        public final int status;
        public final String msg;
        /** 当次到账的积分数量，0 表示平台没有返回。 */
        public final int credit;

        Out(int status, String msg) {
            this(status, msg, 0);
        }

        Out(int status, String msg, int credit) {
            this.status = status;
            this.msg = msg;
            this.credit = Math.max(0, credit);
        }
    }

    private static Out ok(String m) {
        return new Out(Service.ST_OK, m);
    }

    private static Out ok(String m, int credit) {
        return new Out(Service.ST_OK, m, credit);
    }

    private static Out already(String m) {
        return new Out(Service.ST_ALREADY, m);
    }

    private static Out already(String m, int credit) {
        return new Out(Service.ST_ALREADY, m, credit);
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
            return login(Lang.s("未保存登录状态"));
        }
        if ("trae".equals(s.id)) {
            return trae(s, c, claim);
        }
        if ("qoder".equals(s.id) || "qoder-cn".equals(s.id)) {
            return qoder(s, c, claim);
        }
        if ("workbuddy".equals(s.id)) {
            return workbuddy(s, c, claim);
        }
        if ("minimax".equals(s.id)) {
            return minimax(s, c, claim);
        }
        return fail(Lang.s("该平台没有直连接口"));
    }

    // ---------------- Trae ----------------

    /** 客户端版本号参与风控，太旧会被判成非客户端（表现为 9074）。 */
    private static final String TRAE_APP = "3.4.28";

    /**
     * Trae 的 claim 有三道坎：
     *  1. 缺 x-device-id → 9004「订单参数不正确」（status 不校验，所以能查不能领）；
     *  2. 设备号不是客户端在 aha 注册服务里登记过的纯数字 ID → 9074「当前参与用户太多」；
     *  3. x-device-brand / x-device-type / x-os-version / x-app-version 不像客户端 → 同样 9074。
     * 所以这里按客户端 `_applyUgDeviceHeaders` 的样子把头带齐，被 9074 挡下时退避重试几次。
     */
    private static Out trae(Service s, Cred c, boolean claim) {
        String token = cleanTraeToken(c.find("Cloud-IDE-Token", "cloud-ide-token", "accessToken", "token"));
        if (token.length() == 0) {
            token = cleanTraeToken(c.anyToken());
        }
        // 存档里的 JWT 放一小时左右就过期了，网页靠 Cookie 自动续期；
        // 这里签之前先用 Cookie 换一张新的，否则第二天必然「登录已失效」。
        String fresh = traeFreshToken(s, c);
        if (fresh.length() > 0) {
            token = fresh;
        }

        Http.R r = Http.req(s.apiHost + "/trae/api/v2/ug/checkin_credits/status",
                "POST", c.cookie, traeHeaders(c, token, 0), "{\"req_source\":1}");
        if (r.code == -1) {
            return fail(Lang.f("网络不通：%s", r.body));
        }
        // 401/403 要在解析响应体之前判：HttpURLConnection 遇到 401 时可能拿不到 body
        if (r.code == 401 || r.code == 403) {
            return login(token.length() == 0
                    ? Lang.s("没读到 Trae 登录令牌，请回登录页重新登录并保存")
                    : Lang.s("登录已失效，请重新登录 Trae"));
        }
        JSONObject j = r.json();
        if (j == null) {
            return fail(Lang.f("接口返回异常（HTTP %s）", r.code));
        }
        int code = j.optInt("code", -1);
        if (code == 1001) {
            return login(token.length() == 0
                    ? Lang.s("没读到 Trae 登录令牌，请回登录页重新登录并保存")
                    : Lang.s("登录已失效，请重新登录 Trae"));
        }
        if (code != 0) {
            return fail(j.optString("message", Lang.f("接口返回 code=%d", code)));
        }
        if (!j.optBoolean("enable", true)) {
            return fail(Lang.s("Trae 当前没有开放签到活动"));
        }
        int credits = j.optInt("credits", -1);
        String tail = credits >= 0 ? Lang.f("（当前 %d 积分）", credits) : "";
        if (j.optBoolean("checked_in", false)) {
            return already(Lang.s("今日已签到") + tail);
        }
        if (!claim) {
            return new Out(Service.ST_NONE, Lang.s("今日未签") + tail);
        }

        // 领取：9074 多半是设备指纹没被认，退避后再试两次（换个派生设备号）
        int[] waits = {0, 2500, 6000};
        Http.R r2 = null;
        JSONObject j2 = null;
        int tries = 0;
        for (int i = 0; i < waits.length; i++) {
            if (waits[i] > 0) {
                try {
                    Thread.sleep(waits[i]);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            tries++;
            r2 = Http.req(s.apiHost + "/trae/api/v2/ug/checkin_credits/claim",
                    "POST", c.cookie, traeHeaders(c, token, i), "{\"req_source\":1}");
            j2 = r2.json();
            if (j2 == null) {
                break;
            }
            if (j2.optInt("code", -1) == 0) {
                JSONObject d = j2.optJSONObject("data");
                int got = d == null ? -1 : d.optInt("credits", -1);
                return got > 0
                        ? ok(Lang.f("签到成功，到账 %d 积分", got), got)
                        : ok(Lang.s("签到成功") + tail);
            }
            if (j2.optInt("code", -1) != 9074) {
                break;
            }
        }
        if (j2 == null) {
            return fail(Lang.f("领取返回异常（HTTP %s）", r2 == null ? "-" : r2.code));
        }
        int ecode = j2.optInt("code", -1);
        if (ecode == 9004) {
            return fail(Lang.s("Trae 设备标识被拒（9004），请在账户管理页为这个账号设置设备号"));
        }
        if (ecode == 9074) {
            return fail(Lang.f("Trae 排队失败（9074，已试 %d 次）。这个码多数是设备号没被认，"
                    + "请在账户管理页设置设备号；只是高峰期排队的话稍后再试即可", tries));
        }
        return fail(j2.optString("message", Lang.s("领取失败")));
    }

    /**
     * 用网页会话 Cookie 换一张新的 Cloud-IDE-JWT。
     *
     * <p>网页版（www.trae.cn/agent）每次加载都会 POST GetUserToken 拿短期令牌，
     * 缓存在内存里，到期自动续。我们存的是登录那一刻的令牌，所以只能签一次；
     * 之后接口返回 401，但网页本身仍处于登录态——用户看到的就是「明明没掉登录」。
     *
     * @return 新令牌；换不到返回空串（外层会退回存档里的旧令牌）
     */
    private static String traeFreshToken(Service s, Cred c) {
        String cookie = traeCookie(c);
        if (cookie.length() == 0) {
            return "";
        }
        Map<String, String> h = Http.head();
        h.put("Content-Type", "application/json");
        h.put("X-User-Region", "CN");
        h.put("Origin", "https://www.trae.cn");
        h.put("Referer", "https://www.trae.cn/agent");
        Http.R r = Http.req(s.apiHost + "/cloudide/api/v3/common/GetUserToken",
                "POST", cookie, h, "{}");
        if (r.code != 200) {
            return "";
        }
        JSONObject j = r.json();
        if (j == null) {
            return "";
        }
        JSONObject res = j.optJSONObject("Result");
        return cleanTraeToken(res == null ? "" : res.optString("Token", ""));
    }

    private static String cleanTraeToken(String t) {
        if (t == null) {
            return "";
        }
        String s = t.trim();
        if (s.startsWith("Cloud-IDE-JWT ")) {
            s = s.substring("Cloud-IDE-JWT ".length()).trim();
        }
        if (s.startsWith("Bearer ")) {
            s = s.substring(7).trim();
        }
        return s;
    }

    /** 换令牌要用 www.trae.cn 那份 Cookie，没有就退回全部拼在一起。 */
    private static String traeCookie(Cred c) {
        java.util.LinkedHashSet<String> web = new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>();
        if (c.jar != null) {
            for (int i = 0; i < c.jar.length(); i++) {
                JSONObject o = c.jar.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String v = o.optString("c", "");
                if (v.length() == 0) {
                    continue;
                }
                String host = Sessions.host(o.optString("u", ""));
                boolean isWeb = "www.trae.cn".equals(host) || "trae.cn".equals(host);
                for (String one : CookieJar.split(v)) {
                    all.add(one);
                    if (isWeb) {
                        web.add(one);
                    }
                }
            }
        }
        String pick = joinCookie(web.size() > 0 ? web : all);
        if (pick.length() > 0) {
            return pick;
        }
        return c.cookie == null ? "" : c.cookie;
    }

    private static String joinCookie(java.util.Collection<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String x : set) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(x);
        }
        return sb.toString();
    }

    /** 与客户端 `_applyUgDeviceHeaders` 对齐的请求头。 */
    private static Map<String, String> traeHeaders(Cred c, String token, int attempt) {
        Map<String, String> h = Http.head();
        if (token.length() > 0) {
            h.put("Authorization", "Cloud-IDE-JWT " + token);
        }
        h.put("X-User-Region", "CN");
        h.put("Content-Type", "application/json");
        h.put("Origin", "https://www.trae.cn");
        h.put("Referer", "https://www.trae.cn/");
        String dev = traeDevice(c, token, attempt);
        if (dev.length() > 0) {
            h.put("x-device-id", dev);
        }
        h.put("x-device-brand", traeBrand());
        h.put("x-device-type", "Android");
        h.put("x-os-version", android.os.Build.VERSION.RELEASE == null
                ? "13" : android.os.Build.VERSION.RELEASE);
        h.put("x-app-version", TRAE_APP);
        return h;
    }

    /**
     * x-device-id：客户端在 aha 注册服务登记过的纯数字 ID（6~25 位），
     * 只有这种号能过 claim 的设备校验。取值顺序：
     *   1. 用户在账户管理页手填的（来自装了 TRAE 客户端的电脑）；
     *   2. 页面登录态里存过的纯数字设备号；
     *   3. 按令牌派生的 15 位数字 —— 只做兜底，多半仍会被 9074 挡。
     */
    private static String traeDevice(Cred c, String token, int attempt) {
        String saved = trimDevice(c.kv.optString("trae_device", ""));
        if (saved.length() > 0) {
            return saved;
        }
        if (attempt == 0) {
            java.util.Iterator<String> it = c.kv.keys();
            while (it.hasNext()) {
                String key = it.next();
                String lk = key.toLowerCase();
                if (lk.indexOf("device") < 0 && lk.indexOf("webid") < 0) {
                    continue;
                }
                String v = trimDevice(c.kv.optString(key, ""));
                if (v.length() > 0) {
                    return v;
                }
            }
        }
        String seed = token.length() > 0 ? token : c.anyToken();
        if (seed.length() == 0) {
            seed = c.cookie;
        }
        if (attempt > 0) {
            seed = seed + "#" + attempt;
        }
        java.math.BigInteger n = new java.math.BigInteger(md5(seed).substring(0, 15), 16);
        String num = n.toString();
        while (num.length() < 15) {
            num = "1" + num;
        }
        return num.substring(0, 15);
    }

    /** 设备号只认纯数字；填错（带空格、字母）就当没填。 */
    public static String trimDevice(String v) {
        if (v == null) {
            return "";
        }
        String s = v.trim();
        return s.matches("\\d{6,25}") ? s : "";
    }

    private static String traeBrand() {
        try {
            String m = android.os.Build.MODEL;
            if (m != null && m.trim().length() > 0) {
                return m.trim();
            }
        } catch (Throwable ignored) {
        }
        return "Android";
    }

    // ---------------- Qoder（国际版 / 国内版） ----------------

    private static Out qoder(Service s, Cred c, boolean claim) {
        // 两套账号体系彼此独立：域名、Cookie、令牌都不通用。
        // 国际版：qoder.com + openapi.qoder.sh；国内版：qoder.cn + openapi.qoder.com.cn
        boolean cn = "qoder-cn".equals(s.id);
        String web = cn ? "https://qoder.cn" : "https://qoder.com";
        String api = cn ? "https://openapi.qoder.com.cn" : "https://openapi.qoder.sh";

        String token = c.find("token", "access_token", "Authorization");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        // 网页版走同源 Cookie 鉴权；桌面端接口走 openapi + Bearer。两个都试。
        String[] hosts = {web, api};
        Http.R r = null;
        JSONObject j = null;
        String base = "";
        for (int i = 0; i < hosts.length; i++) {
            Map<String, String> h = Http.head();
            h.put("Cosy-ClientType", "10");
            h.put("Cosy-Version", "0.3.4");
            h.put("Origin", web);
            h.put("Referer", web + "/");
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
                return login(Lang.s(cn
                        ? "Qoder CN 登录已失效，请回登录页重新登录并保存"
                        : "Qoder Global 登录已失效，请回登录页重新登录并保存"));
            }
            return fail(Lang.f("接口返回异常（HTTP %s）", r == null ? "-" : r.code));
        }
        JSONArray arr = j.optJSONArray("campaigns");
        if (arr == null) {
            JSONObject d = j.optJSONObject("data");
            arr = d == null ? null : d.optJSONArray("campaigns");
        }
        if (arr == null) {
            return fail(Lang.s("Qoder 未返回活动列表"));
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
                    h.put("Origin", web);
                    h.put("Referer", web + "/");
                    if (api.equals(base) && token.length() > 0) {
                        h.put("Authorization", "Bearer " + token);
                    }
                    // 国内版沿用空 body，国际版要 JSON body（最小头 + 空 body 会回 409）
                    Http.R rc = Http.req(base + "/sash/api/v1/me/campaigns/"
                            + o.optString("campaignId") + "/claim", "POST", c.cookie, h,
                            cn ? "" : "{}");
                    JSONObject jc = rc.json();
                    if (jc != null && "CLAIMED".equals(jc.optString("status"))) {
                        JSONObject b = jc.optJSONObject("benefit");
                        int amt = b == null ? 0 : b.optInt("amount", 0);
                        boolean replayed = jc.optBoolean("replayed", false);
                        if (replayed) {
                            return amt > 0
                                    ? already(Lang.f("今日已领取（%d Credits）", amt), amt)
                                    : already(Lang.s("今日已领取"));
                        }
                        return amt > 0
                                ? ok(Lang.f("签到成功，到账 %d Credits", amt), amt)
                                : ok(Lang.s("签到成功"));
                    }
                    if (jc != null && "BLOCKED".equals(jc.optString("status"))) {
                        return fail(Lang.s("同一设备今天已有其他账号领取过，这个号今天领不到了"));
                    }
                    if (rc.code == 403 || rc.code == 404) {
                        return fail(Lang.s("这个账号没有领取资格（Qoder 签到仅限会员）"));
                    }
                }
            }
        }
        if (claimable == 0) {
            return claimed > 0 ? already(Lang.s("今日已签到")) : fail(Lang.s("当前没有可领取的活动"));
        }
        return new Out(Service.ST_NONE, Lang.f("有 %d 项可领取", claimable));
    }

    // ---------------- WorkBuddy ----------------

    private static Out workbuddy(Service s, Cred c, boolean claim) {
        String token = wbToken(c);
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
                return login(Lang.s("WorkBuddy 登录已失效，请回登录页重新登录并保存"));
            }
            return fail(Lang.f("接口返回异常（HTTP %s）", r == null ? "-" : r.code));
        }
        if (j.optInt("code", 0) != 0) {
            return fail(j.optString("msg", Lang.f("接口返回 code=%d", j.optInt("code", -1))));
        }
        JSONObject d = j.optJSONObject("data");
        if (d == null) {
            d = j;
        }
        if (d.has("active") && !d.optBoolean("active", true)) {
            return fail(Lang.s("WorkBuddy 签到活动未开启"));
        }
        int today = d.optInt("today_credit", d.optInt("todayCredits", 0));
        int streak = d.optInt("streak_days", d.optInt("streakDays", 0));
        String tail = "";
        if (today > 0 && streak > 0) {
            tail = Lang.f("（今日 %d 积分，连签 %d 天）", today, streak);
        } else if (today > 0) {
            tail = Lang.f("（今日 %d 积分）", today);
        } else if (streak > 0) {
            tail = Lang.f("（连签 %d 天）", streak);
        }
        boolean done = d.optBoolean("today_checked_in", d.optBoolean("todayCheckedIn", false));
        if (done) {
            return already(Lang.s("今日已签到") + tail, today);
        }
        if (!claim) {
            return new Out(Service.ST_NONE, Lang.s("今日未签") + tail);
        }
        Map<String, String> h2 = heads(token, uid, domain, base);
        Http.R r2 = Http.req(base + prefix + "daily-checkin", "POST", c.cookie, h2, "{}");
        JSONObject j2 = r2.json();
        if (j2 == null) {
            return fail(Lang.f("领取返回异常（HTTP %s）", r2.code));
        }
        int code2 = j2.optInt("code", -1);
        if (code2 == 10001 || j2.optString("msg", "").contains("已签")) {
            return already(Lang.s("今日已签到"), today);
        }
        if (code2 == 0) {
            JSONObject d2 = j2.optJSONObject("data");
            int got = d2 == null ? 0 : d2.optInt("credit", d2.optInt("today_credit", 0));
            return got > 0
                    ? ok(Lang.f("签到成功，到账 %d 积分", got), got)
                    : ok(Lang.s("签到成功") + tail);
        }
        return fail(j2.optString("msg", Lang.f("领取失败 code=%d", code2)));
    }

    /** WorkBuddy 的令牌：优先用页面里钩到的真实 Authorization，其次存储里的字段。 */
    private static String wbToken(Cred c) {
        String t = c.kv.optString("__ac_token", "");
        if (!looksToken(t)) {
            t = c.find("accessToken", "access_token", "id_token", "jwt", "token");
        }
        if (!looksToken(t)) {
            t = c.anyToken();
        }
        if (!looksToken(t)) {
            return "";
        }
        if (t.startsWith("Bearer ")) {
            t = t.substring(7);
        }
        return t;
    }

    private static boolean looksToken(String t) {
        return t != null && t.length() > 10 && !t.startsWith("{") && !t.startsWith("[");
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
        java.util.List<String> tokens = mmTokens(c);
        if (tokens.isEmpty()) {
            return login(Lang.s("没读到 MiniMax 登录令牌，请回登录页重新登录并保存"));
        }
        // 同一个账号在页面里可能留着两个令牌（_token 与 user_detail_agent.token），
        // 旧的那个一用就报 1022100011「登录已失效」。按 exp 从新到旧逐个试。
        Out last = null;
        for (int i = 0; i < tokens.size(); i++) {
            Out o = minimaxWith(s, c, claim, tokens.get(i));
            if (o.status != Service.ST_LOGIN) {
                return o;
            }
            last = o;
        }
        return last;
    }

    private static Out minimaxWith(Service s, Cred c, boolean claim, String token) {
        String uid = mmUid(c);
        String ticket = mmTicket(c);

        Http.R r = signed(s.apiHost, "/minimax-cloud/api/v1/signin/status", token, uid, ticket,
                c.cookie, "GET", null);
        if (r.code == -1) {
            return fail(Lang.f("网络不通：%s", r.body));
        }
        if (r.code == 401 || r.code == 403) {
            return login(Lang.s("登录已失效，请重新登录 MiniMax"));
        }
        if (r.code == 400) {
            // 签名或公共参数被拒，通常是页面改版，重新登录一次即可拿到新令牌
            return login(Lang.s("签名未被接受，请回登录页重新登录一次"));
        }
        JSONObject j = r.json();
        if (j == null) {
            return fail(Lang.f("接口返回异常（HTTP %s）", r.code));
        }
        JSONObject base = j.optJSONObject("base_resp");
        int sc = base == null ? 0 : base.optInt("status_code", 0);
        if (sc == 1022100011 || sc == 1000048) {
            return login(Lang.s("登录已失效，请重新登录 MiniMax"));
        }
        if (sc != 0) {
            return fail(base == null ? Lang.s("接口无数据")
                    : base.optString("status_msg", Lang.f("接口返回 code=%d", sc)));
        }
        JSONObject data = j.optJSONObject("data");
        if (data == null) {
            return fail(Lang.s("接口无数据"));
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
            return fail(Lang.s("MiniMax 签到面板没有今日项（活动可能未开启）"));
        }
        int pts = today.optInt("points", 0);
        int day = today.optInt("day_no", 0);
        String tail = Lang.f("（第 %d 天 · %d 积分）", day, pts);
        int st = today.optInt("status", 0);
        if (st == 3) {
            return already(Lang.s("今日已签到") + tail, pts);
        }
        if (st != 2) {
            return fail(Lang.s("今日不可领取") + tail);
        }
        if (!claim) {
            return new Out(Service.ST_NONE, Lang.s("今日可领") + tail);
        }
        Http.R r2 = signed(s.apiHost, "/minimax-cloud/api/v1/signin/claim", token, uid, ticket,
                c.cookie, "POST", "{}");
        JSONObject j2 = r2.json();
        if (j2 == null) {
            return fail(Lang.f("领取返回异常（HTTP %s）", r2.code));
        }
        JSONObject base2 = j2.optJSONObject("base_resp");
        int sc2 = base2 == null ? 0 : base2.optInt("status_code", 0);
        if (r2.code == 401 || r2.code == 403 || sc2 == 1022100011 || sc2 == 1000048) {
            return login(Lang.s("登录已失效，请重新登录 MiniMax"));
        }
        if (sc2 != 0) {
            return fail(base2 == null ? Lang.s("领取失败")
                    : base2.optString("status_msg", Lang.s("领取失败")));
        }
        JSONObject d2 = j2.optJSONObject("data");
        if (d2 == null) {
            return fail(Lang.s("领取失败"));
        }
        int cr = d2.optInt("claim_result", 0);
        int got = d2.optInt("points", pts);
        if (cr == 1) {
            return got > 0
                    ? ok(Lang.f("签到成功，到账 %d 积分", got), got)
                    : ok(Lang.s("签到成功"));
        }
        if (cr == 2) {
            return already(Lang.s("今日已签到"), pts);
        }
        return fail(Lang.f("领取失败 code=%d", cr));
    }

    /**
     * MiniMax 的令牌候选，按 JWT 的 exp 从新到旧排。
     * 网页把令牌写在 localStorage 的 _token，同时也会写一份到 user_detail_agent.token；
     * 两者可能一新一旧，只认其中一个就会出现「刚登录完就提示失效」。
     */
    private static java.util.List<String> mmTokens(Cred c) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        addTok(set, c.kv.optString("mm_token", ""));
        addTok(set, c.kv.optString("mm_token_alt", ""));
        JSONObject u = mmUser(c);
        if (u != null) {
            addTok(set, u.optString("token", ""));
        }
        addTok(set, c.kv.optString("_token", ""));
        addTok(set, c.kv.optString("L:_token", ""));
        addTok(set, c.kv.optString("S:_token", ""));
        java.util.Iterator<String> it = c.kv.keys();
        while (it.hasNext()) {
            String v = tidyToken(c.kv.optString(it.next(), ""));
            if (v.startsWith("eyJ")) {
                set.add(v);
            }
        }
        addTok(set, c.anyToken());
        java.util.List<String> list = new java.util.ArrayList<>(set);
        java.util.Collections.sort(list, (a, b) -> Long.compare(jwtExp(b), jwtExp(a)));
        return list;
    }

    private static void addTok(java.util.Set<String> set, String v) {
        String s = tidyToken(v);
        if (s.length() > 0) {
            set.add(s);
        }
    }

    /** 从 JWT 的 payload 里取 exp；不是 JWT 就返回 0（排到最后）。 */
    private static long jwtExp(String t) {
        try {
            int a = t.indexOf('.');
            int b = t.indexOf('.', a + 1);
            if (a <= 0 || b <= a) {
                return 0;
            }
            String p = t.substring(a + 1, b);
            int pad = (4 - p.length() % 4) % 4;
            for (int i = 0; i < pad; i++) {
                p = p + "=";
            }
            byte[] raw = java.util.Base64.getUrlDecoder().decode(p);
            JSONObject o = new JSONObject(new String(raw, "UTF-8"));
            return o.optLong("exp", 0);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 取最优的一个令牌（给账户信息用）。 */
    private static String mmToken(Cred c) {
        java.util.List<String> l = mmTokens(c);
        return l.isEmpty() ? "" : l.get(0);
    }

    /** 去掉引号与 Bearer 前缀，过滤掉明显不是令牌的值。 */
    private static String tidyToken(String v) {
        if (v == null) {
            return "";
        }
        String s = v.trim();
        if (s.length() > 2 && s.charAt(0) == '"' && s.charAt(s.length() - 1) == '"') {
            s = s.substring(1, s.length() - 1);
        }
        if (s.startsWith("Bearer ")) {
            s = s.substring(7);
        }
        if (s.length() < 16 || s.length() > 6000) {
            return "";
        }
        if (s.charAt(0) == '{' || s.charAt(0) == '[') {
            return "";
        }
        return s;
    }

    private static JSONObject mmUser(Cred c) {
        String raw = c.kv.optString("user_detail_agent",
                c.kv.optString("L:user_detail_agent", ""));
        if (raw.length() == 0 || raw.charAt(0) != '{') {
            return null;
        }
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private static String mmUid(Cred c) {
        String v = c.kv.optString("mm_uid", "").trim();
        if (v.length() > 0 && !"0".equals(v)) {
            return v;
        }
        JSONObject u = mmUser(c);
        if (u != null) {
            long id = u.optLong("realUserID", u.optLong("real_user_id", u.optLong("user_id", 0L)));
            if (id > 0) {
                return String.valueOf(id);
            }
            String s = u.optString("uid", "");
            if (s.length() > 0) {
                return s;
            }
        }
        String s = c.find("realUserID");
        if (s.matches("\\d{1,20}")) {
            return s;
        }
        return "0";
    }

    private static String mmTicket(Cred c) {
        String v = c.kv.optString("mm_ticket", "").trim();
        if (v.length() > 0) {
            return v;
        }
        JSONObject u = mmUser(c);
        return u == null ? "" : u.optString("op_ticket", "");
    }

    private static String mmNick(Cred c) {
        String v = c.kv.optString("mm_name", "").trim();
        if (v.length() > 0) {
            return v;
        }
        JSONObject u = mmUser(c);
        if (u == null) {
            return "";
        }
        String n = u.optString("nickname", "");
        if (n.length() == 0) {
            n = u.optString("name", u.optString("userName", ""));
        }
        return cleanName(n);
    }

    // ---------------- 账户信息（昵称 + 余额） ----------------

    /** 尽力读取：余额接口失败也保留昵称，不影响签到。 */
    public static Profile profile(Service s, Cred c) {
        Profile p = new Profile();
        p.ts = System.currentTimeMillis();
        if (s == null || c == null || !c.valid()) {
            return p;
        }
        p.name = c.displayName();
        try {
            if ("trae".equals(s.id)) {
                traeBalance(s, c, p);
            } else if ("workbuddy".equals(s.id)) {
                String nick = workbuddyName(c);
                if (nick.length() > 0) {
                    p.name = nick;
                } else if (p.name != null && p.name.indexOf('@') > 0) {
                    // 读不到昵称时宁可不显示，也不把邮箱这类账号信息摆出来
                    p.name = "";
                }
                workbuddyBalance(s, c, p);
            } else if ("qoder".equals(s.id) || "qoder-cn".equals(s.id)) {
                qoderProfile(s, c, p);
            } else if ("minimax".equals(s.id)) {
                String nick = mmNick(c);
                if (nick.length() > 0) {
                    p.name = nick;
                } else if (p.name != null && p.name.indexOf('@') > 0) {
                    p.name = "";
                }
            }
        } catch (Exception ignored) {
        }
        return p;
    }

    private static void traeBalance(Service s, Cred c, Profile p) {
        String token = c.find("Cloud-IDE-Token", "cloud-ide-token", "accessToken", "token");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        Map<String, String> h = Http.head();
        if (token.length() > 0) {
            h.put("Authorization", "Cloud-IDE-JWT " + token);
        }
        h.put("X-User-Region", "CN");
        h.put("Origin", "https://www.trae.cn");
        h.put("Referer", "https://www.trae.cn/");
        Http.R r = Http.req(s.apiHost
                + "/trae/api/v2/pay/ide_user_ent_usage?require_usage=1&req_source=1",
                "GET", c.cookie, h, null);
        JSONObject j = r.json();
        if (r.code != 200 || j == null) {
            return;
        }
        readProfileJson(j, p, false);
        JSONArray packs = j.optJSONArray("user_entitlement_pack_list");
        if (packs == null) {
            return;
        }
        double remain = 0;
        boolean any = false;
        boolean unlimited = false;
        for (int i = 0; i < packs.length(); i++) {
            JSONObject a = packs.optJSONObject(i);
            if (a == null) {
                continue;
            }
            JSONObject bi = a.optJSONObject("entitlement_base_info");
            JSONObject quota = bi == null ? null : bi.optJSONObject("quota");
            if (quota == null || !quota.has("credits_limit")) {
                continue;
            }
            double limit = quota.optDouble("credits_limit", 0);
            JSONObject usage = a.optJSONObject("usage");
            double used = usage == null ? 0 : usage.optDouble("credits_amount", 0);
            if (limit < 0) {
                unlimited = true;
                continue;
            }
            if (limit <= 0) {
                continue;
            }
            remain += Math.max(limit - used, 0);
            any = true;
        }
        if (unlimited) {
            p.credit = "无限";
            p.unit = "积分";
        } else if (any) {
            p.credit = fmtNum(remain);
            p.unit = "积分";
        }
    }

    /**
     * WorkBuddy 的昵称：网页登录后会写在 sessionStorage 的 website-nickname，
     * 账号接口 /console/accounts 里还有 enterpriseUserName / nickname。
     * 都不行时退回凭据里的用户名，但不返回邮箱、手机号这类账号信息。
     */
    private static String workbuddyName(Cred c) {
        String n = cleanName(c.kv.optString("S:website-nickname", c.kv.optString("website-nickname", "")));
        if (n.length() > 0) {
            return n;
        }
        String uid = c.kv.optString("S:website-userId", c.kv.optString("website-userId", ""));
        if (uid.length() == 0) {
            uid = c.find("userId", "user_id", "uid");
        }
        Map<String, String> h = heads(wbToken(c), uid, c.find("domain"), "https://www.workbuddy.cn");
        Http.R r = Http.req("https://www.workbuddy.cn/console/accounts", "GET", c.cookie, h, null);
        JSONObject j = r.json();
        if (r.code != 200 || j == null) {
            return "";
        }
        JSONObject d = j.optJSONObject("data");
        if (d == null) {
            d = j;
        }
        JSONArray arr = d.optJSONArray("accounts");
        if (arr == null) {
            arr = j.optJSONArray("accounts");
        }
        if (arr == null) {
            return "";
        }
        JSONObject pick = null;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject a = arr.optJSONObject(i);
            if (a == null) {
                continue;
            }
            if (uid.length() > 0 && uid.equals(a.optString("uid", ""))) {
                pick = a;
                break;
            }
            if (pick == null || a.optBoolean("lastLogin", false)) {
                pick = a;
            }
        }
        if (pick == null) {
            return "";
        }
        String name = pick.optString("enterpriseUserName", "");
        if (name.length() == 0) {
            name = pick.optString("nickname", "");
        }
        return cleanName(name);
    }

    /** 昵称必须像昵称：不是邮箱、不是 11 位手机号、长度合理。 */
    private static String cleanName(String v) {
        if (v == null) {
            return "";
        }
        String s = v.trim();
        if (s.length() < 1 || s.length() > 32) {
            return "";
        }
        if (s.indexOf('@') > 0 || s.matches("1\\d{10}")) {
            return "";
        }
        if ("null".equalsIgnoreCase(s) || "undefined".equalsIgnoreCase(s)
                || s.startsWith("{") || s.startsWith("[")) {
            return "";
        }
        return s;
    }

    private static void workbuddyBalance(Service s, Cred c, Profile p) {
        String token = wbToken(c);
        String uid = c.find("userId", "user_id", "uid");
        if (uid.length() == 0) {
            uid = c.deep("user", "id");
        }
        String domain = c.find("domain");
        String[][] hosts = {
                {"https://www.workbuddy.cn", ""},
                {"https://copilot.tencent.com", "/v2"},
                {"https://copilot.tencent.com", ""}
        };
        for (String[] hh : hosts) {
            Map<String, String> h = heads(token, uid, domain, hh[0]);
            Http.R r = Http.req(hh[0] + hh[1] + "/billing/meter/get-user-resource-summary",
                    "POST", c.cookie, h, "");
            JSONObject j = r.json();
            if (r.code != 200 || j == null) {
                if (r.code == 401 || r.code == 403 || r.code == 404) {
                    continue;
                }
                return;
            }
            readProfileJson(j, p, false);
            JSONObject d = j.optJSONObject("data");
            JSONObject root = d == null ? j : d;
            JSONArray pkgs = root.optJSONArray("Packages");
            if (pkgs == null) {
                pkgs = root.optJSONArray("packages");
            }
            if (pkgs == null) {
                return;
            }
            double remain = 0;
            boolean any = false;
            for (int i = 0; i < pkgs.length(); i++) {
                JSONObject pk = pkgs.optJSONObject(i);
                if (pk == null) {
                    continue;
                }
                String v = pk.optString("CycleRemainCapacity",
                        pk.optString("cycleRemainCapacity", ""));
                if (v.length() == 0) {
                    continue;
                }
                try {
                    remain += Double.parseDouble(v);
                    any = true;
                } catch (Exception ignored) {
                }
            }
            if (any) {
                p.credit = fmtNum(remain);
                p.unit = "积分";
            }
            return;
        }
    }

    private static void qoderProfile(Service s, Cred c, Profile p) {
        boolean cn = "qoder-cn".equals(s.id);
        String web = cn ? "https://qoder.cn" : "https://qoder.com";
        String token = c.find("token", "access_token", "Authorization");
        if (token.length() == 0) {
            token = c.anyToken();
        }
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        String[] paths = {"/sash/api/v1/me", "/sash/api/v1/user/info",
                "/sash/api/v1/me/credits", "/sash/api/v1/me/balance"};
        for (String path : paths) {
            Map<String, String> h = Http.head();
            h.put("Cosy-ClientType", "10");
            h.put("Cosy-Version", "0.3.4");
            h.put("Origin", web);
            h.put("Referer", web + "/");
            if (token.length() > 0) {
                h.put("Authorization", "Bearer " + token);
            }
            Http.R r = Http.req(web + path, "GET", c.cookie, h, null);
            JSONObject j = r.json();
            if (r.code != 200 || j == null) {
                if (r.code == 401 || r.code == 403 || r.code == 404) {
                    continue;
                }
                continue;
            }
            readProfileJson(j, p, true);
            if (p.hasCredit()) {
                p.unit = "Credits";
                return;
            }
        }
        if (p.hasCredit()) {
            p.unit = "Credits";
        }
    }

    /** 从任意结构的 JSON 里挑出昵称与余额，字段名做宽松匹配。 */
    private static void readProfileJson(JSONObject j, Profile p, boolean credit) {
        if (!p.hasName()) {
            String n = deep(j, "nickname", "nickName", "displayName", "display_name",
                    "username", "userName", "preferred_username", "email");
            if (n.length() > 0 && n.length() < 64) {
                p.name = n;
            }
        }
        if (credit && !p.hasCredit()) {
            String v = deep(j, "credits", "credit", "balance", "remaining", "availableCredits",
                    "available_credits", "totalCredits", "total_credits", "points");
            if (v.length() > 0) {
                p.credit = fmtNum(v);
                p.unit = "Credits";
            }
        }
    }

    /** 递归找第一个同名（忽略大小写）的标量字段。 */
    private static String deep(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = deepOne(o, k, 0);
            if (v.length() > 0) {
                return v;
            }
        }
        return "";
    }

    private static String deepOne(Object node, String key, int depth) {
        if (depth > 4 || node == null) {
            return "";
        }
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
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
                    String r = deepOne(v, key, depth + 1);
                    if (r.length() > 0) {
                        return r;
                    }
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length() && i < 20; i++) {
                String r = deepOne(arr.opt(i), key, depth + 1);
                if (r.length() > 0) {
                    return r;
                }
            }
        }
        return "";
    }

    static String fmtNum(double d) {
        if (Math.abs(d - Math.rint(d)) < 0.001 && Math.abs(d) < 1e12) {
            return withComma((long) Math.rint(d));
        }
        String s = String.format(java.util.Locale.US, "%.1f", d);
        if (s.endsWith(".0")) {
            s = s.substring(0, s.length() - 2);
        }
        return s;
    }

    private static String fmtNum(String raw) {
        try {
            return fmtNum(Double.parseDouble(raw));
        } catch (Exception e) {
            return raw;
        }
    }

    private static String withComma(long v) {
        String s = String.valueOf(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) {
                sb.append(',');
            }
            sb.append(s.charAt(i));
        }
        return (v < 0 ? "-" : "") + sb;
    }

    /** 复刻 MiniMax 客户端的 MD5 签名协议。 */
    /** MiniMax 网页版的 UA，服务端会看。 */
    private static final String MM_UA = "MiniMaxAgent Mozilla/5.0 (Linux; Android 13) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private static Http.R signed(String host, String path, String token, String uid, String ticket,
                                 String cookie, String method, String body) {
        long ms = System.currentTimeMillis();
        long sec = ms / 1000L;
        String b = body == null ? "" : body;
        StringBuilder qs = new StringBuilder();
        // 与网页版 mavis-chat 的 axios 拦截器一致：公共参数 + 令牌同时出现在 query 和 token 头
        add(qs, "device_platform", "web");
        add(qs, "biz_id", "3");
        add(qs, "app_id", "3001");
        add(qs, "version_code", "22201");
        add(qs, "unix", String.valueOf(ms));
        // 单位是秒（北京 28800）；以前写成 480 分钟，服务端算时区对不上
        add(qs, "timezone_offset", String.valueOf(
                java.util.TimeZone.getDefault().getOffset(ms) / 1000L));
        add(qs, "timezone_id", "Asia/Shanghai");
        add(qs, "sys_language", "zh");
        add(qs, "lang", "zh");
        add(qs, "uuid", "null");
        add(qs, "device_id", "48372915");
        add(qs, "os_name", "Android");
        add(qs, "browser_name", "Chrome");
        add(qs, "browser_language", "zh-CN");
        add(qs, "browser_platform", "Linux armv8l");
        add(qs, "user_id", uid);
        add(qs, "op_ticket", ticket.length() > 0 ? ticket : "undefined");
        add(qs, "screen_width", "412");
        add(qs, "screen_height", "915");
        add(qs, "client", "web");
        add(qs, "unix", String.valueOf(ms));
        add(qs, "token", token);
        String full = path + "?" + qs;

        // 与网页一致：encodeURIComponent(带参路径) + "_" + body + md5(毫秒时间戳) + "ooui"
        String yy = md5(quote(full, true) + "_" + (b.length() > 0 ? b : "{}")
                + md5(String.valueOf(ms)) + "ooui");
        String xsig = md5(sec + "I*7Cf%WZ#S&%1RlZJ&C2" + b);

        Map<String, String> h = Http.head();
        // 网页版把令牌放在 token 头（query 里也有一份）。只发 Authorization 会被当成未登录，
        // 这正是「登录完立刻提示失效」的原因。
        h.put("token", token);
        if (token.startsWith("mmoat_")) {
            h.put("Authorization", "Bearer " + token);
        }
        h.put("Content-Type", "application/json");
        h.put("x-timestamp", String.valueOf(sec));
        h.put("x-signature", xsig);
        h.put("yy", yy);
        h.put("Origin", host);
        h.put("Referer", host + "/");
        h.put("User-Agent", MM_UA);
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
        return quote(s, false);
    }

    /** js 为 true 时按 encodeURIComponent 处理（不保留 /）。 */
    private static String quote(String s, boolean js) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~' || (!js && c == '/')) {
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

package com.agentcheckin.app;

import org.json.JSONException;
import org.json.JSONObject;

/** 一个待签到的平台：去哪登录、调哪个接口、以及最近一次结果。 */
public class Service {

    public static final int ST_NONE = 0;
    public static final int ST_OK = 1;
    public static final int ST_ALREADY = 2;
    public static final int ST_LOGIN = 3;
    public static final int ST_FAIL = 4;

    /** 平台标识：workbuddy / trae / qoder / minimax。同一个平台可以有多个账号。 */
    public String id;
    /**
     * 同一平台内的实例序号。0 是第一个账号，之后依次 1、2…
     * 与 id 组合成唯一的存储键，凭据、资料、签到结果都按这个键分开存。
     */
    public int inst = 0;
    public String name;
    public String mono;
    public String tag;
    public int color;
    public String loginUrl;
    public String checkinUrl;
    public String apiHost;
    public String mode;      // api / visit
    public String hint;
    public String action;    // 保留字段，兼容旧版本存储

    public int lastStatus = ST_NONE;
    public long lastTime = 0L;
    public String lastMsg = "";
    /** 最近一次签到当天到账的积分（0 表示平台没返回数量）。 */
    public int lastCredit = 0;

    public Service() {
    }

    public Service(String id, String name, String mono, String tag, int color,
                   String loginUrl, String checkinUrl, String apiHost, String mode, String hint) {
        this.id = id;
        this.name = name;
        this.mono = mono;
        this.tag = tag;
        this.color = color;
        this.loginUrl = loginUrl;
        this.checkinUrl = checkinUrl;
        this.apiHost = apiHost;
        this.mode = mode;
        this.hint = hint;
        this.action = Repo.CLICK_JS;
    }

    /** 唯一的实例键：首个账号仍是 id，保持与老存档兼容。 */
    public String key() {
        return inst <= 0 ? id : id + "#" + inst;
    }

    /** 第二个及以后的账号显示「账号 2」，方便在卡片上区分。 */
    public String slot() {
        return inst <= 0 ? "" : Lang.f("账号 %d", inst + 1);
    }

    public boolean doneToday() {
        return (lastStatus == ST_OK || lastStatus == ST_ALREADY) && Store.isToday(lastTime);
    }

    public String statusText() {
        if (doneToday()) {
            return lastStatus == ST_ALREADY ? Lang.s("今日已签") : Lang.s("签到成功");
        }
        if (lastStatus == ST_LOGIN) {
            return Lang.s("需要登录");
        }
        if (lastStatus == ST_FAIL && Store.isToday(lastTime)) {
            return Lang.s("签到失败");
        }
        return Lang.s("今日未签");
    }

    public Service copy() {
        Service s = new Service();
        s.id = id;
        s.inst = inst;
        s.name = name;
        s.mono = mono;
        s.tag = tag;
        s.color = color;
        s.loginUrl = loginUrl;
        s.checkinUrl = checkinUrl;
        s.apiHost = apiHost;
        s.mode = mode;
        s.hint = hint;
        s.action = action;
        s.lastStatus = lastStatus;
        s.lastTime = lastTime;
        s.lastMsg = lastMsg;
        s.lastCredit = lastCredit;
        return s;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("inst", inst);
            o.put("name", name);
            o.put("mono", mono);
            o.put("tag", tag);
            o.put("color", color);
            o.put("loginUrl", loginUrl);
            o.put("checkinUrl", checkinUrl);
            o.put("apiHost", apiHost);
            o.put("mode", mode);
            o.put("hint", hint);
            o.put("action", action);
            o.put("lastStatus", lastStatus);
            o.put("lastTime", lastTime);
            o.put("lastMsg", lastMsg);
            o.put("lastCredit", lastCredit);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static Service fromJson(JSONObject o) {
        Service s = new Service();
        s.id = o.optString("id", "");
        s.inst = o.optInt("inst", 0);
        s.name = o.optString("name", "");
        s.mono = o.optString("mono", "");
        s.tag = o.optString("tag", "");
        s.color = o.optInt("color", 0xFF6750A4);
        s.loginUrl = o.optString("loginUrl", "");
        s.checkinUrl = o.optString("checkinUrl", "");
        s.apiHost = o.optString("apiHost", "");
        s.mode = o.optString("mode", "api");
        s.hint = o.optString("hint", "");
        s.action = o.optString("action", Repo.CLICK_JS);
        s.lastStatus = o.optInt("lastStatus", ST_NONE);
        s.lastTime = o.optLong("lastTime", 0L);
        s.lastMsg = o.optString("lastMsg", "");
        s.lastCredit = o.optInt("lastCredit", 0);
        return s;
    }
}

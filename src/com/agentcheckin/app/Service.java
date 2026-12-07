package com.agentcheckin.app;

import org.json.JSONException;
import org.json.JSONObject;

/** 一个待签到的 Agent 平台。 */
public class Service {

    public static final int ST_NONE = 0;
    public static final int ST_OK = 1;
    public static final int ST_ALREADY = 2;
    public static final int ST_LOGIN = 3;
    public static final int ST_FAIL = 4;

    public String id;
    public String name;
    public String mono;
    public String tag;
    public int color;
    public String loginUrl;
    public String checkinUrl;
    public String action;
    public String hint;

    public int lastStatus = ST_NONE;
    public long lastTime = 0L;

    public Service() {
    }

    public Service(String id, String name, String mono, String tag, int color,
                   String loginUrl, String checkinUrl, String hint) {
        this.id = id;
        this.name = name;
        this.mono = mono;
        this.tag = tag;
        this.color = color;
        this.loginUrl = loginUrl;
        this.checkinUrl = checkinUrl;
        this.hint = hint;
        this.action = Repo.GENERIC_ACTION;
    }

    public boolean doneToday() {
        return (lastStatus == ST_OK || lastStatus == ST_ALREADY) && Store.isToday(lastTime);
    }

    public String statusText() {
        if (doneToday()) {
            return lastStatus == ST_ALREADY ? "今日已签" : "签到成功";
        }
        if (lastStatus == ST_LOGIN) {
            return "需要登录";
        }
        if (lastStatus == ST_FAIL && Store.isToday(lastTime)) {
            return "未检测到";
        }
        return "今日未签";
    }

    public Service copy() {
        Service s = new Service();
        s.id = id;
        s.name = name;
        s.mono = mono;
        s.tag = tag;
        s.color = color;
        s.loginUrl = loginUrl;
        s.checkinUrl = checkinUrl;
        s.action = action;
        s.hint = hint;
        s.lastStatus = lastStatus;
        s.lastTime = lastTime;
        return s;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("mono", mono);
            o.put("tag", tag);
            o.put("color", color);
            o.put("loginUrl", loginUrl);
            o.put("checkinUrl", checkinUrl);
            o.put("action", action);
            o.put("hint", hint);
            o.put("lastStatus", lastStatus);
            o.put("lastTime", lastTime);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static Service fromJson(JSONObject o) {
        Service s = new Service();
        s.id = o.optString("id", "");
        s.name = o.optString("name", "");
        s.mono = o.optString("mono", "");
        s.tag = o.optString("tag", "");
        s.color = o.optInt("color", 0xFF6750A4);
        s.loginUrl = o.optString("loginUrl", "");
        s.checkinUrl = o.optString("checkinUrl", "");
        s.action = o.optString("action", Repo.GENERIC_ACTION);
        s.hint = o.optString("hint", "");
        s.lastStatus = o.optInt("lastStatus", ST_NONE);
        s.lastTime = o.optLong("lastTime", 0L);
        return s;
    }
}

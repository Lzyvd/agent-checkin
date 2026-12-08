package com.agentcheckin.app;

import org.json.JSONObject;

/** 一个平台的账户信息快照：昵称 + 余额。只存在本机。 */
public class Profile {

    public String name = "";
    public String credit = "";
    public String unit = "积分";
    public long ts = 0L;

    public boolean hasName() {
        return name != null && name.length() > 0;
    }

    public boolean hasCredit() {
        return credit != null && credit.length() > 0;
    }

    public boolean empty() {
        return !hasName() && !hasCredit();
    }

    public String creditText() {
        if (!hasCredit()) {
            return "";
        }
        return credit + " " + (unit == null || unit.length() == 0 ? "积分" : unit);
    }

    public String toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("name", name);
            o.put("credit", credit);
            o.put("unit", unit);
            o.put("ts", ts);
        } catch (Exception ignored) {
        }
        return o.toString();
    }

    public static Profile fromJson(String raw) {
        Profile p = new Profile();
        if (raw == null || raw.length() == 0) {
            return p;
        }
        try {
            JSONObject o = new JSONObject(raw);
            p.name = o.optString("name", "");
            p.credit = o.optString("credit", "");
            p.unit = o.optString("unit", "积分");
            p.ts = o.optLong("ts", 0L);
        } catch (Exception ignored) {
        }
        return p;
    }
}

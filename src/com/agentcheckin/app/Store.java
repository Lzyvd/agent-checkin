package com.agentcheckin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** 全部数据只落在本机 SharedPreferences，不上传任何服务器。 */
public final class Store {

    public static final String K_DARK = "dark";        // 0 跟随系统 / 1 浅色 / 2 深色
    public static final String K_PALETTE = "palette";  // 0..3
    public static final String K_DELAY = "delay";      // 秒
    public static final String K_AUTO = "auto";        // 启动后提示签到
    public static final String K_GUIDED = "guided";    // 是否看过引导

    private static final String PREF = "agent_checkin";
    private static final String K_SERVICES = "services";
    private static final String K_HISTORY = "history";
    private static final String K_CRED = "cred_";
    private static final String K_PROF = "prof_";

    private Store() {
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static List<Service> services(Context c) {
        String raw = prefs(c).getString(K_SERVICES, null);
        List<Service> out = new ArrayList<>();
        if (raw == null) {
            out.addAll(Repo.defaults());
            saveServices(c, out);
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                out.add(Service.fromJson(arr.getJSONObject(i)));
            }
        } catch (Exception e) {
            out.clear();
            out.addAll(Repo.defaults());
        }
        if (out.isEmpty()) {
            out.addAll(Repo.defaults());
        }
        return migrate(out);
    }

    /** 老版本存档里没有 apiHost / mode，这里按 id 用内置配置补齐，保留签到记录。 */
    private static List<Service> migrate(List<Service> list) {
        List<Service> defs = Repo.defaults();
        for (Service s : list) {
            for (Service d : defs) {
                if (!d.id.equals(s.id)) {
                    continue;
                }
                if (s.apiHost == null || s.apiHost.length() == 0) {
                    s.apiHost = d.apiHost;
                }
                if (s.mode == null || s.mode.length() == 0) {
                    s.mode = d.mode;
                }
                if (s.checkinUrl == null || s.checkinUrl.length() == 0) {
                    s.checkinUrl = d.checkinUrl;
                }
                if (s.loginUrl == null || s.loginUrl.length() == 0) {
                    s.loginUrl = d.loginUrl;
                }
                if (s.name == null || s.name.length() == 0) {
                    s.name = d.name;
                }
                if ("workbuddy".equals(d.id)) {
                    // 旧版登录页指向 /app，会被重定向到官网首页，统一换成站点根地址
                    s.loginUrl = d.loginUrl;
                    s.checkinUrl = d.checkinUrl;
                }
                break;
            }
        }
        return list;
    }

    public static void saveServices(Context c, List<Service> list) {
        JSONArray arr = new JSONArray();
        for (Service s : list) {
            arr.put(s.toJson());
        }
        prefs(c).edit().putString(K_SERVICES, arr.toString()).apply();
    }

    public static void updateService(Context c, Service target) {
        List<Service> list = services(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(target.id)) {
                list.set(i, target);
                break;
            }
        }
        saveServices(c, list);
    }

    public static Service find(Context c, String id) {
        for (Service s : services(c)) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    // ---------- 登录态（Cookie + 页面存储） ----------

    public static Cred cred(Context c, String id) {
        return Cred.fromJson(prefs(c).getString(K_CRED + id, ""));
    }

    public static boolean hasCred(Context c, String id) {
        return cred(c, id).valid();
    }

    public static void saveCred(Context c, String id, Cred cred) {
        prefs(c).edit().putString(K_CRED + id, cred.toJson()).apply();
    }

    public static void clearCred(Context c, String id) {
        prefs(c).edit().remove(K_CRED + id).remove(K_PROF + id).apply();
    }

    public static void clearAllCred(Context c) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) {
            if (k.startsWith(K_CRED) || k.startsWith(K_PROF)) {
                e.remove(k);
            }
        }
        e.apply();
    }

    // ---------- 账户信息（昵称 + 余额） ----------

    public static Profile profile(Context c, String id) {
        return Profile.fromJson(prefs(c).getString(K_PROF + id, ""));
    }

    public static void saveProfile(Context c, String id, Profile p) {
        if (p == null) {
            return;
        }
        prefs(c).edit().putString(K_PROF + id, p.toJson()).apply();
    }

    public static void clearAllProfile(Context c) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) {
            if (k.startsWith(K_PROF)) {
                e.remove(k);
            }
        }
        e.apply();
    }

    // ---------- 历史 ----------

    public static JSONArray history(Context c) {
        try {
            return new JSONArray(prefs(c).getString(K_HISTORY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void addHistory(Context c, Service s, int status, String msg) {
        JSONArray old = history(c);
        JSONArray next = new JSONArray();
        try {
            JSONObject o = new JSONObject();
            o.put("name", s.name);
            o.put("id", s.id);
            o.put("t", System.currentTimeMillis());
            o.put("st", status);
            o.put("msg", msg == null ? "" : msg);
            next.put(o);
            for (int i = 0; i < old.length() && i < 199; i++) {
                next.put(old.get(i));
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(K_HISTORY, next.toString()).apply();
    }

    public static void clearHistory(Context c) {
        prefs(c).edit().putString(K_HISTORY, "[]").apply();
    }

    public static boolean isToday(long t) {
        if (t <= 0) {
            return false;
        }
        Calendar a = Calendar.getInstance();
        Calendar b = Calendar.getInstance();
        b.setTimeInMillis(t);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** 把时间戳渲染成「今天 09:12」「昨天 21:04」「12-05 08:30」。 */
    public static String prettyTime(long t) {
        if (t <= 0) {
            return "—";
        }
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(t);
        String hm = String.format("%02d:%02d", then.get(Calendar.HOUR_OF_DAY), then.get(Calendar.MINUTE));
        if (isToday(t)) {
            return "今天 " + hm;
        }
        boolean yesterday = false;
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (y.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && y.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            yesterday = true;
        }
        if (yesterday) {
            return "昨天 " + hm;
        }
        return String.format("%d-%02d-%02d %s", then.get(Calendar.YEAR),
                then.get(Calendar.MONTH) + 1, then.get(Calendar.DAY_OF_MONTH), hm);
    }

    public static String todayLabel() {
        Calendar c = Calendar.getInstance();
        String[] w = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日 · "
                + w[c.get(Calendar.DAY_OF_WEEK) - 1];
    }
}

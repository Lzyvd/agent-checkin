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

    public static final String K_DARK = "dark";        // 0 跟随系统 / 1 浅色 / 2 深色 / 3 纯黑
    public static final String K_PALETTE = "palette";  // 0..7
    public static final String K_LANG = "lang";        // 0 跟随系统 / 1 简 / 2 繁 / 3 EN
    public static final String K_DELAY = "delay";      // 秒
    public static final String K_AUTO = "auto";        // 启动后提示签到
    public static final String K_ANIM = "anim";        // 界面动画
    public static final String K_GUIDED = "guided";    // 是否看过引导

    // 通知
    public static final String K_NOTIFY_ON = "notify_on";          // 通知总开关
    public static final String K_NOTIFY_DONE = "notify_done";      // 签到完成通知
    public static final String K_NOTIFY_REMIND = "notify_remind";  // 签到提醒
    public static final String K_NOTIFY_ASKED = "notify_asked";    // 是否已经主动申请过
    // 自动化
    public static final String K_AUTO_ON = "auto_checkin";         // 定时自动签到
    public static final String K_AUTO_TIME = "auto_time";          // "08:30"
    public static final String K_REMIND_TIME = "remind_time";      // "09:30"
    public static final String K_BOOT = "boot_start";              // 开机自启
    public static final String K_RESIDENT = "resident";            // 后台常驻
    /** 最近一次自动签到实际跑完的时间（毫秒），给周期兜底任务判断今天是否已跑过。 */
    public static final String K_AUTO_LAST = "auto_last";

    private static final String PREF = "agent_checkin";
    private static final String K_SERVICES = "services";
    private static final String K_HISTORY = "history";
    private static final String K_CRED = "cred_";
    private static final String K_PROF = "prof_";
    /** 每个平台已经分配到的最大实例序号，删掉的号不回收。 */
    private static final String K_SEQ = "seq_";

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
            saveServices(c, out);
        }
        // 注意：空列表是用户自己删空的，不再补回默认平台（否则删了又会长出来）
        return migrate(c, out);
    }

    /**
     * 老版本存档里没有 apiHost / mode，这里按 id 用内置配置补齐，保留签到记录。
     * 平台下线后（千问办公、豆包工作）对应条目和本地凭据一并清掉。
     */
    private static List<Service> migrate(Context c, List<Service> list) {
        List<Service> defs = Repo.all();
        List<Service> keep = new ArrayList<>();
        List<String> dropped = new ArrayList<>();
        boolean changed = false;
        for (Service s : list) {
            Service d = null;
            for (Service x : defs) {
                if (x.id.equals(s.id)) {
                    d = x;
                    break;
                }
            }
            if (d == null) {
                dropped.add(s.id);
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
            if ("workbuddy".equals(d.id) || "minimax".equals(d.id)) {
                // 这两个平台的网页入口改过：WorkBuddy 去掉 /app，MiniMax 统一到 agent.minimax.cn。
                // 老存档里可能还是旧地址，这里直接用内置配置覆盖。
                if (!d.loginUrl.equals(s.loginUrl) || !d.checkinUrl.equals(s.checkinUrl)
                        || !d.apiHost.equals(s.apiHost)) {
                    s.loginUrl = d.loginUrl;
                    s.checkinUrl = d.checkinUrl;
                    s.apiHost = d.apiHost;
                    changed = true;
                }
            }
            if (!d.name.equals(s.name)) {
                s.name = d.name;
                changed = true;
            }
            keep.add(s);
        }
        if (!dropped.isEmpty()) {
            SharedPreferences.Editor e = prefs(c).edit();
            for (String id : dropped) {
                e.remove(K_CRED + id).remove(K_PROF + id);
            }
            e.apply();
        }
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (Service s : keep) {
            String k = s.key();
            if (seen.contains(k)) {
                // 理论上不会出现；万一存档被手工改出重复，往后顺延一个序号
                do {
                    s.inst++;
                } while (seen.contains(s.key()));
                changed = true;
            }
            seen.add(s.key());
        }
        if (changed || !dropped.isEmpty() || keep.size() != list.size()) {
            saveServices(c, keep);
        }
        return keep;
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
            if (list.get(i).key().equals(target.key())) {
                list.set(i, target);
                break;
            }
        }
        saveServices(c, list);
    }

    /** 按唯一实例键查找（同一平台可能有多个账号，不能用 id 找）。 */
    public static Service findByKey(Context c, String key) {
        if (key == null) {
            return null;
        }
        for (Service s : services(c)) {
            if (s.key().equals(key)) {
                return s;
            }
        }
        return null;
    }

    /**
     * 给某个平台再加一个账号，追加到列表末尾。
     * 序号只增不减：删掉的账号即使重新添加也会拿到新号，
     * 免得新账号沿用旧号、跟历史记录里的同名条目混在一起。
     */
    public static Service addAccount(Context c, String platformId) {
        Service base = null;
        for (Service d : Repo.all()) {
            if (d.id.equals(platformId)) {
                base = d;
                break;
            }
        }
        if (base == null) {
            return null;
        }
        List<Service> list = services(c);
        int max = prefs(c).getInt(K_SEQ + platformId, -1);
        for (Service s : list) {
            if (s.id.equals(platformId)) {
                max = Math.max(max, s.inst);
            }
        }
        int inst = max + 1;
        prefs(c).edit().putInt(K_SEQ + platformId, inst).apply();
        Service s = base.copy();
        s.inst = inst;
        s.lastStatus = Service.ST_NONE;
        s.lastTime = 0L;
        s.lastMsg = "";
        s.lastCredit = 0;
        list.add(s);
        saveServices(c, list);
        return s;
    }

    /** 删除一个账号，连同它的登录凭据与资料；历史记录保留。 */
    public static void removeAccount(Context c, String key) {
        List<Service> list = services(c);
        List<Service> next = new ArrayList<>();
        for (Service s : list) {
            if (!s.key().equals(key)) {
                next.add(s);
            }
        }
        if (next.size() == list.size()) {
            return;
        }
        prefs(c).edit().remove(K_CRED + key).remove(K_PROF + key).apply();
        saveServices(c, next);
    }

    /** 某个平台已经添加了几个账号。 */
    public static int countOf(Context c, String platformId) {
        int n = 0;
        for (Service s : services(c)) {
            if (s.id.equals(platformId)) {
                n++;
            }
        }
        return n;
    }

    public static Service find(Context c, String id) {
        for (Service s : services(c)) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    /** 已登录（保存过凭据）的平台。 */
    public static List<Service> signedIn(Context c) {
        List<Service> out = new ArrayList<>();
        for (Service s : services(c)) {
            if (hasCred(c, s.key())) {
                out.add(s);
            }
        }
        return out;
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
        resetStatus(c, id);
    }

    public static void clearAllCred(Context c) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) {
            if (k.startsWith(K_CRED) || k.startsWith(K_PROF)) {
                e.remove(k);
            }
        }
        e.apply();
        List<Service> list = services(c);
        for (Service s : list) {
            s.lastStatus = Service.ST_NONE;
            s.lastTime = 0L;
            s.lastMsg = "";
            s.lastCredit = 0;
        }
        saveServices(c, list);
    }

    /** 退出登录后把「已签到」标记清掉，首页才会重新显示「登录」。 */
    private static void resetStatus(Context c, String key) {
        List<Service> list = services(c);
        for (Service s : list) {
            if (s.key().equals(key)) {
                s.lastStatus = Service.ST_NONE;
                s.lastTime = 0L;
                s.lastMsg = "";
                s.lastCredit = 0;
                break;
            }
        }
        saveServices(c, list);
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
        addHistory(c, s, status, msg, 0);
    }

    /** credit 为当次到账的积分数量，0 表示平台没有返回。 */
    public static void addHistory(Context c, Service s, int status, String msg, int credit) {
        JSONArray old = history(c);
        JSONArray next = new JSONArray();
        try {
            JSONObject o = new JSONObject();
            o.put("name", s.name);
            o.put("id", s.id);
            if (s.inst > 0) {
                o.put("k", s.key());
                o.put("slot", s.inst + 1);
            }
            o.put("t", System.currentTimeMillis());
            o.put("st", status);
            o.put("msg", msg == null ? "" : msg);
            o.put("cr", Math.max(0, credit));
            next.put(o);
            for (int i = 0; i < old.length() && i < 399; i++) {
                next.put(old.get(i));
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(K_HISTORY, next.toString()).apply();
    }

    public static void clearHistory(Context c) {
        prefs(c).edit().putString(K_HISTORY, "[]").apply();
    }

    /** 某天的历史条目，按时间正序。 */
    public static List<JSONObject> historyOf(Context c, int year, int month, int day) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray arr = history(c);
        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Calendar k = Calendar.getInstance();
            k.setTimeInMillis(o.optLong("t", 0));
            if (k.get(Calendar.YEAR) == year && k.get(Calendar.MONTH) + 1 == month
                    && k.get(Calendar.DAY_OF_MONTH) == day) {
                out.add(o);
            }
        }
        return out;
    }

    /** 某天所有平台到账积分之和。 */
    public static int creditOfDay(Context c, int year, int month, int day) {
        int sum = 0;
        for (JSONObject o : historyOf(c, year, month, day)) {
            if (o.optInt("st", Service.ST_NONE) == Service.ST_OK
                    || o.optInt("st", Service.ST_NONE) == Service.ST_ALREADY) {
                sum += Math.max(0, o.optInt("cr", 0));
            }
        }
        return sum;
    }

    public static int creditToday(Context c) {
        Calendar k = Calendar.getInstance();
        int sum = creditOfDay(c, k.get(Calendar.YEAR), k.get(Calendar.MONTH) + 1,
                k.get(Calendar.DAY_OF_MONTH));
        if (sum == 0) {
            // 老版本的历史条目没有拆分数量，用平台上一次的结果兜底
            for (Service s : services(c)) {
                if (s.doneToday()) {
                    sum += Math.max(0, s.lastCredit);
                }
            }
        }
        return sum;
    }

    /** 某天是否签到过（任一个平台成功即算）。 */
    public static boolean signedOn(Context c, int year, int month, int day) {
        for (JSONObject o : historyOf(c, year, month, day)) {
            int st = o.optInt("st", Service.ST_NONE);
            if (st == Service.ST_OK || st == Service.ST_ALREADY) {
                return true;
            }
        }
        return false;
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
            return Lang.s("今天") + " " + hm;
        }
        boolean yesterday = false;
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (y.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && y.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            yesterday = true;
        }
        if (yesterday) {
            return Lang.s("昨天") + " " + hm;
        }
        if (Lang.isEn()) {
            return Lang.monthDay(then.get(Calendar.YEAR), then.get(Calendar.MONTH) + 1,
                    then.get(Calendar.DAY_OF_MONTH)) + " " + hm;
        }
        return String.format("%d-%02d-%02d %s", then.get(Calendar.YEAR),
                then.get(Calendar.MONTH) + 1, then.get(Calendar.DAY_OF_MONTH), hm);
    }

    public static String todayLabel() {
        Calendar c = Calendar.getInstance();
        return Lang.fullDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.DAY_OF_WEEK));
    }
}

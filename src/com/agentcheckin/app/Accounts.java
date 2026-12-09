package com.agentcheckin.app;

import android.app.Activity;

import java.util.List;

/** 「增加账户」共用的平台选择弹层：首页底部与账户管理页都从这里进。 */
public final class Accounts {

    /** 账号加好之后回调，交给调用方去打开这个新账号的登录页。 */
    public interface Added {
        void onAdded(Service s);
    }

    private Accounts() {
    }

    /** 弹平台选择菜单，确定后追加一条账号记录，再执行 cb。 */
    public static void addDialog(final Activity act, final Theme t, final Added cb) {
        final List<Service> defs = Repo.defaults();
        final int more = defs.size();
        final String[] items = new String[more + 1];
        final int[] icons = new int[more + 1];
        final String[] subs = new String[more + 1];
        int pre = 0;
        boolean hasFree = false;
        for (int i = 0; i < defs.size(); i++) {
            Service d = defs.get(i);
            int n = Store.countOf(act, d.id);
            items[i] = d.name;
            icons[i] = Repo.iconFor(d.id);
            if (n == 0) {
                subs[i] = Lang.s("未添加");
                if (!hasFree) {
                    pre = i;
                    hasFree = true;
                }
            } else {
                subs[i] = Lang.f("已添加 %d 个", n);
            }
        }
        // Qoder 不在默认列表里：只有会员能签，且平台随时可能调整，单独放到最后
        items[more] = Lang.s("更多平台（Qoder，仅会员）");
        icons[more] = R.drawable.ic_qoder;
        subs[more] = Lang.s("默认隐藏，需要手动添加");

        final int start = pre;
        Sheets.picker(act, t, Lang.s("选择平台"), items, icons, subs, start, idx -> {
            if (idx == more) {
                pickQoder(act, t, cb);
                return;
            }
            add(act, t, defs.get(idx), cb);
        });
    }

    private static void add(Activity act, Theme t, Service d, Added cb) {
        Service s = Store.addAccount(act, d.id);
        if (s == null) {
            return;
        }
        android.widget.Toast.makeText(act, Lang.f("已添加 %s", s.name),
                android.widget.Toast.LENGTH_SHORT).show();
        if (cb != null) {
            cb.onAdded(s);
        }
    }

    /**
     * Qoder 的两个版本是两套独立账号：国际版 qoder.com / openapi.qoder.sh，
     * 国内版 qoder.com.cn / openapi.qoder.com.cn，必须分开添加。
     */
    private static void pickQoder(final Activity act, final Theme t, final Added cb) {
        final List<Service> hid = Repo.hidden();
        final String[] items = new String[hid.size()];
        final int[] icons = new int[hid.size()];
        for (int i = 0; i < hid.size(); i++) {
            Service d = hid.get(i);
            boolean cn = "qoder-cn".equals(d.id);
            items[i] = d.name + " · " + Lang.s(cn ? "中国版" : "国际版");
            icons[i] = Repo.iconFor(d.id);
        }
        Sheets.sheet(act, t, Lang.s("选择 Qoder 版本"), items, icons,
                i -> warnQoder(act, t, hid.get(i), cb));
    }

    /** 添加前把条件说清楚：免费账号已经没有这个活动的入口，且未做完整测试。 */
    private static void warnQoder(final Activity act, final Theme t, final Service d, final Added cb) {
        Sheets.alert(act, t, Lang.s("Qoder 每日签到仅限会员"),
                Lang.s("Qoder 从 2026 年 11 月 19 日起只对 Pro 试用和个人订阅用户开放每日签到，免费账号没有入口，也领不到 Credits。\n\n"
                        + "这个入口没有经过完整测试：如果你有会员，可以添加后试一下，但能否成功取决于平台当时的下发情况。"),
                Lang.s("仍然添加"), () -> add(act, t, d, cb), Lang.s("取消"), null);
    }
}

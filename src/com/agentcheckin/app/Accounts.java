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
        final String[] items = new String[defs.size()];
        final int[] icons = new int[defs.size()];
        final String[] subs = new String[defs.size()];
        int pre = 0;
        boolean hasFree = false;
        for (int i = 0; i < defs.size(); i++) {
            Service d = defs.get(i);
            int n = Store.countOf(act, d.id);
            items[i] = d.name;
            icons[i] = Repo.iconFor(d.id);
            if (!Repo.multiAccount(d.id) && n > 0) {
                subs[i] = Lang.s("该平台只支持一个账号");
            } else if (n == 0) {
                subs[i] = Lang.s("未添加");
                if (!hasFree) {
                    pre = i;
                    hasFree = true;
                }
            } else {
                subs[i] = Lang.f("已添加 %d 个", n);
            }
        }
        if (!hasFree) {
            // 都已添加过：默认落在第一个还能再加账号的平台
            for (int i = 0; i < defs.size(); i++) {
                if (Repo.multiAccount(defs.get(i).id)) {
                    pre = i;
                    break;
                }
            }
        }
        final int start = pre;
        Sheets.picker(act, t, Lang.s("选择平台"), items, icons, subs, start, idx -> {
            Service d = defs.get(idx);
            if (!Repo.multiAccount(d.id) && Store.countOf(act, d.id) > 0) {
                // 页面内签到的平台共用同一个 WebView 登录态，多账号没有意义
                android.widget.Toast.makeText(act, Lang.s("该平台只支持一个账号"),
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            Service s = Store.addAccount(act, d.id);
            if (s == null) {
                return;
            }
            android.widget.Toast.makeText(act, Lang.f("已添加 %s", s.name),
                    android.widget.Toast.LENGTH_SHORT).show();
            if (cb != null) {
                cb.onAdded(s);
            }
        });
    }
}

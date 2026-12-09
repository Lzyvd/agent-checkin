package com.agentcheckin.app;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 账户列表的排序规则（纯逻辑，不碰 Android API，方便在电脑上跑用例）。
 *
 * <p>排序结果会被写回存储，所以首页卡片顺序会跟着变；「手动」模式不改顺序，
 * 只由管理页的上移 / 下移按钮逐条调整。
 */
public final class Order {

    public static final int MANUAL = 0;
    public static final int PLATFORM = 1;
    public static final int UNSIGNED = 2;
    public static final int SIGNED = 3;
    public static final int NAME = 4;

    /** 平台在列表里的固定先后，用于「按平台归组」。 */
    private static final String[] PLATFORMS = {
            "workbuddy", "trae", "minimax", "qoder", "qoder-cn"};

    private Order() {
    }

    public static int platformRank(String id) {
        for (int i = 0; i < PLATFORMS.length; i++) {
            if (PLATFORMS[i].equals(id)) {
                return i;
            }
        }
        return PLATFORMS.length;
    }

    /** 把 key 对应的账号上移（dir=-1）或下移（dir=1），越界时原样返回。 */
    public static List<Service> moved(List<Service> in, String key, int dir) {
        List<Service> out = new ArrayList<>(in);
        if (key == null || dir == 0) {
            return out;
        }
        int i = indexOf(out, key);
        int j = i + dir;
        if (i < 0 || j < 0 || j >= out.size()) {
            return out;
        }
        Service a = out.get(i);
        out.set(i, out.get(j));
        out.set(j, a);
        return out;
    }

    private static int indexOf(List<Service> list, String key) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).key().equals(key)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 按指定方式重排。
     *
     * @param names 账号昵称表（key → 昵称），用于「按名称」；可为 null
     * @return 新列表；MANUAL 或条数不足时返回原顺序的副本
     */
    public static List<Service> sorted(List<Service> in, int mode, Map<String, String> names) {
        List<Service> out = new ArrayList<>(in);
        if (mode == MANUAL || out.size() < 2) {
            return out;
        }
        final Map<String, String> nm = names == null ? Collections.<String, String>emptyMap() : names;
        final Collator col = Collator.getInstance(Locale.CHINA);

        Comparator<Service> cmp;
        if (mode == PLATFORM) {
            cmp = (a, b) -> {
                int r = platformRank(a.id) - platformRank(b.id);
                if (r != 0) {
                    return r;
                }
                return a.inst - b.inst;
            };
        } else if (mode == UNSIGNED) {
            // 今天还没签到的排前面，方便一眼看到要处理的
            cmp = (a, b) -> Boolean.compare(a.doneToday(), b.doneToday());
        } else if (mode == SIGNED) {
            cmp = (a, b) -> Boolean.compare(b.doneToday(), a.doneToday());
        } else if (mode == NAME) {
            cmp = (a, b) -> {
                String x = label(a, nm);
                String y = label(b, nm);
                int r = col.compare(x, y);
                if (r != 0) {
                    return r;
                }
                int q = platformRank(a.id) - platformRank(b.id);
                return q != 0 ? q : a.inst - b.inst;
            };
        } else {
            return out;
        }
        Collections.sort(out, cmp);
        return out;
    }

    /** 排序用的显示名：优先账号昵称，其次平台名。 */
    private static String label(Service s, Map<String, String> names) {
        String n = names.get(s.key());
        if (n != null && n.trim().length() > 0) {
            return n.trim();
        }
        return s.name == null ? "" : s.name;
    }
}

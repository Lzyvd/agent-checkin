package com.agentcheckin.app;

import org.json.JSONObject;

/** 通过 GitHub Releases 检查更新。只读公开仓库，不发任何本机数据。 */
public final class Update {

    public static final String REPO = "Lzyvd/agent-checkin";
    public static final String REPO_URL = "https://github.com/" + REPO;
    /** 需求与反馈入口。 */
    public static final String ISSUES_URL = REPO_URL + "/issues/new";
    public static final String API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";

    public interface Cb {
        /**
         * @param hasNew 是否有更高版本
         * @param tag    远端版本号，例 v1.2.0
         * @param notes  更新说明
         * @param url    下载页
         * @param err    非空表示检查失败
         */
        void onResult(boolean hasNew, String tag, String notes, String url, String err);
    }

    private Update() {
    }

    public static void check(final Cb cb) {
        new Thread(() -> {
            String err = "";
            boolean hasNew = false;
            String tag = "";
            String notes = "";
            String url = REPO_URL + "/releases";
            try {
                java.util.Map<String, String> h = new java.util.LinkedHashMap<>();
                h.put("Accept", "application/vnd.github+json");
                h.put("User-Agent", "AgentCheckin");
                Http.R r = Http.req(API, "GET", null, h, null);
                JSONObject j = r.json();
                if (r.code == 404) {
                    err = Lang.s("仓库还没有发布版本");
                } else if (r.code != 200 || j == null) {
                    err = Lang.s("GitHub 返回 HTTP ") + r.code;
                } else {
                    tag = j.optString("tag_name", "");
                    notes = j.optString("body", "");
                    String u = j.optString("html_url", "");
                    if (u.length() > 0) {
                        url = u;
                    }
                    hasNew = newer(tag, MainActivity.VERSION);
                }
            } catch (Exception e) {
                err = String.valueOf(e.getMessage());
            }
            final boolean fn = hasNew;
            final String ft = tag;
            final String fo = notes;
            final String fu = url;
            final String fe = err;
            new android.os.Handler(android.os.Looper.getMainLooper())
                    .post(() -> cb.onResult(fn, ft, fo, fu, fe));
        }).start();
    }

    /** v1.2.0 与 1.1.0 比较：只看前三段数字。 */
    static boolean newer(String remote, String local) {
        int[] a = parse(remote);
        int[] b = parse(local);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i];
            }
        }
        return false;
    }

    private static int[] parse(String v) {
        int[] out = new int[3];
        if (v == null) {
            return out;
        }
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1);
        }
        String[] parts = s.split("[.\\-+]");
        for (int i = 0; i < 3 && i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (Exception ignored) {
            }
        }
        return out;
    }
}

package com.agentcheckin.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 单 Activity + 四个页面（首页 / 日历 / 记录 / 设置），底部 MD3 导航栏。 */
public class MainActivity extends Activity implements HomePage.Callback, SettingsPage.Callback {

    public static final String VERSION = "1.12.6";
    private static final int REQ_WEB = 1001;
    private static final int REQ_MANAGE = 1002;
    private static final int REQ_NOTIF = 1003;
    private static final int TABS = 4;

    private Theme t;
    private LinearLayout root;
    private FrameLayout body;
    private FrameLayout content;
    private View fab;
    private View snack;
    private HomePage home;
    private CheckinEngine engine;
    private View currentView;
    private int tab = -1;
    private int lastNav = -1;
    private boolean batchRunning;
    private boolean profiling;
    private boolean waitingNotifySettings;
    private boolean seenExact;
    private boolean seenBattery;
    private long seenAutoLast;
    private long lastBack;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinearLayout[] pills = new LinearLayout[TABS];
    private final View[] indicators = new View[TABS];
    private final ImageView[] icons = new ImageView[TABS];
    private final TextView[] labels = new TextView[TABS];
    private final int[] iconTint = new int[TABS];
    private final int[] labelTint = new int[TABS];

    private final Runnable snackHide = new Runnable() {
        @Override
        public void run() {
            final View v = snack;
            snack = null;
            if (v == null) {
                return;
            }
            v.animate().alpha(0f).translationY(Ui.dp(12)).setDuration(170)
                    .setInterpolator(Anim.EASE_ACCEL)
                    .withEndAction(() -> {
                        if (body != null) {
                            body.removeView(v);
                        }
                    }).start();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.init(this);
        Lang.init(this);
        Theme.invalidate();
        t = Theme.get(this);
        seenExact = Auto.exactOk(this);
        seenBattery = Auto.batteryOk(this);
        seenAutoLast = Store.prefs(this).getLong(Store.K_AUTO_LAST, 0L);

        Notify.ensure(this);
        Auto.schedule(this);

        applyBars();
        buildRoot();
        selectTab(savedInstanceState == null ? 0 : savedInstanceState.getInt("tab", 0));
        maybeGuide();
        askNotifyOnce();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    private void applyBars() {
        getWindow().setBackgroundDrawable(new ColorDrawable(t.surface));
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(t.oled ? 0xFF000000 : 0);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!t.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void buildRoot() {
        root = Ui.column(this);
        root.setBackgroundColor(t.surface);
        root.setPadding(0, Ui.statusBarHeight(this), 0, Ui.navBarHeight(this));
        setContentView(root);

        body = new FrameLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        content = new FrameLayout(this);
        content.setBackgroundColor(t.surface);

        engine = new CheckinEngine(this);
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(Ui.dp(360), Ui.dp(640));
        body.addView(engine.getView(), wlp);

        body.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        fab = buildFab();
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(56));
        flp.gravity = Gravity.BOTTOM | Gravity.END;
        flp.setMargins(0, 0, Ui.dp(18), Ui.dp(18));
        body.addView(fab, flp);

        LinearLayout nav = Ui.row(this);
        nav.setBackgroundColor(t.oled ? 0xFF0A0A0B : t.sContainer);
        nav.setPadding(0, Ui.dp(10), 0, Ui.dp(6));
        nav.addView(navItem(0, R.drawable.ic_home, Lang.s("首页")), Ui.weightH(64));
        nav.addView(navItem(1, R.drawable.ic_calendar, Lang.s("日历")), Ui.weightH(64));
        nav.addView(navItem(2, R.drawable.ic_history, Lang.s("记录")), Ui.weightH(64));
        nav.addView(navItem(3, R.drawable.ic_settings, Lang.s("设置")), Ui.weightH(64));
        root.addView(nav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(80)));
    }

    private View buildFab() {
        LinearLayout fabBox = new LinearLayout(this);
        fabBox.setOrientation(LinearLayout.HORIZONTAL);
        fabBox.setGravity(Gravity.CENTER);
        fabBox.setBackground(Ui.ripple(t.primaryContainer, 18, Ui.alpha(t.onPrimaryContainer, 0.16f)));
        fabBox.setElevation(Ui.dp(3));
        Ui.pad(fabBox, 20, 0, 22, 0);
        fabBox.addView(Ui.icon(this, R.drawable.ic_list_check, t.onPrimaryContainer, 20));
        TextView lbl = Ui.text(this, Lang.s("一键签到"), 14, t.onPrimaryContainer, true);
        LinearLayout.LayoutParams llp = Ui.wrap();
        llp.leftMargin = Ui.dp(10);
        fabBox.addView(lbl, llp);
        fabBox.setOnClickListener(v -> batchCheckin());
        Anim.press(fabBox, 0.94f);
        return fabBox;
    }

    private View navItem(final int index, int iconRes, String label) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);

        // 胶囊 = 透明水波纹底 + 可渐显的选中指示层 + 图标
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(Ui.ripple(0x00000000, 16, Ui.alpha(t.onSurface, 0.12f)));
        pill.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(64), Ui.dp(32)));

        FrameLayout holder = new FrameLayout(this);
        View ind = new View(this);
        ind.setBackground(Ui.round(t.secondaryContainer, 16));
        ind.setAlpha(0f);
        ind.setVisibility(View.INVISIBLE);
        holder.addView(ind, new FrameLayout.LayoutParams(Ui.dp(64), Ui.dp(32)));
        ImageView ic = Ui.icon(this, iconRes, t.onSurfaceVariant, 22);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
        ilp.gravity = Gravity.CENTER;
        holder.addView(ic, ilp);
        pill.addView(holder, new LinearLayout.LayoutParams(Ui.dp(64), Ui.dp(32)));
        item.addView(pill);

        TextView lb = Ui.text(this, label, 11.5f, t.onSurfaceVariant, true);
        LinearLayout.LayoutParams llp = Ui.wrap();
        llp.topMargin = Ui.dp(4);
        item.addView(lb, llp);

        item.setOnClickListener(v -> selectTab(index));

        pills[index] = pill;
        indicators[index] = ind;
        icons[index] = ic;
        labels[index] = lb;
        return item;
    }

    private void updateNav() {
        final boolean animate = lastNav >= 0 && lastNav != tab && Anim.on(this);
        for (int i = 0; i < TABS; i++) {
            final int idx = i;
            boolean on = idx == tab;
            if (pills[idx] == null) {
                continue;
            }
            View ind = indicators[idx];
            if (on) {
                // 先取消旧动画再置可见：cancel 可能同步跑完上一段淡出动画的收尾
                ind.animate().cancel();
                ind.setVisibility(View.VISIBLE);
                if (animate) {
                    ind.setAlpha(0f);
                    ind.setScaleX(0.55f);
                    ind.setScaleY(0.55f);
                    ind.animate().alpha(1f).scaleX(1f).scaleY(1f)
                            .setDuration(260).setInterpolator(Anim.EASE_POP).start();
                } else {
                    ind.setAlpha(1f);
                    ind.setScaleX(1f);
                    ind.setScaleY(1f);
                }
            } else if (ind.getVisibility() == View.VISIBLE) {
                ind.animate().cancel();
                if (animate) {
                    ind.animate().alpha(0f).scaleX(0.72f).scaleY(0.72f)
                            .setDuration(150).setInterpolator(Anim.EASE_ACCEL)
                            .withEndAction(() -> {
                                if (tab != idx) {
                                    ind.setVisibility(View.INVISIBLE);
                                }
                            }).start();
                } else {
                    ind.setAlpha(0f);
                    ind.setVisibility(View.INVISIBLE);
                }
            }

            int icTo = on ? t.onSecondaryContainer : t.onSurfaceVariant;
            if (animate && iconTint[idx] != 0) {
                Anim.tint(icons[idx], iconTint[idx], icTo, 200);
            } else {
                icons[idx].setColorFilter(icTo);
            }
            iconTint[idx] = icTo;

            int txTo = on ? t.onSurface : t.onSurfaceVariant;
            if (animate && labelTint[idx] != 0) {
                Anim.tintText(labels[idx], labelTint[idx], txTo, 200);
            } else {
                labels[idx].setTextColor(txTo);
            }
            labelTint[idx] = txTo;
        }
        if (tab >= 0 && lastNav >= 0 && tab != lastNav && pills[tab] != null) {
            Anim.pop(icons[tab]);
            animLabel(labels[tab]);
        }
        lastNav = tab;
    }

    private void animLabel(TextView v) {
        if (v == null || !Anim.on(this)) {
            return;
        }
        v.setAlpha(0.3f);
        v.animate().alpha(1f).setDuration(220).setInterpolator(Anim.EASE_DECEL).start();
    }

    private void selectTab(int i) {
        if (i < 0 || i >= TABS || (i == tab && currentView != null)) {
            return;
        }
        final View old = currentView;
        final boolean first = old == null;
        final int oldTab = tab;
        tab = i;
        View v;
        if (i == 0) {
            home = new HomePage(this, t, this);
            v = home.view();
        } else if (i == 1) {
            home = null;
            v = new CalendarPage(this, t).view();
        } else if (i == 2) {
            home = null;
            v = new HistoryPage(this, t, null).view();
        } else {
            home = null;
            v = new SettingsPage(this, t, this).view();
        }
        // 首帧（含重建）直接定好悬浮按钮的位置，切换时才播动画
        if (first) {
            fab.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        } else {
            Anim.fab(fab, i == 0);
        }
        content.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        currentView = v;
        Anim.tabIn(v, old, oldTab < 0 || oldTab == i ? 0 : (i > oldTab ? 1 : -1));
        updateNav();
        if (i == 0) {
            h.postDelayed(this::refreshProfiles, 300);
        }
    }

    /** 首次启动主动申请一次通知权限（Android 13+），之后交给设置页里的开关。 */
    private void askNotifyOnce() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (Store.prefs(this).getBoolean(Store.K_NOTIFY_ASKED, false)) {
            return;
        }
        Store.prefs(this).edit().putBoolean(Store.K_NOTIFY_ASKED, true).apply();
        h.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            }
        }, 700);
    }

    private void maybeGuide() {
        if (Store.prefs(this).getBoolean(Store.K_GUIDED, false)) {
            return;
        }
        Store.prefs(this).edit().putBoolean(Store.K_GUIDED, true).apply();
        Sheets.alert(this, t, Lang.s("先登录一次，之后只点签到"),
                Lang.s("每个平台第一次使用：点卡片进入登录页，用账号登录后按右上角「保存」。\n\n"
                        + "保存的是系统 WebView 里的 Cookie 和页面令牌，只留在本机。"
                        + "之后点「签到」就会直接调用该平台的签到接口，不需要再打开页面。"),
                Lang.s("知道了"), null, null, null);
    }

    // ---------- 首页回调 ----------

    @Override
    public void checkin(Service s) {
        if (AutoRunner.RUNNING) {
            snack(Lang.s("后台正在自动签到，请稍候"));
            return;
        }
        if (engine.isBusy()) {
            snack(Lang.s("正在签到中，请稍候"));
            return;
        }
        if (!Store.hasCred(this, s.key())) {
            login(s);
            return;
        }
        snack(Lang.f("正在签到 · %s", s.name));
        engine.runOne(s, new CheckinEngine.Listener() {
            @Override
            public void onStart(Service x) {
            }

            @Override
            public void onResult(Service x, int status, String msg) {
                if (home != null) {
                    home.reload();
                }
            }

            @Override
            public void onDone(int ok, int total) {
                snack(doneText(s, ok));
                refreshProfiles();
            }
        });
    }

    @Override
    public void login(Service s) {
        login(s, false);
    }

    /**
     * 打开登录页。
     * fresh 为 true 时是新建账号：先清空浏览器会话，开一个未登录的干净页面；
     * 否则按这个账号存下的 Cookie / 页面存储把登录状态恢复出来。
     */
    private void login(Service s, boolean fresh) {
        Intent it = new Intent(this, CheckinWebActivity.class);
        it.putExtra(CheckinWebActivity.EXTRA_ID, s.key());
        it.putExtra(CheckinWebActivity.EXTRA_FRESH, fresh);
        startActivityForResult(it, REQ_WEB);
    }

    @Override
    public void addAccount() {
        Accounts.addDialog(this, t, s -> {
            if (home != null) {
                home.reloadBottom();
            }
            // 直接把这个新账号的空白登录页打开，省得用户再点一次
            login(s, true);
        });
    }

    @Override
    public void manage() {
        startActivityForResult(new Intent(this, ManageActivity.class), REQ_MANAGE);
    }

    private String doneText(Service s, int ok) {
        String m = s.lastMsg != null && s.lastMsg.length() > 0 ? s.lastMsg : s.statusText();
        return s.name + " · " + m;
    }

    @Override
    public void batchCheckin() {
        if (AutoRunner.RUNNING) {
            snack(Lang.s("后台正在自动签到，请稍候"));
            return;
        }
        if (batchRunning || engine.isBusy()) {
            snack(Lang.s("正在签到中，请稍候"));
            return;
        }
        List<Service> all = Store.services(this);
        final List<Service> todo = new ArrayList<>();
        int noLogin = 0;
        for (Service s : all) {
            if (!Store.hasCred(this, s.key())) {
                // 没登录的平台不参与一键签到，也不计入进度
                noLogin++;
                continue;
            }
            if (s.doneToday()) {
                continue;
            }
            todo.add(s);
        }
        if (todo.isEmpty()) {
            snack(noLogin > 0
                    ? Lang.f("还有 %d 个平台没登录，点卡片登录一次", noLogin)
                    : Lang.s("今天已经全部签完"));
            return;
        }
        batchRunning = true;
        fab.setEnabled(false);
        fab.setAlpha(0.55f);
        int delay = Math.max(200, Store.prefs(this).getInt(Store.K_DELAY, 2) * 250);
        final int total = todo.size();
        final int skip = noLogin;
        engine.run(todo, delay, new CheckinEngine.Listener() {
            private int step;

            @Override
            public void onStart(Service s) {
                step++;
                snack(Lang.f("正在签到 %d/%d · %s", step, total, s.name));
            }

            @Override
            public void onResult(Service s, int status, String msg) {
                if (home != null) {
                    home.reload();
                }
            }

            @Override
            public void onDone(int ok, int tt) {
                batchRunning = false;
                fab.setEnabled(true);
                fab.setAlpha(1f);
                if (home != null) {
                    home.reload();
                }
                String tail = skip > 0 ? Lang.f("（%d 个未登录已跳过）", skip) : "";
                snack(Lang.f("完成：%d/%d 个平台已签到", ok, tt) + tail);
                refreshProfiles();
            }
        });
    }

    /** 后台补齐昵称与余额；10 分钟内不重复请求。 */
    private void refreshProfiles() {
        if (profiling) {
            return;
        }
        final long now = System.currentTimeMillis();
        final List<Service> todo = new ArrayList<>();
        for (Service s : Store.services(this)) {
            if (!Store.hasCred(this, s.key())) {
                continue;
            }
            Profile p = Store.profile(this, s.key());
            if (p.ts > 0 && p.hasName() && now - p.ts < 10 * 60 * 1000L) {
                continue;
            }
            todo.add(s);
        }
        if (todo.isEmpty()) {
            return;
        }
        profiling = true;
        new Thread(() -> {
            boolean changed = false;
            for (Service s : todo) {
                Profile p = Api.profile(s, Store.cred(this, s.key()));
                if (!p.empty()) {
                    Store.saveProfile(this, s.key(), p);
                    changed = true;
                }
            }
            final boolean c = changed;
            h.post(() -> {
                profiling = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (c && home != null) {
                    home.reload();
                }
            });
        }).start();
    }

    // ---------- 设置回调 ----------

    @Override
    public void onChange() {
        // 等弹层退场动画结束、窗口真的关掉之后再重建，避免在动画中途销毁 Activity
        h.postDelayed(this::rebuildUi, 80);
    }

    @Override
    public void toast(String msg) {
        snack(msg);
    }

    @Override
    public void onSettingsChanged() {
        Auto.schedule(this);
    }

    @Override
    public void requestNotifyPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            return;
        }
        if (!Notify.allowed(this)) {
            // 权限给了但系统里把通知开关关了，只能去系统的应用通知设置页
            try {
                Intent it = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                it.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                waitingNotifySettings = true;
                startActivity(it);
            } catch (Exception ignored) {
            }
            snack(Lang.s("请在系统设置里允许通知"));
            return;
        }
        Store.prefs(this).edit().putBoolean(Store.K_NOTIFY_ON, true).apply();
        Notify.ensure(this);
        Auto.schedule(this);
        snack(Lang.s("通知已开启"));
        if (tab == 3) {
            rebuildUi();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_NOTIF) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Store.prefs(this).edit().putBoolean(Store.K_NOTIFY_ON, ok).apply();
            Auto.schedule(this);
            if (ok) {
                Notify.ensure(this);
                snack(Lang.s("通知已开启"));
            } else {
                snack(Lang.s("没有通知权限，签到提醒与完成通知都不会显示"));
            }
            if (tab == 3) {
                rebuildUi();
            }
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    /**
     * 原地重建界面：换配色 / 换语言 / 改完设置后调用。
     *
     * <p>以前这里用 recreate()，如果是在弹层的点击回调里调用，窗口还在播退场动画，
     * Activity 先被销毁，Dialog 的窗口就成了野指针，表现是切配色必闪退。
     * 改成同一 Activity 内重建视图树，窗口和 Token 都不换，动画也能正常收尾。
     */
    private void rebuildUi() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        final int keep = tab < 0 ? 0 : tab;
        if (engine != null) {
            engine.destroy();
            engine = null;
        }
        snack = null;
        home = null;
        currentView = null;
        fab = null;
        lastNav = -1;
        for (int i = 0; i < TABS; i++) {
            pills[i] = null;
            indicators[i] = null;
            icons[i] = null;
            labels[i] = null;
            iconTint[i] = 0;
            labelTint[i] = 0;
        }
        Theme.invalidate();
        t = Theme.get(this);
        applyBars();
        if (root != null) {
            root.removeAllViews();
        }
        buildRoot();
        selectTab(keep);
        // 换配色 / 换语言后，新界面从中心圆形揭开（系统 ViewAnimationUtils）
        Anim.revealIn(root);
    }

    @Override
    public void onBackPressed() {
        if (tab != 0) {
            selectTab(0);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastBack < 2000) {
            super.onBackPressed();
            return;
        }
        lastBack = now;
        snack(Lang.s("再按一次退出"));
    }

    // ---------- 杂项 ----------

    private void snack(String msg) {
        if (snack != null) {
            body.removeView(snack);
            snack = null;
        }
        h.removeCallbacks(snackHide);

        LinearLayout bar = Ui.row(this);
        bar.setBackground(Ui.round(t.inverseSurface, 14));
        bar.setElevation(Ui.dp(6));
        Ui.pad(bar, 16, 13, 16, 13);
        TextView tv = Ui.text(this, msg, 13, t.inverseOnSurface, false);
        tv.setMaxLines(3);
        bar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.setMargins(Ui.dp(16), 0, Ui.dp(16), Ui.dp(88));
        body.addView(bar, lp);

        bar.setAlpha(0f);
        bar.setTranslationY(Ui.dp(18));
        bar.animate().alpha(1f).translationY(0f).setDuration(200)
                .setInterpolator(Anim.EASE_DECEL).start();
        snack = bar;
        h.postDelayed(snackHide, 3600);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_MANAGE) {
            // 管理页里可能删了账号，回来重新读一遍
            if (home != null) {
                home.reload();
            }
            refreshProfiles();
            return;
        }
        if (requestCode != REQ_WEB) {
            return;
        }
        if (home != null) {
            home.reload();
        }
        if (data != null && data.getBooleanExtra(CheckinWebActivity.EXTRA_AUTO, false)) {
            Service s = Store.findByKey(this, data.getStringExtra(CheckinWebActivity.EXTRA_ID));
            if (s != null && !engine.isBusy()) {
                checkin(s);
            }
        }
    }

    /** 回到前台时盯一眼：后台自动签到跑完了就刷新首页与积分。 */
    private final Runnable autoWatch = new Runnable() {
        @Override
        public void run() {
            long last = Store.prefs(MainActivity.this).getLong(Store.K_AUTO_LAST, 0L);
            if (last != seenAutoLast) {
                seenAutoLast = last;
                if (home != null) {
                    home.reload();
                }
                refreshProfiles();
            }
            if (!isFinishing() && !isDestroyed()) {
                h.postDelayed(this, 2000);
            }
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        boolean needRebuild = false;
        // 从系统「应用通知设置」返回：权限可能刚被打开，补通知、重排提醒闹钟并刷新设置页
        if (waitingNotifySettings) {
            waitingNotifySettings = false;
            if (Notify.allowed(this)) {
                Store.prefs(this).edit().putBoolean(Store.K_NOTIFY_ON, true).apply();
                Notify.ensure(this);
                Auto.schedule(this);
                snack(Lang.s("通知已开启"));
                needRebuild = true;
            }
        }
        // 从系统「精确闹钟」/「忽略电池优化」/「应用详情」返回：状态可能变了，重排并按需刷新设置页
        boolean ex = Auto.exactOk(this);
        boolean bat = Auto.batteryOk(this);
        if (ex != seenExact || bat != seenBattery) {
            seenExact = ex;
            seenBattery = bat;
            Auto.schedule(this);
            if (Auto.on(this)) {
                // 刚拿到精确闹钟权限 / 电池白名单：把还没签的一次性作业重新尽快排上（如果今天已过点）
                if (Auto.dueNow(this) && Auto.hasPending(this)) {
                    AutoJobService.runSoon(this, 0L);
                }
            }
            needRebuild = true;
        }
        long last = Store.prefs(this).getLong(Store.K_AUTO_LAST, 0L);
        if (last != seenAutoLast) {
            seenAutoLast = last;
            if (home != null) {
                home.reload();
            }
            refreshProfiles();
        }
        if (needRebuild && tab == 3) {
            rebuildUi();
        }
        h.removeCallbacks(autoWatch);
        h.postDelayed(autoWatch, 1500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(autoWatch);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        home = null;
        if (engine != null) {
            engine.destroy();
        }
        super.onDestroy();
    }
}

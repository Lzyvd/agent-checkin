package com.agentcheckin.app;

import android.app.Activity;
import android.content.Intent;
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

/** 单 Activity + 三个页面，底部 MD3 导航栏。 */
public class MainActivity extends Activity implements HomePage.Callback, SettingsPage.Callback {

    public static final String VERSION = "1.0.0";
    private static final int REQ_WEB = 1001;

    private Theme t;
    private LinearLayout root;
    private FrameLayout body;
    private FrameLayout content;
    private View fab;
    private View snack;
    private HomePage home;
    private CheckinEngine engine;
    private int tab = -1;
    private boolean batchRunning;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinearLayout[] pills = new LinearLayout[3];
    private final ImageView[] icons = new ImageView[3];
    private final TextView[] labels = new TextView[3];

    private final Runnable snackHide = new Runnable() {
        @Override
        public void run() {
            final View v = snack;
            snack = null;
            if (v == null) {
                return;
            }
            v.animate().alpha(0f).translationY(Ui.dp(12)).setDuration(160)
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
        Theme.invalidate();
        t = Theme.get(this);

        applyBars();
        buildRoot();
        selectTab(savedInstanceState == null ? 0 : savedInstanceState.getInt("tab", 0));
        maybeGuide();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    private void applyBars() {
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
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
        nav.setBackgroundColor(t.sContainer);
        nav.setPadding(0, Ui.dp(10), 0, Ui.dp(6));
        nav.addView(navItem(0, R.drawable.ic_home, "首页"), Ui.weightH(64));
        nav.addView(navItem(1, R.drawable.ic_history, "记录"), Ui.weightH(64));
        nav.addView(navItem(2, R.drawable.ic_settings, "设置"), Ui.weightH(64));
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
        TextView lbl = Ui.text(this, "一键签到", 14, t.onPrimaryContainer, true);
        LinearLayout.LayoutParams llp = Ui.wrap();
        llp.leftMargin = Ui.dp(10);
        fabBox.addView(lbl, llp);
        fabBox.setOnClickListener(v -> batchCheckin());
        return fabBox;
    }

    private View navItem(final int index, int iconRes, String label) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);

        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(Ui.ripple(0x00000000, 16, Ui.alpha(t.onSurface, 0.12f)));
        pill.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(64), Ui.dp(32)));
        ImageView ic = Ui.icon(this, iconRes, t.onSurfaceVariant, 22);
        pill.addView(ic);
        item.addView(pill);

        TextView lb = Ui.text(this, label, 11.5f, t.onSurfaceVariant, true);
        LinearLayout.LayoutParams llp = Ui.wrap();
        llp.topMargin = Ui.dp(4);
        item.addView(lb, llp);

        item.setOnClickListener(v -> selectTab(index));

        pills[index] = pill;
        icons[index] = ic;
        labels[index] = lb;
        return item;
    }

    private void updateNav() {
        for (int i = 0; i < 3; i++) {
            boolean on = i == tab;
            if (pills[i] == null) {
                continue;
            }
            pills[i].setBackground(Ui.ripple(on ? t.secondaryContainer : 0x00000000, 16,
                    Ui.alpha(on ? t.onSecondaryContainer : t.onSurface, 0.14f)));
            icons[i].setColorFilter(on ? t.onSecondaryContainer : t.onSurfaceVariant);
            labels[i].setTextColor(on ? t.onSurface : t.onSurfaceVariant);
        }
    }

    private void selectTab(int i) {
        tab = i;
        content.removeAllViews();
        View v;
        if (i == 0) {
            home = new HomePage(this, t, this);
            v = home.view();
            if (fab != null) {
                fab.setVisibility(View.VISIBLE);
            }
        } else if (i == 1) {
            home = null;
            v = new HistoryPage(this, t, null).view();
            if (fab != null) {
                fab.setVisibility(View.GONE);
            }
        } else {
            home = null;
            v = new SettingsPage(this, t, this).view();
            if (fab != null) {
                fab.setVisibility(View.GONE);
            }
        }
        content.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(160).start();
        updateNav();
    }

    private void maybeGuide() {
        if (Store.prefs(this).getBoolean(Store.K_GUIDED, false)) {
            return;
        }
        Store.prefs(this).edit().putBoolean(Store.K_GUIDED, true).apply();
        Sheets.alert(this, t, "先登录一次",
                "每个平台第一次使用，需要在页面里登录一次。Cookie 由系统 WebView 保存在本机，之后点「签到」就能直接运行。\n\n"
                        + "如果自动没认出签到按钮：可以在页面里手动签到，再按「标记已签」；"
                        + "也可以在右上角菜单里把当前页设为签到页。",
                "开始使用", null, null, null);
    }

    // ---------- 首页回调 ----------

    @Override
    public void openService(Service s, boolean auto) {
        Intent it = new Intent(this, CheckinWebActivity.class);
        it.putExtra(CheckinWebActivity.EXTRA_ID, s.id);
        it.putExtra(CheckinWebActivity.EXTRA_AUTO, auto);
        startActivityForResult(it, REQ_WEB);
    }

    @Override
    public void editService(Service s) {
        openService(s, false);
    }

    @Override
    public void batchCheckin() {
        if (batchRunning || engine.isBusy()) {
            snack("正在签到中，请稍候");
            return;
        }
        List<Service> all = Store.services(this);
        final List<Service> todo = new ArrayList<>();
        for (Service s : all) {
            if (!s.doneToday()) {
                todo.add(s);
            }
        }
        if (todo.isEmpty()) {
            snack("今天已经全部签完");
            return;
        }
        batchRunning = true;
        fab.setEnabled(false);
        fab.setAlpha(0.55f);
        int delay = Store.prefs(this).getInt(Store.K_DELAY, 2) * 1000;
        final int total = todo.size();
        engine.run(todo, delay, new CheckinEngine.Listener() {
            private int step;

            @Override
            public void onStart(Service s) {
                step++;
                snack("正在签到 " + step + "/" + total + " · " + s.name);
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
                snack("完成：" + ok + "/" + tt + " 个平台已签到");
            }
        });
    }

    // ---------- 设置回调 ----------

    @Override
    public void onChange() {
        recreate();
    }

    @Override
    public void toast(String msg) {
        snack(msg);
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
        bar.animate().alpha(1f).translationY(0f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).start();
        snack = bar;
        h.postDelayed(snackHide, 3600);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_WEB && home != null) {
            home.reload();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (engine != null) {
            engine.destroy();
        }
        super.onDestroy();
    }
}

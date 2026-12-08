package com.agentcheckin.app;

import android.content.Context;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/**
 * 统一动效层。所有时长、曲线集中在这里，方便一处调参。
 *
 * <p>设置里的「界面动画」关掉后，这里所有方法都退化成瞬时切换；
 * 系统开发者选项里把动画缩放设为 0 时同样视为关闭。
 */
public final class Anim {

    /** 弹层遮罩最终不透明度。 */
    private static final float DIM = 0.45f;

    private Anim() {
    }

    /** 用户是否勾选了动画（只看设置，不看系统）。 */
    public static boolean enabled(Context c) {
        return Store.prefs(c).getBoolean(Store.K_ANIM, true);
    }

    public static void setEnabled(Context c, boolean v) {
        Store.prefs(c).edit().putBoolean(Store.K_ANIM, v).apply();
    }

    /** 当前是否应该播动画：设置开 + 系统未关闭动画。 */
    public static boolean on(Context c) {
        if (c == null || !enabled(c)) {
            return false;
        }
        try {
            float s = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return s > 0.01f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    // ---------- 板块切换 ----------

    /**
     * 板块切换：旧页缩小淡出并移除，新页淡入，列表内容自上而下依次浮现。
     * 调用前新页已经加进容器。
     */
    public static void tabIn(View in, View out) {
        final Context c = in.getContext();
        if (!on(c)) {
            remove(out);
            return;
        }
        // 淡出淡入错开一点：旧页先快速退场，新页随后淡入，避免两页文字叠在一起
        in.setAlpha(0f);
        in.setScaleX(0.98f);
        in.setScaleY(0.98f);
        in.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(70)
                .setDuration(230)
                .setInterpolator(new DecelerateInterpolator(1.3f)).start();

        if (out != null) {
            out.setEnabled(false);
            out.animate().alpha(0f).scaleX(1.02f).scaleY(1.02f)
                    .setDuration(120)
                    .setInterpolator(new AccelerateInterpolator())
                    .withEndAction(() -> remove(out)).start();
        }
        stagger(listOf(in), 130, 24);
    }

    private static void remove(View v) {
        if (v != null && v.getParent() instanceof ViewGroup) {
            ((ViewGroup) v.getParent()).removeView(v);
        }
    }

    /** 找到页面里滚动容器内的内容列，作为依次浮现的对象。 */
    private static ViewGroup listOf(View root) {
        List<View> queue = new ArrayList<>();
        queue.add(root);
        int guard = 0;
        while (!queue.isEmpty() && guard++ < 400) {
            View v = queue.remove(0);
            if (v instanceof ScrollView) {
                ViewGroup sc = (ViewGroup) v;
                if (sc.getChildCount() > 0 && sc.getChildAt(0) instanceof ViewGroup) {
                    return (ViewGroup) sc.getChildAt(0);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return null;
    }

    /** 让子视图错开时间上浮淡入。 */
    public static void stagger(ViewGroup parent, int startDelay, int step) {
        if (parent == null || !on(parent.getContext())) {
            return;
        }
        for (int i = 0; i < parent.getChildCount(); i++) {
            View ch = parent.getChildAt(i);
            ch.setAlpha(0f);
            ch.setTranslationY(Ui.dp(12));
            ch.animate().alpha(1f).translationY(0f)
                    .setStartDelay(startDelay + Math.min(i, 9) * step)
                    .setDuration(240)
                    .setInterpolator(new DecelerateInterpolator(1.4f))
                    .start();
        }
    }

    // ---------- 日历翻月 ----------

    /**
     * 翻月：整块内容先朝翻页方向退场，重建后再从反方向滑入。
     * rebuild 在中间时刻被调用。
     */
    public static void monthSwitch(final View body, final int dir, final Runnable rebuild) {
        if (!on(body.getContext())) {
            rebuild.run();
            return;
        }
        final float outX = Ui.dp(dir > 0 ? -30 : 30);
        final float inX = Ui.dp(dir > 0 ? 34 : -34);
        body.animate().cancel();
        body.animate().alpha(0.12f).translationX(outX)
                .setDuration(115)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    body.setTranslationX(inX);
                    body.setAlpha(0.12f);
                    rebuild.run();
                    body.animate().alpha(1f).translationX(0f)
                            .setDuration(235)
                            .setInterpolator(new DecelerateInterpolator(1.4f))
                            .start();
                }).start();
    }

    /** 月份标题的小幅翻动。 */
    public static void monthLabel(View label, int dir) {
        if (!on(label.getContext())) {
            return;
        }
        label.setAlpha(0f);
        label.setTranslationY(Ui.dp(dir > 0 ? 8 : -8));
        label.animate().alpha(1f).translationY(0f).setDuration(230)
                .setInterpolator(new DecelerateInterpolator(1.4f)).start();
    }

    // ---------- 居中弹层 ----------

    /** 让窗口的系统遮罩从透明渐变到目标值，避免弹层出现时背景「啪」地变暗。 */
    private static void dim(final android.view.Window w, final float to, int duration, boolean instant) {
        if (w == null) {
            return;
        }
        if (instant) {
            w.setDimAmount(to);
            return;
        }
        final float from = w.getAttributes().dimAmount;
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(from, to);
        a.setDuration(duration);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(x -> w.setDimAmount((float) x.getAnimatedValue()));
        a.start();
    }

    public static void dialogIn(final View panel, android.view.Window w) {
        Context c = panel.getContext();
        final boolean on = on(c);
        dim(w, DIM, 220, !on);
        if (!on) {
            return;
        }
        panel.setScaleX(0.90f);
        panel.setScaleY(0.90f);
        panel.setAlpha(0f);
        panel.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(250)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
    }

    public static void dialogOut(final View panel, final android.view.Window w, final Runnable end) {
        Context c = panel.getContext();
        final boolean on = on(c);
        dim(w, 0f, 140, !on);
        if (!on) {
            if (end != null) {
                end.run();
            }
            return;
        }
        panel.animate().scaleX(0.94f).scaleY(0.94f).alpha(0f)
                .setDuration(140)
                .setInterpolator(new AccelerateInterpolator()).start();
        panel.postDelayed(() -> {
            if (end != null) {
                end.run();
            }
        }, 140);
    }

    // ---------- 底部弹层 ----------

    public static void sheetIn(final View panel, android.view.Window w, final View root) {
        Context c = panel.getContext();
        final boolean on = on(c);
        dim(w, DIM, 240, !on);
        if (!on) {
            return;
        }
        final float h = root.getHeight() > 0 ? root.getHeight() : Ui.dp(620);
        panel.setTranslationY(h);
        panel.animate().translationY(0f)
                .setDuration(290)
                .setInterpolator(new DecelerateInterpolator(1.7f)).start();
    }

    public static void sheetOut(final View panel, final android.view.Window w, final View root,
                                final Runnable end) {
        Context c = panel.getContext();
        final boolean on = on(c);
        dim(w, 0f, 200, !on);
        if (!on) {
            if (end != null) {
                end.run();
            }
            return;
        }
        final float h = root.getHeight() > 0 ? root.getHeight() : Ui.dp(620);
        panel.animate().translationY(h)
                .setDuration(200)
                .setInterpolator(new AccelerateInterpolator()).start();
        panel.postDelayed(() -> {
            if (end != null) {
                end.run();
            }
        }, 200);
    }

    // ---------- 小组件 ----------

    /** 导航栏选中项的一次轻微弹跳。 */
    public static void pop(View v) {
        if (!on(v.getContext())) {
            return;
        }
        v.setScaleX(0.86f);
        v.setScaleY(0.86f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(new OvershootInterpolator(1.8f)).start();
    }

    /** 悬浮按钮的显示 / 收起。 */
    public static void fab(View v, boolean show) {
        if (v == null) {
            return;
        }
        if (!on(v.getContext())) {
            v.setVisibility(show ? View.VISIBLE : View.GONE);
            return;
        }
        if (!show && v.getVisibility() != View.VISIBLE) {
            return;
        }
        v.animate().cancel();
        if (show) {
            v.setVisibility(View.VISIBLE);
            v.setScaleX(0.75f);
            v.setScaleY(0.75f);
            v.setAlpha(0f);
            v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(230)
                    .setInterpolator(new OvershootInterpolator(1.3f)).start();
        } else {
            v.animate().scaleX(0.75f).scaleY(0.75f).alpha(0f)
                    .setDuration(150)
                    .setInterpolator(new AccelerateInterpolator())
                    .withEndAction(() -> v.setVisibility(View.GONE)).start();
        }
    }
}

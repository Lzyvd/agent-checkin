package com.agentcheckin.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 统一动效层。所有时长、曲线集中在这里，方便一处调参。
 *
 * <p>曲线用系统的 PathInterpolator 走 Material 节奏：
 * 进场减速（emphasized decelerate）、退场加速、强调项带一点回弹。
 * 设置里的「界面动画」关掉、或系统动画缩放为 0 时，这里所有方法都退化成瞬时切换。
 */
public final class Anim {

    /** 弹层遮罩最终不透明度。 */
    private static final float DIM = 0.45f;
    /** 每个窗口当前在跑的遮罩动画，关窗/重开时先取消旧的。 */
    private static final WeakHashMap<android.view.Window, ValueAnimator> DIMS = new WeakHashMap<>();

    /** 标准缓动：快起慢停。 */
    public static final Interpolator EASE_STD = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** 强调减速：用于进场、弹层上滑，尾巴更长更稳。 */
    public static final Interpolator EASE_DECEL = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** 强调加速：用于退场，先慢后快。 */
    public static final Interpolator EASE_ACCEL = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    /** 轻微回弹：用于开关、弹窗落定。 */
    public static final Interpolator EASE_BACK = new PathInterpolator(0.3f, 1.28f, 0.5f, 1f);
    /** 回弹更明显：用于图标、导航胶囊。 */
    public static final Interpolator EASE_POP = new PathInterpolator(0.34f, 1.56f, 0.64f, 1f);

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
            if (!ValueAnimator.areAnimatorsEnabled()) {
                return false;
            }
            float s = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return s > 0.01f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** 保证结束回调只跑一次：动画正常结束和兜底 postDelayed 谁先到谁执行。 */
    private static Runnable once(Runnable r) {
        if (r == null) {
            return null;
        }
        final boolean[] done = {false};
        return () -> {
            if (!done[0]) {
                done[0] = true;
                r.run();
            }
        };
    }

    // ---------- 板块切换 ----------

    public static void tabIn(View in, View out) {
        tabIn(in, out, 0);
    }

    /**
     * 板块切换：旧页缩小淡出并移除，新页按方向滑入淡入，列表内容再依次浮现。
     * dir > 0 表示切换到右边的板块（新页从右侧进），dir < 0 反之，0 为原地淡入。
     * 调用前新页已经加进容器。
     */
    public static void tabIn(View in, View out, int dir) {
        final Context c = in.getContext();
        if (!on(c)) {
            remove(out);
            return;
        }
        final float dx = dir == 0 ? 0f : Ui.dp(dir > 0 ? 26 : -26);
        in.animate().cancel();
        in.setAlpha(0f);
        in.setTranslationX(dx);
        in.setScaleX(0.985f);
        in.setScaleY(0.985f);
        in.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(dir == 0 ? 240 : 280)
                .setInterpolator(EASE_DECEL).start();

        if (out != null) {
            out.setEnabled(false);
            out.animate().cancel();
            out.animate().alpha(0f).translationX(dir == 0 ? 0f : -dx * 0.6f)
                    .scaleX(0.985f).scaleY(0.985f)
                    .setDuration(150)
                    .setInterpolator(EASE_ACCEL)
                    .withEndAction(() -> remove(out)).start();
        }
        stagger(listOf(in), 90, 22);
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
        final int n = Math.min(parent.getChildCount(), 10);
        for (int i = 0; i < n; i++) {
            View ch = parent.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) {
                continue;
            }
            ch.animate().cancel();
            ch.setAlpha(0f);
            ch.setTranslationY(Ui.dp(10));
            ch.animate().alpha(1f).translationY(0f)
                    .setStartDelay(startDelay + Math.min(i, 8) * step)
                    .setDuration(260)
                    .setInterpolator(EASE_DECEL)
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
                .setDuration(120)
                .setInterpolator(EASE_ACCEL)
                .withEndAction(() -> {
                    body.setTranslationX(inX);
                    body.setAlpha(0.12f);
                    rebuild.run();
                    body.animate().alpha(1f).translationX(0f)
                            .setDuration(250)
                            .setInterpolator(EASE_DECEL)
                            .start();
                }).start();
    }

    /** 月份标题的小幅翻动。 */
    public static void monthLabel(View label, int dir) {
        if (!on(label.getContext())) {
            return;
        }
        label.animate().cancel();
        label.setAlpha(0f);
        label.setTranslationY(Ui.dp(dir > 0 ? 8 : -8));
        label.animate().alpha(1f).translationY(0f).setDuration(240)
                .setInterpolator(EASE_BACK).start();
    }

    // ---------- 居中弹层 ----------

    /** 让窗口的系统遮罩从透明渐变到目标值，避免弹层出现时背景「啪」地变暗。 */
    private static void dim(final android.view.Window w, final float to, int duration, boolean instant) {
        if (w == null) {
            return;
        }
        ValueAnimator prev = DIMS.remove(w);
        if (prev != null) {
            prev.cancel();
        }
        if (instant) {
            w.setDimAmount(to);
            return;
        }
        final float from = w.getAttributes().dimAmount;
        final ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(duration);
        a.setInterpolator(EASE_STD);
        a.addUpdateListener(x -> w.setDimAmount((float) x.getAnimatedValue()));
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator x) {
                if (DIMS.get(w) == a) {
                    DIMS.remove(w);
                }
            }
        });
        DIMS.put(w, a);
        a.start();
    }

    public static void dialogIn(final View panel, android.view.Window w) {
        Context c = panel.getContext();
        final boolean on = on(c);
        dim(w, DIM, 220, !on);
        if (!on) {
            return;
        }
        panel.animate().cancel();
        panel.setScaleX(0.86f);
        panel.setScaleY(0.86f);
        panel.setAlpha(0f);
        panel.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(260)
                .setInterpolator(EASE_BACK).start();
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
        final Runnable fin = once(end);
        panel.animate().cancel();
        panel.animate().scaleX(0.92f).scaleY(0.92f).alpha(0f)
                .setDuration(140)
                .setInterpolator(EASE_ACCEL)
                .withEndAction(fin).start();
        // 兜底：个别机型动画被系统吞掉时也要把窗关掉
        panel.postDelayed(fin, 140 + 80);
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
        panel.animate().cancel();
        panel.setTranslationY(h);
        panel.animate().translationY(0f)
                .setDuration(300)
                .setInterpolator(EASE_DECEL).start();
        // 弹层内容轻微依次浮现，只动前几项，避免长菜单显得拖沓
        if (root instanceof ViewGroup && ((ViewGroup) root).getChildCount() > 0
                && ((ViewGroup) root).getChildAt(0) instanceof ViewGroup) {
            stagger((ViewGroup) ((ViewGroup) root).getChildAt(0), 80, 16);
        }
    }

    public static void sheetOut(final View panel, android.view.Window w, final View root,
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
        final Runnable fin = once(end);
        panel.animate().cancel();
        panel.animate().translationY(h)
                .setDuration(210)
                .setInterpolator(EASE_ACCEL)
                .withEndAction(fin).start();
        panel.postDelayed(fin, 210 + 80);
    }

    // ---------- 小组件 ----------

    /** 导航栏选中项的一次轻微弹跳。 */
    public static void pop(View v) {
        if (!on(v.getContext())) {
            return;
        }
        v.animate().cancel();
        v.setScaleX(0.84f);
        v.setScaleY(0.84f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(EASE_POP).start();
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
                    .setDuration(250)
                    .setInterpolator(EASE_POP).start();
        } else {
            v.animate().scaleX(0.75f).scaleY(0.75f).alpha(0f)
                    .setDuration(150)
                    .setInterpolator(EASE_ACCEL)
                    .withEndAction(() -> v.setVisibility(View.GONE)).start();
        }
    }

    /**
     * 按压缩放反馈：按下缩一点，松手带轻微回弹恢复。
     * 返回 false 不拦截点击，水波纹和 OnClickListener 照常工作。
     */
    public static void press(View v, final float scale) {
        if (v == null) {
            return;
        }
        v.setOnTouchListener((view, e) -> {
            if (!on(view.getContext())) {
                // 按到一半关掉动画时，松手仍要把缩放恢复，避免停在按下态
                int up = e.getActionMasked();
                if (up == MotionEvent.ACTION_UP || up == MotionEvent.ACTION_CANCEL) {
                    view.setScaleX(1f);
                    view.setScaleY(1f);
                }
                return false;
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().cancel();
                    // 若入场错峰动画还没跑完，先落到终态，避免按下去停在半透明/偏移的位置
                    view.setAlpha(1f);
                    view.setTranslationY(0f);
                    view.animate().scaleX(scale).scaleY(scale)
                            .setDuration(110).setInterpolator(EASE_STD).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(240).setInterpolator(EASE_POP).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** 文案切换时先淡出旧字、再淡入新字，避免设置项说明「啪」地换掉。 */
    public static void textSwap(final TextView tv, final CharSequence s) {
        if (tv == null || s == null || s.equals(tv.getText())) {
            return;
        }
        if (!on(tv.getContext()) || tv.getWidth() == 0) {
            tv.setText(s);
            return;
        }
        tv.animate().cancel();
        tv.animate().alpha(0f).translationY(-Ui.dp(3))
                .setDuration(80).setInterpolator(EASE_ACCEL)
                .withEndAction(() -> {
                    tv.setText(s);
                    tv.setAlpha(0f);
                    tv.setTranslationY(Ui.dp(4));
                    tv.animate().alpha(1f).translationY(0f)
                            .setDuration(200).setInterpolator(EASE_DECEL).start();
                }).start();
    }

    /** 图标换色时颜色平滑过渡，而不是瞬间跳变。 */
    public static void tint(final ImageView v, final int from, final int to, int dur) {
        if (v == null) {
            return;
        }
        if (from == to || !on(v.getContext())) {
            v.setColorFilter(to);
            return;
        }
        ValueAnimator a = ValueAnimator.ofArgb(from, to);
        a.setDuration(dur);
        a.setInterpolator(EASE_STD);
        a.addUpdateListener(x -> v.setColorFilter((int) x.getAnimatedValue()));
        a.start();
    }

    /** 文字颜色平滑过渡。 */
    public static void tintText(final TextView v, final int from, final int to, int dur) {
        if (v == null) {
            return;
        }
        if (from == to || !on(v.getContext())) {
            v.setTextColor(to);
            return;
        }
        ValueAnimator a = ValueAnimator.ofArgb(from, to);
        a.setDuration(dur);
        a.setInterpolator(EASE_STD);
        a.addUpdateListener(x -> v.setTextColor((int) x.getAnimatedValue()));
        a.start();
    }

    /**
     * 主题 / 配色切换后，新界面从中心圆形揭开（系统 ViewAnimationUtils）。
     * 退化路径：拿不到尺寸或 API 异常时直接显示，不影响重建流程。
     */
    public static void revealIn(final View root) {
        if (root == null || !on(root.getContext())) {
            return;
        }
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!root.getViewTreeObserver().isAlive()) {
                    return true;
                }
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                try {
                    int w = root.getWidth();
                    int h = root.getHeight();
                    if (w <= 0 || h <= 0) {
                        return true;
                    }
                    float maxR = (float) Math.hypot(w, h) / 2f;
                    Animator a = ViewAnimationUtils.createCircularReveal(root,
                            w / 2, (int) (h * 0.45f), Ui.dp(16), maxR);
                    a.setDuration(360);
                    a.setInterpolator(EASE_STD);
                    a.start();
                } catch (Throwable ignored) {
                }
                return true;
            }
        });
    }
}

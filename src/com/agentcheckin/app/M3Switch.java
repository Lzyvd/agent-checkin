package com.agentcheckin.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 自绘的 MD3 Switch：52x32 轨道，16/24dp 滑块，带按压状态层与移动伸缩。 */
public class M3Switch extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean checked;
    /** 滑块位置 0..1。 */
    private float pos;
    /** 移动中的伸缩量 0..1（速度感）。 */
    private float motion;
    private float lastPos;
    /** 按压状态层强度 0..1。 */
    private float press;
    private int trackOn, trackOff, outlineColor, thumbOn, thumbOff;

    private ValueAnimator anim;
    private ValueAnimator pressAnim;

    public M3Switch(Context c) {
        super(c);
        setClickable(true);
        setLayoutParams(new android.widget.LinearLayout.LayoutParams(Ui.dp(52), Ui.dp(32)));
    }

    public void setColors(int trackOn, int trackOff, int outline, int thumbOn, int thumbOff) {
        this.trackOn = trackOn;
        this.trackOff = trackOff;
        this.outlineColor = outline;
        this.thumbOn = thumbOn;
        this.thumbOff = thumbOff;
        invalidate();
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean v) {
        setChecked(v, true);
    }

    public void setChecked(boolean v, boolean animate) {
        checked = v;
        final float target = v ? 1f : 0f;
        if (anim != null) {
            ValueAnimator old = anim;
            anim = null;
            old.cancel();
        }
        // 「界面动画」被关掉、或系统关闭了动画时直接到位
        if (!animate || !Anim.on(getContext())) {
            pos = target;
            motion = 0f;
            invalidate();
            return;
        }
        if (Math.abs(pos - target) < 0.001f) {
            invalidate();
            return;
        }
        lastPos = pos;
        final ValueAnimator run = ValueAnimator.ofFloat(pos, target);
        anim = run;
        run.setDuration(230);
        run.setInterpolator(Anim.EASE_STD);
        run.addUpdateListener(a -> {
            if (a != anim) {
                return;
            }
            float np = (float) a.getAnimatedValue();
            float v2 = Math.abs(np - lastPos);
            motion = Math.max(motion * 0.72f, Math.min(1f, v2 * 16f));
            lastPos = np;
            pos = np;
            invalidate();
        });
        run.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                if (a != anim) {
                    return;
                }
                anim = null;
                pos = target;
                motion = 0f;
                invalidate();
            }
        });
        run.start();
    }

    /** 按下时状态层扩散、松开时缓慢收回。 */
    private void animatePress(final float to, int dur) {
        if (pressAnim != null) {
            pressAnim.cancel();
            pressAnim = null;
        }
        if (!Anim.on(getContext())) {
            press = to;
            invalidate();
            return;
        }
        pressAnim = ValueAnimator.ofFloat(press, to);
        pressAnim.setDuration(dur);
        pressAnim.setInterpolator(to > press ? Anim.EASE_STD : Anim.EASE_DECEL);
        pressAnim.addUpdateListener(a -> {
            press = (float) a.getAnimatedValue();
            invalidate();
        });
        pressAnim.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (isEnabled()) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                animatePress(1f, 120);
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                animatePress(0f, 220);
            }
        }
        return super.onTouchEvent(e);
    }

    private static int blend(int from, int to, float f) {
        if (f <= 0f) {
            return from;
        }
        if (f >= 1f) {
            return to;
        }
        int a = (int) (((from >> 24) & 0xff) + (((to >> 24) & 0xff) - ((from >> 24) & 0xff)) * f);
        int r = (int) (((from >> 16) & 0xff) + (((to >> 16) & 0xff) - ((from >> 16) & 0xff)) * f);
        int g = (int) (((from >> 8) & 0xff) + (((to >> 8) & 0xff) - ((from >> 8) & 0xff)) * f);
        int b = (int) ((from & 0xff) + ((to & 0xff) - (from & 0xff)) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Ui.dp(52), Ui.dp(32));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float r = h / 2f;
        float p = Math.max(0f, Math.min(1f, pos));

        // 轨道
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(trackOff, trackOn, p));
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, r, r, paint);

        // 未选中时的描边，随滑块移动渐隐
        if (p < 0.995f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1, Ui.dp(2)));
            paint.setColor(blend(outlineColor, blend(trackOff, trackOn, 1f), p));
            float inset = paint.getStrokeWidth() / 2f;
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, r - inset, r - inset, paint);
        }

        // 按压状态层：滑块后面的半透明圆
        float dOn = h * 0.75f;
        float dOff = h * 0.5f;
        float base = dOff + (dOn - dOff) * p;
        float cx = h / 2f + (w - h) * p;
        float cy = h / 2f;

        // 移动中滑块略微拉长，松手恢复；拉长后仍限制在轨道内
        if (motion > 0.01f) {
            float half = (base + motion * Ui.dp(2.4f)) / 2f;
            cx = Math.max(half + Ui.dp(2), Math.min(w - half - Ui.dp(2), cx));
        }
        float d = base + motion * Ui.dp(2.4f) + press * Ui.dp(1.6f);
        int thumbColor = blend(thumbOff, thumbOn, p);

        if (press > 0.01f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.alpha(thumbColor, 0.16f * press));
            canvas.drawCircle(cx, cy, d / 2f + Ui.dp(8) * press, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(thumbColor);
        canvas.drawCircle(cx, cy, d / 2f, paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            ValueAnimator old = anim;
            anim = null;
            old.cancel();
            pos = checked ? 1f : 0f;
            motion = 0f;
        }
        if (pressAnim != null) {
            pressAnim.cancel();
            pressAnim = null;
        }
        super.onDetachedFromWindow();
    }
}

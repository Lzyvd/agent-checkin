package com.agentcheckin.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** 自绘的 MD3 Switch：52x32 轨道，16/24dp 滑块。 */
public class M3Switch extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean checked;
    private float pos;
    private int trackOn, trackOff, outlineColor, thumbOn, thumbOff;
    private ValueAnimator anim;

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
        float target = v ? 1f : 0f;
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        // 「界面动画」被关掉、或系统关闭了动画时直接到位
        if (!animate || !Anim.on(getContext())) {
            pos = target;
            invalidate();
            return;
        }
        if (Math.abs(pos - target) < 0.001f) {
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(pos, target);
        anim.setDuration(180);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    private static int blend(int from, int to, float f) {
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

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(trackOff, trackOn, pos));
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, r, r, paint);

        if (pos < 0.99f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1, Ui.dp(2)));
            paint.setColor(blend(outlineColor, blend(trackOff, trackOn, 1f), pos));
            float inset = paint.getStrokeWidth() / 2f;
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, r - inset, r - inset, paint);
        }

        float dOn = h * 0.75f;
        float dOff = h * 0.5f;
        float d = dOff + (dOn - dOff) * pos;
        float cx = h / 2f + (w - h) * pos;
        float cy = h / 2f;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(thumbOff, thumbOn, pos));
        canvas.drawCircle(cx, cy, d / 2f, paint);
    }
}

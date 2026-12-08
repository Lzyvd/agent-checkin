package com.agentcheckin.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * MD3 对话框与底部弹层。
 *
 * <p>出现时面板缩放 / 上滑，同时窗口的系统遮罩由透明渐变到目标值；
 * 关闭时先播完退场动画再 dismiss（返回键同样走动画）。
 */
public final class Sheets {

    public interface OnPick {
        void onPick(int index);
    }

    public interface OnText {
        void onText(String value);
    }

    private Sheets() {
    }

    /** 弹层宿主：统一处理「先播动画，再真正关闭」。 */
    private static final class Host {
        private final Dialog d;
        private final View panel;
        private final View anchor;
        private final boolean bottom;
        private boolean closing;

        Host(Dialog d, View panel, View anchor, boolean bottom) {
            this.d = d;
            this.panel = panel;
            this.anchor = anchor;
            this.bottom = bottom;
        }

        void close() {
            if (closing) {
                return;
            }
            closing = true;
            Window w = d.getWindow();
            if (bottom) {
                Anim.sheetOut(panel, w, anchor, d::dismiss);
            } else {
                Anim.dialogOut(panel, w, d::dismiss);
            }
        }
    }

    /** 让返回键也走动画关闭。 */
    private static final class ADialog extends Dialog {
        private Host host;

        ADialog(Context c, int theme) {
            super(c, theme);
        }

        @Override
        public void onBackPressed() {
            if (host != null && !host.closing) {
                host.close();
                return;
            }
            super.onBackPressed();
        }
    }

    private static void window(Activity act, Dialog d, float widthRatio, int gravity) {
        Window w = d.getWindow();
        if (w == null) {
            return;
        }
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        boolean full = gravity == Gravity.BOTTOM;
        w.setLayout(full ? ViewGroup.LayoutParams.MATCH_PARENT
                        : (int) (act.getResources().getDisplayMetrics().widthPixels * widthRatio),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setGravity(gravity);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        // 从 0 开始，由 Anim 渐入，避免出现瞬间变暗
        w.setDimAmount(0f);
    }

    public static Dialog alert(Activity act, Theme t, String title, String body,
                               String posLabel, final Runnable onPos,
                               String negLabel, final Runnable onNeg) {
        final ADialog d = new ADialog(act, R.style.DialogTheme);
        LinearLayout panel = Ui.column(act);
        panel.setBackground(Ui.round(t.dark ? t.sHigh : t.sContainer, 28));
        Ui.pad(panel, 24, 24, 24, 20);

        if (title != null) {
            panel.addView(Ui.text(act, title, 22, t.onSurface, false));
        }
        if (body != null) {
            TextView bt = Ui.text(act, body, 14, t.onSurfaceVariant, false);
            bt.setLineSpacing(Ui.dp(5), 1f);
            bt.setPadding(0, Ui.dp(16), 0, 0);
            panel.addView(bt);
        }

        final Host host = new Host(d, panel, panel, false);
        d.host = host;

        LinearLayout bar = Ui.row(act);
        bar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        bar.setPadding(0, Ui.dp(22), 0, 0);

        if (negLabel != null) {
            bar.addView(Widgets.button(act, t, negLabel, Widgets.TEXT, true, v -> {
                host.close();
                if (onNeg != null) {
                    onNeg.run();
                }
            }));
        }
        if (posLabel != null) {
            TextView pos = Widgets.button(act, t, posLabel, Widgets.TEXT, true, v -> {
                host.close();
                if (onPos != null) {
                    onPos.run();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(40));
            lp.leftMargin = Ui.dp(8);
            bar.addView(pos, lp);
        }
        panel.addView(bar);

        d.setContentView(panel);
        d.show();
        window(act, d, 0.86f, Gravity.CENTER);
        Anim.dialogIn(panel, d.getWindow());
        return d;
    }

    public static Dialog input(Activity act, Theme t, String title, String hint, String value,
                               String posLabel, final OnText onPos) {
        final ADialog d = new ADialog(act, R.style.DialogTheme);
        LinearLayout panel = Ui.column(act);
        panel.setBackground(Ui.round(t.dark ? t.sHigh : t.sContainer, 28));
        Ui.pad(panel, 24, 24, 24, 20);

        panel.addView(Ui.text(act, title, 22, t.onSurface, false));

        EditText et = new EditText(act);
        et.setText(value);
        et.setHint(hint);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        et.setTextColor(t.onSurface);
        et.setHintTextColor(t.onSurfaceVariant);
        et.setBackground(Ui.roundStroke(t.dark ? t.sLow : t.sHighest, 4, t.outline, 1));
        Ui.pad(et, 14, 12, 14, 12);
        et.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setSingleLine(false);
        et.setMinLines(2);
        et.setMaxLines(4);
        LinearLayout.LayoutParams lp = Ui.match();
        lp.topMargin = Ui.dp(20);
        panel.addView(et, lp);

        final Host host = new Host(d, panel, panel, false);
        d.host = host;

        LinearLayout bar = Ui.row(act);
        bar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        bar.setPadding(0, Ui.dp(22), 0, 0);
        bar.addView(Widgets.button(act, t, Lang.s("取消"), Widgets.TEXT, true, v -> host.close()));
        TextView ok = Widgets.button(act, t, posLabel, Widgets.TEXT, true, v -> {
            String s = et.getText().toString();
            host.close();
            if (onPos != null) {
                onPos.onText(s);
            }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(40));
        lp2.leftMargin = Ui.dp(8);
        bar.addView(ok, lp2);
        panel.addView(bar);

        d.setContentView(panel);
        d.show();
        window(act, d, 0.88f, Gravity.CENTER);
        Window w = d.getWindow();
        if (w != null) {
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        Anim.dialogIn(panel, w);
        return d;
    }

    /** 自定义内容卡片：居中的圆角面板，内容由调用方自己排。 */
    public static Dialog panel(Activity act, Theme t, View content) {
        final ADialog d = new ADialog(act, R.style.DialogTheme);
        LinearLayout panel = Ui.column(act);
        panel.setBackground(Ui.round(t.dark ? t.sHigh : t.sContainer, 28));
        Ui.pad(panel, 22, 22, 22, 14);
        panel.addView(content);

        final Host host = new Host(d, panel, panel, false);
        d.host = host;

        LinearLayout bar = Ui.row(act);
        bar.setGravity(Gravity.END);
        bar.setPadding(0, Ui.dp(14), 0, 0);
        bar.addView(Widgets.button(act, t, Lang.s("完成"), Widgets.TEXT, true, v -> host.close()));
        panel.addView(bar);

        // 内容过长时在面板内部滚动，而不是把面板撑出屏幕
        CapScroll sc = new CapScroll(act,
                (int) (act.getResources().getDisplayMetrics().heightPixels * 0.72f));
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(panel);

        d.setContentView(sc);
        d.show();
        window(act, d, 0.90f, Gravity.CENTER);
        Anim.dialogIn(sc, d.getWindow());
        return d;
    }

    /** 限制最大高度、超出后内部滚动的容器。 */
    private static final class CapScroll extends ScrollView {
        private final int maxHeight;

        CapScroll(Context c, int maxHeight) {
            super(c);
            this.maxHeight = maxHeight;
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(widthSpec,
                    MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
        }
    }

    /** 底部弹层菜单。items 为文案，icons 可传 null。 */
    public static Dialog sheet(Activity act, Theme t, String title, String[] items, int[] icons,
                               final OnPick cb) {
        final ADialog d = new ADialog(act, R.style.DialogTheme);
        LinearLayout panel = Ui.column(act);
        android.graphics.drawable.GradientDrawable bg = Ui.roundTop(t.dark ? t.sHigh : t.sLow, 28);
        panel.setBackground(bg);
        Ui.pad(panel, 8, 12, 8, 12 + Ui.navBarHeight(act));

        LinearLayout handle = new LinearLayout(act);
        View bar = new View(act);
        bar.setBackground(Ui.round(t.outlineVariant, 2));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(32), Ui.dp(4));
        handle.setGravity(Gravity.CENTER);
        handle.addView(bar, blp);
        panel.addView(handle, Ui.matchH(20));

        if (title != null) {
            TextView tt = Ui.text(act, title, 16, t.onSurface, true);
            tt.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(8));
            panel.addView(tt);
        }

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout row = Ui.row(act);
            Ui.pad(row, 16, 16, 16, 16);
            row.setBackground(Ui.ripple(Ui.round(0x00000000, 0), Ui.alpha(t.onSurface, 0.10f)));
            if (icons != null && icons[i] != 0) {
                LinearLayout ib = new LinearLayout(act);
                ib.setGravity(Gravity.CENTER);
                ib.addView(Ui.icon(act, icons[i], t.onSurfaceVariant, 22),
                        new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
                ilp.rightMargin = Ui.dp(16);
                row.addView(ib, ilp);
            }
            TextView tv = Ui.text(act, items[i], 15, t.onSurface, false);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> {
                // 立刻开始收起，回调紧接着执行，避免等待动画结束才有反应
                if (d.host != null) {
                    d.host.close();
                }
                if (cb != null) {
                    cb.onPick(idx);
                }
            });
            panel.addView(row);
        }

        panel.addView(new View(act), new LinearLayout.LayoutParams(1, Ui.dp(8)));

        ScrollView sc = new ScrollView(act);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(panel);

        d.setContentView(sc);
        d.show();
        window(act, d, 1f, Gravity.BOTTOM);
        final Host host = new Host(d, sc, sc, true);
        d.host = host;
        sc.post(() -> Anim.sheetIn(sc, d.getWindow(), sc));
        return d;
    }
}

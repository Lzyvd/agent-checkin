package com.agentcheckin.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** MD3 基础组件工厂：按钮、Chip、卡片、列表项。 */
public final class Widgets {

    public static final int FILLED = 0;
    public static final int TONAL = 1;
    public static final int OUTLINED = 2;
    public static final int TEXT = 3;

    private Widgets() {
    }

    public static TextView button(Context c, Theme t, String label, int style,
                                  boolean enabled, View.OnClickListener l) {
        TextView v = new TextView(c);
        v.setText(label);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        v.setTypeface(Ui.MED);
        v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false);
        v.setSingleLine(true);
        Ui.pad(v, 20, 0, 20, 0);
        v.setMinWidth(Ui.dp(64));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(40)));

        int bg, fg, rip;
        if (style == FILLED) {
            bg = t.primary;
            fg = t.onPrimary;
            rip = Ui.alpha(t.onPrimary, 0.16f);
            v.setBackground(Ui.ripple(bg, 20, rip));
            v.setElevation(Ui.dp(0.5f));
        } else if (style == TONAL) {
            bg = t.secondaryContainer;
            fg = t.onSecondaryContainer;
            rip = Ui.alpha(t.onSecondaryContainer, 0.16f);
            v.setBackground(Ui.ripple(bg, 20, rip));
        } else if (style == OUTLINED) {
            fg = t.primary;
            rip = Ui.alpha(t.primary, 0.12f);
            v.setBackground(Ui.ripple(Ui.roundStroke(0x00000000, 20, t.outline, 1), rip));
        } else {
            fg = t.primary;
            rip = Ui.alpha(t.primary, 0.12f);
            v.setBackground(Ui.ripple(0x00000000, 20, rip));
        }
        v.setTextColor(fg);
        if (enabled && l != null) {
            v.setOnClickListener(l);
            Anim.press(v, 0.95f);
        } else {
            v.setEnabled(false);
            if (style == FILLED) {
                v.setBackground(Ui.round(Ui.alpha(t.onSurface, 0.12f), 20));
            } else {
                v.setTextColor(Ui.alpha(t.onSurface, 0.38f));
            }
        }
        return v;
    }

    /** MD3 icon button：48dp 触摸目标，24dp 图标。 */
    public static View iconButton(Context c, Theme t, int iconRes, int tint, View.OnClickListener l) {
        return iconButton(c, t, iconRes, tint, null, l);
    }

    public static View iconButton(Context c, Theme t, int iconRes, int tint, String desc,
                                  View.OnClickListener l) {
        LinearLayout box = new LinearLayout(c);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.ripple(Ui.round(0x00000000, 24), Ui.alpha(t.onSurfaceVariant, 0.12f)));
        box.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(48), Ui.dp(48)));
        box.addView(Ui.icon(c, iconRes, tint, 23));
        if (desc != null) {
            box.setContentDescription(desc);
        }
        if (l != null) {
            box.setOnClickListener(l);
            Anim.press(box, 0.88f);
        }
        return box;
    }

    public static TextView chip(Context c, Theme t, String label, int bg, int fg) {
        TextView v = new TextView(c);
        v.setText(label);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        v.setTypeface(Ui.MED);
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER);
        Ui.pad(v, 10, 0, 10, 0);
        v.setBackground(Ui.round(bg, 8));
        v.setTextColor(fg);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(26)));
        return v;
    }

    /** 已填充的高位卡片（elevated card）。 */
    public static LinearLayout card(Context c, Theme t, float radiusDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.round(t.dark ? t.sHigh : t.sLowest, radiusDp));
        l.setElevation(Ui.dp(t.dark ? 0 : 1));
        if (t.dark) {
            l.setBackground(Ui.roundStroke(t.sHigh, radiusDp, Ui.alpha(t.outlineVariant, 0.5f), 1));
        }
        return l;
    }

    public static LinearLayout listItem(Context c, Theme t, int iconRes, String title,
                                        String subtitle, View trailing, View.OnClickListener l) {
        return listItem(c, t, iconRes, title, subtitle, trailing, l, null);
    }

    /**
     * 同上；subOut 非空时把副标题 TextView 回传，调用方可直接改文案做过渡动画。
     */
    public static LinearLayout listItem(Context c, Theme t, int iconRes, String title,
                                        String subtitle, View trailing, View.OnClickListener l,
                                        TextView[] subOut) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(row, 16, 14, 12, 14);
        row.setBackground(Ui.ripple(Ui.round(0x00000000, 0), Ui.alpha(t.onSurface, 0.10f)));
        row.setMinimumHeight(Ui.dp(subtitle == null ? 56 : 68));

        if (iconRes != 0) {
            LinearLayout iconBox = new LinearLayout(c);
            iconBox.setGravity(Gravity.CENTER);
            iconBox.addView(Ui.icon(c, iconRes, t.onSurfaceVariant, 22));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24));
            lp.rightMargin = Ui.dp(16);
            row.addView(iconBox, lp);
        }

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tt = Ui.text(c, title, 15.5f, t.onSurface, false);
        col.addView(tt);
        if (subtitle != null && subtitle.length() > 0) {
            TextView st = Ui.text(c, subtitle, 12, t.onSurfaceVariant, false);
            st.setPadding(0, Ui.dp(3), 0, 0);
            col.addView(st);
            if (subOut != null && subOut.length > 0) {
                subOut[0] = st;
            }
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (trailing != null) {
            row.addView(trailing);
        }
        if (l != null) {
            row.setOnClickListener(l);
        }
        return row;
    }

    public static TextView sectionLabel(Context c, Theme t, String s) {
        TextView v = Ui.text(c, s, 13, t.primary, true);
        v.setLetterSpacing(0.02f);
        return v;
    }

    public static TextView monoAvatar(Context c, Theme t, String mono, int color, int sizeDp) {
        TextView v = new TextView(c);
        v.setText(mono);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        v.setTypeface(Ui.MED);
        v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false);
        GradientDrawable bg = Ui.circle(Ui.alpha(color, 0.14f));
        bg.setStroke(Math.max(1, Ui.dp(1)), Ui.alpha(color, 0.35f));
        v.setBackground(bg);
        v.setTextColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(sizeDp), Ui.dp(sizeDp)));
        return v;
    }

    public static View divider(Context c, Theme t) {
        View v = new View(c);
        v.setBackgroundColor(t.outlineVariant);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.6f))));
        return v;
    }

    public static View gap(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(dp)));
        return v;
    }

    public static View hgap(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(dp), 1));
        return v;
    }

    static RippleDrawable rippleOf(GradientDrawable d, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), d, null);
    }
}

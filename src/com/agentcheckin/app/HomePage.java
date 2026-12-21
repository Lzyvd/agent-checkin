package com.agentcheckin.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 首页：今日进度 + 全部平台签到入口。 */
public class HomePage {

    public interface Callback {
        void checkin(Service s);

        void login(Service s);

        void batchCheckin();

        /** 底部「增加账户」。 */
        void addAccount();

        /** 长按卡片进入账户管理页。 */
        void manage();
    }

    private final Activity act;
    private final Theme t;
    private final Callback cb;
    private final ScrollView scroll;
    private final LinearLayout body;
    /** 上次渲染的今日进度，重载时从这里接着走，不再从 0 重播。 */
    private float lastRatio;

    public HomePage(Activity act, Theme t, Callback cb) {
        this.act = act;
        this.t = t;
        this.cb = cb;

        LinearLayout root = Ui.column(act);
        root.addView(buildTopBar());

        scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        body = Ui.column(act);
        Ui.pad(body, 16, 4, 16, 108);
        scroll.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        this.view = root;
        reload();
    }

    private final View view;

    public View view() {
        return view;
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.column(act);
        Ui.pad(bar, 20, 12, 12, 6);

        TextView date = Ui.text(act, Store.todayLabel(), 12, t.onSurfaceVariant, true);
        bar.addView(date);

        LinearLayout titleRow = Ui.row(act);
        TextView h1 = Ui.text(act, Lang.s("签到中心"), 28, t.onSurface, true);
        titleRow.addView(h1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(Widgets.iconButton(act, t, R.drawable.ic_refresh, t.onSurfaceVariant,
                Lang.s("刷新"), v -> reload()));
        LinearLayout.LayoutParams trp = Ui.match();
        trp.topMargin = Ui.dp(2);
        bar.addView(titleRow, trp);

        bar.addView(Ui.text(act, Lang.s("登录一次，之后一键领完当日免费额度"), 12.5f,
                t.onSurfaceVariant, false), withTop(4));
        return bar;
    }

    private LinearLayout.LayoutParams withTop(int top) {
        LinearLayout.LayoutParams lp = Ui.match();
        lp.topMargin = Ui.dp(top);
        return lp;
    }

    public void reload() {
        final int keep = scroll.getScrollY();
        List<Service> list = Store.services(act);
        body.removeAllViews();
        body.addView(buildOverview(list), Ui.match());
        buildSectionHeader(list);
        for (Service s : list) {
            body.addView(buildCard(s), withCard());
        }
        LinearLayout.LayoutParams alp = Ui.match();
        alp.topMargin = Ui.dp(2);
        alp.bottomMargin = Ui.dp(12);
        body.addView(buildAdd(), alp);
        body.addView(buildFooter());
        scroll.post(() -> scroll.scrollTo(0, keep));
    }

    /** 新增账号后重绘并滚到最底部，新卡片正好在眼前。 */
    public void reloadBottom() {
        reload();
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private View buildOverview(List<Service> list) {
        int logged = 0;
        int done = 0;
        for (Service s : list) {
            if (!Store.hasCred(act, s.key())) {
                continue;
            }
            logged++;
            if (s.doneToday()) {
                done++;
            }
        }
        int credit = Store.creditToday(act);

        LinearLayout card = Ui.column(act);
        card.setBackground(Ui.round(t.primaryContainer, 28));
        Ui.pad(card, 22, 20, 22, 20);

        LinearLayout head = Ui.row(act);
        head.addView(Ui.text(act, Lang.s("今日进度"), 12.5f, Ui.alpha(t.onPrimaryContainer, 0.78f), true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Widgets.chip(act, t,
                logged > 0 && done >= logged ? Lang.s("今日已完成") : Lang.s("进行中"),
                Ui.alpha(t.onPrimaryContainer, 0.12f), t.onPrimaryContainer));
        card.addView(head);

        LinearLayout numRow = Ui.row(act);
        numRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView big = Ui.text(act, String.valueOf(done), 40, t.onPrimaryContainer, true);
        TextView small = Ui.text(act, " / " + logged, 17, Ui.alpha(t.onPrimaryContainer, 0.65f), false);
        numRow.addView(big);
        LinearLayout.LayoutParams slp = Ui.wrap();
        slp.leftMargin = Ui.dp(2);
        numRow.addView(small, slp);
        String rightText;
        if (logged == 0) {
            rightText = Lang.s("先登录一个平台");
        } else if (done >= logged) {
            rightText = Lang.s("全部完成");
        } else {
            rightText = Lang.f("还需完成 %d 个", logged - done);
        }
        TextView right = Ui.text(act, rightText, 12.5f, Ui.alpha(t.onPrimaryContainer, 0.8f), false);
        right.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        numRow.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(2);
        card.addView(numRow, nlp);

        float target = logged == 0 ? 0f : (float) done / logged;
        ProgressLine pl = new ProgressLine(act, Ui.alpha(t.onPrimaryContainer, 0.18f), t.onPrimaryContainer);
        pl.setRatio(lastRatio);
        pl.animateTo(target);
        lastRatio = target;
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(7));
        plp.topMargin = Ui.dp(14);
        card.addView(pl, plp);

        if (credit > 0) {
            TextView cr = Ui.text(act, Lang.f("今日到账 %s 积分", String.valueOf(credit)), 12,
                    Ui.alpha(t.onPrimaryContainer, 0.9f), true);
            cr.setPadding(0, Ui.dp(12), 0, 0);
            card.addView(cr);
        }

        TextView tip = Ui.text(act, logged == 0
                        ? Lang.s("还没有登录任何平台，点下面的卡片登录一次")
                        : Lang.s("已是登录态的平台点「签到」直接调接口，几秒出结果"),
                11.5f, Ui.alpha(t.onPrimaryContainer, 0.7f), false);
        tip.setPadding(0, credit > 0 ? Ui.dp(4) : Ui.dp(12), 0, 0);
        card.addView(tip);
        return card;
    }

    private void buildSectionHeader(List<Service> list) {
        LinearLayout row = Ui.row(act);
        row.setPadding(0, Ui.dp(26), 0, Ui.dp(10));
        row.addView(Ui.text(act, Lang.s("全部平台"), 16, t.onSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int logged = 0;
        for (Service s : list) {
            if (Store.hasCred(act, s.key())) {
                logged++;
            }
        }
        row.addView(Ui.text(act, Lang.f("已登录 %d/%d", logged, list.size()), 12,
                t.onSurfaceVariant, false));
        body.addView(row);
    }

    private View buildCard(Service s) {
        LinearLayout card = Widgets.card(act, t, 20);
        // 卡片本身可点（进登录页），补一层水波纹反馈
        android.graphics.drawable.GradientDrawable bg = t.dark
                ? Ui.roundStroke(t.sHigh, 20, Ui.alpha(t.outlineVariant, 0.5f), 1)
                : Ui.round(t.sLowest, 20);
        card.setBackground(Ui.ripple(bg, Ui.alpha(t.onSurface, 0.10f)));
        LinearLayout row = Ui.row(act);
        Ui.pad(row, 16, 15, 12, 15);

        int iconRes = Repo.iconFor(s.id);
        if (iconRes != 0) {
            row.addView(Ui.image(act, iconRes, 44));
        } else {
            row.addView(Widgets.monoAvatar(act, t, s.mono, s.color, 44));
        }

        Profile p = Store.profile(act, s.key());

        LinearLayout col = Ui.column(act);

        TextView name = Ui.text(act, s.name, 15.5f, t.onSurface, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(name);

        // 第二行：用户名（左） + 余额（右）。多账号没昵称时退化为「账号 2」。
        String who = p.hasName() ? p.name : s.slot();
        if (who.length() > 0 || p.hasCredit()) {
            LinearLayout info = Ui.row(act);
            if (who.length() > 0) {
                TextView acc = Ui.text(act, who, 12, t.onSurfaceVariant, false);
                acc.setSingleLine(true);
                acc.setEllipsize(android.text.TextUtils.TruncateAt.END);
                info.addView(acc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                info.addView(Ui.text(act, "", 12, t.onSurfaceVariant, false),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            if (p.hasCredit()) {
                TextView credit = Ui.text(act, p.creditText(), 12, t.primary, true);
                credit.setSingleLine(true);
                credit.setPadding(Ui.dp(10), 0, 0, 0);
                info.addView(credit);
            }
            LinearLayout.LayoutParams ilp = Ui.match();
            ilp.topMargin = Ui.dp(3);
            col.addView(info, ilp);
        }

        TextView sub = Ui.text(act, subtitle(s), 11.5f, t.onSurfaceVariant, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = Ui.match();
        slp.topMargin = Ui.dp(who.length() > 0 || p.hasCredit() ? 2 : 4);
        col.addView(sub, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(14);
        row.addView(col, clp);

        if (s.doneToday()) {
            LinearLayout box = Ui.row(act);
            box.setGravity(Gravity.CENTER);
            box.addView(Ui.icon(act, R.drawable.ic_check, t.primary, 16));
            TextView chip = Widgets.chip(act, t, Lang.s("已签到"), Ui.alpha(t.primary, 0.10f), t.primary);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(26));
            lp.leftMargin = Ui.dp(4);
            box.addView(chip, lp);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(40));
            blp.leftMargin = Ui.dp(8);
            row.addView(box, blp);
        } else {
            boolean logged = Store.hasCred(act, s.key());
            TextView btn = Widgets.button(act, t, logged ? Lang.s("签到") : Lang.s("登录"),
                    logged ? Widgets.TONAL : Widgets.FILLED, true,
                    v -> {
                        if (logged) {
                            cb.checkin(s);
                        } else {
                            cb.login(s);
                        }
                    });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(40));
            blp.leftMargin = Ui.dp(8);
            row.addView(btn, blp);
        }

        card.addView(row);
        card.setOnClickListener(v -> cb.login(s));
        Anim.press(card, 0.985f);
        card.setOnLongClickListener(v -> {
            cb.manage();
            return true;
        });
        return card;
    }

    private String subtitle(Service s) {
        if (s.doneToday()) {
            String m = s.lastMsg != null && s.lastMsg.length() > 0 ? s.lastMsg : Lang.s("今日已签");
            return m + " · " + Store.prettyTime(s.lastTime);
        }
        if (!Store.hasCred(act, s.key())) {
            return Lang.s("未登录 · 先点「登录」保存一次");
        }
        if (s.lastStatus == Service.ST_LOGIN) {
            return Lang.s("登录已过期 · 点「登录」重新保存");
        }
        if (s.lastStatus == Service.ST_FAIL && Store.isToday(s.lastTime)) {
            String m = s.lastMsg != null && s.lastMsg.length() > 0 ? s.lastMsg : Lang.s("签到失败");
            return m + Lang.s(" · 可重试");
        }
        String hint = Repo.hintFor(s.id);
        return hint.length() > 0 ? hint : Lang.s("已登录，点「签到」领今日额度");
    }

    /** 列表末尾的「增加账户」：虚线描边，和已添加的平台卡片区分开。 */
    private View buildAdd() {
        LinearLayout box = Ui.row(act);
        box.setGravity(Gravity.CENTER);
        Ui.pad(box, 16, 15, 16, 15);

        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(Ui.dp(18));
        bg.setColor(0x00000000);
        bg.setStroke(Math.max(1, Ui.dp(1.2f)), Ui.alpha(t.outline, 0.65f),
                Ui.dp(5), Ui.dp(4));
        box.setBackground(Ui.ripple(bg, Ui.alpha(t.primary, 0.10f)));

        box.addView(Ui.icon(act, R.drawable.ic_add, t.primary, 20));
        TextView tv = Ui.text(act, Lang.s("增加账户"), 14, t.primary, true);
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.leftMargin = Ui.dp(8);
        box.addView(tv, lp);
        box.setOnClickListener(v -> cb.addAccount());
        Anim.press(box, 0.97f);
        return box;
    }

    private LinearLayout.LayoutParams withCard() {
        LinearLayout.LayoutParams lp = Ui.match();
        lp.bottomMargin = Ui.dp(10);
        return lp;
    }

    private View buildFooter() {
        LinearLayout f = Ui.column(act);
        f.setPadding(0, Ui.dp(18), 0, 0);
        TextView tip = Ui.text(act, Lang.s("长按卡片可管理账户"), 11, t.onSurfaceVariant, false);
        tip.setGravity(Gravity.CENTER);
        f.addView(tip, Ui.match());
        TextView a = Ui.text(act, Lang.s("签到请求直接发往各平台官方域名，Cookie 只保存在本机。"),
                11, t.onSurfaceVariant, false);
        a.setGravity(Gravity.CENTER);
        a.setPadding(0, Ui.dp(5), 0, 0);
        f.addView(a, Ui.match());
        return f;
    }

    /** 细长进度条，MD3 线性进度指示器外观。 */
    static class ProgressLine extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float ratio;
        private final int trackColor;
        private final int indColor;
        private android.animation.ValueAnimator anim;

        ProgressLine(Context c, int trackColor, int indColor) {
            super(c);
            this.trackColor = trackColor;
            this.indColor = indColor;
        }

        void setRatio(float v) {
            ratio = Math.max(0f, Math.min(1f, v));
            invalidate();
        }

        /** 从当前进度过渡到新进度，切换页面或签到后不会突然跳一下。 */
        void animateTo(float target) {
            final float to = Math.max(0f, Math.min(1f, target));
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            if (!Anim.on(getContext())) {
                setRatio(to);
                return;
            }
            anim = android.animation.ValueAnimator.ofFloat(ratio, to);
            anim.setDuration(620);
            anim.setInterpolator(Anim.EASE_DECEL);
            anim.addUpdateListener(x -> setRatio((float) x.getAnimatedValue()));
            anim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float rad = h / 2f;
            p.setColor(trackColor);
            r.set(0, 0, w, h);
            canvas.drawRoundRect(r, rad, rad, p);
            if (ratio > 0) {
                p.setColor(indColor);
                r.set(0, 0, Math.max(h, w * ratio), h);
                canvas.drawRoundRect(r, rad, rad, p);
            }
        }
    }
}

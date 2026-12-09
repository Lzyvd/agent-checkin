package com.agentcheckin.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 账户管理页：从首页长按卡片进入。
 * 列出所有已添加的账号，可逐个删除，也可以在这里继续加账号。
 */
public class ManageActivity extends Activity {

    private Theme t;
    private LinearLayout list;
    private TextView count;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Lang.init(this);
        Theme.invalidate();
        t = Theme.get(this);

        getWindow().setBackgroundDrawable(new ColorDrawable(t.surface));
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(t.oled ? 0xFF000000 : 0);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!t.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);

        build();
        render();
    }

    private void build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(t.surface);
        root.setPadding(0, Ui.statusBarHeight(this), 0, Ui.navBarHeight(this));

        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(2), Ui.dp(4), Ui.dp(16), Ui.dp(4));
        top.addView(Widgets.iconButton(this, t, R.drawable.ic_back, t.onSurface,
                Lang.s("返回"), v -> goBack()));

        LinearLayout head = Ui.column(this);
        head.addView(Ui.text(this, Lang.s("管理账户"), 21, t.onSurface, true));
        count = Ui.text(this, "", 11.5f, t.onSurfaceVariant, false);
        count.setPadding(0, Ui.dp(3), 0, 0);
        head.addView(count);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.leftMargin = Ui.dp(6);
        top.addView(head, hlp);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(64)));

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipToPadding(false);
        LinearLayout body = Ui.column(this);
        Ui.pad(body, 16, 8, 16, 24);

        TextView hint = Ui.text(this, Lang.s("点账号打开它的登录页，会自动恢复这个账号自己的登录状态。删除会一并清除登录状态，签到记录保留。"),
                11.5f, t.onSurfaceVariant, false);
        hint.setLineSpacing(Ui.dp(3), 1f);
        hint.setPadding(Ui.dp(4), 0, Ui.dp(4), Ui.dp(12));
        body.addView(hint);

        list = Ui.column(this);
        list.setBackground(Ui.round(t.sContainer, 20));
        list.setClipToOutline(true);
        body.addView(list, Ui.match());

        TextView add = Widgets.button(this, t, Lang.s("增加账户"), Widgets.FILLED, true,
                v -> Accounts.addDialog(this, t, s -> {
                    render();
                    open(s, true);
                }));
        android.graphics.drawable.Drawable plus = getResources().getDrawable(R.drawable.ic_add, getTheme());
        plus.setTint(t.onPrimary);
        plus.setBounds(0, 0, Ui.dp(18), Ui.dp(18));
        add.setCompoundDrawables(plus, null, null, null);
        add.setCompoundDrawablePadding(Ui.dp(8));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(48));
        alp.topMargin = Ui.dp(18);
        body.addView(add, alp);

        TextView foot = Ui.text(this, Lang.s("同一平台可以添加多个账号，签到结果分别记录。"),
                11, t.onSurfaceVariant, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, Ui.dp(14), 0, 0);
        body.addView(foot, Ui.match());

        sc.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void render() {
        if (list == null) {
            return;
        }
        List<Service> all = Store.services(this);
        list.removeAllViews();
        count.setText(Lang.f("共 %d 个账号", all.size()));
        if (all.isEmpty()) {
            TextView empty = Ui.text(this, Lang.s("还没有添加任何账户"), 13, t.onSurfaceVariant, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(30), 0, Ui.dp(30));
            list.addView(empty, Ui.match());
            return;
        }
        for (int i = 0; i < all.size(); i++) {
            if (i > 0) {
                list.addView(Widgets.divider(this, t));
            }
            list.addView(row(all.get(i)));
        }
    }

    private View row(final Service s) {
        LinearLayout box = Ui.row(this);
        Ui.pad(box, 16, 12, 6, 12);

        int iconRes = Repo.iconFor(s.id);
        if (iconRes != 0) {
            box.addView(Ui.image(this, iconRes, 36));
        } else {
            box.addView(Widgets.monoAvatar(this, t, s.mono, s.color, 36));
        }

        LinearLayout col = Ui.column(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(13);

        String title = s.slot().length() > 0 ? s.name + " · " + s.slot() : s.name;
        col.addView(Ui.text(this, title, 15, t.onSurface, false));

        Profile p = Store.profile(this, s.key());
        boolean logged = Store.hasCred(this, s.key());
        String sub;
        if (logged) {
            sub = p.hasName() ? p.name + " · " + Lang.s("已登录") : Lang.s("已登录");
        } else {
            sub = Lang.s("未登录");
        }
        TextView st = Ui.text(this, sub, 11.5f, logged ? t.primary : t.onSurfaceVariant, false);
        st.setSingleLine(true);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        st.setPadding(0, Ui.dp(3), 0, 0);
        col.addView(st);
        box.addView(col, clp);

        // 删除：先弹确认，避免误触
        box.addView(Widgets.iconButton(this, t, R.drawable.ic_delete, t.error,
                Lang.s("删除"), v -> confirmDelete(s)));

        // 点整行：打开这个账号的登录页，会按它自己的 Cookie / 存储恢复登录态
        box.setBackground(Ui.ripple(Ui.round(0x00000000, 0), Ui.alpha(t.onSurface, 0.08f)));
        box.setOnClickListener(v -> open(s, false));
        return box;
    }

    private static final int REQ_WEB = 2001;

    /** 打开账号的登录页：fresh 为 true 时是干净的新会话。 */
    private void open(Service s, boolean fresh) {
        Intent it = new Intent(this, CheckinWebActivity.class);
        it.putExtra(CheckinWebActivity.EXTRA_ID, s.key());
        it.putExtra(CheckinWebActivity.EXTRA_FRESH, fresh);
        startActivityForResult(it, REQ_WEB);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_WEB) {
            render();
        }
    }

    private void confirmDelete(final Service s) {
        String title = s.slot().length() > 0 ? s.name + " · " + s.slot() : s.name;
        Sheets.alert(this, t, Lang.f("删除 %s？", title),
                Lang.s("这个账号的登录状态会一起清除，签到记录保留。"),
                Lang.s("删除"), () -> {
                    Store.removeAccount(this, s.key());
                    render();
                }, Lang.s("取消"), null);
    }

    private void goBack() {
        finish();
        overridePendingTransition(0, android.R.anim.fade_out);
    }

    @Override
    public void onBackPressed() {
        goBack();
    }
}

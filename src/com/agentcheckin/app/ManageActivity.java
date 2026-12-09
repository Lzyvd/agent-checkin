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
import android.widget.Toast;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 账户管理页：从首页长按卡片进入。
 * 列出所有已添加的账号，可逐个删除、调整顺序，也可以在这里继续加账号。
 */
public class ManageActivity extends Activity {

    private Theme t;
    private LinearLayout list;
    private TextView count;
    private TextView sortBtn;
    private ScrollView sc;
    /** 是否处于手动排序（行尾显示上移 / 下移）。 */
    private boolean sorting;
    /** 当前排序方式，只用来在菜单里打勾。 */
    private int sortMode = Order.MANUAL;

    /** 排序方式与菜单项一一对应。 */
    private static final int[] MODES = {
            Order.MANUAL, Order.PLATFORM, Order.UNSIGNED, Order.SIGNED, Order.NAME};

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

        // 排序入口：点开选排序方式；已在手动排序时变成「完成」，点一下退出
        sortBtn = Widgets.button(this, t, Lang.s("排序"), Widgets.TONAL, true, v -> pickSort());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(36));
        slp.rightMargin = Ui.dp(2);
        top.addView(sortBtn, slp);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(64)));

        sc = new ScrollView(this);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipToPadding(false);
        LinearLayout body = Ui.column(this);
        Ui.pad(body, 16, 8, 16, 24);

        TextView hint = Ui.text(this, Lang.s("点账号打开它的登录页，会自动恢复这个账号自己的登录状态。右上角「排序」可以调整显示顺序，首页会同步。"),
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
        count.setText(Lang.f("共 %d 个账号", all.size())
                + (sorting ? " · " + Lang.s("手动排序中") : ""));
        if (sortBtn != null) {
            sortBtn.setText(sorting ? Lang.s("完成") : Lang.s("排序"));
        }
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
            list.addView(row(all.get(i), i, all.size()));
        }
    }

    private View row(final Service s, final int pos, final int total) {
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

        if (sorting) {
            // 手动排序：行尾换成上移 / 下移，删除按钮暂时收起，避免误删
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40));
            box.addView(arrow(R.drawable.ic_arrow_up, pos > 0, v -> move(s, -1)), alp);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40));
            box.addView(arrow(R.drawable.ic_arrow_down, pos < total - 1, v -> move(s, 1)), dlp);
        } else {
            if ("trae".equals(s.id)) {
                // Trae 的领取要过设备校验，这里让用户填客户端真实设备号
                box.addView(Widgets.iconButton(this, t, R.drawable.ic_shield, t.onSurfaceVariant,
                        Lang.s("设备号"), v -> editDevice(s)));
            }
            // 删除：先弹确认，避免误触
            box.addView(Widgets.iconButton(this, t, R.drawable.ic_delete, t.error,
                    Lang.s("删除"), v -> confirmDelete(s)));
        }

        // 点整行：打开这个账号的登录页，会按它自己的 Cookie / 存储恢复登录态
        box.setBackground(Ui.ripple(Ui.round(0x00000000, 0), Ui.alpha(t.onSurface, 0.08f)));
        if (!sorting) {
            box.setOnClickListener(v -> open(s, false));
        }
        return box;
    }

    /** 行尾的小箭头，禁用时降低透明度。 */
    private View arrow(int iconRes, boolean enabled, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.ripple(Ui.round(0x00000000, 20), Ui.alpha(t.onSurfaceVariant, 0.10f)));
        b.addView(Ui.icon(this, iconRes,
                        enabled ? t.onSurfaceVariant : Ui.alpha(t.onSurfaceVariant, 0.28f), 20),
                new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));
        if (enabled) {
            b.setOnClickListener(l);
        } else {
            b.setEnabled(false);
        }
        return b;
    }

    /** 手动排序：把这一条上移或下移一格，立刻写回存储，首页跟着变。 */
    private void move(Service s, int dir) {
        List<Service> next = Order.moved(Store.services(this), s.key(), dir);
        Store.saveServices(this, next);
        int y = sc == null ? 0 : sc.getScrollY();
        render();
        // 重排后列表会重建，把滚动位置放回去，免得每点一下就跳回顶部
        if (sc != null) {
            sc.post(() -> sc.scrollTo(0, y));
        }
    }

    /** 排序入口：手动模式再点一次就退出，否则弹出排序方式。 */
    private void pickSort() {
        if (sorting) {
            sorting = false;
            render();
            return;
        }
        String[] items = {Lang.s("手动调整（上移 / 下移）"), Lang.s("按平台归组"),
                Lang.s("未签到在前"), Lang.s("已签到在前"), Lang.s("按名称")};
        int[] icons = {R.drawable.ic_motion, R.drawable.ic_list_check,
                R.drawable.ic_check_circle, R.drawable.ic_check, R.drawable.ic_edit};
        int cur = 0;
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i] == sortMode) {
                cur = i;
            }
        }
        Sheets.sheetCheck(this, t, Lang.s("排序方式"), items, icons, cur, this::applySort);
    }

    private void applySort(int idx) {
        if (idx < 0 || idx >= MODES.length) {
            return;
        }
        int mode = MODES[idx];
        sortMode = mode;
        if (mode == Order.MANUAL) {
            sorting = true;
            render();
            return;
        }
        sorting = false;
        List<Service> all = Store.services(this);
        Map<String, String> names = new HashMap<>();
        for (Service s : all) {
            Profile p = Store.profile(this, s.key());
            if (p.hasName()) {
                names.put(s.key(), p.name);
            }
        }
        Store.saveServices(this, Order.sorted(all, mode, names));
        Toast.makeText(this, Lang.s("顺序已更新"), Toast.LENGTH_SHORT).show();
        render();
        if (sc != null) {
            sc.post(() -> sc.scrollTo(0, 0));
        }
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

    /** Trae 设备号：领取时服务端只认客户端在 aha 注册过的纯数字设备号。 */
    private void editDevice(final Service s) {
        Sheets.alert(this, t, Lang.s("Trae 设备号"),
                Lang.s("Trae 只让安装过客户端并登录过的设备签到，否则一律回「当前参与用户太多」。\n\n"
                        + "电脑上打开 TRAE 的用户目录：Windows 是 %APPDATA%\\Trae CN\\User\\globalStorage\\storage.json，"
                        + "macOS 是 ~/Library/Application Support/Trae CN/ahanet/tt_net_config.config。\n\n"
                        + "storage.json 里 iCubeAuthInfo://icube-dc: 开头的键，冒号后那串 12~20 位数字就是设备号；"
                        + "tt_net_config.config 里 device_id&#* 后面的数字也行。填进来之后领取就能过。"),
                Lang.s("填写"), () -> inputDevice(s), Lang.s("取消"), null);
    }

    private void inputDevice(final Service s) {
        Cred c = Store.cred(this, s.key());
        Sheets.input(this, t, Lang.s("Trae 设备号"), Lang.s("12~25 位纯数字"),
                c.kv.optString("trae_device", ""), Lang.s("保存"), v -> {
                    String raw = v == null ? "" : v.trim();
                    String dev = Api.trimDevice(raw);
                    if (raw.length() > 0 && dev.length() == 0) {
                        Toast.makeText(this, Lang.s("设备号应为 6~25 位纯数字"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Cred nc = Store.cred(this, s.key());
                    try {
                        if (dev.length() == 0) {
                            nc.kv.remove("trae_device");
                        } else {
                            nc.kv.put("trae_device", dev);
                        }
                    } catch (Exception ignored) {
                    }
                    Store.saveCred(this, s.key(), nc);
                    Toast.makeText(this,
                            dev.length() == 0 ? Lang.s("已清除设备号") : Lang.s("已保存设备号"),
                            Toast.LENGTH_SHORT).show();
                });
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

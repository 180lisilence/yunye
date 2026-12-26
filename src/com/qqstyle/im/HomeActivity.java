package com.qqstyle.im;

import com.qqstyle.im.model.Msg;
import com.qqstyle.im.model.Conv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Pinyin;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;
import com.qqstyle.im.ui.Updater;

import java.util.ArrayList;
import java.util.List;

/** 主界面：左上头像（点开左侧抽屉）、消息/联系人/动态三页签、会话未读与页签总红点。 */
public class HomeActivity extends Activity implements Store.Listener {

    private final List<View> pages = new ArrayList<View>();
    private final List<Ui.Ico> tabIcos = new ArrayList<Ui.Ico>();
    private final List<TextView> tabLabels = new ArrayList<TextView>();
    private final List<TextView> tabBadges = new ArrayList<TextView>();
    private TextView barTitle;
    private LinearLayout msgList;
    private FrameLayout rootLayer;
    private View scrim;
    private LinearLayout drawer;
    private boolean drawerOpen = false;
    private View minePane;
    private View mineWrap;
    private View mineScrim;
    private int mineW = 0;
    private Store store;
    /** 登录失效弹窗只弹一次，避免多个请求同时 401 时叠出多个框。 */
    private boolean authDialogShown = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());
        Api.attach(this);
        store = Store.get(this);
        store.addListener(this);
        // 重新登录后回到首页：清掉上一轮留下的失联标记，弹窗状态不跨会话
        if (Api.loggedIn(this)) store.clearAuthLost();

        rootLayer = new FrameLayout(this);
        rootLayer.setBackgroundColor(Ui.PAGE_BG);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Ui.PAGE_BG);
        page.setFitsSystemWindows(true);
        rootLayer.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---------- 标题栏：头像在左，标题居中偏左，右侧搜索/加号 ----------
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.headerGradient());
        bar.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 14), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));

        Ui.Avatar me = new Ui.Avatar(this, "我", 0xFF3B7BFF, Ui.dp(this, 34));
        bar.addView(me);
        me.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMine(); }
        });

        barTitle = Ui.boldText(this, "消息", 19.5f, Color.WHITE);
        LinearLayout.LayoutParams tp = Ui.lpw(1);
        tp.leftMargin = Ui.dp(this, 10);
        bar.addView(barTitle, tp);

        Ui.Ico search = new Ui.Ico(this, Ui.Ico.SEARCH, Ui.dp(this, 24)).tint(Color.WHITE);
        bar.addView(search, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24)));
        search.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, SearchActivity.class));
            }
        });

        Ui.Ico plus = new Ui.Ico(this, Ui.Ico.PLUS, Ui.dp(this, 24)).tint(Color.WHITE);
        LinearLayout.LayoutParams pp = Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24));
        pp.leftMargin = Ui.dp(this, 18);
        bar.addView(plus, pp);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                android.widget.PopupMenu m = new android.widget.PopupMenu(HomeActivity.this, v);
                m.getMenu().add(0, 1, 0, "加好友");
                m.getMenu().add(0, 2, 1, "创建群聊");
                m.setOnMenuItemClickListener(new android.widget.PopupMenu.OnMenuItemClickListener() {
                    @Override public boolean onMenuItemClick(android.view.MenuItem item) {
                        if (item.getItemId() == 1) startActivity(new Intent(HomeActivity.this, AddFriendActivity.class));
                        else startActivity(new Intent(HomeActivity.this, CreateGroupActivity.class));
                        return true;
                    }
                });
                m.show();
            }
        });
        page.addView(bar);

        // ---------- 内容区 ----------
        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(content);

        pages.add(buildMsgPage());
        pages.add(buildContactsPage());
        pages.add(buildDynamicPage());
        for (View p : pages) {
            p.setVisibility(View.GONE);
            content.addView(p, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        pages.get(0).setVisibility(View.VISIBLE);

        // ---------- 底栏 ----------
        View hair = new View(this);
        hair.setBackgroundColor(Ui.DIVIDER);
        page.addView(hair, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(Ui.TAB_BG);
        tabs.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
        page.addView(tabs, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));

        String[] names = {"消息", "联系人", "动态"};
        int[] icons = {Ui.Ico.BUBBLE, Ui.Ico.CONTACT, Ui.Ico.DYNAMIC};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);

            FrameLayout iconWrap = new FrameLayout(this);
            Ui.Ico ic = new Ui.Ico(this, icons[i], Ui.dp(this, 24));
            iconWrap.addView(ic, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
            TextView badge = badgeView();
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 16));
            bp.gravity = Gravity.TOP | Gravity.RIGHT;
            bp.leftMargin = Ui.dp(this, 12);
            iconWrap.addView(badge, bp);
            item.addView(iconWrap, Ui.lp(Ui.dp(this, 34), Ui.dp(this, 24)));

            TextView lab = Ui.text(this, names[i], 10.5f, Ui.TEXT_SUB);
            LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 2);
            item.addView(lab, lp);

            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (idx == 0 && store.totalUnread() > 0) {
                        // 点消息页签 = 批量清除所有会话红点（QQ 行为）
                        store.clearAllUnread();
                        renderConvs();
                        refreshBadges();
                        Toast.makeText(HomeActivity.this, "已清除全部未读", Toast.LENGTH_SHORT).show();
                    }
                    select(idx);
                }
            });

            tabIcos.add(ic);
            tabLabels.add(lab);
            tabBadges.add(badge);
            LinearLayout.LayoutParams ip = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
            ip.weight = 1;
            ip.gravity = Gravity.CENTER;
            tabs.addView(item, ip);
        }

        // ---------- 抽屉遮罩 ----------
        scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setVisibility(View.GONE);
        rootLayer.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDrawer(); }
        });

        // ---------- 左侧抽屉 ----------
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int drawerW = (int) (screenW * 0.80f);
        drawer = buildDrawer();
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(drawerW, ViewGroup.LayoutParams.MATCH_PARENT);
        rootLayer.addView(drawer, dp);
        drawer.setTranslationX(-drawerW);
        drawer.setVisibility(View.GONE);

        setContentView(rootLayer);

        // 启动后静默检查一次线上更新，有新版本才弹框
        Updater.check(this, false);

        store.boot();
        renderConvs();
        refreshBadges();
        select(0);
        applyDeepLinkTab();
        showWelcomeOnce();

        // 后台常驻服务 + 通知权限（Android 13+）
        NotifyService.start(this);
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 2001);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        com.qqstyle.im.data.Foreground.enter();
        if (msgList != null) {
            renderConvs();
            refreshBadges();
        }
        loadFriends();
    }

    @Override protected void onPause() {
        super.onPause();
        com.qqstyle.im.data.Foreground.leave();
    }

    // ---------------- 抽屉 ----------------
    private LinearLayout buildDrawer() {
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setBackgroundColor(Ui.CARD_BG);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(Ui.headerGradient());
        head.setPadding(Ui.dp(this, 20), Ui.dp(this, 34), Ui.dp(this, 20), Ui.dp(this, 20));
        head.addView(new Ui.Avatar(this, Api.nickname(this), Api.color(this), Ui.dp(this, 64)));
        TextView n = Ui.boldText(this, Api.nickname(this), 19, Color.WHITE);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(this, 12);
        head.addView(n, np);
        LinearLayout qRow = new LinearLayout(this);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        qRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView q = Ui.text(this, "云烨号：" + Api.account(this), 12, 0xE6FFFFFF);
        qRow.addView(q);
        TextView lv = Ui.boldText(this, "LV.8", 10, 0xFF17324D);
        lv.setGravity(Gravity.CENTER);
        lv.setBackground(Ui.round(0xFFFFE08A, Ui.dp(this, 7)));
        lv.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        LinearLayout.LayoutParams lvp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 16));
        lvp.leftMargin = Ui.dp(this, 8);
        qRow.addView(lv, lvp);
        LinearLayout.LayoutParams qp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qp.topMargin = Ui.dp(this, 4);
        head.addView(qRow, qp);
        d.addView(head);

        View.OnClickListener open = new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleDrawer();
                startActivity(new Intent(HomeActivity.this, SettingsActivity.class));
            }
        };
        d.addView(Widgets.settingRow(this, Ui.Ico.CONTACT, 0xFF12B7F5, "个人信息", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toggleDrawer();
                        startActivity(new Intent(HomeActivity.this, ProfileActivity.class));
                    }
                }));
        d.addView(Ui.divider(this));
        d.addView(Widgets.settingRow(this, Ui.Ico.STAR, 0xFFFFC94D, "我的收藏", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toggleDrawer();
                        startActivity(new Intent(HomeActivity.this, FavoritesActivity.class));
                    }
                }));
        d.addView(Ui.divider(this));
        d.addView(Widgets.settingRow(this, Ui.Ico.MOMENT, 0xFF6C7BFF, "空间相册", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toggleDrawer();
                        startActivity(new Intent(HomeActivity.this, AlbumActivity.class));
                    }
                }));
        d.addView(Ui.divider(this));
        d.addView(Widgets.settingRow(this, Ui.Ico.QR, 0xFF36C5A0, "扫一扫", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toggleDrawer();
                        startActivity(new Intent(HomeActivity.this, ScanActivity.class));
                    }
                }));
        d.addView(Ui.divider(this));
        d.addView(Widgets.settingRow(this, Ui.Ico.QR, 0xFF2F7DD1, "我的名片", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toggleDrawer();
                        showMyCode();
                    }
                }));
        d.addView(Ui.divider(this));
        d.addView(Widgets.settingRow(this, Ui.Ico.SETTINGS, 0xFF8E7CFF, "设置", null, open));

        d.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        TextView v = Ui.text(this, "云烨 v" + Updater.currentVersion(this), 11.5f, Ui.TEXT_SUB);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, 0, 0, Ui.dp(this, 16));
        d.addView(v, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40)));
        return d;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void toggleDrawer() {
        if (drawerOpen) {
            drawer.animate().translationX(-drawer.getWidth()).setDuration(200).start();
            scrim.animate().alpha(0f).setDuration(200).start();
            scrim.postDelayed(new Runnable() {
                @Override public void run() { scrim.setVisibility(View.GONE); drawer.setVisibility(View.GONE); }
            }, 200);
            drawerOpen = false;
        } else {
            scrim.setAlpha(0f);
            scrim.setVisibility(View.VISIBLE);
            drawer.setVisibility(View.VISIBLE);
            drawer.setTranslationX(-drawer.getWidth());
            scrim.animate().alpha(1f).setDuration(200).start();
            drawer.animate().translationX(0f).setDuration(200).start();
            drawerOpen = true;
        }
    }

    // ---------------- 我的：左侧半屏抽屉 ----------------
    /** 左边缘 24dp 内向右滑可拉出「我的」抽屉；点头像也能打开。 */
    private float edgeX = -1, edgeY = 0;

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                edgeX = ev.getX() < Ui.dp(this, 24) ? ev.getX() : -1;
                edgeY = ev.getY();
                break;
            case android.view.MotionEvent.ACTION_UP:
                if (edgeX >= 0 && ev.getX() - edgeX > Ui.dp(this, 60)
                        && Math.abs(ev.getY() - edgeY) < Ui.dp(this, 60)
                        && mineWrap != null && mineWrap.getVisibility() != View.VISIBLE) {
                    showMine();
                }
                edgeX = -1;
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(ev);
    }

    /** 右侧圆角底：抽屉贴屏右侧做成 QQ 那种直角左、圆角右。 */
    private android.graphics.drawable.Drawable roundRight(int color, int r) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        float rr = r;
        g.setCornerRadii(new float[]{0, 0, rr, rr, rr, rr, 0, 0});
        return g;
    }

    /** 点头像弹出的「我的」面板：占约 62% 屏宽，从左侧滑入。 */
    private void showMine() {
        if (mineWrap == null) {
            int screenW = getResources().getDisplayMetrics().widthPixels;
            mineW = (int) (screenW * 0.62f);

            mineScrim = new View(this);
            mineScrim.setBackgroundColor(0x88000000);
            mineScrim.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { hideMine(); }
            });
            mineScrim.setVisibility(View.GONE);
            rootLayer.addView(mineScrim, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            minePane = MineActivity.build(this, new Runnable() {
                @Override public void run() { hideMine(); }
            }, true);
            minePane.setBackgroundColor(Ui.CARD_BG);

            FrameLayout wrap = new FrameLayout(this);
            wrap.setBackground(roundRight(Ui.CARD_BG, Ui.dp(this, 14)));
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                wrap.setClipToOutline(true);
                wrap.setElevation(Ui.dp(this, 12));
            }
            wrap.addView(minePane, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            mineWrap = wrap;
            FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(mineW, ViewGroup.LayoutParams.MATCH_PARENT);
            mp.gravity = Gravity.START | Gravity.TOP;
            rootLayer.addView(mineWrap, mp);
            mineWrap.setVisibility(View.GONE);
        }
        mineScrim.setAlpha(0f);
        mineScrim.setVisibility(View.VISIBLE);
        mineWrap.setVisibility(View.VISIBLE);
        mineWrap.setTranslationX(-mineW);
        mineScrim.animate().alpha(1f).setDuration(240).start();
        mineWrap.animate().translationX(0f).setDuration(240).start();
    }

    private void hideMine() {
        if (mineWrap == null) return;
        mineWrap.animate().translationX(-mineW).setDuration(220).start();
        mineScrim.animate().alpha(0f).setDuration(220).start();
        mineWrap.postDelayed(new Runnable() {
            @Override public void run() {
                if (mineWrap != null) mineWrap.setVisibility(View.GONE);
                if (mineScrim != null) mineScrim.setVisibility(View.GONE);
            }
        }, 220);
    }

    // ---------------- 页签 ----------------
    private TextView badgeView() {
        TextView t = Ui.boldText(this, "", 9.5f, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.UNREAD, Ui.dp(this, 8)));
        t.setMinWidth(Ui.dp(this, 16));
        t.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        t.setVisibility(View.GONE);
        return t;
    }

    /** 统一的页签角标：0 不显示。 */
    private void tabBadge(TextView b, int n) {
        if (b == null) return;
        if (n > 0) {
            b.setText(n > 99 ? "99+" : String.valueOf(n));
            b.setVisibility(View.VISIBLE);
        } else {
            b.setVisibility(View.GONE);
        }
    }

    /** 会话分组：-1 置顶 / 0 今天 / 1 昨天 / 2 更早。 */
    private int dayBucket(Conv c) {
        if (c.pinned) return -1;
        if (c.lastAt <= 0) return 2;
        java.util.Calendar now = java.util.Calendar.getInstance();
        java.util.Calendar t = java.util.Calendar.getInstance();
        t.setTimeInMillis(c.lastAt);
        if (now.get(java.util.Calendar.YEAR) == t.get(java.util.Calendar.YEAR)) {
            int diff = now.get(java.util.Calendar.DAY_OF_YEAR) - t.get(java.util.Calendar.DAY_OF_YEAR);
            if (diff == 0) return 0;
            if (diff == 1) return 1;
        }
        return 2;
    }

    /** 支持从外部（启动页/深链）直接定位到指定页签。 */
    private void applyDeepLinkTab() {
        String tab = getIntent().getStringExtra("tab");
        if (tab == null) return;
        if ("contacts".equals(tab)) select(1);
        else if ("dynamic".equals(tab)) select(2);
        else select(0);
    }

    /** 欢迎语按版本持久化：同一版本首次进首页弹一次，冷启动/回前台不再重复；升级到新版本再弹一次。 */
    private void showWelcomeOnce() {
        android.content.SharedPreferences sp = getSharedPreferences("yunye_welcome", MODE_PRIVATE);
        String curVer = Updater.currentVersion(this);
        if (curVer != null && curVer.equals(sp.getString("version", ""))) return;
        sp.edit().putString("version", curVer == null ? "" : curVer).apply();
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String hello = hour < 6 ? "夜深了" : hour < 11 ? "早上好" : hour < 14 ? "中午好"
                : hour < 18 ? "下午好" : "晚上好";
        String nick = Api.nickname(this);
        if (nick == null || nick.length() == 0) nick = "朋友";
        String msg = hello + "，" + nick + "。\n\n"
                + "欢迎使用云烨，你的消息、文件和动态都跑在自己的服务器上，没有第三方托管，也没有多余的推荐。\n\n"
                + "愿你今天一切顺利：想说的话都有人回应，重要的人都能及时找到你，忙的时候有片刻清静，闲的时候有人陪聊。\n\n"
                + "云烨 v" + Updater.currentVersion(this) + " 已就绪。";
        Ui.dialog(this)
                .setTitle("欢迎使用云烨")
                .setMessage(msg)
                .setNegativeButton("去逛逛", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        select(2);
                    }
                })
                .setPositiveButton("开始使用", null)
                .show();
    }

    private void select(int idx) {
        for (int i = 0; i < pages.size(); i++) pages.get(i).setVisibility(i == idx ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tabIcos.size(); i++) {
            boolean on = i == idx;
            tabIcos.get(i).tint(on ? Ui.TAB_SELECTED : Ui.TAB_NORMAL);
            tabLabels.get(i).setTextColor(on ? Ui.BLUE : Ui.TEXT_SUB);
        }
        barTitle.setText(idx == 0 ? "消息" : idx == 1 ? "联系人" : "动态");
        if (idx == 0) refreshBadges();
    }

    private void refreshBadges() {
        if (tabBadges.size() > 1) tabBadge(tabBadges.get(1), pendingReq);
        int total = store.totalUnread();
        TextView b = tabBadges.get(0);
        if (total > 0) {
            b.setText(total > 99 ? "99+" : String.valueOf(total));
            b.setVisibility(View.VISIBLE);
        } else {
            b.setVisibility(View.GONE);
        }
    }

    // ---------------- 消息页 ----------------
    private View buildMsgPage() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.PAGE_BG);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 顶部搜索条
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setBackgroundColor(Ui.CARD_BG);
        searchRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, 16)));
        pill.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        pill.addView(new Ui.Ico(this, Ui.Ico.SEARCH, Ui.dp(this, 16)).tint(Ui.TEXT_HINT));
        pill.addView(Ui.text(this, " 搜索", 13, Ui.TEXT_HINT));
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HomeActivity.this, SearchActivity.class)); }
        });
        searchRow.addView(pill, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 32)));
        list.addView(searchRow);
        list.addView(Ui.divider(this));

        msgList = new LinearLayout(this);
        msgList.setOrientation(LinearLayout.VERTICAL);
        list.addView(msgList, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return sv;
    }

    /** 顶部离线横条：提示消息可能不送达，右侧一键「重新登录」。 */
    private View buildOfflineBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(0xFFFFF1EF);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));

        TextView msg = Ui.text(this, "当前离线，消息可能不会送达", 12.5f, 0xFFE05A4F);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        row.addView(msg, mp);

        TextView btn = Ui.boldText(this, "重新登录", 12.5f, Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.round(0xFFE05A4F, Ui.dp(this, 14)));
        btn.setPadding(Ui.dp(this, 14), Ui.dp(this, 5), Ui.dp(this, 14), Ui.dp(this, 5));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goLogin(); }
        });
        row.addView(btn);
        return row;
    }

    /** 会话列表按当前数据重绘：未读数、预览、时间都跟着状态走。 */
    private void renderConvs() {
        if (msgList == null) return;
        msgList.removeAllViews();
        // 登录态失效时常驻顶部横条：既提示离线，也给一个随时能点的回登录页入口
        if (store.authLost() || !Api.loggedIn(this)) msgList.addView(buildOfflineBar());
        List<Conv> convs = store.convs();
        java.util.Collections.sort(convs, new java.util.Comparator<Conv>() {
            @Override public int compare(Conv a, Conv b) {
                if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                return Long.compare(b.lastId, a.lastId);
            }
        });
        int lastBucket = -2;
        for (int i = 0; i < convs.size(); i++) {
            final Conv c = convs.get(i);
            int bucket = dayBucket(c);
            if (bucket != lastBucket) {
                lastBucket = bucket;
                msgList.addView(Widgets.section(this, bucket == -1 ? "置顶"
                        : bucket == 0 ? "今天" : bucket == 1 ? "昨天" : "更早"));
            }
            String pv = (c.atMe > 0 ? "[有人@我] " : "") + (c.muted ? "🔕 " : "") + c.preview();
            if (com.qqstyle.im.data.Drafts.has(this, c.id)) {
                String d = com.qqstyle.im.data.Drafts.get(this, c.id).trim();
                if (d.length() > 24) d = d.substring(0, 24) + "…";
                pv = "[草稿] " + d;
            }
            View r = Widgets.convRow(this, (c.pinned ? "📌 " : "") + c.name, pv, c.time(), c.unread, c.color, c.group,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            store.markRead(c.id);
                            Intent it = new Intent(HomeActivity.this, ChatActivity.class);
                            it.putExtra("convId", c.id);
                            it.putExtra("name", c.name);
                            it.putExtra("color", c.color);
                            it.putExtra("group", c.group);
                            startActivity(it);
                            refreshBadges();
                        }
                    });
            r.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    String[] acts = {c.pinned ? "取消置顶" : "置顶会话", c.muted ? "关闭免打扰" : "消息免打扰",
                            c.unread > 0 ? "标为已读" : "标为未读", "清空聊天记录", "删除会话"};
                    new android.app.AlertDialog.Builder(HomeActivity.this).setItems(acts,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                if (which == 0) { store.setPref(c.id, !c.pinned, c.muted); renderConvs(); }
                                else if (which == 1) { store.setPref(c.id, c.pinned, !c.muted); renderConvs(); }
                                else if (which == 2) {
                                    if (c.unread > 0) store.markRead(c.id);
                                    else store.markUnread(c.id, 1);
                                    renderConvs();
                                }
                                else if (which == 3) { store.clearConv(c.id); renderConvs(); Toast.makeText(HomeActivity.this, "已清空聊天记录", Toast.LENGTH_SHORT).show(); }
                                else {
                                    new android.app.AlertDialog.Builder(HomeActivity.this).setTitle("删除会话")
                                        .setMessage("删除后本机不再显示该会话，聊天记录一并清除。")
                                        .setNegativeButton("取消", null)
                                        .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                                            @Override public void onClick(android.content.DialogInterface dd, int ww) {
                                                Long cid = c.id;
                                                store.removeConv(cid);
                                                renderConvs();
                                            }
                                        }).show();
                                }
                            }
                        }).show();
                    return true;
                }
            });
            msgList.addView(r);
            msgList.addView(Ui.divider(this));
        }
    }

    /* ---------------- Store.Listener ---------------- */

    @Override public void onConvsChanged() {
        renderConvs();
        refreshBadges();
    }

    @Override public void onNewMessages(List<Msg> msgs) { }

    @Override public void onRead(long conv, long uid, long lastId) { }

    @Override public void onRecalled(long conv, long id) { }

    @Override public void onTyping(long conv, long uid, boolean active) { }

    @Override public void onEdited(long conv, long id, String body) { }

    @Override public void onSyncError(String msg) {
        if (msg != null && msg.startsWith(com.qqstyle.im.data.Store.AUTH_LOST)) {
            if (isFinishing() || authDialogShown) return;
            authDialogShown = true;
            String[] parts = msg.split("\\|");
            String reason = parts.length > 1 ? parts[1] : "";
            boolean hasCred = parts.length > 2 && "1".equals(parts[2]);
            String body;
            if ("session-not-found".equals(reason)) {
                body = hasCred
                        ? "这台设备已被登出（可能在别的设备上退出登录或下线了本机，也可能是服务器会话被重置）。已尝试用本机保存的账号自动重登但未成功，请手动登录一次。"
                        : "这台设备已被登出（可能在别的设备上退出了全部登录，或服务器会话被重置），本机也没有保存登录凭证，请重新输入账号密码。";
            } else if ("no-token".equals(reason)) {
                body = "本机的登录信息丢失了，需要重新输入账号密码。";
            } else {
                body = "登录状态已失效，需要重新登录一次。本地聊天记录不会丢，登录后会自动同步。";
            }
            // 这个回调来自后台同步线程（yunye-boot / yunye-sync），建弹窗、刷新列表都必须回主线程
            final String fbody = body;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    renderConvs();
                    Ui.dialog(HomeActivity.this).setTitle("登录已失效").setMessage(fbody)
                            .setNegativeButton("稍后", null)
                            .setPositiveButton("重新登录", new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    d.dismiss();
                                    goLogin();
                                }
                            }).show();
                }
            });
            return;
        }
        final String fmsg = msg;
        runOnUiThread(new Runnable() {
            @Override public void run() { Toast.makeText(HomeActivity.this, fmsg, Toast.LENGTH_SHORT).show(); }
        });
    }

    /** 回到登录页：清本地会话后用 reauth 标记启动，避免登录页把用户又弹回首页。 */
    private void goLogin() {
        authDialogShown = false;
        try {
            Api.clearSession(this);
            store.clearAuthLost();
            Intent it = new Intent(this, LoginActivity.class);
            it.putExtra("reauth", true);
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(it);
            finish();
        } catch (Throwable t) {
            // 兜底：直接把任务栈清掉重走启动页
            try {
                Intent s = new Intent(this, SplashActivity.class);
                s.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(s);
                finish();
            } catch (Throwable ignored) { }
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (store != null) store.removeListener(this);
    }

    // ---------------- 联系人页 ----------------
    private LinearLayout friendsBox;
    private TextView newFriendBadge;
    private org.json.JSONArray lastFriends;
    private String letterFilter = null;
    private int pendingReq = 0;

    private View buildContactsPage() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.PAGE_BG);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView csearch = Ui.text(this, "🔍  搜索好友、群聊、云烨号", 13, Ui.TEXT_HINT);
        csearch.setGravity(Gravity.CENTER);
        csearch.setBackground(Ui.roundStroke(0xFFF3F3F5, Ui.dp(this, 18), 0xFFE8E8EC, Ui.dp(this, 1)));
        LinearLayout.LayoutParams csp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 38));
        csp.leftMargin = Ui.dp(this, 16);
        csp.rightMargin = Ui.dp(this, 16);
        csp.topMargin = Ui.dp(this, 10);
        csp.bottomMargin = Ui.dp(this, 10);
        csearch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HomeActivity.this, SearchActivity.class)); }
        });
        list.addView(csearch, csp);

        Object[][] quick = {
                {Integer.valueOf(Ui.Ico.ADD_FRIEND), Integer.valueOf(0xFF4C8DFF), "新朋友"},
                {Integer.valueOf(Ui.Ico.GROUP), Integer.valueOf(0xFF6C7BFF), "群通知"},
                {Integer.valueOf(Ui.Ico.DEVICE), Integer.valueOf(0xFF2FBF9B), "设备"},
        };
        for (final Object[] q : quick) {
            final int qi = ((Integer) q[0]).intValue();
            final int qc = ((Integer) q[1]).intValue();
            final String ql = (String) q[2];
            LinearLayout r = Widgets.row(this);
            r.addView(Widgets.iconBoxSoft(this, qi, qc, 40));
            TextView t = Ui.text(this, ql, 16, Ui.TEXT_MAIN);
            LinearLayout.LayoutParams tp = Ui.lpw(1);
            tp.leftMargin = Ui.dp(this, 12);
            r.addView(t, tp);
            if (ql.equals("新朋友")) {
                newFriendBadge = Ui.boldText(this, "0", 10, Color.WHITE);
                newFriendBadge.setGravity(Gravity.CENTER);
                newFriendBadge.setBackground(Ui.round(Ui.UNREAD, Ui.dp(this, 8)));
                newFriendBadge.setMinWidth(Ui.dp(this, 18));
                newFriendBadge.setPadding(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
                newFriendBadge.setVisibility(View.GONE);
                LinearLayout.LayoutParams nbp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 18));
                nbp.rightMargin = Ui.dp(this, 6);
                r.addView(newFriendBadge, nbp);
            }
            r.addView(Ui.text(this, "›", 20, Ui.TEXT_HINT));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (ql.equals("新朋友")) startActivity(new Intent(HomeActivity.this, FriendRequestsActivity.class));
                    else if (ql.equals("群通知")) startActivity(new Intent(HomeActivity.this, GroupsActivity.class));
                    else startActivity(new Intent(HomeActivity.this, DevicesActivity.class));
                }
            });
            list.addView(r);
            list.addView(Ui.divider(this));
        }

        friendsBox = new LinearLayout(this);
        friendsBox.setOrientation(LinearLayout.VERTICAL);
        list.addView(friendsBox, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        loadFriends();

        sv.setPadding(0, 0, Ui.dp(this, 20), 0);
        android.widget.FrameLayout fl = new android.widget.FrameLayout(this);
        fl.addView(sv, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // 索引条离屏幕右边缘留 6dp，减少边缘误触
        android.widget.FrameLayout.LayoutParams ibp = new android.widget.FrameLayout.LayoutParams(
                Ui.dp(this, 24), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        ibp.rightMargin = Ui.dp(this, 6);
        fl.addView(buildIndexBar(), ibp);
        return fl;
    }

    /** 拉取真实好友并渲染；服务端同步时可能重入。 */
    private void loadFriends() {
        if (friendsBox == null) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONArray fs = Api.friends(HomeActivity.this);
                    final org.json.JSONObject all = Api.get("friends", Api.token(HomeActivity.this));
                    final int pending = all.optInt("pending", 0);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            renderFriends(fs);
                            pendingReq = pending;
                            if (newFriendBadge != null) {
                                newFriendBadge.setText(pending > 99 ? "99+" : String.valueOf(pending));
                                newFriendBadge.setVisibility(pending > 0 ? View.VISIBLE : View.GONE);
                            }
                            refreshBadges();
                        }
                    });
                } catch (Exception ignored) { }
            }
        }, "yunye-friends").start();
    }

    private void renderFriends(org.json.JSONArray fs) {
        friendsBox.removeAllViews();
        TextView h = Ui.text(this, letterFilter == null ? "好友" : ("好友 · " + letterFilter), 13, Ui.TEXT_SUB);
        h.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 6));
        friendsBox.addView(h);
        if (fs == null || fs.length() == 0) {
            TextView empty = Ui.text(this, "还没有好友，点右上角加号搜索云烨号添加", 13, Ui.TEXT_HINT);
            empty.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
            friendsBox.addView(empty);
            return;
        }
        lastFriends = fs;
        for (int i = 0; i < fs.length(); i++) {
            try {
                final org.json.JSONObject f = fs.getJSONObject(i);
                final long uid = f.optLong("id");
                final String remark = f.optString("remark", "");
                final String nm = remark.length() > 0 ? remark : f.optString("name");
                final int col = f.optInt("color", 0xFF12B7F5);
                String ini = initialOf(nm, f.optString("account", ""));
                if (letterFilter != null && !letterFilter.equals(ini)) continue;
                LinearLayout r = Widgets.row(this);
                r.addView(new Ui.Avatar(this, nm, col, Ui.dp(this, 42)));
                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(Ui.text(this, nm, 16, Ui.TEXT_MAIN));
                TextView sub = Ui.text(this, "云烨号：" + f.optString("account")
                        + (remark.length() > 0 && f.optString("name").length() > 0
                        && !f.optString("name").equals(nm) ? " · " + f.optString("name") : ""), 11, Ui.TEXT_HINT);
                LinearLayout.LayoutParams sp2 = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sp2.topMargin = Ui.dp(this, 2);
                mid.addView(sub, sp2);
                LinearLayout.LayoutParams tp = Ui.lpw(1);
                tp.leftMargin = Ui.dp(this, 12);
                r.addView(mid, tp);
                r.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    final long conv = Api.direct(HomeActivity.this, uid);
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            Intent it = new Intent(HomeActivity.this, ChatActivity.class);
                                            it.putExtra("convId", conv);
                                            it.putExtra("name", nm);
                                            it.putExtra("color", col);
                                            it.putExtra("group", false);
                                            startActivity(it);
                                        }
                                    });
                                } catch (Exception e) {
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() { toast("打开会话失败：" + Api.friendly(e)); }
                                    });
                                }
                            }
                        }, "yunye-direct").start();
                    }
                });
                friendsBox.addView(r);
                friendsBox.addView(Ui.divider(this));
            } catch (Exception ignored) { }
        }
    }

    // ---------------- 动态页 ----------------
    private View buildDynamicPage() {
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.PAGE_BG);
        sv.setClipToPadding(false);
        sv.setPadding(0, 0, 0, Ui.dp(this, 76));   // 给右下角悬浮按钮让位
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        // 头部用极淡主色渐变，和顶栏之间有个柔和的过渡，不再白卡直撞纯蓝
        header.setBackground(Ui.softHeaderGradient());
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Ui.Avatar(this, Api.nickname(this), Api.color(this), Ui.dp(this, 42)));
        top.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMine(); }
        });
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 12);
        mp.rightMargin = Ui.dp(this, 8);
        mid.addView(Ui.boldText(this, "动态", 17, Ui.TEXT_MAIN));
        TextView s = Ui.text(this, "关注的人最近都在发什么", 12, Ui.TEXT_SUB);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 3);
        mid.addView(s, sp);
        top.addView(mid, mp);
        TextView enter = Ui.text(this, "⊞", 19, Ui.TEXT_SUB);
        enter.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new android.app.AlertDialog.Builder(HomeActivity.this).setItems(
                        new String[]{"好友动态", "空间相册", "我的收藏", "扫一扫"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                if (w == 0) openMoments(false);
                                else if (w == 1) startActivity(new Intent(HomeActivity.this, AlbumActivity.class));
                                else if (w == 2) startActivity(new Intent(HomeActivity.this, FavoritesActivity.class));
                                else startActivity(new Intent(HomeActivity.this, ScanActivity.class));
                            }
                        }).show();
            }
        });
        top.addView(enter);
        header.addView(top);

        TextView dsearch = Ui.text(this, "🔍  搜索动态、好友、聊天记录", 13, Ui.TEXT_HINT);
        dsearch.setGravity(Gravity.CENTER);
        dsearch.setBackground(Ui.roundStroke(0xFFF3F3F5, Ui.dp(this, 18), 0xFFE8E8EC, Ui.dp(this, 1)));
        LinearLayout.LayoutParams dsp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 36));
        dsp.topMargin = Ui.dp(this, 12);
        dsearch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HomeActivity.this, SearchActivity.class)); }
        });
        header.addView(dsearch, dsp);
        list.addView(header);
        list.addView(Ui.space(this, 8));

        // 快捷入口：2×2 卡片，比两行通栏列表更有分区感，也把页面中段填实
        final String[] titles = {"好友动态", "空间相册", "我的收藏", "扫一扫"};
        final int[] ico = {Ui.Ico.MOMENT, Ui.Ico.CAMERA, Ui.Ico.BOOKMARK, Ui.Ico.SCAN};
        final int[] col = {0xFF4C8DFF, 0xFFFF9F43, 0xFF9B7BF0, 0xFF2FBF9B};
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setBackgroundColor(Ui.CARD_BG);
        grid.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 4));
        for (int gr = 0; gr < 2; gr++) {
            LinearLayout rowGrid = new LinearLayout(this);
            rowGrid.setOrientation(LinearLayout.HORIZONTAL);
            rowGrid.setPadding(0, gr == 0 ? 0 : Ui.dp(this, 8), 0, 0);
            for (int gc = 0; gc < 2; gc++) {
                final int idx = gr * 2 + gc;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.HORIZONTAL);
                cell.setGravity(Gravity.CENTER_VERTICAL);
                cell.setBackground(Ui.round(Ui.blend(Ui.CARD_BG, Ui.PAGE_BG, 0.55f), Ui.dp(this, 10)));
                cell.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
                cell.addView(Widgets.iconBox(this, ico[idx], col[idx], 32));
                TextView t = Ui.text(this, titles[idx], 14.5f, Ui.TEXT_MAIN);
                LinearLayout.LayoutParams tp = Ui.lpw(1);
                tp.leftMargin = Ui.dp(this, 10);
                cell.addView(t, tp);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (idx == 0) openMoments(false);
                        else if (idx == 1) startActivity(new Intent(HomeActivity.this, AlbumActivity.class));
                        else if (idx == 2) startActivity(new Intent(HomeActivity.this, FavoritesActivity.class));
                        else startActivity(new Intent(HomeActivity.this, ScanActivity.class));
                    }
                });
                LinearLayout.LayoutParams cp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.weight = 1;
                if (gc == 1) cp.leftMargin = Ui.dp(this, 8);
                rowGrid.addView(cell, cp);
            }
            grid.addView(rowGrid, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        list.addView(grid);

        // 最近动态：真实数据异步拉取，填住页面中段的空白
        LinearLayout feedHead = new LinearLayout(this);
        feedHead.setOrientation(LinearLayout.HORIZONTAL);
        feedHead.setGravity(Gravity.CENTER_VERTICAL);
        feedHead.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 6));
        feedHead.addView(Ui.boldText(this, "最近动态", 15, Ui.TEXT_MAIN), Ui.lpw(1));
        TextView more = Ui.text(this, "查看全部 ›", 12.5f, Ui.TEXT_SUB);
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openMoments(false); }
        });
        feedHead.addView(more);
        list.addView(feedHead);

        LinearLayout feed = new LinearLayout(this);
        feed.setOrientation(LinearLayout.VERTICAL);
        feed.setPadding(0, 0, 0, Ui.dp(this, 2));
        list.addView(feed, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        loadFeed(feed);

        TextView go = Ui.boldText(this, "进入动态广场", 14, Ui.BLUE);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.roundStroke(0x00000000, Ui.dp(this, 22), Ui.BLUE, Ui.dp(this, 1)));
        LinearLayout.LayoutParams gp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        gp.leftMargin = Ui.dp(this, 16);
        gp.rightMargin = Ui.dp(this, 16);
        gp.topMargin = Ui.dp(this, 14);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HomeActivity.this, MomentsActivity.class)); }
        });
        list.addView(go, gp);

        // 「记录此刻」改成右下角悬浮按钮：头部不再被长条按钮占掉一整行
        android.widget.FrameLayout.LayoutParams svp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        wrap.addView(sv, svp);
        TextView fab = Ui.boldText(this, "+", 26, Color.WHITE);
        fab.setGravity(Gravity.CENTER);
        fab.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 26)));
        fab.setElevation(Ui.dp(this, 6));
        fab.setContentDescription("记录此刻");
        android.widget.FrameLayout.LayoutParams fabp = new android.widget.FrameLayout.LayoutParams(
                Ui.dp(this, 52), Ui.dp(this, 52), Gravity.BOTTOM | Gravity.RIGHT);
        fabp.rightMargin = Ui.dp(this, 18);
        fabp.bottomMargin = Ui.dp(this, 18);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openMoments(true); }
        });
        wrap.addView(fab, fabp);
        return wrap;
    }
    /** 拉最近动态填进动态页；失败给可点击重试的提示，不静默留白。 */
    private void loadFeed(final LinearLayout feed) {
        feed.removeAllViews();
        feed.addView(feedTip("正在加载最近动态…", Ui.TEXT_HINT), feedLp());
        new Thread(new Runnable() {
            @Override public void run() {
                org.json.JSONArray arr = null;
                String err = null;
                boolean auth = false;
                try {
                    arr = Api.moments(HomeActivity.this);
                } catch (Exception e) {
                    auth = Api.isAuthError(e);
                    err = Api.friendly(e);
                }
                final org.json.JSONArray data = arr;
                final String error = err;
                final boolean needLogin = auth;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        feed.removeAllViews();
                        if (error != null) {
                            // 未登录/登录失效不该显示成“加载失败”，直接引导登录
                            String text = needLogin ? "登录后即可查看最近动态，点此登录 ›" : error + "，点此重试";
                            TextView tip = feedTip(text, needLogin ? Ui.BLUE : Ui.TEXT_SUB);
                            tip.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    if (needLogin) goLogin();
                                    else loadFeed(feed);
                                }
                            });
                            feed.addView(tip, feedLp());
                            return;
                        }
                        int shown = 0;
                        if (data != null) {
                            for (int i = 0; i < data.length() && shown < 3; i++) {
                                org.json.JSONObject m = data.optJSONObject(i);
                                if (m == null) continue;
                                feed.addView(feedCard(m), feedLp());
                                shown++;
                            }
                        }
                        if (shown == 0) {
                            TextView tip = feedTip("还没有动态，点右下角「+」发第一条", Ui.TEXT_SUB);
                            tip.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { openMoments(true); }
                            });
                            feed.addView(tip, feedLp());
                        }
                    }
                });
            }
        }, "yunye-feed").start();
    }

    private LinearLayout.LayoutParams feedLp() {
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 12);
        lp.rightMargin = Ui.dp(this, 12);
        lp.topMargin = Ui.dp(this, 6);
        return lp;
    }

    private TextView feedTip(String text, int color) {
        TextView t = Ui.text(this, text, 13, color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20));
        t.setBackground(Ui.round(Ui.CARD_BG, Ui.dp(this, 12)));
        return t;
    }

    /** 一条最近动态卡片：头像 + 名称 + 时间 + 正文（最多 3 行）+ 缩略图 + 互动数。 */
    private View feedCard(final org.json.JSONObject m) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(Ui.CARD_BG, Ui.dp(this, 12)));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Ui.Avatar(this, m.optString("name"), m.optInt("color", 0xFF12B7F5), Ui.dp(this, 34)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.boldText(this, m.optString("name", "好友"), 14, Ui.TEXT_MAIN));
        col.addView(Ui.text(this, relTime(m.optLong("at")), 11.5f, Ui.TEXT_HINT));
        LinearLayout.LayoutParams cp = Ui.lpw(1);
        cp.leftMargin = Ui.dp(this, 10);
        top.addView(col, cp);
        card.addView(top);

        String body = m.optString("body");
        if (body.length() > 0) {
            TextView t = Ui.text(this, body, 14.5f, Ui.TEXT_MAIN);
            t.setMaxLines(3);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.topMargin = Ui.dp(this, 8);
            card.addView(t, tp);
        }

        String img = cleanImg(m.optString("img", ""));
        org.json.JSONArray imgs = m.optJSONArray("imgs");
        if (img.length() == 0 && imgs != null && imgs.length() > 0) img = cleanImg(imgs.optString(0, ""));
        if (img.length() > 0) {
            final android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(Ui.blend(Ui.CARD_BG, Ui.DIVIDER, 0.5f), Ui.dp(this, 8)));
            LinearLayout.LayoutParams ip = Ui.lp(Ui.dp(this, 116), Ui.dp(this, 116));
            ip.topMargin = Ui.dp(this, 8);
            iv.setLayoutParams(ip);
            card.addView(iv);
            final String url = Api.absUrl(img);
            new Thread(new Runnable() {
                @Override public void run() {
                    final android.graphics.Bitmap bmp = MediaUtil.loadImage(url, 300);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (bmp == null) { card.removeView(iv); return; }
                            iv.setImageBitmap(bmp);
                        }
                    });
                }
            }, "yunye-feedimg").start();
        }

        LinearLayout stat = new LinearLayout(this);
        stat.setOrientation(LinearLayout.HORIZONTAL);
        stat.setPadding(0, Ui.dp(this, 8), 0, 0);
        stat.addView(Ui.text(this, "♡ " + m.optInt("likes", 0) + "     💬 " + m.optInt("comments", 0), 12, Ui.TEXT_HINT));
        card.addView(stat);

        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openMoments(false); }
        });
        return card;
    }

    /** 相对时间：刚刚 / N 分钟前 / N 小时前 / 昨天 / MM-dd。 */
    private String relTime(long at) {
        if (at <= 0) return "";
        long d = System.currentTimeMillis() - at;
        if (d < 60_000L) return "刚刚";
        if (d < 3600_000L) return (d / 60_000L) + " 分钟前";
        if (d < 86400_000L) return (d / 3600_000L) + " 小时前";
        if (d < 172800_000L) return "昨天";
        return new java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA).format(new java.util.Date(at));
    }

    /** 规范化动态图片地址：剔除 JSON null 被 optString 转成的 "null"/"undefined" 与空白，避免无图动态挂出空白占位框。 */
    private static String cleanImg(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() == 0 || "null".equalsIgnoreCase(s) || "undefined".equalsIgnoreCase(s)) return "";
        return s;
    }

    /** 打开动态；compose=true 直接弹出发布框。 */
    private void openMoments(boolean compose) {
        Intent i = new Intent(this, MomentsActivity.class);
        i.putExtra("compose", compose);
        startActivity(i);
    }

    /** 我的二维码名片（暂以云烨号展示，扫码库下一版接入）。 */
    private void showMyCode() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 10));
        box.addView(new Ui.Avatar(this, Api.nickname(this), 0xFF3B7BFF, Ui.dp(this, 64)));
        TextView nm = Ui.boldText(this, Api.nickname(this), 17, Ui.TEXT_MAIN);
        nm.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(nm);
        box.addView(Ui.text(this, "云烨号：" + Api.account(this), 13, Ui.TEXT_SUB));
        new android.app.AlertDialog.Builder(this)
                .setTitle("我的名片")
                .setView(box)
                .setPositiveButton("复制云烨号", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("yunye", Api.account(HomeActivity.this)));
                        Toast.makeText(HomeActivity.this, "云烨号已复制", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }
    /** 昵称/账号首字母（ASCII），中文归入 #。 */
    private String initialOf(String name, String account) {
        for (String src : new String[]{account, name}) {
            if (src == null || src.length() == 0) continue;
            String ini = Pinyin.initialOf(src);
            if (!"#".equals(ini)) return ini;
        }
        return "#";
    }

    /** 右侧 A-Z 索引条，点一下按首字母过滤，再点一次取消。 */
    private View buildIndexBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER);
        // 微弱的圆角底 + 内缩，避免贴边误触，也让浮字不至于直接压在白底上
        bar.setBackground(Ui.round(0x14333333, Ui.dp(this, 12)));
        bar.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        String letters = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        for (int i = 0; i < letters.length(); i++) {
            final String L = String.valueOf(letters.charAt(i));
            TextView t = Ui.boldText(this, L, 10, Ui.TEXT_SUB);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 1), 0, Ui.dp(this, 1));
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                t.setBackground(Widgets.ripple(this, 0x00000000));
            }
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    letterFilter = (letterFilter != null && letterFilter.equals(L)) ? null : L;
                    if (lastFriends != null) renderFriends(lastFriends);
                }
            });
            bar.addView(t);
        }
        return bar;
    }
}
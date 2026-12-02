package com.qqstyle.im;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Prefs;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Updater;
import com.qqstyle.im.ui.Widgets;

/** 我的：QQ 式个人页，首页以左侧半屏抽屉滑入，也保留整页模式。 */
public class MineActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());
        setContentView(build(this, fallbackClose(), false));
    }

    private Runnable fallbackClose() { return null; }

    public static View build(final Context c, final Runnable onClose, boolean compact) {
        final Activity act = (c instanceof Activity) ? (Activity) c : null;
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(Ui.headerGradient());
        head.setPadding(Ui.dp(c, 18), Ui.dp(c, compact ? 16 : 26), Ui.dp(c, 18), Ui.dp(c, 14));
        head.addView(new Ui.Avatar(c, Api.nickname(c), Api.color(c), Ui.dp(c, compact ? 52 : 64)));

        LinearLayout nameRow = new LinearLayout(c);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(Ui.boldText(c, Api.nickname(c), compact ? 17 : 19, Color.WHITE));
        TextView switchAcc = Ui.text(c, " 切换账号 ", 11, 0xE6FFFFFF);
        switchAcc.setBackground(Ui.roundStroke(0x33FFFFFF, Ui.dp(c, 10), 0x66FFFFFF, Ui.dp(c, 1)));
        switchAcc.setPadding(Ui.dp(c, 10), Ui.dp(c, 3), Ui.dp(c, 10), Ui.dp(c, 3));
        switchAcc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // 切换账号必须先摘掉当前 token，否则登录页会因「已有 token」直接弹回首页
                Intent sw = new Intent(c, LoginActivity.class);
                sw.putExtra("reauth", true);
                c.startActivity(sw);
                if (act != null) act.finish();
            }
        });
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.leftMargin = Ui.dp(c, 10);
        nameRow.addView(switchAcc, sp);
        LinearLayout.LayoutParams nrp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nrp.topMargin = Ui.dp(c, 8);
        head.addView(nameRow, nrp);

        TextView acc = Ui.text(c, "云烨号：" + Api.account(c), 12, 0xC0FFFFFF);
        LinearLayout.LayoutParams ap = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = Ui.dp(c, 5);
        head.addView(acc, ap);
        root.addView(head);

        int unread = Store.get(c).totalUnread();
        LinearLayout stat = new LinearLayout(c);
        stat.setOrientation(LinearLayout.HORIZONTAL);
        stat.setGravity(Gravity.CENTER_VERTICAL);
        stat.setBackgroundColor(Ui.CARD_BG);
        stat.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
        stat.addView(Ui.text(c, unread > 0 ? (unread + " 条未读") : "消息都已读完", 13, Ui.TEXT_SUB));
        TextView ver = Ui.text(c, "v" + Updater.currentVersion(c), 12, Ui.TEXT_HINT);
        ver.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams vp = Ui.lpw(1);
        ver.setPadding(Ui.dp(c, 8), 0, 0, 0);
        stat.addView(ver, vp);
        root.addView(stat);
        root.addView(Ui.divider(c));

        ScrollView sv = new ScrollView(c);
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        body.addView(Widgets.section(c, "常用"));
        body.addView(row(c, Ui.Ico.ALBUM, AlbumActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.BOOKMARK, FavoritesActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.MONEY, WalletActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.PALETTE, ThemeActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.IDCARD, ProfileActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.SCAN, ScanActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.CHAT2, GroupsActivity.class));
        body.addView(Ui.divider(c));
        body.addView(row(c, Ui.Ico.PHONE, DevicesActivity.class));
        body.addView(Ui.space(c, 10));

        LinearLayout footer = new LinearLayout(c);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBackgroundColor(Ui.CARD_BG);
        footer.setPadding(Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 30));
        footer.addView(footItem(c, "设置", new View.OnClickListener() {
            @Override public void onClick(View v) { c.startActivity(new Intent(c, SettingsActivity.class)); }
        }), footLp(c, 0));
        footer.addView(footItem(c, Prefs.darkMode(c) == 2 ? "深色·跟随" : "深色模式", new View.OnClickListener() {
            @Override public void onClick(View v) {
                int next = (Prefs.darkMode(c) + 1) % 3;
                Prefs.setDarkMode(c, next);
                Toast.makeText(c, "深色模式：" + Prefs.darkModeLabel(c), Toast.LENGTH_SHORT).show();
                if (act != null) act.recreate();
            }
        }), footLp(c, 1));
        footer.addView(footItem(c, "官方网站", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    c.startActivity(new Intent(Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://lizyi.asia/yunye/official/")));
                } catch (Exception e) {
                    Toast.makeText(c, "没有可用浏览器", Toast.LENGTH_SHORT).show();
                }
            }
        }), footLp(c, 2));
        View topGap = new View(c);
        topGap.setBackgroundColor(Ui.CARD_BG);
        root.addView(topGap, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 12)));
        root.addView(Ui.divider(c));
        root.addView(footer);
        return root;
    }

    private static LinearLayout row(final Context c, int icoType, final Class<?> target) {
        String title;
        int color;
        switch (icoType) {
            case Ui.Ico.ALBUM:    title = "相册";     color = 0xFFFFC300; break;
            case Ui.Ico.BOOKMARK: title = "收藏";     color = 0xFF33C1FF; break;
            case Ui.Ico.MONEY:    title = "钱包";     color = 0xFF18C7C7; break;
            case Ui.Ico.PALETTE:  title = "个性装扮"; color = 0xFFFF4D9D; break;
            case Ui.Ico.IDCARD:   title = "个人信息"; color = 0xFF36C5A0; break;
            case Ui.Ico.SCAN:     title = "扫一扫";   color = 0xFF2F7DD1; break;
            case Ui.Ico.CHAT2:    title = "我的群聊"; color = 0xFF6C7BFF; break;
            default:              title = "登录设备"; color = 0xFF8894A5; break;
        }
        return Widgets.settingRow(c, icoType, color, title, null, new View.OnClickListener() {
            @Override public void onClick(View v) { c.startActivity(new Intent(c, target)); }
        });
    }

    /** 底部三格等分布局：每格 36dp 高，格间留 8dp。 */
    private static LinearLayout.LayoutParams footLp(Context c, int index) {
        LinearLayout.LayoutParams lp = Ui.lp(0, Ui.dp(c, 36));
        lp.weight = 1;
        if (index > 0) lp.leftMargin = Ui.dp(c, 8);
        return lp;
    }

    /** 底部三格做成圆角浅底按钮，带描边与按压回调，不再是裸文字浮在底部。 */
    private static TextView footItem(Context c, String label, View.OnClickListener l) {
        TextView t = Ui.text(c, label, 13, Ui.TEXT_SUB);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setBackground(Ui.roundStroke(Ui.blend(Ui.CARD_BG, Ui.PAGE_BG, 0.62f), Ui.dp(c, 18), Ui.DIVIDER, Ui.dp(c, 1)));
        t.setOnClickListener(l);
        return t;
    }
}
package com.qqstyle.im;

import android.app.Activity;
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
import com.qqstyle.im.data.Db;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Updater;
import com.qqstyle.im.ui.Widgets;

/** 我的：QQ 式个人页，头像/账号在最上面，下面是数据条和功能行。 */
public class MineActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.HEADER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);

        // ---------- 头部：头像 + 昵称 + 云烨号 ----------
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(Ui.HEADER);
        head.setPadding(Ui.dp(this, 20), Ui.dp(this, 26), Ui.dp(this, 20), Ui.dp(this, 18));
        head.addView(new Ui.Avatar(this, Api.nickname(this), Api.color(this), Ui.dp(this, 64)));

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(Ui.boldText(this, Api.nickname(this), 19, Color.WHITE));
        TextView switchAcc = Ui.text(this, " 切换账号 ", 11, 0xE6FFFFFF);
        switchAcc.setBackground(Ui.roundStroke(0x33FFFFFF, Ui.dp(this, 10), 0x66FFFFFF, Ui.dp(this, 1)));
        switchAcc.setPadding(Ui.dp(this, 10), Ui.dp(this, 3), Ui.dp(this, 10), Ui.dp(this, 3));
        switchAcc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(MineActivity.this, LoginActivity.class);
                startActivity(i);
                finish();
            }
        });
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.leftMargin = Ui.dp(this, 10);
        nameRow.addView(switchAcc, sp);
        LinearLayout.LayoutParams nrp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nrp.topMargin = Ui.dp(this, 10);
        head.addView(nameRow, nrp);

        TextView acc = Ui.text(this, "云烨号：" + Api.account(this), 12, 0xC0FFFFFF);
        LinearLayout.LayoutParams ap = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = Ui.dp(this, 6);
        head.addView(acc, ap);
        root.addView(head);

        // ---------- 数据条：会话未读 / 好友数 ----------
        int unread = Store.get(this).totalUnread();
        LinearLayout stat = new LinearLayout(this);
        stat.setOrientation(LinearLayout.HORIZONTAL);
        stat.setGravity(Gravity.CENTER_VERTICAL);
        stat.setBackgroundColor(Ui.CARD_BG);
        stat.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        stat.addView(Ui.text(this, unread > 0 ? (unread + " 条未读消息") : "消息都已读完", 13, Ui.TEXT_SUB));
        TextView ver = Ui.text(this, "v" + Updater.currentVersion(this), 12, Ui.TEXT_HINT);
        LinearLayout.LayoutParams vp = Ui.lpw(1);
        vp.gravity = Gravity.RIGHT;
        stat.addView(ver, vp);
        root.addView(stat);
        root.addView(Ui.divider(this));

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        body.addView(Widgets.section(this, "常用"));
        body.addView(row(Ui.Ico.ALBUM, 0xFFFFC300, "相册", AlbumActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.BOOKMARK, 0xFF33C1FF, "收藏", FavoritesActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.MONEY, 0xFF18C7C7, "钱包", WalletActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.PALETTE, 0xFFFF4D9D, "个性装扮", ThemeActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.IDCARD, 0xFF36C5A0, "个人信息", ProfileActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.SCAN, 0xFF2F7DD1, "扫一扫", ScanActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.CHAT2, 0xFF6C7BFF, "我的群聊", GroupsActivity.class, null));
        body.addView(Ui.divider(this));
        body.addView(row(Ui.Ico.PHONE, 0xFF8894A5, "登录设备", DevicesActivity.class, null));
        body.addView(Ui.space(this, 10));

        // ---------- 底部三格：设置 / 深色 / 官网 ----------
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setBackgroundColor(Ui.CARD_BG);
        footer.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        footer.addView(footItem("设置", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MineActivity.this, SettingsActivity.class)); }
        }), Ui.lpw(1));
        footer.addView(footItem("深色模式", new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean dark = com.qqstyle.im.data.Prefs.dark(MineActivity.this);
                com.qqstyle.im.data.Prefs.setDark(MineActivity.this, !dark);
                recreate();
            }
        }), Ui.lpw(1));
        footer.addView(footItem("官方网站", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://lizyi.asia/yunye/official/"))); }
                catch (Exception e) { Toast.makeText(MineActivity.this, "没有可用浏览器", Toast.LENGTH_SHORT).show(); }
            }
        }), Ui.lpw(1));
        root.addView(footer);
        setContentView(root);
    }

    private LinearLayout row(int ico, int color, String title, final Class<?> target, String extra) {
        LinearLayout r = Widgets.settingRow(this, ico, color, title, null, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MineActivity.this, target)); }
        });
        return r;
    }

    private LinearLayout footItem(String label, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.addView(Ui.text(this, label, 13, Ui.TEXT_SUB));
        c.setOnClickListener(l);
        return c;
    }
}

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
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Updater;

/** 我的 / 设置页。 */
public class SettingsActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);

        View.OnClickListener todo = new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(SettingsActivity.this, "功能骨架，接口待接", Toast.LENGTH_SHORT).show();
            }
        };

        root.addView(Ui.titleBar(this, "设置", true, null));


        View.OnClickListener theme = new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, ThemeActivity.class));
            }
        };

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 个人信息卡
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundColor(Ui.CARD_BG);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18));
        card.addView(new Ui.Avatar(this, "我", 0xFF3B7BFF, Ui.dp(this, 58)));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = Ui.lpw(1);
        mp.leftMargin = Ui.dp(this, 14);
        mid.addView(Ui.boldText(this, "云烨用户", 18, Ui.TEXT_MAIN));
        TextView no = Ui.text(this, "云烨号：100086  等级 LV.8", 12.5f, Ui.TEXT_SUB);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(this, 5);
        mid.addView(no, np);
        card.addView(mid, mp);
        card.addView(Ui.text(this, "›", 20, Ui.TEXT_HINT));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, ProfileActivity.class));
            }
        });
        list.addView(card);
        list.addView(Ui.space(this, 8));

        list.addView(Widgets.section(this, "账号"));
        list.addView(Widgets.settingRow(this, Ui.Ico.LOCK, 0xFF12B7F5, "账号与安全", null, todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.QR, 0xFF36C5A0, "登录设备管理", "2 台", todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.SETTINGS, 0xFF6C7BFF, "我的收藏", null, todo));
        list.addView(Ui.space(this, 8));

        list.addView(Widgets.section(this, "通用"));
        list.addView(Widgets.settingRow(this, Ui.Ico.BELL, 0xFFFF9F43, "消息通知", null, todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.STAR, 0xFFE4733A, "主题与外观", ThemeManager.active(this).name, theme));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.LOCK, 0xFF8E7CFF, "隐私", "已开启", todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.FOLDER, 0xFF36C5A0, "存储空间", "1.2 GB", todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.BELL, 0xFFFF7A45, "检查更新", "当前 " + Updater.currentVersion(this), new View.OnClickListener() {
            @Override public void onClick(View v) { Updater.check(SettingsActivity.this, true); }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.INFO, 0xFF6C7BFF, "关于 云烨", "v" + Updater.currentVersion(this), todo));
        list.addView(Ui.space(this, 24));

        TextView quit = Ui.text(this, "退出登录", 15.5f, Ui.UNREAD);
        quit.setGravity(Gravity.CENTER);
        quit.setBackgroundColor(Ui.CARD_BG);
        quit.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle("退出登录")
                        .setMessage("退出后需要重新输入账号密码，本机聊天记录会保留。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("退出", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface dlg, int which) {
                                Store.get(SettingsActivity.this).stopPoll();
                                NotifyService.stop(SettingsActivity.this);
                                Api.clearSession(SettingsActivity.this);
                                Intent i = new Intent(SettingsActivity.this, LoginActivity.class);
                                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(i);
                                finishAffinity();
                            }
                        })
                        .show();
            }
        });
        list.addView(quit);

        root.addView(sv);
        setContentView(root);
    }
}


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

import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;

/** 首次启动引导：三张说明卡，看过后不再出现。 */
public class GuideActivity extends Activity {

    private static final String SP = "yunye_guide";

    public static boolean needed(android.content.Context c) {
        return !c.getSharedPreferences(SP, MODE_PRIVATE).getBoolean("done", false);
    }

    private static void markDone(android.content.Context c) {
        c.getSharedPreferences(SP, MODE_PRIVATE).edit().putBoolean("done", true).apply();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(Ui.HEADER);
        head.setPadding(Ui.dp(this, 22), Ui.dp(this, 30), Ui.dp(this, 22), Ui.dp(this, 26));
        TextView logo = Ui.boldText(this, "云烨", 20, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(Ui.round(0xFF0FA3DE, Ui.dp(this, 18)));
        head.addView(logo, Ui.lp(Ui.dp(this, 76), Ui.dp(this, 76)));
        TextView t1 = Ui.boldText(this, "欢迎使用 云烨", 20, Color.WHITE);
        LinearLayout.LayoutParams t1p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        t1p.topMargin = Ui.dp(this, 16);
        head.addView(t1, t1p);
        TextView t2 = Ui.text(this, "一个自建即时通讯客户端，消息走你自己的服务器", 12.5f, 0xCFFFFFFF);
        LinearLayout.LayoutParams t2p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        t2p.topMargin = Ui.dp(this, 6);
        head.addView(t2, t2p);
        root.addView(head);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        body.addView(card("聊天与消息", "文字、表情、图片、文件、语音，支持撤回、引用回复、多选转发；左滑左边缘可拉出「我的」抽屉。"));
        body.addView(card("红包与转账", "单聊群聊都能发红包，群红包拼手速；转账走站内零钱，对方点卡片收款，钱包里能看收支明细。"));
        body.addView(card("你的数据在你自己手里", "服务端 Node + SQLite 自托管，登录设备可查看与下线；主题包、字体大小、深色模式都能自定义。"));
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 26));

        TextView go = Ui.boldText(this, "开始使用", 15, Color.WHITE);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 22)));
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                markDone(GuideActivity.this);
                startActivity(new Intent(GuideActivity.this, LoginActivity.class));
                finish();
            }
        });
        foot.addView(go, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46)));

        TextView skip = Ui.text(this, "跳过，直接登录", 12.5f, Ui.TEXT_HINT);
        skip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams skp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        skp.topMargin = Ui.dp(this, 6);
        skip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                markDone(GuideActivity.this);
                startActivity(new Intent(GuideActivity.this, LoginActivity.class));
                finish();
            }
        });
        foot.addView(skip, skp);
        root.addView(foot);

        setContentView(root);
    }

    private LinearLayout card(String title, String desc) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(Ui.CARD_BG);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 10);
        c.setLayoutParams(lp);
        c.addView(Ui.boldText(this, title, 15, Ui.TEXT_MAIN));
        TextView d = Ui.text(this, desc, 13, Ui.TEXT_SUB);
        d.setLineSpacing(Ui.dp(this, 4), 1f);
        LinearLayout.LayoutParams dp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.topMargin = Ui.dp(this, 6);
        c.addView(d, dp);
        return c;
    }
}
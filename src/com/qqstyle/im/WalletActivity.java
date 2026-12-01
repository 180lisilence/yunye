package com.qqstyle.im;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;

/** 钱包：站内零钱余额，转账/收红包共用这一份账。 */
public class WalletActivity extends Activity {

    private TextView balanceView, statusView;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.HEADER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "钱包", true, null));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Ui.HEADER);
        card.setPadding(Ui.dp(this, 22), Ui.dp(this, 26), Ui.dp(this, 22), Ui.dp(this, 28));
        card.addView(Ui.text(this, "零钱余额（元）", 12, 0xCCFFFFFF));
        balanceView = Ui.boldText(this, "—", 34, Color.WHITE);
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(this, 8);
        card.addView(balanceView, bp);
        statusView = Ui.text(this, "正在读取…", 12, 0xCCFFFFFF);
        LinearLayout.LayoutParams stp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.topMargin = Ui.dp(this, 8);
        card.addView(statusView, stp);
        root.addView(card);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(Ui.space(this, 10));
        body.addView(Widgets.section(this, "说明"));
        TextView note = Ui.text(this,
                "零钱只在本应用内流转：聊天里发转账、发红包都会从这里扣，对方收款后进对方零钱。\n"
                        + "不接入任何外部支付，余额只存在你自己的服务器上。", 13, Ui.TEXT_SUB);
        note.setLineSpacing(Ui.dp(this, 4), 1f);
        note.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 12));
        body.addView(note);

        body.addView(Ui.space(this, 6));
        TextView refresh = Ui.boldText(this, "刷新余额", 14, Ui.BLUE);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(Ui.roundStroke(0x00000000, Ui.dp(this, 22), Ui.BLUE, Ui.dp(this, 1)));
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        rp.leftMargin = Ui.dp(this, 16);
        rp.rightMargin = Ui.dp(this, 16);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { load(); }
        });
        body.addView(refresh, rp);
        root.addView(body);

        setContentView(root);
        load();
    }

    private void load() {
        statusView.setText("正在读取…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONObject w = Api.wallet(WalletActivity.this);
                    final String txt = w.optString("balanceText", "0.00");
                    ui.post(new Runnable() {
                        @Override public void run() {
                            balanceView.setText(txt);
                            statusView.setText("已更新");
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { statusView.setText(msg); }
                    });
                }
            }
        }, "yunye-wallet").start();
    }
}

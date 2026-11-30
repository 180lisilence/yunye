package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Updater;

/** 启动页：蓝底 + QQ 标识，1.2s 后进登录页（已登录则直接进主界面）。 */
public class SplashActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.BLUE);

        TextView logo = Ui.boldText(this, "云烨", 21, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(Ui.round(0xFF0FA3DE, Ui.dp(this, 20)));
        LinearLayout.LayoutParams lp = Ui.lp(Ui.dp(this, 96), Ui.dp(this, 96));
        root.addView(logo, lp);

        TextView title = Ui.text(this, "云烨", 15, 0xCCFFFFFF);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(this, 18);
        root.addView(title, tp);

        TextView ver = Ui.text(this, "v" + Updater.currentVersion(this), 12, 0x99FFFFFF);
        LinearLayout.LayoutParams vp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vp.topMargin = Ui.dp(this, 6);
        root.addView(ver, vp);

        setContentView(root);

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                boolean logged = getSharedPreferences("qqstyle", MODE_PRIVATE).getBoolean("logged_in", false);
                startActivity(new Intent(SplashActivity.this, logged ? HomeActivity.class : LoginActivity.class));
                finish();
            }
        }, 1200);
    }
}


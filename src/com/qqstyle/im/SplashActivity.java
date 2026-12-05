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

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Updater;

/** 启动页：蓝底 + QQ 标识，1.2s 后进登录页（已登录则直接进主界面）。 */
public class SplashActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        com.qqstyle.im.data.Api.attach(this);
        CrashLog.install(getApplicationContext());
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
                boolean logged = Api.loggedIn(SplashActivity.this);
                if (logged) Store.get(SplashActivity.this).boot();
                final String acc = getIntent().getStringExtra("account");
                final String pwd = getIntent().getStringExtra("password");
                if (!logged && acc != null && pwd != null && acc.length() > 0) {
                    // 带账号密码启动：后台直接登录，成功进主页
                    new Thread(new Runnable() {
                        @Override public void run() {
                            try {
                                org.json.JSONObject o = com.qqstyle.im.data.Api.login(acc, pwd);
                                com.qqstyle.im.data.Api.saveSession(SplashActivity.this, o.optString("token"), o.optJSONObject("user"));
                                com.qqstyle.im.data.Store.get(SplashActivity.this).boot();
                                runOnUiThread(new Runnable() {
                                    @Override public void run() {
                                        Intent hi = new Intent(SplashActivity.this, HomeActivity.class);
                                        String tab = getIntent().getStringExtra("tab");
                                        if (tab != null) hi.putExtra("tab", tab);
                                        startActivity(hi);
                                        finish();
                                    }
                                });
                            } catch (final Exception e) {
                                runOnUiThread(new Runnable() {
                                    @Override public void run() {
                                        android.widget.Toast.makeText(SplashActivity.this,
                                                "自动登录失败：" + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                                        Intent li = new Intent(SplashActivity.this, LoginActivity.class);
                                        li.putExtra("account", acc);
                                        li.putExtra("password", pwd);
                                        startActivity(li);
                                        finish();
                                    }
                                });
                            }
                        }
                    }, "yunye-autologin").start();
                    return;
                }
                String darkFlag = getIntent().getStringExtra("dark");
                if (darkFlag != null) {
                    com.qqstyle.im.data.Prefs.setDark(SplashActivity.this, "1".equals(darkFlag));
                    ThemeManager.init(SplashActivity.this);
                }
                Intent go;
                if (!logged && GuideActivity.needed(SplashActivity.this)) {
                    go = new Intent(SplashActivity.this, GuideActivity.class);
                } else {
                    go = new Intent(SplashActivity.this, logged ? HomeActivity.class : LoginActivity.class);
                }
                String tab = getIntent().getStringExtra("tab");
                if (logged && tab != null) go.putExtra("tab", tab);
                startActivity(go);
                finish();
            }
        }, 1200);
    }
}


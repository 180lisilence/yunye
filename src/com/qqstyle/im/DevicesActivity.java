package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 登录设备管理：列出在线会话，可把其它设备踢下线。 */
public class DevicesActivity extends Activity {

    private LinearLayout list;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "登录设备管理", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);
        setContentView(root);
        load();
    }

    private void load() {
        list.removeAllViews();
        list.addView(Ui.text(this, "加载中…", 13, Ui.TEXT_HINT));
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                JSONArray arr = null;
                try { arr = Api.sessions(DevicesActivity.this); }
                catch (Exception e) { err = Api.friendly(e); }
                final JSONArray a = arr;
                final String e2 = err;
                ui.post(new Runnable() {
                    @Override public void run() {
                        list.removeAllViews();
                        if (e2 != null) {
                            TextView t = Ui.text(DevicesActivity.this, e2, 13, Ui.TEXT_HINT);
                            t.setPadding(Ui.dp(DevicesActivity.this, 16), Ui.dp(DevicesActivity.this, 16), 0, 0);
                            list.addView(t);
                            return;
                        }
                        render(a);
                    }
                });
            }
        }, "yunye-devices").start();
    }

    private void render(JSONArray arr) {
        TextView head = Ui.text(this, "共 " + arr.length() + " 台设备在线，点右侧「下线」可移除其它设备", 12, Ui.TEXT_HINT);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 8));
        list.addView(head);
        java.util.List<JSONObject> items = new java.util.ArrayList<JSONObject>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optInt("current") == 1) items.add(0, o); else items.add(o);
        }
        for (int i = 0; i < items.size(); i++) {
            try {
                JSONObject o = items.get(i);
                final String full = o.optString("full");
                final boolean current = o.optInt("current") == 1;
                String dev = o.optString("dev", "");
                String when = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                        .format(new Date(o.optLong("at")));
                LinearLayout r = Widgets.row(this);
                if (i >= 6) { list.addView(Ui.text(this, "仅显示最近 6 台，其余已隐藏", 11, Ui.TEXT_HINT)); break; }
                r.addView(new Ui.Avatar(this, current ? "本机" : (dev.length() > 0 ? dev : "设备"),
                        current ? Ui.BLUE : Ui.colorOf(dev), Ui.dp(this, 40)));
                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                // 本机行也带型号，便于和其它设备对照；老会话没记型号就别硬编
                String localModel = (android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL).trim();
                String title = current ? ("当前设备（本机）· " + localModel)
                        : (dev.length() > 0 ? dev : "历史设备（未记录型号）");
                mid.addView(Ui.text(this, title, 15.5f, Ui.TEXT_MAIN));
                mid.addView(Ui.text(this, (current ? "登录时间：" : "设备标识 " + o.optString("token") + " · 登录 ")
                        + when, 11, Ui.TEXT_HINT));
                LinearLayout.LayoutParams mp = Ui.lpw(1);
                mp.leftMargin = Ui.dp(this, 12);
                r.addView(mid, mp);
                if (!current) {
                    TextView kick = Ui.text(this, "下线", 12, Ui.UNREAD);
                    kick.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
                    r.addView(kick);
                    r.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { confirmKick(full); }
                    });
                }
                list.addView(r);
                list.addView(Ui.divider(this));
            } catch (Exception ignored) { }
        }
    }

    private void confirmKick(final String token) {
        Ui.dialog(this).setTitle("下线设备").setMessage("被下线的设备需要重新登录，确定？")
                .setNegativeButton("取消", null)
                .setPositiveButton("下线", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try {
                                    Api.kickSession(DevicesActivity.this, token);
                                    tip = "已下线该设备";
                                } catch (Exception e) {
                                    tip = "操作失败：" + Api.friendly(e);
                                }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(DevicesActivity.this, t, Toast.LENGTH_SHORT).show();
                                        load();
                                    }
                                });
                            }
                        }, "yunye-kick2").start();
                    }
                }).show();
    }
}

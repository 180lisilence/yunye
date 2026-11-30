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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;

import org.json.JSONArray;

/** 新朋友：展示待处理的好友申请，可一键同意。 */
public class FriendRequestsActivity extends Activity {

    private LinearLayout list;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "新朋友", true, null));

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        load();
    }

    private void load() {
        list.removeAllViews();
        list.addView(Ui.text(this, "加载中…", 13, Ui.TEXT_HINT));
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final JSONArray arr = Api.friendRequests(FriendRequestsActivity.this);
                    ui.post(new Runnable() {
                        @Override public void run() { render(arr); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            list.removeAllViews();
                            list.addView(Ui.text(FriendRequestsActivity.this, msg, 13, Ui.TEXT_HINT));
                        }
                    });
                }
            }
        }, "yunye-req").start();
    }

    private void render(JSONArray arr) {
        list.removeAllViews();
        if (arr == null || arr.length() == 0) {
            TextView t = Ui.text(this, "暂无新的好友申请", 13, Ui.TEXT_HINT);
            t.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18));
            list.addView(t);
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                final org.json.JSONObject r0 = arr.getJSONObject(i);
                final long from = r0.optLong("from");
                final String nm = r0.optString("name");
                LinearLayout r = Widgets.row(this);
                r.addView(new Ui.Avatar(this, nm, r0.optInt("color", 0xFF12B7F5), Ui.dp(this, 42)));
                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(Ui.text(this, nm, 16, Ui.TEXT_MAIN));
                mid.addView(Ui.text(this, "云烨号：" + r0.optString("account") + " · 请求加你为好友", 11, Ui.TEXT_HINT));
                LinearLayout.LayoutParams tp = Ui.lpw(1);
                tp.leftMargin = Ui.dp(this, 12);
                r.addView(mid, tp);
                TextView ok = Ui.text(this, "同意", 13, Color.WHITE);
                ok.setGravity(Gravity.CENTER);
                ok.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 14)));
                ok.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
                r.addView(ok, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 28)));
                ok.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { accept(from); }
                });
                list.addView(r);
                list.addView(Ui.divider(this));
            } catch (Exception ignored) { }
        }
    }

    private void accept(final long from) {
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                try { Api.acceptFriend(FriendRequestsActivity.this, from); tip = "已添加为好友"; }
                catch (Exception e) { tip = Api.friendly(e); }
                final String t = tip;
                ui.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(FriendRequestsActivity.this, t, Toast.LENGTH_SHORT).show();
                        load();
                    }
                });
            }
        }, "yunye-accept").start();
    }
}

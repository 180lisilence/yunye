package com.qqstyle.im;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;

import org.json.JSONArray;
import org.json.JSONObject;

/** 加好友：按云烨号搜索，一键发送好友申请。 */
public class AddFriendActivity extends Activity {

    private EditText q;
    private LinearLayout results;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "加好友", true, null));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        box.setBackgroundColor(Ui.CARD_BG);
        q = new EditText(this);
        q.setHint("输入云烨号 / 账号");
        q.setTextSize(14);
        q.setTextColor(Ui.TEXT_MAIN);
        q.setHintTextColor(Ui.TEXT_HINT);
        q.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, 16)));
        q.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        q.setSingleLine(true);
        box.addView(q, Ui.lpw(1));
        TextView go = Ui.boldText(this, "搜索", 14, Color.WHITE);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 16)));
        go.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        box.addView(go, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 34)));
        root.addView(box);
        root.addView(Ui.divider(this));

        ScrollView sv = new ScrollView(this);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        sv.addView(results, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { search(q.getText().toString().trim()); }
        });
        setContentView(root);
        String pre = getIntent().getStringExtra("q");
        if (pre != null && pre.length() > 0) {
            q.setText(pre);
            q.setSelection(pre.length());
            search(pre.trim());
        } else {
            search("");
        }
    }

    private void search(final String kw) {
        results.removeAllViews();
        results.addView(Ui.text(this, "搜索中…", 13, Ui.TEXT_HINT));
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final JSONArray arr = Api.searchUsers(AddFriendActivity.this, kw);
                    ui.post(new Runnable() {
                        @Override public void run() { render(arr); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            results.removeAllViews();
                            results.addView(Ui.text(AddFriendActivity.this, msg, 13, Ui.TEXT_HINT));
                        }
                    });
                }
            }
        }, "yunye-search").start();
    }

    private void render(JSONArray arr) {
        results.removeAllViews();
        if (arr == null || arr.length() == 0) {
            results.addView(Ui.text(this, "没找到这个用户", 13, Ui.TEXT_HINT));
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                final JSONObject u = arr.getJSONObject(i);
                final long uid = u.optLong("id");
                if (uid == Api.uid(this)) continue;
                final String nm = u.optString("name", u.optString("nickname"));
                LinearLayout r = Widgets.row(this);
                r.addView(new Ui.Avatar(this, nm, u.optInt("color", 0xFF12B7F5), Ui.dp(this, 42)));
                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(Ui.text(this, nm, 16, Ui.TEXT_MAIN));
                mid.addView(Ui.text(this, "云烨号：" + u.optString("account"), 11, Ui.TEXT_HINT));
                LinearLayout.LayoutParams tp = Ui.lpw(1);
                tp.leftMargin = Ui.dp(this, 12);
                r.addView(mid, tp);
                TextView add = Ui.text(this, "添加", 13, Color.WHITE);
                add.setGravity(Gravity.CENTER);
                add.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 14)));
                add.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
                r.addView(add, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 28)));
                add.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        sendRequest(uid, (TextView) v);
                    }
                });
                results.addView(r);
                results.addView(Ui.divider(this));
            } catch (Exception ignored) { }
        }
    }

    private void sendRequest(final long uid, final TextView btn) {
        btn.setText("发送中");
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                boolean ok = true;
                try {
                    JSONObject o = Api.addFriend(AddFriendActivity.this, uid);
                    if (o.optBoolean("already")) tip = "你们已经是好友了";
                    else if (o.optBoolean("mutual")) tip = "已互相添加为好友";
                    else tip = "好友申请已发送";
                } catch (Exception e) {
                    ok = false;
                    tip = Api.friendly(e);
                }
                final String t = tip;
                final boolean fok = ok;
                ui.post(new Runnable() {
                    @Override public void run() {
                        btn.setText(fok ? "已发送" : "添加");
                        Toast.makeText(AddFriendActivity.this, t, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }, "yunye-friendreq").start();
    }
}

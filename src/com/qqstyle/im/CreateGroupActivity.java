package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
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

import java.util.ArrayList;
import java.util.List;

/** 创建群聊：勾选好友 + 起个群名。 */
public class CreateGroupActivity extends Activity {

    private EditText nameInput;
    private LinearLayout list;
    private final List<Long> picked = new ArrayList<Long>();
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "创建群聊", true, null));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        head.setBackgroundColor(Ui.CARD_BG);
        nameInput = new EditText(this);
        nameInput.setHint("群名称，如 周末约饭");
        nameInput.setTextSize(15);
        nameInput.setSingleLine(true);
        head.addView(nameInput, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        root.addView(head);
        root.addView(Ui.divider(this));

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        TextView create = Ui.boldText(this, "创建群聊（0 人）", 15, Color.WHITE);
        create.setGravity(Gravity.CENTER);
        create.setBackgroundColor(Ui.BLUE);
        root.addView(create, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        final TextView cbtn = create;
        createLabel = create;
        cbtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { createGroup(cbtn); }
        });

        setContentView(root);
        loadFriends();
    }

    private void loadFriends() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final JSONArray fs = Api.friends(CreateGroupActivity.this);
                    ui.post(new Runnable() {
                        @Override public void run() { render(fs); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            list.removeAllViews();
                            list.addView(Ui.text(CreateGroupActivity.this, msg, 13, Ui.TEXT_HINT));
                        }
                    });
                }
            }
        }, "yunye-gfriends").start();
    }

    private void render(JSONArray fs) {
        list.removeAllViews();
        if (fs == null || fs.length() == 0) {
            TextView t = Ui.text(this, "还没有好友，先去加好友吧", 13, Ui.TEXT_HINT);
            t.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18));
            list.addView(t);
            return;
        }
        for (int i = 0; i < fs.length(); i++) {
            try {
                final JSONObject f = fs.getJSONObject(i);
                final long uid = f.optLong("id");
                LinearLayout r = Widgets.row(this);
                r.addView(new Ui.Avatar(this, f.optString("name"), f.optInt("color", 0xFF12B7F5), Ui.dp(this, 40)));
                LinearLayout.LayoutParams tp = Ui.lpw(1);
                tp.leftMargin = Ui.dp(this, 12);
                r.addView(Ui.text(this, f.optString("name"), 16, Ui.TEXT_MAIN), tp);
                final CheckBox cb = new CheckBox(this);
                cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                        if (on) picked.add(Long.valueOf(uid));
                        else picked.remove(Long.valueOf(uid));
                        updateCreateText();
                    }
                });
                r.addView(cb);
                list.addView(r);
                list.addView(Ui.divider(this));
            } catch (Exception ignored) { }
        }
    }

    private TextView createLabel;
    private void updateCreateText() {
        if (createLabel != null) createLabel.setText("创建群聊（" + picked.size() + " 人）");
    }

    private void createGroup(final TextView btn) {
        String nm = nameInput.getText().toString().trim();
        if (picked.isEmpty()) { Toast.makeText(this, "至少选一位好友", Toast.LENGTH_SHORT).show(); return; }
        if (nm.length() == 0) nm = "新群聊";
        final String name = nm;
        btn.setText("创建中…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final long conv = Api.createGroup(CreateGroupActivity.this, name, picked);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(CreateGroupActivity.this, "群聊已创建", Toast.LENGTH_SHORT).show();
                            Intent it = new Intent(CreateGroupActivity.this, ChatActivity.class);
                            it.putExtra("convId", conv);
                            it.putExtra("name", name);
                            it.putExtra("group", true);
                            startActivity(it);
                            finish();
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            btn.setText("创建群聊（" + picked.size() + " 人）");
                            Toast.makeText(CreateGroupActivity.this, "创建失败：" + msg, Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }, "yunye-gcreate").start();
    }
}

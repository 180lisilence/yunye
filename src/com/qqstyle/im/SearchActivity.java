package com.qqstyle.im;

import com.qqstyle.im.model.Msg;
import com.qqstyle.im.model.Conv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Db;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;
import com.qqstyle.im.ui.Ui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** 全局搜索：会话名、联系人名、本地已同步的聊天记录，一处搜完。 */
public class SearchActivity extends Activity {

    private EditText q;
    private LinearLayout results;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "搜索", true, null));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        box.setBackgroundColor(Ui.CARD_BG);
        q = new EditText(this);
        q.setHint("搜会话、联系人、聊天记录");
        q.setTextSize(14);
        q.setTextColor(Ui.TEXT_MAIN);
        q.setHintTextColor(Ui.TEXT_HINT);
        q.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, 16)));
        q.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        q.setSingleLine(true);
        box.addView(q, Ui.lpw(1));
        root.addView(box);
        root.addView(Ui.divider(this));

        ScrollView sv = new ScrollView(this);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        sv.addView(results, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable s) {
                if (pending != null) ui.removeCallbacks(pending);
                pending = new Runnable() {
                    @Override public void run() { doSearch(q.getText().toString().trim()); }
                };
                ui.postDelayed(pending, 260);
            }
        });

        setContentView(root);
        ui.post(new Runnable() {
            @Override public void run() { q.requestFocus(); }
        });
        doSearch("");
    }

    private Runnable pending;

    private void doSearch(final String kw) {
        results.removeAllViews();
        if (kw.length() == 0) {
            results.addView(Ui.text(this, "输入关键词开始搜索", 13, Ui.TEXT_HINT));
            return;
        }
        final List<Conv> hit = new ArrayList<Conv>();
        for (Conv c : Store.get(this).convs()) {
            String n = c.name == null ? "" : c.name;
            if (n.toLowerCase().contains(kw.toLowerCase())) hit.add(c);
        }
        if (hit.size() > 0) {
            results.addView(Widgets.searchSection(this, "会话与联系人"));
            for (final Conv c : hit) results.addView(Widgets.searchRow(this, c.name,
                    (c.group ? "群聊" : "联系人") + " · " + (c.preview() == null ? "" : c.preview()),
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { openConv(c); }
                    }));
        }

        new Thread(new Runnable() {
            @Override public void run() {
                final List<Msg> msgs = Db.get(SearchActivity.this).searchAllMsgs(kw);
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (kw.equals(q.getText().toString().trim()) && msgs.size() > 0) {
                            results.addView(Widgets.searchSection(SearchActivity.this,
                                    "聊天记录（" + msgs.size() + "）"));
                            SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm");
                            for (final Msg m : msgs) {
                                Conv c = Store.get(SearchActivity.this).byId(m.conv);
                                String who = c == null ? "会话" : c.name;
                                String body = m.preview() == null ? "" : m.preview();
                                if (body.length() > 60) body = body.substring(0, 60) + "…";
                                results.addView(Widgets.searchRow(SearchActivity.this,
                                        body, who + " · " + f.format(new Date(m.at)),
                                        new View.OnClickListener() {
                                            @Override public void onClick(View v) {
                                                Conv cc = Store.get(SearchActivity.this).byId(m.conv);
                                                if (cc != null) openConv(cc);
                                            }
                                        }));
                            }
                        }
                        if (results.getChildCount() == 0) {
                            results.addView(Ui.text(SearchActivity.this, "没有找到「" + kw + "」相关内容",
                                    13, Ui.TEXT_HINT));
                        }
                    }
                });
            }
        }, "yunye-search").start();
    }

    private void openConv(Conv c) {
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("convId", c.id);
        i.putExtra("name", c.name);
        i.putExtra("color", c.color);
        i.putExtra("group", c.group);
        startActivity(i);
    }
}

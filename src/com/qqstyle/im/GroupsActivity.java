package com.qqstyle.im;

import com.qqstyle.im.model.Conv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;

import java.util.List;

/** 群聊列表：我加入的所有群，点进去直接聊天，右上角可新建群。 */
public class GroupsActivity extends Activity {

    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);

        TextView plus = Ui.text(this, "＋", 22, 0xFFFFFFFF);
        plus.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(GroupsActivity.this, CreateGroupActivity.class));
            }
        });
        root.addView(Ui.titleBar(this, "群聊", true, plus));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        List<Conv> convs = com.qqstyle.im.data.Db.get(this).loadConvs();
        if (convs.isEmpty()) convs = Store.get(this).convs();
        int count = 0;
        for (final Conv c : convs) {
            if (!c.group) continue;
            count++;
            View r = Widgets.convRow(this, c.name, c.preview(), c.time(), c.unread, c.color, true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Store.get(GroupsActivity.this).markRead(c.id);
                            Intent it = new Intent(GroupsActivity.this, ChatActivity.class);
                            it.putExtra("convId", c.id);
                            it.putExtra("name", c.name);
                            it.putExtra("color", c.color);
                            it.putExtra("group", true);
                            startActivity(it);
                        }
                    });
            list.addView(r);
            list.addView(Ui.divider(this));
        }
        if (count == 0) {
            list.addView(Ui.empty(this, Ui.Ico.GROUP, "还没有群聊", "点右上角 + 创建一个群"));
            list.postDelayed(new Runnable() {
                @Override public void run() {
                    if (list == null || list.getChildCount() > 1) return;
                    render();
                }
            }, 1500);
        }
    }
}

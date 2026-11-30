package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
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
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 聊天页：消息来自 SQLite，收发改走服务端，长轮询推来的新消息实时上屏。 */
public class ChatActivity extends Activity implements Store.Listener {

    private LinearLayout msgBox;
    private ScrollView sv;
    private EditText input;
    private TextView send;
    private long convId;
    private String name = "好友";
    private int color = 0xFF12B7F5;
    private boolean group;
    private Store store;
    private long renderedMax = 0;
    /** 已上屏但还没收到服务器回执的本地消息：正文 + 时间，用于回执去重。 */
    private final java.util.List<String[]> pending = new java.util.ArrayList<String[]>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        store = Store.get(this);
        convId = getIntent().getLongExtra("convId", 0);
        name = getIntent().getStringExtra("name");
        if (name == null) name = "好友";
        color = getIntent().getIntExtra("color", 0xFF12B7F5);
        group = getIntent().getBooleanExtra("group", false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.CHAT_BG);
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.titleBar(this, name, true, null);
        final Ui.Ico more = new Ui.Ico(this, Ui.Ico.MORE, Ui.dp(this, 24)).tint(Color.WHITE);
        bar.addView(more);
        root.addView(bar);

        sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        sv.addView(msgBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);

        LinearLayout bar2 = new LinearLayout(this);
        bar2.setOrientation(LinearLayout.HORIZONTAL);
        bar2.setGravity(Gravity.CENTER_VERTICAL);
        bar2.setBackgroundColor(Ui.CARD_BG);
        bar2.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        root.addView(bar2, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        Ui.Ico voice = new Ui.Ico(this, Ui.Ico.VOICE, Ui.dp(this, 26)).tint(0xFF444444);
        bar2.addView(voice);

        input = new EditText(this);
        input.setHint("输入消息");
        input.setTextSize(15);
        input.setHintTextColor(Ui.TEXT_HINT);
        input.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, Ui.BUBBLE_RADIUS + 10)));
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        input.setSingleLine(false);
        input.setMaxLines(4);
        LinearLayout.LayoutParams ip = Ui.lpw(1);
        ip.leftMargin = Ui.dp(this, 8);
        ip.rightMargin = Ui.dp(this, 8);
        bar2.addView(input, ip);

        final Ui.Ico emoji = new Ui.Ico(this, Ui.Ico.EMOJI, Ui.dp(this, 26)).tint(0xFF444444);
        bar2.addView(emoji);
        final Ui.Ico plus = new Ui.Ico(this, Ui.Ico.PLUS, Ui.dp(this, 26)).tint(0xFF444444);
        LinearLayout.LayoutParams pp = Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26));
        pp.leftMargin = Ui.dp(this, 10);
        bar2.addView(plus, pp);

        send = Ui.boldText(this, "发送", 14, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 16)));
        send.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32));
        sp.leftMargin = Ui.dp(this, 8);
        send.setVisibility(View.GONE);
        bar2.addView(send, sp);

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                boolean has = s.toString().trim().length() > 0;
                send.setVisibility(has ? View.VISIBLE : View.GONE);
                emoji.setVisibility(has ? View.GONE : View.VISIBLE);
                plus.setVisibility(has ? View.GONE : View.VISIBLE);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = input.getText().toString().trim();
                if (t.length() == 0) return;
                pending.add(new String[]{t, String.valueOf(System.currentTimeMillis())});
                store.send(convId, t);
                input.setText("");
            }
        });

        emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(ChatActivity.this, "表情面板（下一批）", Toast.LENGTH_SHORT).show();
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(ChatActivity.this, "更多功能（下一批）", Toast.LENGTH_SHORT).show();
            }
        });
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(ChatActivity.this, ProfileActivity.class);
                i.putExtra("name", name);
                i.putExtra("color", color);
                startActivity(i);
            }
        });

        setContentView(root);

        store.setActiveConv(convId);
        store.markRead(convId);
        store.addListener(this);
        renderHistory();
    }

    /** 首次打开：从库中取最近 60 条上屏。 */
    private void renderHistory() {
        List<Store.Msg> msgs = Db.get(this).loadMsgs(convId, 60);
        msgBox.removeAllViews();
        renderedMax = 0;
        if (msgs.isEmpty()) {
            addTimeHeader("会话已建立，发条消息试试");
            return;
        }
        long lastAt = msgs.get(0).at;
        for (Store.Msg m : msgs) {
            if (m.at - lastAt > 6 * 60 * 1000L) addTimeHeader(dayOf(m.at));
            lastAt = m.at;
            addBubble(m);
            if (m.id > renderedMax) renderedMax = m.id;
        }
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private String dayOf(long at) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.CHINA);
        SimpleDateFormat df = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        return System.currentTimeMillis() - at < 86400000L ? "今天 " + f.format(new Date(at)) : df.format(new Date(at));
    }

    private void addTimeHeader(String text) {
        TextView time = Ui.text(this, text, 11, Ui.TEXT_HINT);
        time.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(this, 4);
        tp.bottomMargin = Ui.dp(this, 10);
        msgBox.addView(time, tp);
    }

    private void addBubble(Store.Msg m) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(m.mine ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(rp);

        String who = m.mine ? "我" : (m.senderName != null && m.senderName.length() > 0 ? m.senderName : name);
        int ac = m.mine ? 0xFF3B7BFF : color;
        Ui.Avatar av = new Ui.Avatar(this, who, ac, Ui.dp(this, 38), !m.mine && group);
        TextView body = Ui.text(this, m.body, 15, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
        body.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        body.setMaxWidth(Ui.dp(this, 252));
        body.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(this, 8);
        bp.rightMargin = Ui.dp(this, 8);

        if (m.mine) {
            row.addView(body, bp);
            row.addView(av);
        } else {
            row.addView(av);
            row.addView(body, bp);
        }
        msgBox.addView(row);
        if (m.id > renderedMax) renderedMax = m.id;

        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }

    /* ---------------- Store.Listener ---------------- */

    @Override public void onConvsChanged() { }

    @Override public void onNewMessages(List<Store.Msg> msgs) {
        boolean appended = false;
        for (Store.Msg m : msgs) {
            if (m.conv != convId) continue;
            if (m.id < 0) {
                // 本地乐观消息，正常上屏
                addBubble(m);
                appended = true;
                continue;
            }
            if (m.id == renderedMax) continue;
            if (m.mine && consumePending(m.body, m.at)) {
                // 服务器回执：气泡已经显示过，只更新已读位置，不再插一条
                if (m.id > renderedMax) renderedMax = m.id;
                continue;
            }
            addBubble(m);
            appended = true;
        }
        if (appended) store.markRead(convId);
    }

    /** 回执与本地那条对上就消耗掉，防止同一条消息出现两次。 */
    private boolean consumePending(String body, long at) {
        for (int i = 0; i < pending.size(); i++) {
            String[] p = pending.get(i);
            if (body.equals(p[0]) && Math.abs(at - Long.parseLong(p[1])) < 120000L) {
                pending.remove(i);
                return true;
            }
        }
        return false;
    }

    @Override public void onSyncError(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (store != null) {
            store.removeListener(this);
            store.setActiveConv(0);
            store.markRead(convId);
        }
    }
}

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

import com.qqstyle.im.data.Demo;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

/** 聊天页：与列表共用同一份会话数据，发出的消息会回写预览与时间。 */
public class ChatActivity extends Activity {

    private LinearLayout msgBox;
    private ScrollView sv;
    private EditText input;
    private TextView send;
    private Demo.Conv conv;
    private String name = "好友";
    private int color = 0xFF12B7F5;
    private int myColor = 0xFF3B7BFF;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        int idx = getIntent().getIntExtra("index", -1);
        if (idx >= 0 && idx < Demo.convs().size()) {
            conv = Demo.convs().get(idx);
        }
        if (conv != null) {
            conv.unread = 0;
            name = conv.name;
            color = conv.color;
        }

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
                if (conv != null) conv.append(new Demo.Msg(true, t));
                addBubble(t, true);
                input.setText("");
            }
        });

        emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(ChatActivity.this, "表情面板（骨架示意）", Toast.LENGTH_SHORT).show();
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(ChatActivity.this, "更多功能（骨架示意）", Toast.LENGTH_SHORT).show();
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

        if (conv != null && !conv.msgs.isEmpty()) {
            addTimeHeader("今天 10:24");
            for (Demo.Msg m : conv.msgs) addBubble(m.text, m.mine);
        }

        setContentView(root);
    }

    private void addTimeHeader(String text) {
        TextView time = Ui.text(this, text, 11, Ui.TEXT_HINT);
        time.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(this, 4);
        tp.bottomMargin = Ui.dp(this, 10);
        msgBox.addView(time, tp);
    }

    private void addBubble(String text, boolean mine) {
        if (msgBox.getChildCount() == 0) addTimeHeader("今天 10:24");

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(rp);

        Ui.Avatar av = new Ui.Avatar(this, mine ? "我" : name, mine ? myColor : color, Ui.dp(this, 38));
        TextView body = Ui.text(this, text, 15, mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
        body.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        body.setMaxWidth(Ui.dp(this, 252));
        body.setBackground(Ui.round(mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(this, 8);
        bp.rightMargin = Ui.dp(this, 8);

        if (mine) {
            row.addView(body, bp);
            row.addView(av);
        } else {
            row.addView(av);
            row.addView(body, bp);
        }
        msgBox.addView(row);

        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }
}

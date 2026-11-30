package com.qqstyle.im;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;
import com.qqstyle.im.ui.ThemeManager;

/** 个人资料页。 */
public class ProfileActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        String name = getIntent().getStringExtra("name");
        if (name == null || name.length() == 0) name = "云烨用户";
        int color = getIntent().getIntExtra("color", 0xFF3B7BFF);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "个人资料", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setBackgroundColor(Ui.CARD_BG);
        head.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 24));
        head.addView(new Ui.Avatar(this, name, color, Ui.dp(this, 72)));
        TextView n = Ui.boldText(this, name, 18, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(this, 10);
        head.addView(n, np);
        TextView sig = Ui.text(this, "QQ号：100086 · 在线", 12, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 4);
        head.addView(sig, sp);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btlp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        btlp.topMargin = Ui.dp(this, 16);
        btlp.leftMargin = Ui.dp(this, 24);
        btlp.rightMargin = Ui.dp(this, 24);
        String[] labels = {"发消息", "语音通话"};
        for (final String lab : labels) {
            TextView t = Ui.boldText(this, lab, 14, Ui.BLUE);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.round(Ui.CARD_BG, Ui.dp(this, 20), Ui.dp(this, 1), Ui.BLUE));
            LinearLayout.LayoutParams tp = Ui.lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
            tp.weight = 1;
            tp.rightMargin = Ui.dp(this, 10);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Toast.makeText(ProfileActivity.this, lab + "（骨架示意）", Toast.LENGTH_SHORT).show();
                }
            });
            btns.addView(t, tp);
        }
        head.addView(btns, btlp);
        list.addView(head);
        list.addView(Ui.space(this, 8));

        View.OnClickListener todo = new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(ProfileActivity.this, "功能骨架，接口待接", Toast.LENGTH_SHORT).show();
            }
        };
        list.addView(Widgets.settingRow(this, Ui.Ico.STAR, 0xFFFFC94D, "个性标签", "开发 / 音乐", todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.PLACE, 0xFF36C5A0, "所在地", "河南 焦作", todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.CAMERA, 0xFF6C7BFF, "相册", "128 张", todo));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.MOMENT, 0xFF12B7F5, "空间动态", null, todo));

        root.addView(sv);
        setContentView(root);
    }
}


package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;
import com.qqstyle.im.ui.ThemeManager;

/** 登录页：账号 / 密码 / 安全登录 / 其他登录方式。 */
public class LoginActivity extends Activity {

    private EditText account, password;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.setPadding(Ui.dp(this, 24), Ui.dp(this, 48), Ui.dp(this, 24), Ui.dp(this, 20));

        TextView logo = Ui.boldText(this, "云烨", 17, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 16)));
        root.addView(logo, Ui.lp(Ui.dp(this, 72), Ui.dp(this, 72)));

        TextView title = Ui.boldText(this, "登录", 24, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(this, 26);
        root.addView(title, tp);

        TextView sub = Ui.text(this, "登录后可同步消息、文件和收藏", 13, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 6);
        root.addView(sub, sp);

        account = field("手机号 / QQ 号", InputType.TYPE_CLASS_PHONE);
        LinearLayout.LayoutParams ap = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        ap.topMargin = Ui.dp(this, 28);
        root.addView(account, ap);

        password = field("密码", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams pp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        pp.topMargin = Ui.dp(this, 10);
        root.addView(password, pp);

        TextView btn = Ui.boldText(this, "安全登录", 16, Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 24)));
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        bp.topMargin = Ui.dp(this, 30);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doLogin(); }
        });
        root.addView(btn, bp);

        root.addView(Ui.space(this, 24));

        TextView other = Ui.text(this, "其他登录方式", 12, Ui.TEXT_HINT);
        other.setGravity(Gravity.CENTER);
        root.addView(other);

        LinearLayout methods = new LinearLayout(this);
        methods.setOrientation(LinearLayout.HORIZONTAL);
        methods.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 64));
        mp.topMargin = Ui.dp(this, 10);
        Object[][] defs = {
                {Integer.valueOf(Ui.Ico.QR), Integer.valueOf(0xFF12B7F5), "二维码"},
                {Integer.valueOf(Ui.Ico.CONTACT), Integer.valueOf(0xFF36C5A0), "通讯录"},
                {Integer.valueOf(Ui.Ico.VOICE), Integer.valueOf(0xFF8E7CFF), "短信验证"}
        };
        for (final Object[] d : defs) {
            final int di = ((Integer) d[0]).intValue();
            final int dc = ((Integer) d[1]).intValue();
            final String dl = (String) d[2];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.addView(new Ui.Ico(this, di, Ui.dp(this, 28)).tint(dc));
            TextView lab = Ui.text(this, dl, 11, Ui.TEXT_SUB);
            LinearLayout.LayoutParams lp2 = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp2.topMargin = Ui.dp(this, 4);
            item.addView(lab, lp2);
            LinearLayout.LayoutParams ip = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
            ip.weight = 1;
            methods.addView(item, ip);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Toast.makeText(LoginActivity.this, dl + "登录暂未接入", Toast.LENGTH_SHORT).show();
                }
            });
        }
        root.addView(methods, mp);

        root.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        TextView foot = Ui.text(this, "新用户注册 · 帮助与反馈 · 隐私政策", 11, Ui.TEXT_HINT);
        foot.setGravity(Gravity.CENTER);
        root.addView(foot, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 30)));

        setContentView(root);
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(Ui.TEXT_MAIN);
        e.setHintTextColor(Ui.TEXT_HINT);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setBackground(null);
        e.setPadding(Ui.dp(this, 0), Ui.dp(this, 6), Ui.dp(this, 0), Ui.dp(this, 6));
        // 底部 1px 分隔线用容器包一层
        LinearLayout wrap = null;
        return e;
    }

    private void doLogin() {
        String a = account.getText().toString().trim();
        String p = password.getText().toString().trim();
        if (a.length() == 0) {
            Toast.makeText(this, "请输入手机号或 QQ 号", Toast.LENGTH_SHORT).show();
            return;
        }
        if (p.length() == 0) {
            Toast.makeText(this, "请输入密码", Toast.LENGTH_SHORT).show();
            return;
        }
        getSharedPreferences("qqstyle", MODE_PRIVATE).edit().putBoolean("logged_in", true).apply();
        startActivity(new Intent(this, HomeActivity.class));
        finish();
    }
}


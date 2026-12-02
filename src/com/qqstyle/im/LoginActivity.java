package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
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

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import org.json.JSONObject;

/** 登录页：账号密码走线上接口，登录成功写 token 并进入主界面。 */
public class LoginActivity extends Activity {

    private EditText account, password;
    private TextView btn;
    private TextView err;
    private boolean busy = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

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

        account = field("账号（演示：yunye）", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams ap = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        ap.topMargin = Ui.dp(this, 28);
        root.addView(account, ap);

        password = field("密码（演示：123456）", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams pp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        pp.topMargin = Ui.dp(this, 10);
        root.addView(password, pp);

        btn = Ui.boldText(this, "安全登录", 16, Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 24)));
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        bp.topMargin = Ui.dp(this, 30);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doLogin(); }
        });
        root.addView(btn, bp);

        err = Ui.text(this, "", 12.5f, 0xFFE05A4F);
        err.setGravity(Gravity.CENTER);
        err.setVisibility(View.GONE);
        LinearLayout.LayoutParams ep = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.topMargin = Ui.dp(this, 10);
        root.addView(err, ep);

        TextView reg = Ui.text(this, "注册新账号", 13, Ui.BLUE);
        reg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        rp.topMargin = Ui.dp(this, 14);
        reg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRegister(); }
        });
        root.addView(reg, rp);

        root.addView(Ui.space(this, 10));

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
            final String dl = (String) d[2];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.addView(new Ui.Ico(this, ((Integer) d[0]).intValue(), Ui.dp(this, 28)).tint(((Integer) d[1]).intValue()));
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

        TextView foot = Ui.text(this, "登录即表示同意 用户协议 · 隐私政策", 11, Ui.TEXT_HINT);
        foot.setGravity(Gravity.CENTER);
        foot.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new android.app.AlertDialog.Builder(LoginActivity.this).setItems(
                        new String[]{"用户协议", "隐私政策"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                LegalActivity.open(LoginActivity.this,
                                        w == 0 ? LegalActivity.DOC_TERMS : LegalActivity.DOC_PRIVACY);
                            }
                        }).setNegativeButton("关闭", null).show();
            }
        });
        root.addView(foot, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 30)));

        setContentView(root);

        // 从「登录已失效」引导过来时不自动回跳，否则用户点「重新登录」会立刻被弹回首页
        boolean force = getIntent().getBooleanExtra("reauth", false);
        if (force) {
            // 预填上次保存的账号，密码留空，避免旧凭证把页面又顶回首页
            String acc0 = com.qqstyle.im.data.Prefs.acc(this);
            if (acc0 != null && acc0.length() > 0) account.setText(acc0);
            if (Api.loggedIn(this)) Api.clearSession(this);
        }

        // 已有 token 直接进主页
        if (!force && Api.loggedIn(this)) {
            Store.get(this).boot();
            startActivity(new Intent(this, HomeActivity.class));
            finish();
            return;
        }
        // 便于自动化/桌面快捷方式传参登录：账号密码以 intent extra 传入
        String autoAcc = getIntent().getStringExtra("account");
        String autoPwd = getIntent().getStringExtra("password");
        if (autoAcc != null && autoPwd != null && autoAcc.length() > 0) {
            account.setText(autoAcc);
            password.setText(autoPwd);
            doLogin();
        }
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(Ui.TEXT_MAIN);
        e.setHintTextColor(Ui.TEXT_HINT);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setBackgroundColor(Color.WHITE);
        e.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        return e;
    }

    private void doLogin() {
        final String a = account.getText().toString().trim();
        final String p = password.getText().toString().trim();
        if (a.length() == 0) { toast("请输入账号"); return; }
        if (p.length() < 6) { toast("密码至少 6 位"); return; }
        if (busy) return;
        busy = true;
        btn.setText("登录中…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = Api.login(a, p);
                    Api.saveSession(LoginActivity.this, o.getString("token"), o.getJSONObject("user"));
                    com.qqstyle.im.data.Prefs.cred(LoginActivity.this, a, p);
                    Store.get(LoginActivity.this).boot();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            busy = false;
                            startActivity(new Intent(LoginActivity.this, HomeActivity.class));
                            finish();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            busy = false;
                            btn.setText("安全登录");
                            showError(Api.friendly(e));
                        }
                    });
                }
            }
        }, "yunye-login").start();
    }

    private void showRegister() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 6));
        final EditText acc = field("账号（字母/数字）", InputType.TYPE_CLASS_TEXT);
        final EditText nick = field("昵称", InputType.TYPE_CLASS_TEXT);
        final EditText pwd = field("密码（至少 6 位）", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(acc, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        box.addView(nick, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        box.addView(pwd, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));

        Ui.dialog(this)
                .setTitle("注册云烨账号")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("注册", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        final String a = acc.getText().toString().trim();
                        final String n = nick.getText().toString().trim();
                        final String p = pwd.getText().toString().trim();
                        if (a.length() < 2 || p.length() < 6) { toast("账号至少 2 位、密码至少 6 位"); return; }
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    JSONObject o = Api.register(a, p, n.length() > 0 ? n : a);
                                    Api.saveSession(LoginActivity.this, o.getString("token"), o.getJSONObject("user"));
                                    com.qqstyle.im.data.Prefs.cred(LoginActivity.this, a, p);
                                    Store.get(LoginActivity.this).boot();
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            startActivity(new Intent(LoginActivity.this, HomeActivity.class));
                                            finish();
                                        }
                                    });
                                } catch (final Exception e) {
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() { toast(Api.friendly(e)); }
                                    });
                                }
                            }
                        }, "yunye-register").start();
                    }
                })
                .show();
    }

    private void showError(String msg) {
        if (err == null) return;
        err.setText(msg);
        err.setVisibility(View.VISIBLE);
        toast(msg);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}

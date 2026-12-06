package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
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
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;

import org.json.JSONObject;

/** 管理员后台：查看注册/在线人数、发放一次性准入口令、为用户补发令牌。仅 admin 角色可进入。 */
public class AdminActivity extends Activity {

    private TextView statView;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "管理员后台", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));

        statView = Ui.text(this, "统计加载中…", 14, Ui.TEXT_MAIN);
        LinearLayout statCard = new LinearLayout(this);
        statCard.setOrientation(LinearLayout.VERTICAL);
        statCard.setBackground(Ui.roundStroke(Ui.CARD_BG, Ui.dp(this, 16),
                com.qqstyle.im.data.Prefs.dark(this) ? 0xFF3A3A3D : 0xFFE6E6EA, 1));
        statCard.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        statCard.addView(statView);
        list.addView(statCard);

        TextView invite = bigButton("发放准入口令");
        invite.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onInvite(); }
        });
        list.addView(invite, gap());

        TextView issue = bigButton("为用户补发令牌");
        issue.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onIssue(); }
        });
        list.addView(issue, gap());

        TextView tip = Ui.text(this, "口令 24 小时内有效、仅可使用一次；补发新令牌后旧令牌立即作废。", 12, Ui.TEXT_HINT);
        tip.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), 0);
        list.addView(tip);

        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);
        setContentView(root);

        loadStats();
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        lp.topMargin = Ui.dp(this, 16);
        return lp;
    }

    private TextView bigButton(String label) {
        TextView t = Ui.boldText(this, label, 15, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 24)));
        return t;
    }

    private void loadStats() {
        new Thread(new Runnable() {
            @Override public void run() {
                String text;
                try {
                    JSONObject o = Api.adminStats(AdminActivity.this);
                    text = "注册人数：" + o.optInt("registered", 0) + "　　在线人数：" + o.optInt("online", 0);
                } catch (Exception e) {
                    text = "统计加载失败：" + Api.friendly(e);
                }
                final String t = text;
                ui.post(new Runnable() {
                    @Override public void run() { statView.setText(t); }
                });
            }
        }, "yunye-admin-stats").start();
    }

    private void onInvite() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = Api.adminInvite(AdminActivity.this);
                    final String code = o.optString("code");
                    ui.post(new Runnable() {
                        @Override public void run() { showTokenDialog("准入口令", code, "口令已复制"); loadStats(); }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(AdminActivity.this, Api.friendly(e), Toast.LENGTH_LONG).show(); }
                    });
                }
            }
        }, "yunye-admin-invite").start();
    }

    private void onIssue() {
        final EditText uidField = new EditText(this);
        uidField.setHint("用户 UID");
        uidField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 6));
        box.addView(uidField);
        Ui.dialog(this).setTitle("补发令牌")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("生成", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String s = uidField.getText().toString().trim();
                        if (s.length() == 0) { Toast.makeText(AdminActivity.this, "请输入用户 UID", Toast.LENGTH_SHORT).show(); return; }
                        final long uid;
                        try { uid = Long.parseLong(s); } catch (NumberFormatException nfe) {
                            Toast.makeText(AdminActivity.this, "UID 格式不正确", Toast.LENGTH_SHORT).show(); return;
                        }
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    JSONObject o = Api.adminIssueToken(AdminActivity.this, uid);
                                    final String token = o.optString("loginToken");
                                    ui.post(new Runnable() {
                                        @Override public void run() { showTokenDialog("新登录令牌", token, "令牌已复制"); loadStats(); }
                                    });
                                } catch (final Exception e) {
                                    ui.post(new Runnable() {
                                        @Override public void run() { Toast.makeText(AdminActivity.this, Api.friendly(e), Toast.LENGTH_LONG).show(); }
                                    });
                                }
                            }
                        }, "yunye-admin-issue").start();
                    }
                }).show();
    }

    private void showTokenDialog(String title, String value, String copyTip) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 6));
        final EditText tok = new EditText(this);
        tok.setText(value);
        tok.setFocusable(false);
        tok.setClickable(false);
        tok.setTextSize(15);
        box.addView(tok);
        Ui.dialog(this).setTitle(title)
                .setView(box)
                .setNegativeButton("复制", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("yunye-token", value));
                        Toast.makeText(AdminActivity.this, copyTip, Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton("关闭", null)
                .show();
    }
}

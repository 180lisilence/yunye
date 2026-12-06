package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import org.json.JSONObject;

/** 登录页：令牌制。注册凭一次性口令 + 昵称领取长期令牌；登录只填令牌，校验通过后进主页。 */
public class LoginActivity extends Activity {

    private LinearLayout root;
    private LinearLayout lastCard;
    private LinearLayout formGroup;
    private EditText tokenField;
    private TextView btn;
    private TextView err;
    private CheckBox agree;
    private ProgressBar loading;
    private boolean busy = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        root = new LinearLayout(this);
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

        TextView sub = Ui.text(this, "输入登录令牌，进入后可同步消息、文件和收藏", 13, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 6);
        root.addView(sub, sp);

        lastCard = buildLastCard();
        if (lastCard != null) root.addView(lastCard);

        formGroup = new LinearLayout(this);
        formGroup.setOrientation(LinearLayout.VERTICAL);

        tokenField = field("请输入登录令牌", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams tlp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        tlp.topMargin = Ui.dp(this, 28);
        formGroup.addView(tokenField, tlp);

        agree = new CheckBox(this);
        agree.setText("我已阅读并同意用户协议和隐私政策");
        agree.setTextSize(12.5f);
        agree.setTextColor(Ui.TEXT_SUB);
        agree.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        LinearLayout.LayoutParams gp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gp.topMargin = Ui.dp(this, 14);
        formGroup.addView(agree, gp);

        loading = new ProgressBar(this);
        loading.setVisibility(View.GONE);
        LinearLayout.LayoutParams ldp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 28));
        ldp.topMargin = Ui.dp(this, 12);
        ldp.gravity = Gravity.CENTER;
        formGroup.addView(loading, ldp);

        btn = Ui.boldText(this, "登录", 16, Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 24)));
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        bp.topMargin = Ui.dp(this, 18);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doLogin(); }
        });
        formGroup.addView(btn, bp);

        err = Ui.text(this, "", 12.5f, 0xFFE05A4F);
        err.setGravity(Gravity.CENTER);
        err.setVisibility(View.GONE);
        LinearLayout.LayoutParams ep = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.topMargin = Ui.dp(this, 10);
        formGroup.addView(err, ep);

        TextView reg = Ui.text(this, "注册新账号", 13, Ui.BLUE);
        reg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        rp.topMargin = Ui.dp(this, 14);
        reg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRegister(); }
        });
        formGroup.addView(reg, rp);

        root.addView(formGroup);
        root.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        TextView foot = Ui.text(this, "用户协议 · 隐私政策", 11, Ui.TEXT_HINT);
        foot.setGravity(Gravity.CENTER);
        foot.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(LoginActivity.this).setItems(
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
        applyLastMode();

        boolean force = getIntent().getBooleanExtra("reauth", false);
        if (force) {
            if (Api.loggedIn(this)) Api.clearSession(this);
            showForm();
        }

        if (!force && Api.loggedIn(this)) {
            Store.get(this).boot();
            startActivity(new Intent(this, HomeActivity.class));
            finish();
            return;
        }
        // 自动化/桌面快捷方式传令牌登录
        String autoTok = getIntent().getStringExtra("token");
        if (autoTok != null && autoTok.length() > 0) {
            tokenField.setText(autoTok);
            showForm();
            doLogin();
        }
    }

    /* ---------------- 输入框 ---------------- */

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(Ui.TEXT_MAIN);
        e.setHintTextColor(Ui.TEXT_HINT);
        e.setInputType(inputType);
        e.setSingleLine(true);
        int stroke = com.qqstyle.im.data.Prefs.dark(this) ? 0xFF3A3A3D : 0xFFD9D9DE;
        e.setBackground(Ui.roundStroke(Ui.CARD_BG, Ui.dp(this, 12), stroke, 1));
        e.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        return e;
    }

    /* ---------------- 上次登录卡片 ---------------- */

    private LinearLayout buildLastCard() {
        if (!Api.hasLast(this) && Api.loginToken(this).length() == 0) return null;
        final String nick = Api.lastNickname(this);
        final String avatar = Api.lastAvatar(this);
        final int color = Api.lastColor(this);
        String showName = nick != null && nick.length() > 0 ? nick : "云烨用户";

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.roundStroke(Ui.CARD_BG, Ui.dp(this, 16),
                com.qqstyle.im.data.Prefs.dark(this) ? 0xFF3A3A3D : 0xFFE6E6EA, 1));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));

        int avSize = Ui.dp(this, 48);
        if (avatar != null && avatar.length() > 0) {
            final android.widget.ImageView av = new android.widget.ImageView(this);
            av.setLayoutParams(new LinearLayout.LayoutParams(avSize, avSize));
            av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            av.setBackground(Ui.round(Ui.blend(color, 0xFFFFFFFF, 0.55f), avSize / 2));
            card.addView(av);
            final String url = Api.absUrl(avatar);
            new Thread(new Runnable() {
                @Override public void run() {
                    final android.graphics.Bitmap bmp = MediaUtil.loadImage(url, 120);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (bmp != null) av.setImageBitmap(bmp);
                        }
                    });
                }
            }, "yunye-avatar-load").start();
        } else {
            card.addView(new Ui.Avatar(this, showName, color, avSize));
        }

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = Ui.lpw(1);
        mp.leftMargin = Ui.dp(this, 12);
        TextView name = Ui.boldText(this, showName, 15.5f, Ui.TEXT_MAIN);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(name);
        TextView sub2 = Ui.text(this, "上次登录的设备", 12, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp2 = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp2.topMargin = Ui.dp(this, 3);
        mid.addView(sub2, sp2);
        card.addView(mid, mp);

        TextView quick = Ui.boldText(this, "一键登录", 14, Color.WHITE);
        quick.setGravity(Gravity.CENTER);
        quick.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 18)));
        LinearLayout.LayoutParams qcp = Ui.lp(Ui.dp(this, 84), Ui.dp(this, 38));
        qcp.leftMargin = Ui.dp(this, 8);
        quick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { quickLogin(); }
        });
        card.addView(quick, qcp);

        LinearLayout.LayoutParams cp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = Ui.dp(this, 22);
        card.setLayoutParams(cp);

        TextView switcher = Ui.text(this, "切换账号", 13, Ui.BLUE);
        switcher.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams swp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 34));
        swp.topMargin = Ui.dp(this, 8);
        switcher.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showForm(); }
        });

        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.addView(card);
        holder.addView(switcher, swp);
        return holder;
    }

    private void applyLastMode() {
        if (lastCard != null) {
            lastCard.setVisibility(View.VISIBLE);
            formGroup.setVisibility(View.GONE);
        } else {
            showForm();
        }
    }

    private void showForm() {
        if (lastCard != null) lastCard.setVisibility(View.GONE);
        formGroup.setVisibility(View.VISIBLE);
        tokenField.requestFocus();
    }

    /* ---------------- 登录 / 一键登录 ---------------- */

    private boolean agreementChecked() {
        if (agree != null && !agree.isChecked()) {
            toast("请先阅读并勾选用户协议和隐私政策");
            return false;
        }
        return true;
    }

    private void setBusy(boolean on) {
        busy = on;
        loading.setVisibility(on ? View.VISIBLE : View.GONE);
        btn.setText(on ? "验证中…" : "登录");
        btn.setEnabled(!on);
    }

    private void doLogin() {
        final String tok = tokenField.getText().toString().trim();
        if (tok.length() == 0) { toast("请输入登录令牌"); tokenField.requestFocus(); return; }
        if (!agreementChecked()) return;
        if (busy) return;
        setBusy(true);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = Api.login(tok);
                    JSONObject user = o.optJSONObject("user");
                    Api.saveSession(LoginActivity.this, o.optString("token"), tok, user);
                    rememberLast(user);
                    Store.get(LoginActivity.this).boot();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setBusy(false);
                            startActivity(new Intent(LoginActivity.this, HomeActivity.class));
                            finish();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setBusy(false);
                            showError(Api.friendly(e));
                        }
                    });
                }
            }
        }, "yunye-login").start();
    }

    /** 一键登录：优先本地会话静默校验；会话失效则用长期令牌静默换回。 */
    private void quickLogin() {
        if (busy) return;
        setBusy(true);
        new Thread(new Runnable() {
            @Override public void run() {
                boolean alive = false;
                try {
                    if (Api.loggedIn(LoginActivity.this)) alive = Api.sessionAlive(LoginActivity.this);
                    else if (Api.hasCred(LoginActivity.this)) alive = Api.relogin(LoginActivity.this);
                } catch (Exception e) { alive = false; }
                if (alive) {
                    try { rememberLast(Api.me(LoginActivity.this)); } catch (Exception ignore) { }
                    Store.get(LoginActivity.this).boot();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setBusy(false);
                            startActivity(new Intent(LoginActivity.this, HomeActivity.class));
                            finish();
                        }
                    });
                } else {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setBusy(false);
                            Api.clearSession(LoginActivity.this);
                            toast("登录已过期，请重新输入令牌");
                            showForm();
                            tokenField.requestFocus();
                        }
                    });
                }
            }
        }, "yunye-quick").start();
    }

    private void rememberLast(JSONObject user) throws org.json.JSONException {
        String nick = user != null ? user.optString("nickname") : "";
        String avatar = user != null ? user.optString("avatar", "") : "";
        int color = user != null ? user.optInt("color", 0xFF3B7BFF) : 0xFF3B7BFF;
        Api.rememberLast(this, "", nick, avatar, color);
    }

    /* ---------------- 注册 ---------------- */

    private void showRegister() {
        if (!agreementChecked()) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 6));
        final EditText code = field("内部准入口令", InputType.TYPE_CLASS_TEXT);
        final EditText nick = field("昵称", InputType.TYPE_CLASS_TEXT);
        box.addView(code, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        box.addView(nick, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));

        final CheckBox regAgree = new CheckBox(this);
        regAgree.setText("我已阅读并同意用户协议和隐私政策");
        regAgree.setTextSize(12.5f);
        regAgree.setTextColor(Ui.TEXT_SUB);
        regAgree.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        LinearLayout.LayoutParams rgp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rgp.topMargin = Ui.dp(this, 12);
        box.addView(regAgree, rgp);

        final AlertDialog dlg = Ui.dialog(this)
                .setTitle("注册云烨账号")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("注册", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        final String inv = code.getText().toString().trim();
                        final String n = nick.getText().toString().trim();
                        if (!regAgree.isChecked()) { toast("请先阅读并勾选用户协议和隐私政策"); return; }
                        if (inv.length() == 0) { toast("请输入准入口令"); return; }
                        if (n.length() == 0) { toast("请填写昵称"); return; }
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    JSONObject o = Api.register(inv, n);
                                    final String loginToken = o.optString("loginToken");
                                    final JSONObject user = o.optJSONObject("user");
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() { showTokenDialog(loginToken, user); }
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
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.BLUE);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    }

    /** 注册成功：展示长期令牌，复制后跳转登录页并预填令牌。 */
    private void showTokenDialog(final String loginToken, JSONObject user) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 6));

        TextView tip = Ui.text(this, "注册成功！请复制并妥善保管登录令牌，下次登录凭此令牌进入：", 13, Ui.TEXT_SUB);
        box.addView(tip);

        final EditText tok = new EditText(this);
        tok.setText(loginToken);
        tok.setFocusable(false);
        tok.setClickable(false);
        tok.setTextSize(15);
        tok.setTextColor(Ui.TEXT_MAIN);
        LinearLayout.LayoutParams tlp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        tlp.topMargin = Ui.dp(this, 12);
        box.addView(tok, tlp);

        AlertDialog dlg = Ui.dialog(this)
                .setTitle("注册成功")
                .setView(box)
                .setNegativeButton("复制令牌", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { copyToken(loginToken); }
                })
                .setPositiveButton("去登录", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        tokenField.setText(loginToken);
                        showForm();
                        tokenField.requestFocus();
                    }
                })
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.BLUE);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    }

    private void copyToken(String token) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("yunye-token", token));
        Toast.makeText(this, "令牌已复制", Toast.LENGTH_SHORT).show();
    }

    private void showError(String msg) {
        if (err == null) return;
        err.setText(msg);
        err.setVisibility(View.VISIBLE);
        toast(msg);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}

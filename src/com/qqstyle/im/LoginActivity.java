package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import org.json.JSONObject;

/** 登录页：账号密码走线上接口，登录成功写 token 并进入主界面；支持上次登录一键登录。 */
public class LoginActivity extends Activity {

    private LinearLayout root;
    private LinearLayout lastCard;
    private LinearLayout formGroup;
    private EditText account, password;
    private Ui.Ico eye;
    private TextView btn;
    private TextView err;
    private CheckBox agree;
    private boolean showPwd = false;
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

        TextView sub = Ui.text(this, "登录后可同步消息、文件和收藏", 13, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 6);
        root.addView(sub, sp);

        // 上次登录卡片（场景 A/C：有记录才显示，可点切换账号收起）
        lastCard = buildLastCard();
        if (lastCard != null) root.addView(lastCard);

        // 账号密码表单（场景 B：点切换账号后才展示）
        formGroup = new LinearLayout(this);
        formGroup.setOrientation(LinearLayout.VERTICAL);

        account = field("请输入账号", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams ap = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        ap.topMargin = Ui.dp(this, 28);
        formGroup.addView(account, ap);

        password = field("请输入密码", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        attachEye(password);
        LinearLayout.LayoutParams pp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        pp.topMargin = Ui.dp(this, 10);
        formGroup.addView(password, pp);

        // 协议勾选：默认不勾，未勾选不允许登录/注册
        agree = new CheckBox(this);
        agree.setText("我已阅读并同意用户协议和隐私政策");
        agree.setTextSize(12.5f);
        agree.setTextColor(Ui.TEXT_SUB);
        agree.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        agree.setOnCheckedChangeListener((v, checked) -> {});
        LinearLayout.LayoutParams gp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gp.topMargin = Ui.dp(this, 14);
        formGroup.addView(agree, gp);

        btn = Ui.boldText(this, "安全登录", 16, Color.WHITE);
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

        root.addView(Ui.space(this, 10));

        TextView other = Ui.text(this, "其他登录方式", 12, Ui.TEXT_HINT);
        other.setGravity(Gravity.CENTER);
        root.addView(other);

        LinearLayout methods = new LinearLayout(this);
        methods.setOrientation(LinearLayout.HORIZONTAL);
        methods.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 64));
        mp.topMargin = Ui.dp(this, 10);
        // 三个登录方式统一为细线框图标，主色同色，避免蓝/绿/紫拼凑感
        Object[][] defs = {
                {Integer.valueOf(Ui.Ico.QR), "二维码"},
                {Integer.valueOf(Ui.Ico.CONTACT), "通讯录"},
                {Integer.valueOf(Ui.Ico.VOICE), "短信验证"}
        };
        for (final Object[] d : defs) {
            final String dl = (String) d[1];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.addView(new Ui.Ico(this, ((Integer) d[0]).intValue(), Ui.dp(this, 28)).tint(Ui.BLUE));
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

        TextView foot = Ui.text(this, "用户协议 · 隐私政策", 11, Ui.TEXT_HINT);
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

        // 有上次记录且展示卡片时，先隐藏表单；无记录直接展示表单
        applyLastMode();

        // 从「登录已失效」引导过来时不自动回跳，否则用户点「重新登录」会立刻被弹回首页
        boolean force = getIntent().getBooleanExtra("reauth", false);
        if (force) {
            // 预填上次保存的账号，密码留空，避免旧凭证把页面又顶回首页
            String acc0 = com.qqstyle.im.data.Prefs.acc(this);
            if (acc0 != null && acc0.length() > 0) account.setText(acc0);
            if (Api.loggedIn(this)) Api.clearSession(this);
            showForm();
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
        // 浅灰描边 + 圆角 + 浅色底，浅灰背景上轮廓清晰
        int stroke = com.qqstyle.im.data.Prefs.dark(this) ? 0xFF3A3A3D : 0xFFD9D9DE;
        int fill = Ui.CARD_BG;
        e.setBackground(Ui.roundStroke(fill, Ui.dp(this, 12), stroke, 1));
        e.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        return e;
    }

    /** 密码框右侧小眼睛：明文/密文切换。 */
    private void attachEye(final EditText pwd) {
        eye = new Ui.Ico(this, Ui.Ico.EYE_OFF, Ui.dp(this, 22));
        eye.tint(Ui.TEXT_HINT);
        eye.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        eye.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showPwd = !showPwd;
                int type = showPwd
                        ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
                pwd.setInputType(type);
                pwd.setSelection(pwd.getText().length());
                eye.type(showPwd ? Ui.Ico.EYE : Ui.Ico.EYE_OFF).tint(Ui.TEXT_HINT);
            }
        });
        // 外层水平框：描边圆角背景挂外层，输入框自身透明，眼睛叠在右侧
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        int stroke = com.qqstyle.im.data.Prefs.dark(this) ? 0xFF3A3A3D : 0xFFD9D9DE;
        wrap.setBackground(Ui.roundStroke(Ui.CARD_BG, Ui.dp(this, 12), stroke, 1));
        pwd.setBackground(null);
        pwd.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        LinearLayout.LayoutParams ew = Ui.lpw(1);
        wrap.addView(pwd, ew);
        wrap.addView(eye, Ui.lp(Ui.dp(this, 36), Ui.dp(this, 36)));
        // 用外层替换密码框在父容器里的位置（调用方先 addView(password)）
        ViewGroup parent = (ViewGroup) pwd.getParent();
        if (parent != null) {
            int idx = parent.indexOfChild(pwd);
            parent.removeView(pwd);
            parent.addView(wrap, idx, pwd.getLayoutParams());
        }
    }

    /* ---------------- 上次登录卡片 ---------------- */

    private LinearLayout buildLastCard() {
        if (!Api.hasLast(this)) return null;
        final String acc = Api.lastAccount(this);
        final String nick = Api.lastNickname(this);
        final String avatar = Api.lastAvatar(this);
        final int color = Api.lastColor(this);
        String showName = nick != null && nick.length() > 0 ? nick : acc;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.roundStroke(Ui.CARD_BG, Ui.dp(this, 16),
                com.qqstyle.im.data.Prefs.dark(this) ? 0xFF3A3A3D : 0xFFE6E6EA, 1));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));

        // 头像：优先图片头像，加载失败/无头像回退首字色块
        int avSize = Ui.dp(this, 48);
        if (avatar != null && avatar.length() > 0) {
            final ImageView av = new ImageView(this);
            av.setLayoutParams(new LinearLayout.LayoutParams(avSize, avSize));
            av.setScaleType(ImageView.ScaleType.CENTER_CROP);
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
        TextView sub2 = Ui.text(this, "上次登录：" + (acc.length() > 0 ? acc : showName), 12, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp2 = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp2.topMargin = Ui.dp(this, 3);
        mid.addView(sub2, sp2);
        card.addView(mid, mp);

        // 一键登录按钮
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

        // 切换账号：卡片下方一行文字按钮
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

    /** 依据是否有上次记录，决定展示卡片还是完整表单。 */
    private void applyLastMode() {
        boolean showCard = lastCard != null;
        if (showCard) {
            lastCard.setVisibility(View.VISIBLE);
            formGroup.setVisibility(View.GONE);
        } else {
            showForm();
        }
    }

    private void showForm() {
        if (lastCard != null) lastCard.setVisibility(View.GONE);
        formGroup.setVisibility(View.VISIBLE);
        account.requestFocus();
    }

    /* ---------------- 登录 / 一键登录 ---------------- */

    private boolean agreementChecked() {
        if (agree != null && !agree.isChecked()) {
            toast("请先阅读并勾选用户协议和隐私政策");
            return false;
        }
        return true;
    }

    private void doLogin() {
        final String a = account.getText().toString().trim();
        final String p = password.getText().toString().trim();
        if (a.length() == 0) { toast("请输入账号"); account.requestFocus(); return; }
        if (p.length() < 6) { toast("密码至少 6 位"); password.requestFocus(); return; }
        if (!agreementChecked()) return;
        if (busy) return;
        busy = true;
        btn.setText("登录中…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = Api.login(a, p);
                    JSONObject user = o.getJSONObject("user");
                    Api.saveSession(LoginActivity.this, o.getString("token"), user);
                    com.qqstyle.im.data.Prefs.cred(LoginActivity.this, a, p);
                    rememberLast(user);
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

    /** 一键登录：优先本地 token 静默校验；token 已清则用加密保存的账号密码静默重登。 */
    private void quickLogin() {
        if (busy) return;
        busy = true;
        new Thread(new Runnable() {
            @Override public void run() {
                boolean alive = false;
                try {
                    if (Api.loggedIn(LoginActivity.this)) {
                        alive = Api.sessionAlive(LoginActivity.this);
                    } else if (Api.hasCred(LoginActivity.this)) {
                        // 退出后 token 已清：用本机加密保存的账号密码静默重登一次
                        alive = Api.relogin(LoginActivity.this);
                    }
                } catch (Exception e) {
                    alive = false;
                }
                if (alive) {
                    // 刷新上次展示信息（昵称/头像可能在别处改过）
                    try {
                        JSONObject me = Api.me(LoginActivity.this);
                        rememberLast(me);
                    } catch (Exception ignore) { }
                    Store.get(LoginActivity.this).boot();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            busy = false;
                            startActivity(new Intent(LoginActivity.this, HomeActivity.class));
                            finish();
                        }
                    });
                } else {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            busy = false;
                            // token/重登均失败：清失效会话，保留上次展示信息，聚焦密码框
                            Api.clearSession(LoginActivity.this);
                            toast("登录已过期，请重新输入密码");
                            showForm();
                            password.requestFocus();
                        }
                    });
                }
            }
        }, "yunye-quick").start();
    }

    /** 记录上次登录展示信息（账号/昵称/头像/色），不在这里存密码。 */
    private void rememberLast(JSONObject user) throws org.json.JSONException {
        Api.rememberLast(this,
                user.optString("account"),
                user.optString("nickname"),
                user.optString("avatar", ""),
                user.optInt("color", 0xFF3B7BFF));
    }

    private void showRegister() {
        if (!agreementChecked()) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 6));
        final EditText acc = field("账号（字母/数字）", InputType.TYPE_CLASS_TEXT);
        final EditText nick = field("昵称", InputType.TYPE_CLASS_TEXT);
        final EditText pwd = field("密码（至少 6 位）", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        attachEye(pwd);
        box.addView(acc, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        box.addView(nick, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        box.addView(pwd, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));

        // 注册弹窗协议勾选，默认不勾
        final CheckBox regAgree = new CheckBox(this);
        regAgree.setText("我已阅读并同意用户协议和隐私政策");
        regAgree.setTextSize(12.5f);
        regAgree.setTextColor(Ui.TEXT_SUB);
        regAgree.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        LinearLayout.LayoutParams rgp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rgp.topMargin = Ui.dp(this, 12);
        box.addView(regAgree, rgp);

        // 注册按钮改为主题蓝实心；取消保留纯文本。系统弹窗按钮文案可着色。
        final android.app.AlertDialog dlg = Ui.dialog(this)
                .setTitle("注册云烨账号")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("注册", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        final String a = acc.getText().toString().trim();
                        final String n = nick.getText().toString().trim();
                        final String p = pwd.getText().toString().trim();
                        if (!regAgree.isChecked()) { toast("请先阅读并勾选用户协议和隐私政策"); return; }
                        if (a.length() < 2 || p.length() < 6) { toast("账号至少 2 位、密码至少 6 位"); return; }
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    JSONObject o = Api.register(a, p, n.length() > 0 ? n : a);
                                    JSONObject user = o.getJSONObject("user");
                                    Api.saveSession(LoginActivity.this, o.getString("token"), user);
                                    com.qqstyle.im.data.Prefs.cred(LoginActivity.this, a, p);
                                    rememberLast(user);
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
                .create();
        dlg.show();
        // 「注册」按钮染成主题蓝实心观感：文字用主色加粗；取消保持默认纯文本灰字
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.BLUE);
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    }

    private void showError(String msg) {
        if (err == null) return;
        err.setText(msg);
        err.setVisibility(View.VISIBLE);
        toast(msg);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}

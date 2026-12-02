package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;

/** 用户协议 / 隐私政策：纯本地全文页，不依赖网络，离线也能点开看。 */
public class LegalActivity extends Activity {

    public static final String EXTRA_DOC = "doc";
    public static final String DOC_TERMS = "terms";
    public static final String DOC_PRIVACY = "privacy";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        String doc = getIntent() == null ? DOC_PRIVACY : getIntent().getStringExtra(EXTRA_DOC);
        boolean isTerms = DOC_TERMS.equals(doc);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, isTerms ? "用户协议" : "隐私政策", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(Ui.CARD_BG);
        body.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 24));
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        wrap.addView(sv, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(wrap);
        setContentView(root);

        body.addView(Ui.text(this, "更新日期：2026-12-01　生效日期：2026-12-01", 12, Ui.TEXT_HINT));
        if (isTerms) terms(body); else privacy(body);
        body.addView(Ui.text(this, "如有疑问，可在「关于云烨与帮助」里导出日志或通过官网反馈。", 12, Ui.TEXT_HINT));

        // 目录：长文没有锚点很难定位，右上角挂一个可点的悬浮入口
        if (!heads.isEmpty()) {
            TextView toc = Ui.text(this, "☰ 目录", 12, Ui.BLUE);
            toc.setGravity(Gravity.CENTER);
            toc.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
            toc.setBackground(Ui.roundStroke(0xF0FFFFFF, Ui.dp(this, 16), Ui.blend(Ui.BLUE, 0xFFFFFFFF, 0.4f), Ui.dp(this, 1)));
            toc.setElevation(Ui.dp(this, 4));
            android.widget.FrameLayout.LayoutParams tp = new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.RIGHT);
            tp.topMargin = Ui.dp(this, 12);
            tp.rightMargin = Ui.dp(this, 12);
            final ScrollView scroll = sv;
            final java.util.List<String> keys = new java.util.ArrayList<String>(heads.keySet());
            toc.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    new android.app.AlertDialog.Builder(LegalActivity.this)
                            .setTitle("目录")
                            .setItems(keys.toArray(new String[0]),
                                    new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int which) {
                                            d.dismiss();
                                            final TextView target = heads.get(keys.get(which));
                                            if (target == null) return;
                                            // 目录项在 body 内多层嵌套，累加各级 getTop 才是相对 ScrollView 的真实偏移；
                                            // 用 post 等弹窗收起、布局稳定后再滚，避免落点偏上一截
                                            scroll.post(new Runnable() {
                                                @Override public void run() {
                                                    int y = 0;
                                                    View v = target;
                                                    while (v != null && v != scroll) {
                                                        y += v.getTop();
                                                        android.view.ViewParent p = v.getParent();
                                                        v = (p instanceof View) ? (View) p : null;
                                                    }
                                                    scroll.smoothScrollTo(0, Math.max(0, y - Ui.dp(LegalActivity.this, 12)));
                                                }
                                            });
                                        }
                                    })
                            .setNegativeButton("关闭", null)
                            .show();
                }
            });
            wrap.addView(toc, tp);
        }
    }

    private final java.util.LinkedHashMap<String, TextView> heads = new java.util.LinkedHashMap<String, TextView>();

    private void head(LinearLayout body, String t) {
        TextView v = Ui.boldText(this, t, 15, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 18);
        body.addView(v, lp);
        heads.put(t, v);
    }

    private void para(LinearLayout body, String t) {
        TextView v = Ui.text(this, t, 13.5f, Ui.TEXT_SUB);
        v.setLineSpacing(Ui.dp(this, 3), 1.05f);
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 8);
        body.addView(v, lp);
    }

    /* ---------------- 隐私政策 ---------------- */
    private void privacy(LinearLayout body) {
        para(body, "本政策说明云烨（com.qqstyle.im）在你使用期间如何处理你的信息。云烨为自托管即时通讯客户端，"
                + "消息与文件存放在运营者自己的服务器上，不经过任何第三方云服务。");

        head(body, "一、我们处理哪些信息");
        para(body, "1. 账号信息：云烨号、昵称、头像色值，用于登录识别与界面展示。\n"
                + "2. 登录凭据：密码以加盐哈希存入服务器，服务器不保存明文；本机如需自动重登，用 AndroidKeyStore 加密保存账号密码。\n"
                + "3. 通讯内容：文本、图片、文件、语音、动态、评论，仅用于在你与对方之间投递与展示。\n"
                + "4. 关系与设备：好友、群成员、登录设备标识与时间，用于会话列表、群聊与设备管理。\n"
                + "5. 站内积分记录：红包与转账的站内记账流水（仅站内记录，不涉及真实资金）。\n"
                + "6. 崩溃日志：默认只写在本机文件里，不会自动上传，只有你主动导出反馈时才离开设备。");

        head(body, "二、信息存在哪里");
        para(body, "全部存放在运营者自有服务器（HTTPS 加密传输）。本机另存一份聊天记录数据库用于离线浏览。"
                + "我们不会把你的信息上传到广告平台、统计平台或任何第三方 SDK。");

        head(body, "三、保存期限与删除");
        para(body, "账号与通讯内容在账号存续期间保存。你可以随时：\n"
                + "· 在设置里清空本机聊天记录；\n"
                + "· 删除动态、撤回消息；\n"
                + "· 在「登录设备管理」里下线其他设备；\n"
                + "· 通过官网联系方式申请注销账号，注销后服务器上的账号、消息与文件将被清除（备份轮换期内可能短暂留存）。");

        head(body, "四、权限使用");
        para(body, "仅在你主动使用对应功能时申请权限：相册/存储（发送图片、文件）、麦克风（语音消息）、相机（拍照、扫一扫）、通知（新消息提醒）。"
                + "拒绝授权只会让对应功能不可用，不影响其它功能。");

        head(body, "五、未成年人");
        para(body, "本应用不面向 14 周岁以下未成年人。若你是未成年人，请在监护人陪同下阅读本政策并使用。");

        head(body, "六、你的权利");
        para(body, "你可以查阅、更正你的昵称与头像；可以导出或清除本机数据；可以要求删除服务器上的账号数据。"
                + "本应用不进行用户画像，不用于广告投放。");

        head(body, "七、政策变更");
        para(body, "政策有实质变更时会在应用内提示，并在本页更新日期。继续使用即表示接受更新后的政策。");
    }

    /* ---------------- 用户协议 ---------------- */
    private void terms(LinearLayout body) {
        para(body, "欢迎使用云烨。本协议是你与云烨运营者之间关于使用本客户端的约定，请在使用前阅读。");

        head(body, "一、服务内容");
        para(body, "云烨提供自托管即时通讯服务，包括单聊、群聊、文件与语音消息、动态与相册、多设备登录管理、应用内更新。"
                + "服务由运营者自行部署与维护，可能因维护、升级、故障短暂中断。");

        head(body, "二、账号与安全");
        para(body, "你需要自行保管账号与密码，不得转让、出借账号。发现账号被盗用，应立即修改密码并在「登录设备管理」中下线可疑设备。"
                + "因你主动泄露凭据造成的损失由你自行承担。");

        head(body, "三、使用规范");
        para(body, "你不得利用本服务发送违法违规内容，包括但不限于：侵犯他人权利的内容、诈骗与赌博信息、恶意软件、骚扰与威胁、侵害未成年人权益的内容。"
                + "运营者有权对明显违规的账号采取限制或停用措施。");

        head(body, "四、红包与零钱的定位");
        para(body, "应用内的零钱、红包、转账均为站内娱乐积分：不可充值、不可提现、不可兑换现金或任何实物，也不构成支付、理财或资金存管服务。"
                + "积分仅在应用内用于互动玩法，账号注销时一并失效，不产生任何现金权益。");

        head(body, "五、内容归属");
        para(body, "你发送的消息与上传的文件归你所有。为完成投递与展示，你授权运营者在你使用期间对其进行必要的存储与传输。"
                + "你应确保上传内容不侵犯他人著作权、肖像权等权利。");

        head(body, "六、免责与责任限制");
        para(body, "因网络运营商、设备故障、不可抗力导致的服务中断，运营者不承担责任，但会尽力恢复。"
                + "本应用为自托管工具，请自行做好重要数据的额外备份。");

        head(body, "七、协议变更与终止");
        para(body, "协议变更会在应用内提示。你可以随时停止使用并申请注销账号；注销后本协议终止。");
    }

    /** 便于其它页面直接打开。 */
    public static void open(Activity from, String doc) {
        Intent i = new Intent(from, LegalActivity.class);
        i.putExtra(EXTRA_DOC, doc);
        from.startActivity(i);
    }
}

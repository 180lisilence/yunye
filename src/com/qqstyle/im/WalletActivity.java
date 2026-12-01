package com.qqstyle.im;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Db;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Widgets;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 钱包：站内零钱余额 + 本机收支流水（转账/红包）。 */
public class WalletActivity extends Activity {

    private TextView balanceView, statusView, sumView;
    private LinearLayout billList;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "钱包", true, null));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Ui.HEADER);
        card.setPadding(Ui.dp(this, 22), Ui.dp(this, 26), Ui.dp(this, 22), Ui.dp(this, 24));
        card.addView(Ui.text(this, "零钱积分", 12, 0xCCFFFFFF));
        balanceView = Ui.boldText(this, "—", 34, Color.WHITE);
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(this, 8);
        card.addView(balanceView, bp);
        statusView = Ui.text(this, "正在读取…", 12, 0xCCFFFFFF);
        LinearLayout.LayoutParams stp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.topMargin = Ui.dp(this, 8);
        card.addView(statusView, stp);
        TextView scopeTip = Ui.text(this, "站内娱乐积分，不可充值 · 不可提现 · 不可兑换人民币", 11, 0xD9FFFFFF);

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams slp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 12);
        card.addView(side, slp);
        sumView = Ui.text(this, "本机记录：—", 12, 0xE6FFFFFF);
        side.addView(sumView, Ui.lpw(1));
        TextView refresh = Ui.text(this, "刷新", 12, 0xFFFFFFFF);
        refresh.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        refresh.setBackground(Ui.roundStroke(0x33FFFFFF, Ui.dp(this, 12), 0x66FFFFFF, Ui.dp(this, 1)));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { load(); }
        });
        side.addView(refresh);
        LinearLayout.LayoutParams tlp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 14);
        scopeTip.setGravity(android.view.Gravity.CENTER);
        scopeTip.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        scopeTip.setBackground(Ui.roundStroke(0x1A000000, Ui.dp(this, 8), 0x22FFFFFF, Ui.dp(this, 1)));
        card.addView(scopeTip, tlp);
        root.addView(card);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(Widgets.section(this, "收支明细（本机记录）"));
        billList = new LinearLayout(this);
        billList.setOrientation(LinearLayout.VERTICAL);
        billList.setBackgroundColor(Ui.CARD_BG);
        body.addView(billList);

        body.addView(Ui.space(this, 12));
        body.addView(Widgets.section(this, "说明"));
        TextView note = Ui.text(this,
                "零钱是站内娱乐积分，只在聊天里发红包、转账时使用，不能充值、不能提现、不能兑换成人民币或任何实物。\n"
                        + "积分只存在你自己的服务器上，不接入任何外部支付通道。\n"
                        + "明细按本机已同步的聊天记录统计，换设备或清空记录后不保留。", 13, Ui.TEXT_SUB);
        note.setLineSpacing(Ui.dp(this, 4), 1f);
        note.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16));
        body.addView(note);
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        load();
        renderBill();
    }

    private void load() {
        statusView.setText("正在读取…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONObject w = Api.wallet(WalletActivity.this);
                    final String txt = w.optString("balanceText", "0.00");
                    ui.post(new Runnable() {
                        @Override public void run() {
                            balanceView.setText(txt);
                            statusView.setText("已更新");
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { statusView.setText(msg); }
                    });
                }
            }
        }, "yunye-wallet").start();
    }

    /** 扫本机聊天记录，聚出转账/红包流水。 */
    private void renderBill() {
        billList.removeAllViews();
        List<Object[]> items = new ArrayList<Object[]>();      // {at, convName, label, isIncome, amount}
        double spend = 0, income = 0;
        Db db = Db.get(this);
        Store store = Store.get(this);
        List<Store.Conv> convs = store.convs();
        for (Store.Conv c : convs) {
            List<Store.Msg> msgs;
            try { msgs = db.loadMsgs(c.id, 500); } catch (Exception e) { continue; }
            for (Store.Msg m : msgs) {
                if (m.kind == null) continue;
                boolean rp = m.kind.equals("redpacket");
                boolean tf = m.kind.equals("transfer");
                if (!rp && !tf) continue;
                double amt = amountOf(m.body);
                if (amt <= 0) continue;
                if (m.mine) {
                    spend += amt;
                    items.add(new Object[]{Long.valueOf(m.at), c.name, rp ? "发红包" : "转出", Boolean.TRUE, Double.valueOf(amt)});
                } else if (tf && m.body != null && m.body.contains("已收款")) {
                    income += amt;
                    items.add(new Object[]{Long.valueOf(m.at), c.name, "收到转账", Boolean.FALSE, Double.valueOf(amt)});
                }
            }
        }
        java.util.Collections.sort(items, new java.util.Comparator<Object[]>() {
            @Override public int compare(Object[] a, Object[] b) {
                return Long.compare(((Long) a[0]).longValue(), ((Long) b[0]).longValue()) * -1;
            }
        });
        sumView.setText(String.format(Locale.CHINA, "支出 %.2f 积分  ·  收入 %.2f 积分", spend, income));
        if (items.isEmpty()) {
            TextView empty = Ui.text(this, "本机还没有转账或红包记录", 13, Ui.TEXT_SUB);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 26));
            billList.addView(empty);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        int n = 0;
        for (Object[] it : items) {
            if (n++ >= 30) break;
            billList.addView(billRow(f.format(new Date(((Long) it[0]).longValue())),
                    (String) it[1], (String) it[2], ((Boolean) it[3]).booleanValue(), ((Double) it[4]).doubleValue()));
            billList.addView(Ui.divider(this));
        }
        if (items.size() > 30) {
            TextView more = Ui.text(this, "仅显示最近 30 条，共 " + items.size() + " 条", 12, Ui.TEXT_HINT);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            billList.addView(more);
        }
    }

    private LinearLayout billRow(String time, String who, String label, boolean spend, double amt) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.text(this, label + "  " + who, 14.5f, Ui.TEXT_MAIN));
        left.addView(Ui.text(this, time, 11.5f, Ui.TEXT_HINT));
        r.addView(left, Ui.lpw(1));

        TextView a = Ui.boldText(this, (spend ? "-" : "+") + String.format(Locale.CHINA, "%.2f", amt), 16,
                spend ? 0xFFE05B00 : 0xFF18A058);
        r.addView(a);
        return r;
    }

    /** 从 "转账 ¥12.00 · …" / "红包 ¥8.00 · 3个 · 待抢 …" 里取金额。 */
    private double amountOf(String body) {
        if (body == null) return 0;
        int i = body.indexOf('¥');
        if (i < 0) return 0;
        int end = i + 1;
        while (end < body.length()) {
            char ch = body.charAt(end);
            if ((ch >= '0' && ch <= '9') || ch == '.') end++;
            else break;
        }
        try { return Double.parseDouble(body.substring(i + 1, end)); } catch (Exception e) { return 0; }
    }
}
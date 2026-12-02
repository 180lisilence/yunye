package com.qqstyle.im.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 列表行 / 分组头 / 设置行等公共布局拼装。 */
public final class Widgets {

    private Widgets() {}

    public static LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(ripple(c, Ui.CARD_BG));
        r.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 16), 0);
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, Ui.SETTING_ROW_H)));
        return r;
    }

    /** 带水波纹的底色：让每个可点行都有按下反馈。 */
    public static android.graphics.drawable.Drawable ripple(Context c, int baseColor) {
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            return new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x1F000000),
                    new android.graphics.drawable.ColorDrawable(baseColor), null);
        }
        return new android.graphics.drawable.ColorDrawable(baseColor);
    }

    /** 圆角方形彩色图标底，内含白色线性图标。 */
    public static LinearLayout iconBox(Context c, int icoType, int bgColor, int sizeDp) {
        LinearLayout box = new LinearLayout(c);
        box.setGravity(Gravity.CENTER);
        int s = Ui.dp(c, sizeDp);
        box.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        box.setBackground(Ui.round(bgColor == 0 ? Ui.BLUE : bgColor, Ui.dp(c, sizeDp / 5f)));
        box.addView(new Ui.Ico(c, icoType, Ui.dp(c, sizeDp - 14)).tint(Color.WHITE));
        return box;
    }

    /** 浅色底的图标块：低饱和底色 + 同色系线框图标（用于功能入口，避免高饱和块扎眼）。 */
    public static LinearLayout iconBoxSoft(Context c, int icoType, int color, int sizeDp) {
        LinearLayout box = new LinearLayout(c);
        box.setGravity(Gravity.CENTER);
        int s = Ui.dp(c, sizeDp);
        box.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        box.setBackground(Ui.round(Ui.blend(color, 0xFFFFFFFF, 0.82f), Ui.dp(c, sizeDp / 5f)));
        box.addView(new Ui.Ico(c, icoType, Ui.dp(c, sizeDp - 14)).tint(color));
        return box;
    }

    /** 灰色分组标题（联系人字母分组 / 设置分段）。 */
    public static TextView section(Context c, String text) {
        TextView t = Ui.boldText(c, text, 13, Ui.TEXT_SUB);
        t.setLetterSpacing(0.06f);
        t.setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 6));
        return t;
    }

    public static LinearLayout.LayoutParams wrap(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    /** 搜索结果分组标题。 */
    public static TextView searchSection(Context c, String text) {
        TextView t = section(c, text);
        t.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 6));
        return t;
    }

    /** 搜索结果行：主标题（或消息内容）+ 副标题 + 点击进会话。 */
    public static LinearLayout searchRow(Context c, String title, String sub, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(ripple(c, Ui.CARD_BG));
        r.setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10));
        TextView t = Ui.text(c, title == null ? "" : title, 14.5f, Ui.TEXT_MAIN);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(t);
        TextView s = Ui.text(c, sub == null ? "" : sub, 12, Ui.TEXT_SUB);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(c, 2);
        r.addView(s, p);
        if (l != null) r.setOnClickListener(l);
        r.addView(Ui.divider(c));
        return r;
    }

    /** 通用设置行：彩色图标 + 标题 + 右侧值 + 箭头。 */
    public static LinearLayout settingRow(Context c, int icoType, int color, String title,
                                          String value, View.OnClickListener onClick) {
        LinearLayout r = row(c);
        r.addView(iconBox(c, icoType, color, 30));
        TextView t = Ui.text(c, title, 15, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams tp = Ui.lpw(1);
        tp.leftMargin = Ui.dp(c, 12);
        r.addView(t, tp);
        if (value != null) r.addView(Ui.text(c, value, 13, Ui.TEXT_SUB));
        TextView arrow = Ui.text(c, "›", 16, Ui.TEXT_HINT);
        arrow.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 2), 0);
        r.addView(arrow);
        if (onClick != null) r.setOnClickListener(onClick);
        return r;
    }

    private static TextView timeText(Context c, String time) {
        TextView t = Ui.text(c, time, 11.5f, 0xFF86868C);
        t.setSingleLine(true);
        t.setGravity(Gravity.RIGHT);
        t.setMinWidth(Ui.dp(c, 68));
        return t;
    }

    /** 消息列表项：头像 + 名称/预览 + 时间/未读。 */
    public static LinearLayout convRow(Context c, String name, String preview, String time,
                                       int unread, int color, boolean group, View.OnClickListener onClick) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(ripple(c, Ui.CARD_BG));
        r.setPadding(Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8));
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, Ui.CONV_ROW_H)));
        String avatarName = name == null ? "" : name;
        if (avatarName.startsWith("📌 ")) avatarName = avatarName.substring(3);
        if (avatarName.startsWith("🔕 ")) avatarName = avatarName.substring(3);
        // 群头像不再统一写「群」：用群名首字 + 名字派生色，列表里一眼能区分
        int avatarColor = group ? Ui.colorOf(avatarName) : color;
        r.addView(new Ui.Avatar(c, group ? avatarName : avatarName, avatarColor, Ui.dp(c, 44), group));

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = Ui.lpw(1);
        mp.leftMargin = Ui.dp(c, 12);
        TextView n = Ui.text(c, name, 15.5f, Ui.TEXT_MAIN);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView p = Ui.text(c, preview, 12.5f, Ui.TEXT_SUB);
        p.setSingleLine(true);
        p.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(n);
        LinearLayout.LayoutParams pp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = Ui.dp(c, 3);
        mid.addView(p, pp);
        r.addView(mid, mp);

        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.RIGHT);
        right.setMinimumWidth(Ui.dp(c, 68));
        right.addView(timeText(c, time));
        if (unread > 0) {
            TextView b = Ui.text(c, unread > 99 ? "99+" : String.valueOf(unread), 11, Color.WHITE);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Ui.round(Ui.UNREAD, Ui.dp(c, 9)));
            b.setMinWidth(Ui.dp(c, 18));
            b.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
            LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(c, 18));
            bp.topMargin = Ui.dp(c, 6);
            bp.gravity = Gravity.RIGHT;
            right.addView(b, bp);
        }
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.leftMargin = Ui.dp(c, 8);
        r.addView(right, rp);
        if (onClick != null) r.setOnClickListener(onClick);
        return r;
    }
}


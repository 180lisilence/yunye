package com.qqstyle.im.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 云烨 UI 基础组件（全部代码绘制，无外部图片资源）。配色由 ThemeManager 在 onCreate 时注入。 */
public final class Ui {

    public static int BLUE = 0xFF12B7F5;
    public static int BLUE_DARK = 0xFF0EA0E0;
    public static int PAGE_BG = 0xFFF2F2F2;
    public static int CARD_BG = 0xFFFFFFFF;
    public static int TEXT_MAIN = 0xFF1A1A1A;
    public static int TEXT_SUB = 0xFF6B6B70;
    public static int TEXT_HINT = 0xFF9C9CA1;
    public static int DIVIDER = 0xFFEDEDED;
    public static int BUBBLE = 0xFFE6E6E6;

    public static int CHAT_BG = 0xFFEDEDED;
    public static int MY_BUBBLE = 0xFF12B7F5;
    public static int MY_BUBBLE_TEXT = 0xFFFFFFFF;
    public static int OTHER_BUBBLE = 0xFFFFFFFF;
    public static int OTHER_BUBBLE_TEXT = 0xFF1A1A1A;
    public static int TAB_BG = 0xFFFFFFFF;
    public static int TAB_SELECTED = 0xFF12B7F5;
    public static int TAB_NORMAL = 0xFF8C8C8C;
    public static int UNREAD = 0xFFF25D5D;

    public static float FONT_SCALE = 1f;
    public static int TITLE_H = 50;
    public static int CONV_ROW_H = 68;
    public static int SETTING_ROW_H = 56;
    public static int BUBBLE_RADIUS = 8;
    /** 标题栏/状态栏底色：浅色下等于主色，深色下改用暗色。 */
    public static int HEADER = BLUE;
    public static boolean AVATAR_ALL_SQUARE = false;

    /** 把一套主题灌进全局静态值，所有界面控件都读这里。 */
    public static void apply(Theme t) {
        if (t == null) return;
        BLUE = t.primary;
        HEADER = t.primary;
        BLUE_DARK = t.primaryDark;
        PAGE_BG = t.pageBg;
        CARD_BG = t.cardBg;
        TEXT_MAIN = t.textMain;
        TEXT_SUB = t.textSub;
        TEXT_HINT = t.textHint;
        DIVIDER = t.divider;
        CHAT_BG = t.chatBg;
        MY_BUBBLE = t.myBubble;
        MY_BUBBLE_TEXT = t.myBubbleText;
        OTHER_BUBBLE = t.otherBubble;
        OTHER_BUBBLE_TEXT = t.otherBubbleText;
        TAB_BG = t.tabBg;
        TAB_SELECTED = t.tabSelected;
        TAB_NORMAL = t.tabNormal;
        UNREAD = t.unread;
        TITLE_H = t.titleH;
        CONV_ROW_H = t.convRowH;
        SETTING_ROW_H = t.settingRowH;
        BUBBLE_RADIUS = t.bubbleRadius;
        AVATAR_ALL_SQUARE = t.avatarSquare;
        BUBBLE = t.otherBubble;
    }

    private Ui() {}

    /** 深色模式调色板：只改底色与文字，品牌蓝保留。 */
    public static void applyDark() {
        PAGE_BG = 0xFF111112;
        CARD_BG = 0xFF1C1C1E;
        TEXT_MAIN = 0xFFE8E8EA;
        TEXT_SUB = 0xFF9B9BA0;
        TEXT_HINT = 0xFF6E6E73;
        DIVIDER = 0xFF3A3A3D;
        BUBBLE = 0xFF2C2C2E;
        CHAT_BG = 0xFF0E0E0F;
        OTHER_BUBBLE = 0xFF2C2C2E;
        OTHER_BUBBLE_TEXT = 0xFFE8E8EA;
        TAB_BG = 0xFF1C1C1E;
        TAB_NORMAL = 0xFF8E8E93;
        HEADER = 0xFF1A1A1C;
        TEXT_SUB = 0xFFA6A6AC;
        TEXT_HINT = 0xFF8C8C92;
    }
    /** 颜色混合：a 为主，b 占比 0~1。 */
    public static int blend(int a, int b, float ratio) {
        float r = 1f - ratio;
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg2 = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | ((int) (ar * r + br * ratio) << 16)
                | ((int) (ag * r + bg2 * ratio) << 8) | ((int) (ab * r + bb * ratio));
    }

    /** 设置状态栏底色并自动切换图标明暗，深色下用浅色图标。 */
    public static void statusBar(android.app.Activity a, int color) {
        a.getWindow().setStatusBarColor(color);
        android.view.View dv = a.getWindow().getDecorView();
        int f = dv.getSystemUiVisibility();
        int light = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        long lum = ((color >> 16 & 0xFF) * 299L + (color >> 8 & 0xFF) * 587L + (color & 0xFF) * 114L) / 1000;
        if (lum > 180) f |= light; else f &= ~light;
        dv.setSystemUiVisibility(f);
    }
    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    /** 描边圆角：fill + 1px 细边框，用于轻量按钮/输入框。 */
    public static GradientDrawable roundStroke(int fill, int radiusPx, int strokeColor, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    public static GradientDrawable round(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable round(int color, int radiusPx, int strokePx, int strokeColor) {
        GradientDrawable d = round(color, radiusPx);
        d.setStroke(strokePx, strokeColor);
        return d;
    }

    public static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp * FONT_SCALE);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView boldText(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    /** 跟随深浅色主题的弹窗构造器：系统弹窗默认是否白底，深色下换暗色主题。 */
    public static android.app.AlertDialog.Builder dialog(Context c) {
        int theme = com.qqstyle.im.data.Prefs.dark(c)
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
        return new android.app.AlertDialog.Builder(c, theme);
    }

    /** 空态：大圆图标 + 标题 + 说明，统一所有「还没有内容」的页面。 */
    public static LinearLayout empty(Context c, int icoType, String title, String sub) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(c, 32), dp(c, 48), dp(c, 32), dp(c, 32));

        LinearLayout circle = new LinearLayout(c);
        circle.setGravity(Gravity.CENTER);
        int sz = dp(c, 84);
        circle.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        circle.setBackground(round(blend(BLUE, CARD_BG, 0.82f), sz / 2));
        circle.addView(new Ico(c, icoType, dp(c, 40)).tint(blend(BLUE, 0xFFFFFFFF, 0.25f)));
        box.addView(circle);

        TextView t = boldText(c, title, 15, TEXT_MAIN);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(c, 14);
        box.addView(t, tp);

        if (sub != null && sub.length() > 0) {
            TextView d = text(c, sub, 12.5f, TEXT_HINT);
            d.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dp2.topMargin = dp(c, 6);
            box.addView(d, dp2);
        }
        return box;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpw(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
    }

    public static LinearLayout.LayoutParams lpwh(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static View space(Context c, int hdp) {
        View v = new View(c);
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, hdp)));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(DIVIDER);
        // 0.5dp 在 2.75 密度下只剩 1px，深色背景上几乎看不见：统一提到 1dp
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1f))));
        return v;
    }

    /** 微信/QQ 风格的圆形头像：色块 + 首字。 */
    public static class Avatar extends View {
        private final String name;
        private final int color;
        private final boolean square;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Avatar(Context c, String name, int color, int sizePx) {
            this(c, name, color, sizePx, false);
        }

        public Avatar(Context c, String name, int color, int sizePx, boolean square) {
            super(c);
            this.name = name == null ? "" : name;
            this.color = color;
            this.square = square || AVATAR_ALL_SQUARE;
            setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            p.setColor(blend(color, 0xFFFFFFFF, 0.55f));
            if (square) {
                canvas.drawRoundRect(new RectF(0, 0, w, h), dp(getContext(), 6), dp(getContext(), 6), p);
            } else {
                canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, p);
            }
            String s = name.length() == 0 ? "?" : name.substring(0, 1);
            p.setColor(blend(color, 0xFF000000, 0.32f));
            p.setTextAlign(Paint.Align.CENTER);
            p.setFakeBoldText(true);
            p.setTextSize(Math.min(w, h) * 0.30f);
            float cy = h / 2f - (p.descent() + p.ascent()) / 2f;
            canvas.drawText(s, w / 2f, cy, p);
        }
    }

    /** 代码绘制的图标集。 */
    public static class Ico extends View {
        public static final int BUBBLE = 0, CONTACT = 1, DYNAMIC = 2, SEARCH = 3, PLUS = 4,
                MORE = 5, BACK = 6, EMOJI = 7, VOICE = 8, ADD_FRIEND = 9, GROUP = 10, DEVICE = 11,
                SETTINGS = 12, BELL = 13, LOCK = 14, INFO = 15, QR = 16, MOMENT = 17, STAR = 18,
                FOLDER = 19, CAMERA = 20, PLACE = 21, REFRESH = 22, INFO_CIRCLE = 23;

        private final int type;
        private int tint = 0xFF333333;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Ico(Context c, int type, int sizePx) {
            super(c);
            this.type = type;
            setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        }

        public Ico tint(int color) { this.tint = color; invalidate(); return this; }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            float u = Math.min(w, h) / 24f;
            p.setColor(tint);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f * u);
            Path path = new Path();
            float cx = w / 2f, cy = h / 2f;
            switch (type) {
                case BUBBLE: {
                    RectF r = new RectF(cx - 8 * u, cy - 7 * u, cx + 8 * u, cy + 5 * u);
                    canvas.drawRoundRect(r, 4 * u, 4 * u, p);
                    path.moveTo(cx - 4 * u, cy + 5 * u);
                    path.lineTo(cx - 5 * u, cy + 9 * u);
                    path.lineTo(cx + 1 * u, cy + 5 * u);
                    p.setStyle(Paint.Style.FILL_AND_STROKE);
                    canvas.drawPath(path, p);
                    break;
                }
                case CONTACT: {
                    canvas.drawCircle(cx, cy - 5 * u, 4 * u, p);
                    RectF arc = new RectF(cx - 6.5f * u, cy + 1 * u, cx + 6.5f * u, cy + 13 * u);
                    canvas.drawArc(arc, 200, 140, false, p);
                    break;
                }
                case DYNAMIC: {
                    canvas.drawCircle(cx, cy, 8 * u, p);
                    path.moveTo(cx, cy - 5 * u);
                    path.lineTo(cx + 1.5f * u, cy + 1 * u);
                    path.lineTo(cx - 3 * u, cy + 1.5f * u);
                    path.lineTo(cx - 1.5f * u, cy + 5 * u);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawPath(path, p);
                    break;
                }
                case SEARCH: {
                    canvas.drawCircle(cx - 1 * u, cy - 1 * u, 6 * u, p);
                    canvas.drawLine(cx + 3.5f * u, cy + 3.5f * u, cx + 8 * u, cy + 8 * u, p);
                    break;
                }
                case PLUS:
                    canvas.drawLine(cx - 7 * u, cy, cx + 7 * u, cy, p);
                    canvas.drawLine(cx, cy - 7 * u, cx, cy + 7 * u, p);
                    break;
                case MORE:
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx - 6 * u, cy, 1.8f * u, p);
                    canvas.drawCircle(cx, cy, 1.8f * u, p);
                    canvas.drawCircle(cx + 6 * u, cy, 1.8f * u, p);
                    break;
                case BACK:
                    path.moveTo(cx + 4 * u, cy - 8 * u);
                    path.lineTo(cx - 4 * u, cy);
                    path.lineTo(cx + 4 * u, cy + 8 * u);
                    canvas.drawPath(path, p);
                    break;
                case EMOJI: {
                    canvas.drawCircle(cx, cy, 8 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx - 3 * u, cy - 2 * u, 1.2f * u, p);
                    canvas.drawCircle(cx + 3 * u, cy - 2 * u, 1.2f * u, p);
                    p.setStyle(Paint.Style.STROKE);
                    RectF m = new RectF(cx - 4 * u, cy - 1 * u, cx + 4 * u, cy + 5 * u);
                    canvas.drawArc(m, 20, 140, false, p);
                    break;
                }
                case VOICE: {
                    RectF m = new RectF(cx - 3 * u, cy - 9 * u, cx + 3 * u, cy + 3 * u);
                    canvas.drawRoundRect(m, 3 * u, 3 * u, p);
                    RectF arc = new RectF(cx - 7 * u, cy - 4 * u, cx + 7 * u, cy + 7 * u);
                    canvas.drawArc(arc, 0, 180, false, p);
                    canvas.drawLine(cx, cy + 7 * u, cx, cy + 10 * u, p);
                    break;
                }
                case ADD_FRIEND: {
                    canvas.drawCircle(cx - 2 * u, cy - 4 * u, 4 * u, p);
                    RectF arc = new RectF(cx - 8 * u, cy + 1 * u, cx + 4 * u, cy + 12 * u);
                    canvas.drawArc(arc, 195, 150, false, p);
                    canvas.drawLine(cx + 7 * u, cy - 7 * u, cx + 7 * u, cy + 1 * u, p);
                    canvas.drawLine(cx + 3 * u, cy - 3 * u, cx + 11 * u, cy - 3 * u, p);
                    break;
                }
                case GROUP: {
                    canvas.drawCircle(cx - 4 * u, cy - 3 * u, 3.2f * u, p);
                    canvas.drawCircle(cx + 4 * u, cy - 3 * u, 3.2f * u, p);
                    RectF a1 = new RectF(cx - 9 * u, cy + 1 * u, cx + 1 * u, cy + 10 * u);
                    canvas.drawArc(a1, 195, 150, false, p);
                    RectF a2 = new RectF(cx - 1 * u, cy + 1 * u, cx + 9 * u, cy + 10 * u);
                    canvas.drawArc(a2, 195, 150, false, p);
                    break;
                }
                case DEVICE: {
                    RectF r = new RectF(cx - 5 * u, cy - 9 * u, cx + 5 * u, cy + 9 * u);
                    canvas.drawRoundRect(r, 2 * u, 2 * u, p);
                    canvas.drawLine(cx - 2 * u, cy + 6 * u, cx + 2 * u, cy + 6 * u, p);
                    break;
                }
                case SETTINGS: {
                    canvas.drawCircle(cx, cy, 7 * u, p);
                    p.setStyle(Paint.Style.STROKE);
                    canvas.drawCircle(cx, cy, 3 * u, p);
                    for (int i = 0; i < 6; i++) {
                        double a = Math.PI / 3 * i;
                        float x1 = (float) (cx + 7 * u * Math.cos(a)), y1 = (float) (cy + 7 * u * Math.sin(a));
                        float x2 = (float) (cx + 9 * u * Math.cos(a)), y2 = (float) (cy + 9 * u * Math.sin(a));
                        canvas.drawLine(x1, y1, x2, y2, p);
                    }
                    break;
                }
                case BELL: {
                    path.moveTo(cx - 6 * u, cy + 5 * u);
                    path.lineTo(cx - 4 * u, cy + 3 * u);
                    path.lineTo(cx - 4 * u, cy - 2 * u);
                    path.quadTo(cx, cy - 10 * u, cx + 4 * u, cy - 2 * u);
                    path.lineTo(cx + 4 * u, cy + 3 * u);
                    path.lineTo(cx + 6 * u, cy + 5 * u);
                    path.lineTo(cx - 6 * u, cy + 5 * u);
                    canvas.drawPath(path, p);
                    canvas.drawLine(cx - 1.5f * u, cy + 8 * u, cx + 1.5f * u, cy + 8 * u, p);
                    break;
                }
                case LOCK: {
                    RectF r = new RectF(cx - 6 * u, cy - 1 * u, cx + 6 * u, cy + 9 * u);
                    canvas.drawRoundRect(r, 2 * u, 2 * u, p);
                    RectF a = new RectF(cx - 4 * u, cy - 9 * u, cx + 4 * u, cy + 1 * u);
                    canvas.drawArc(a, 180, 180, false, p);
                    break;
                }
                case INFO: {
                    canvas.drawCircle(cx, cy, 8 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy - 5 * u, 1.3f * u, p);
                    canvas.drawRect(cx - 1 * u, cy - 2 * u, cx + 1 * u, cy + 5 * u, p);
                    break;
                }
                case QR: {
                    RectF t1 = new RectF(cx - 8 * u, cy - 8 * u, cx - 2 * u, cy - 2 * u);
                    RectF t2 = new RectF(cx + 2 * u, cy - 8 * u, cx + 8 * u, cy - 2 * u);
                    RectF t3 = new RectF(cx - 8 * u, cy + 2 * u, cx - 2 * u, cy + 8 * u);
                    canvas.drawRect(t1, p); canvas.drawRect(t2, p); canvas.drawRect(t3, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx + 5 * u, cy + 5 * u, 1.5f * u, p);
                    break;
                }
                case MOMENT: {
                    canvas.drawCircle(cx, cy, 8 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    float[] pts = {cx, cy - 6 * u, cx + 5 * u, cy + 4 * u, cx - 5 * u, cy + 4 * u};
                    Path tri = new Path();
                    tri.moveTo(pts[0], pts[1]); tri.lineTo(pts[2], pts[3]); tri.lineTo(pts[4], pts[5]);
                    tri.close();
                    canvas.drawPath(tri, p);
                    break;
                }
                case STAR: {
                    Path star = new Path();
                    for (int i = 0; i < 5; i++) {
                        double a = Math.toRadians(-90 + i * 144);
                        double b = Math.toRadians(-90 + i * 144 + 72);
                        float x1 = (float) (cx + 8 * u * Math.cos(a)), y1 = (float) (cy + 8 * u * Math.sin(a));
                        float x2 = (float) (cx + 3.4 * u * Math.cos(b)), y2 = (float) (cy + 3.4 * u * Math.sin(b));
                        if (i == 0) star.moveTo(x1, y1); else star.lineTo(x1, y1);
                        star.lineTo(x2, y2);
                    }
                    star.close();
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawPath(star, p);
                    break;
                }
                case FOLDER: {
                    path.moveTo(cx - 8 * u, cy - 5 * u);
                    path.lineTo(cx - 2 * u, cy - 5 * u);
                    path.lineTo(cx, cy - 3 * u);
                    path.lineTo(cx + 8 * u, cy - 3 * u);
                    path.lineTo(cx + 8 * u, cy + 6 * u);
                    path.lineTo(cx - 8 * u, cy + 6 * u);
                    path.close();
                    p.setStyle(Paint.Style.FILL_AND_STROKE);
                    canvas.drawPath(path, p);
                    break;
                }
                case CAMERA: {
                    RectF r = new RectF(cx - 8 * u, cy - 4 * u, cx + 8 * u, cy + 6 * u);
                    canvas.drawRoundRect(r, 2 * u, 2 * u, p);
                    canvas.drawCircle(cx, cy + 1 * u, 3 * u, p);
                    canvas.drawRect(cx - 3 * u, cy - 7 * u, cx + 3 * u, cy - 4 * u, p);
                    break;
                }
                case PLACE: {
                    path.moveTo(cx, cy + 8 * u);
                    path.quadTo(cx - 7 * u, cy - 1 * u, cx, cy - 9 * u);
                    path.quadTo(cx + 7 * u, cy - 1 * u, cx, cy + 8 * u);
                    canvas.drawPath(path, p);
                    canvas.drawCircle(cx, cy - 3 * u, 2 * u, p);
                    break;
                }
                case REFRESH: {
                    RectF arc = new RectF(cx - 8 * u, cy - 8 * u, cx + 8 * u, cy + 8 * u);
                    canvas.drawArc(arc, -40, 260, false, p);
                    p.setStyle(Paint.Style.FILL);
                    path.moveTo(cx + 8 * u, cy - 8 * u);
                    path.lineTo(cx + 11 * u, cy - 6 * u);
                    path.lineTo(cx + 7 * u, cy - 3 * u);
                    path.close();
                    canvas.drawPath(path, p);
                    p.setStyle(Paint.Style.STROKE);
                    break;
                }
                case INFO_CIRCLE: {
                    canvas.drawCircle(cx, cy, 9 * u, p);
                    float ty = cy - 3 * u;
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, ty, 1.4f * u, p);
                    canvas.drawRect(cx - 1.1f * u, cy - 0.5f * u, cx + 1.1f * u, cy + 6 * u, p);
                    p.setStyle(Paint.Style.STROKE);
                    break;
                }
                default:
                    canvas.drawCircle(cx, cy, 6 * u, p);
            }
        }
    }

    /** 顶部蓝色标题栏：左返回/标题，右操作区。 */
    public static LinearLayout titleBar(Context c, String title, boolean back, View right) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(HEADER);
        bar.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, TITLE_H)));
        if (back) {
            Ico b = new Ico(c, Ico.BACK, dp(c, 26)).tint(Color.WHITE);
            b.setOnClickListener(v -> ((android.app.Activity) c).finish());
            bar.addView(b);
        }
        TextView t = boldText(c, title, 17, Color.WHITE);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = lpw(1);
        tp.leftMargin = dp(c, 6);
        bar.addView(t, tp);
        if (right != null) bar.addView(right);
        return bar;
    }
}


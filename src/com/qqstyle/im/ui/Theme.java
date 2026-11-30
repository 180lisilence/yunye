package com.qqstyle.im.ui;

import org.json.JSONObject;

/** 一套主题：颜色 + 少量尺寸开关。theme.json 与本类字段一一对应。 */
public class Theme {

    public String id = "default";
    public String name = "默认蓝";
    public String author = "builtin";

    // 主色
    public int primary = 0xFF12B7F5;
    public int primaryDark = 0xFF0EA0E0;
    // 背景
    public int pageBg = 0xFFF2F2F2;
    public int cardBg = 0xFFFFFFFF;
    public int chatBg = 0xFFEDEDED;
    public int tabBg = 0xFFFFFFFF;
    // 文字
    public int textMain = 0xFF1A1A1A;
    public int textSub = 0xFF6B6B70;
    public int textHint = 0xFF9C9CA1;
    public int divider = 0xFFEDEDED;
    // 气泡
    public int myBubble = 0xFF12B7F5;
    public int myBubbleText = 0xFFFFFFFF;
    public int otherBubble = 0xFFFFFFFF;
    public int otherBubbleText = 0xFF1A1A1A;
    // 页签 / 红点
    public int tabSelected = 0xFF12B7F5;
    public int tabNormal = 0xFF8C8C8C;
    public int unread = 0xFFF25D5D;
    // 尺寸开关
    public int titleH = 50;
    public int convRowH = 62;
    public int settingRowH = 56;
    public int bubbleRadius = 8;
    public boolean avatarSquare = false;

    public Theme() {}

    public Theme(String id, String name) {
        this.id = id;
        this.name = name;
    }

    // -------- JSON --------

    public static int color(String s, int def) {
        if (s == null) return def;
        s = s.trim();
        try {
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() == 6) return (int) (0xFF000000L | Long.parseLong(s, 16));
            if (s.length() == 8) return (int) Long.parseLong(s, 16);
        } catch (Exception e) {
            return def;
        }
        return def;
    }

    public static Theme fromJson(JSONObject o, String fallbackId) {
        Theme t = new Theme();
        t.id = safeId(o.optString("id", fallbackId));
        t.name = o.optString("name", t.id);
        t.author = o.optString("author", "external");
        t.primary = color(o.optString("primary"), t.primary);
        t.primaryDark = color(o.optString("primaryDark"), t.primary);
        t.pageBg = color(o.optString("pageBg"), t.pageBg);
        t.cardBg = color(o.optString("cardBg"), t.cardBg);
        t.chatBg = color(o.optString("chatBg"), t.chatBg);
        t.tabBg = color(o.optString("tabBg"), t.tabBg);
        t.textMain = color(o.optString("textMain"), t.textMain);
        t.textSub = color(o.optString("textSub"), t.textSub);
        t.textHint = color(o.optString("textHint"), t.textHint);
        t.divider = color(o.optString("divider"), t.divider);
        t.myBubble = color(o.optString("myBubble"), t.primary);
        t.myBubbleText = color(o.optString("myBubbleText"), t.myBubbleText);
        t.otherBubble = color(o.optString("otherBubble"), t.otherBubble);
        t.otherBubbleText = color(o.optString("otherBubbleText"), t.otherBubbleText);
        t.tabSelected = color(o.optString("tabSelected"), t.primary);
        t.tabNormal = color(o.optString("tabNormal"), t.tabNormal);
        t.unread = color(o.optString("unread"), t.unread);
        t.titleH = clamp(o.optInt("titleH", t.titleH), 40, 90);
        t.convRowH = clamp(o.optInt("convRowH", t.convRowH), 54, 90);
        t.settingRowH = clamp(o.optInt("settingRowH", t.settingRowH), 48, 80);
        t.bubbleRadius = clamp(o.optInt("bubbleRadius", t.bubbleRadius), 0, 20);
        t.avatarSquare = o.optBoolean("avatarSquare", t.avatarSquare);
        return t;
    }

    public String toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("author", author);
            o.put("primary", hex(primary));
            o.put("primaryDark", hex(primaryDark));
            o.put("pageBg", hex(pageBg));
            o.put("cardBg", hex(cardBg));
            o.put("chatBg", hex(chatBg));
            o.put("tabBg", hex(tabBg));
            o.put("textMain", hex(textMain));
            o.put("textSub", hex(textSub));
            o.put("textHint", hex(textHint));
            o.put("divider", hex(divider));
            o.put("myBubble", hex(myBubble));
            o.put("myBubbleText", hex(myBubbleText));
            o.put("otherBubble", hex(otherBubble));
            o.put("otherBubbleText", hex(otherBubbleText));
            o.put("tabSelected", hex(tabSelected));
            o.put("tabNormal", hex(tabNormal));
            o.put("unread", hex(unread));
            o.put("titleH", titleH);
            o.put("convRowH", convRowH);
            o.put("settingRowH", settingRowH);
            o.put("bubbleRadius", bubbleRadius);
            o.put("avatarSquare", avatarSquare);
        } catch (Exception ignored) {}
        return o.toString();
    }

    private static String hex(int c) {
        return String.format("#%08X", c);
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static String safeId(String s) {
        if (s == null) return "theme";
        String r = s.trim().toLowerCase().replaceAll("[^a-z0-9_-]", "");
        if (r.length() == 0) r = "theme";
        return r.length() > 24 ? r.substring(0, 24) : r;
    }
}

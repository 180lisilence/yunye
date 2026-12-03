package com.qqstyle.im.data;

import android.content.Context;
import android.content.SharedPreferences;

/** 输入框草稿：按会话 id 存本地，退出聊天保留，发出去就清掉。 */
public class Drafts {
    private static final String SP = "yunye-drafts";

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(SP, Context.MODE_PRIVATE);
    }

    public static void put(Context c, long conv, String text) {
        if (text == null) text = "";
        if (text.trim().length() == 0) clear(c, conv);
        else sp(c).edit().putString(key(conv), text).apply();
    }

    public static String get(Context c, long conv) {
        String s = sp(c).getString(key(conv), "");
        return s == null ? "" : s;
    }

    public static boolean has(Context c, long conv) {
        return get(c, conv).trim().length() > 0;
    }

    public static void clear(Context c, long conv) {
        sp(c).edit().remove(key(conv)).apply();
    }

    private static String key(long conv) {
        return "c" + conv;
    }
}

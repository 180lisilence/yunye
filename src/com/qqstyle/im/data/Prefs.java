package com.qqstyle.im.data;

import android.content.Context;
import android.content.SharedPreferences;

/** 界面偏好：深色模式、字体大小、提示音。 */
public final class Prefs {

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("yunye_ui", Context.MODE_PRIVATE);
    }

    /** 深色模式三态：0 关闭 / 1 开启 / 2 跟随系统。 */
    public static int darkMode(Context c) {
        return sp(c).getInt("darkMode", sp(c).getBoolean("dark", false) ? 1 : 0);
    }

    public static void setDarkMode(Context c, int mode) {
        sp(c).edit().putInt("darkMode", mode).putBoolean("dark", mode == 1).apply();
    }

    public static String darkModeLabel(Context c) {
        int m = darkMode(c);
        return m == 0 ? "已关闭" : (m == 1 ? "已开启" : "跟随系统");
    }

    /** 生效中的深色：跟随系统时读系统 uiMode。 */
    public static boolean dark(Context c) {
        int m = darkMode(c);
        if (m == 2) {
            int night = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            return night == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        }
        return m == 1;
    }

    /** 记住账号密码（AES-GCM 加密后落盘）：仅用于登录态被服务端踢掉后静默重登。
     *  口令绝不落明文：Keystore 加密失败时清空口令，下次登录重新输入；账号是标识符，加密失败可明文保留。 */
    public static void cred(Context c, String account, String password) {
        android.content.SharedPreferences.Editor e = sp(c).edit();
        String ea = Secure.encrypt(c, account);
        String ep = Secure.encrypt(c, password);
        if (ea != null) e.putString("accE", ea).remove("acc");
        else e.putString("acc", account).remove("accE");
        if (ep != null) e.putString("pwdE", ep).remove("pwd");
        else e.remove("pwdE").remove("pwd");   // 口令加密失败：不写明文，也不留旧明文
        e.apply();
    }

    public static String acc(Context c) {
        String e = sp(c).getString("accE", null);
        if (e != null) {
            String v = Secure.decrypt(c, e);
            if (v.length() > 0) return v;
        }
        return sp(c).getString("acc", "");          // 兼容旧版明文，下次 cred() 自动迁移
    }

    public static String pwd(Context c) {
        String e = sp(c).getString("pwdE", null);
        if (e != null) {
            String v = Secure.decrypt(c, e);
            if (v.length() > 0) return v;
        }
        return sp(c).getString("pwd", "");
    }

    public static void clearCred(Context c) {
        sp(c).edit().remove("accE").remove("pwdE").remove("acc").remove("pwd").apply();
    }

    /** 旧明文是否已迁移为密文。 */
    public static boolean credEncrypted(Context c) {
        return sp(c).getString("accE", null) != null;
    }

    public static void setDark(Context c, boolean on) { setDarkMode(c, on ? 1 : 0); }

    /** 字体缩放，0.85 / 1.0 / 1.15 / 1.3。 */
    public static float font(Context c) { return sp(c).getFloat("font", 1f); }

    public static void setFont(Context c, float f) { sp(c).edit().putFloat("font", f).apply(); }

    public static boolean sound(Context c) { return sp(c).getBoolean("sound", true); }

    public static void setSound(Context c, boolean on) { sp(c).edit().putBoolean("sound", on).apply(); }
}

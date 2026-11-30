package com.qqstyle.im.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 主题库：内置预设 + 外部导入的 theme.zip（解压到 filesDir/themes/&lt;id&gt;/）。 */
public final class ThemeManager {

    public static final String SP = "qqstyle_theme";
    public static final String KEY_ACTIVE = "active_theme";
    public static final String DEFAULT_ID = "default";

    private ThemeManager() {}

    // ---------------- 内置预设 ----------------

    public static List<Theme> builtins() {
        List<Theme> l = new ArrayList<Theme>();

        Theme def = new Theme(DEFAULT_ID, "默认蓝");
        def.author = "builtin";
        l.add(def);

        Theme ocean = new Theme("ocean", "深海蓝");
        ocean.author = "builtin";
        ocean.primary = 0xFF1163A8;
        ocean.primaryDark = 0xFF0C4E86;
        ocean.pageBg = 0xFFEAF1F7;
        ocean.cardBg = 0xFFFFFFFF;
        ocean.chatBg = 0xFFE3ECF4;
        ocean.tabBg = 0xFFFFFFFF;
        ocean.textMain = 0xFF17232E;
        ocean.textSub = 0xFF74838F;
        ocean.textHint = 0xFFA7B3BE;
        ocean.divider = 0xFFE1E8EE;
        ocean.myBubble = 0xFF1163A8;
        ocean.myBubbleText = 0xFFFFFFFF;
        ocean.otherBubble = 0xFFFFFFFF;
        ocean.otherBubbleText = 0xFF17232E;
        ocean.tabSelected = 0xFF1163A8;
        ocean.tabNormal = 0xFF8C979F;
        ocean.unread = 0xFFE0533F;
        ocean.avatarSquare = false;
        ocean.bubbleRadius = 10;
        l.add(ocean);

        Theme night = new Theme("night", "夜间模式");
        night.author = "builtin";
        night.primary = 0xFF2A2F36;
        night.primaryDark = 0xFF20242A;
        night.pageBg = 0xFF14171B;
        night.cardBg = 0xFF1E2227;
        night.chatBg = 0xFF15181C;
        night.tabBg = 0xFF1A1D22;
        night.textMain = 0xFFE9EDF1;
        night.textSub = 0xFF9AA4AF;
        night.textHint = 0xFF6B7480;
        night.divider = 0xFF2A2F36;
        night.myBubble = 0xFF2E6B57;
        night.myBubbleText = 0xFFEFF7F2;
        night.otherBubble = 0xFF262B31;
        night.otherBubbleText = 0xFFE9EDF1;
        night.tabSelected = 0xFF4FC3A1;
        night.tabNormal = 0xFF6E7A86;
        night.unread = 0xFFE0523F;
        night.avatarSquare = true;
        night.bubbleRadius = 8;
        l.add(night);

        Theme aurora = new Theme("aurora", "极光绿");
        aurora.author = "builtin";
        aurora.primary = 0xFF1FBF8F;
        aurora.primaryDark = 0xFF169C74;
        aurora.pageBg = 0xFFEFF6F3;
        aurora.cardBg = 0xFFFFFFFF;
        aurora.chatBg = 0xFFE8F3EE;
        aurora.tabBg = 0xFFFFFFFF;
        aurora.textMain = 0xFF16241F;
        aurora.textSub = 0xFF74857E;
        aurora.textHint = 0xFFA6B5AF;
        aurora.divider = 0xFFE2EDE8;
        aurora.myBubble = 0xFF1FBF8F;
        aurora.myBubbleText = 0xFFFFFFFF;
        aurora.otherBubble = 0xFFFFFFFF;
        aurora.otherBubbleText = 0xFF16241F;
        aurora.tabSelected = 0xFF1FBF8F;
        aurora.tabNormal = 0xFF86968F;
        aurora.unread = 0xFFEB5A46;
        aurora.avatarSquare = true;
        aurora.bubbleRadius = 14;
        l.add(aurora);

        return l;
    }

    // ---------------- 目录 / 状态 ----------------

    public static File themeRoot(Context c) {
        File d = new File(c.getFilesDir(), "themes");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String activeId(Context c) {
        return c.getSharedPreferences(SP, Context.MODE_PRIVATE).getString(KEY_ACTIVE, DEFAULT_ID);
    }

    public static boolean isBuiltin(String id) {
        for (Theme t : builtins()) if (t.id.equals(id)) return true;
        return false;
    }

    public static Theme findBuiltin(String id) {
        for (Theme t : builtins()) if (t.id.equals(id)) return t;
        return null;
    }

    /** 当前生效主题（外部包读 theme.json，读失败回默认）。 */
    public static Theme active(Context c) {
        String id = activeId(c);
        Theme b = findBuiltin(id);
        if (b != null) return b;
        File f = new File(new File(themeRoot(c), id), "theme.json");
        if (f.exists()) {
            try {
                String s = readAll(new FileInputStream(f));
                Theme t = Theme.fromJson(new JSONObject(s), id);
                t.id = id;
                return t;
            } catch (Exception ignored) {}
        }
        return new Theme();
    }

    /** 每个 Activity 的 onCreate 先调一次，把主题值灌进 Ui，再搭界面。 */
    public static Theme init(Context c) {
        Theme t = active(c);
        Ui.apply(t);
        Ui.FONT_SCALE = com.qqstyle.im.data.Prefs.font(c);
        if (com.qqstyle.im.data.Prefs.dark(c)) Ui.applyDark();
        return t;
    }

    /** 主题列表：内置在前，外部包按目录名排序。 */
    public static List<Theme> all(Context c) {
        List<Theme> l = new ArrayList<Theme>(builtins());
        File[] dirs = themeRoot(c).listFiles();
        if (dirs != null) {
            java.util.Arrays.sort(dirs);
            for (File d : dirs) {
                if (!d.isDirectory()) continue;
                File f = new File(d, "theme.json");
                if (!f.exists()) continue;
                try {
                    Theme t = Theme.fromJson(new JSONObject(readAll(new FileInputStream(f))), d.getName());
                    t.id = d.getName();
                    l.add(t);
                } catch (Exception ignored) {}
            }
        }
        return l;
    }

    public static void setActive(Context c, String id) {
        c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE, id).apply();
    }

    public static void delete(Context c, String id) {
        if (isBuiltin(id)) return;
        File d = new File(themeRoot(c), id);
        if (d.exists()) deleteTree(d);
        if (activeId(c).equals(id)) setActive(c, DEFAULT_ID);
    }

    // ---------------- 导入 ----------------

    /** 导入 theme.zip；返回主题名，失败抛异常带原因。 */
    public static Theme install(Context c, Uri uri) throws Exception {
        File tmpZip = new File(c.getCacheDir(), "import_theme.zip");
        copy(c.getContentResolver().openInputStream(uri), new FileOutputStream(tmpZip));

        File tmpDir = new File(c.getCacheDir(), "import_theme");
        if (tmpDir.exists()) deleteTree(tmpDir);
        tmpDir.mkdirs();
        unzip(tmpZip, tmpDir);

        File json = findThemeJson(tmpDir);
        if (json == null) throw new Exception("压缩包里没有 theme.json");

        String text = readAll(new FileInputStream(json));
        Theme t;
        try {
            t = Theme.fromJson(new JSONObject(text), "theme");
        } catch (Exception e) {
            throw new Exception("theme.json 解析失败：格式不是合法 JSON");
        }

        String id = Theme.safeId(t.id);
        if (isBuiltin(id)) id = id + "-ext";
        if (id.equals(DEFAULT_ID)) id = "theme-ext";
        t.id = id;

        File dest = new File(themeRoot(c), id);
        if (dest.exists()) deleteTree(dest);
        File srcDir = json.getParentFile();
        if (!srcDir.renameTo(dest)) copyTree(srcDir, dest);
        File norm = new File(dest, "theme.json");
        if (!norm.exists()) throw new Exception("写入主题目录失败");
        FileOutputStream fos = new FileOutputStream(norm);
        fos.write(t.toJson().getBytes("UTF-8"));
        fos.close();

        tmpZip.delete();
        if (tmpDir.exists()) deleteTree(tmpDir);
        return t;
    }

    private static void copyTree(File src, File dst) throws Exception {
        if (src.isDirectory()) {
            dst.mkdirs();
            File[] cs = src.listFiles();
            if (cs != null) for (File x : cs) copyTree(x, new File(dst, x.getName()));
        } else {
            if (dst.getParentFile() != null) dst.getParentFile().mkdirs();
            copy(new FileInputStream(src), new FileOutputStream(dst));
        }
    }

    private static File findThemeJson(File dir) {
        File direct = new File(dir, "theme.json");
        if (direct.exists()) return direct;
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (f.isDirectory()) {
                File sub = new File(f, "theme.json");
                if (sub.exists()) return sub;
            }
        }
        return null;
    }

    private static void unzip(File zip, File out) throws Exception {
        ZipInputStream zis = new ZipInputStream(new FileInputStream(zip));
        ZipEntry e;
        byte[] buf = new byte[4096];
        String root = out.getCanonicalPath();
        while ((e = zis.getNextEntry()) != null) {
            File f = new File(out, e.getName());
            String p = f.getCanonicalPath();
            if (!p.startsWith(root)) continue;             // zip-slip 防护
            if (e.isDirectory()) {
                f.mkdirs();
            } else {
                File parent = f.getParentFile();
                if (parent != null) parent.mkdirs();
                FileOutputStream fos = new FileOutputStream(f);
                int n;
                while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                fos.close();
            }
            zis.closeEntry();
        }
        zis.close();
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        if (in == null) throw new Exception("无法读取文件");
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        out.close();
    }

    public static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        byte[] b = new byte[4096];
        int n;
        while ((n = in.read(b)) > 0) sb.append(new String(b, 0, n, "UTF-8"));
        in.close();
        return sb.toString();
    }

    private static void deleteTree(File f) {
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) for (File x : cs) deleteTree(x);
        }
        f.delete();
    }

    public static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }
}

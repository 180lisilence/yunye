package com.qqstyle.im.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.qqstyle.im.ApkProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * 应用内更新（在线渠道）：
 *   1) 先看本地 update/ 目录（离线调试用）；
 *   2) 再拉服务器 version.json（基址由 Api.BASE 推导，失败回退备用通道）；
 *   3) 有新版 → 弹框 → 下载 apk 到 cache/apk/update.apk → ApkProvider 交给系统安装器。
 * 覆盖安装，聊天记录与主题设置保留。
 */
public final class Updater {

    private Updater() {}

    /** 由 API 基址推导各通道 version.json 地址；服务器域名/IP 只在 Api.BASE 维护一处，此处不再写死。 */
    private static String[] versionChannels() {
        List<String> out = new ArrayList<String>();
        for (String b : com.qqstyle.im.data.Api.basesPublic()) {
            if (b == null || !b.startsWith("http")) continue;
            String site = b.endsWith("/api/") ? b.substring(0, b.length() - "api/".length()) : b;
            out.add(site + "version.json");
        }
        return out.toArray(new String[0]);
    }

    public static class Info {
        public int code;
        public String name = "0";
        public String note = "";
        public String apkUrl = "";
        public File apk;
        public String baseUrl = "";
        public int rollout = 100;      // 灰度比例（0-100），按 uid 取模命中
        public String sha256 = "";     // 期望校验值，空表示不校验
        public int minCode = 0;        // 最低可用 versionCode，低于此值强制更新（不可跳过）
    }

    // ---------------- 本地状态 ----------------

    public static String currentVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "1.0.0";
        }
    }

    public static int currentCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionCode;
        } catch (Exception e) {
            return 1;
        }
    }

    private static File[] dirs(Context c) {
        File ext = c.getExternalFilesDir(null);
        return new File[]{
                new File(c.getFilesDir(), "update"),
                ext == null ? null : new File(ext, "update")
        };
    }

    /** 离线通道：update/update.json + update.apk */
    public static Info local(Context c) {
        for (File d : dirs(c)) {
            if (d == null || !d.isDirectory()) continue;
            File json = new File(d, "update.json");
            File apk = new File(d, "update.apk");
            if (!json.exists() || !apk.exists()) continue;
            try {
                JSONObject o = new JSONObject(ThemeManager.readAll(new FileInputStream(json)));
                Info i = new Info();
                i.code = o.optInt("versionCode", 0);
                i.name = o.optString("versionName", "0");
                i.note = o.optString("note", "");
                i.apk = apk;
                return i;
            } catch (Exception ignored) {}
        }
        return null;
    }

    /** 兼容旧调用：不做灰度过滤。 */
    public static Info remote() { return remote(null); }

    /** 在线通道：逐个 URL 拉 version.json，连不上或未命中灰度返回 null。 */
    public static Info remote(Context c) {
        for (String ch : versionChannels()) {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(ch);
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Cache-Control", "no-cache");
                if (conn.getResponseCode() != 200) continue;
                String body = ThemeManager.readAll(conn.getInputStream());
                JSONObject o = new JSONObject(body);
                Info i = new Info();
                i.code = o.optInt("versionCode", 0);
                i.name = o.optString("versionName", "0");
                i.note = o.optString("note", "");
                i.rollout = o.optInt("rollout", 100);
                i.sha256 = o.optString("sha256", "");
                i.minCode = o.optInt("minCode", 0);
                String apk = o.optString("apk", "");
                i.baseUrl = ch.substring(0, ch.lastIndexOf('/') + 1);
                i.apkUrl = apk.startsWith("http") ? apk : (apk.length() == 0 ? "" : i.baseUrl + apk);
                if (i.code > 0 && i.apkUrl.length() > 0) {
                    if (!bucketHit(c, i.rollout)) continue;   // 灰度未命中：这一版对当前设备不可见
                    return i;
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }

    /** 按 uid 哈希分桶：rollout>=100 全量，<=0 仅灰度外可见；bucket 用 uid 取模保证同机稳定。 */
    private static boolean bucketHit(Context c, int rollout) {
        if (rollout >= 100) return true;
        if (rollout <= 0) return false;
        if (c == null) return true;
        long uid = com.qqstyle.im.data.Api.uid(c);
        if (uid <= 0) return true;                       // 未登录不做灰度限制
        long bucket = (uid * 2654435761L) % 100L;
        if (bucket < 0) bucket += 100L;
        return bucket < rollout;
    }

    // ---------------- 检查 ----------------

    /** 手动检查：先云端后本地，有新版本弹框。 */
    public static void check(final Activity act, final boolean manual) {
        if (manual) Toast.makeText(act, "正在检查更新…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                final Info remote = remote(act);
                final Info local = local(act);
                final int cur = currentCode(act);

                Info pick = null;
                if (remote != null && remote.code > cur) pick = remote;
                else if (local != null && local.code > cur) pick = local;

                final Info chosen = pick;
                final boolean force = remote != null && remote.minCode > cur;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() {
                        if (force && chosen != null) { showForceDialog(act, chosen); return; }
                        if (chosen == null) {
                            if (manual) {
                                String extra = (remote == null) ? "（未连上更新服务器）" : "";
                                Toast.makeText(act, "当前已是最新版本 " + currentVersion(act) + extra, Toast.LENGTH_SHORT).show();
                            }
                            return;
                        }
                        showDialog(act, chosen);
                    }
                });
            }
        }).start();
    }

    /** 低于最低版本时的强制更新框：不能跳过、不能取消。 */
    private static void showForceDialog(final Activity act, final Info info) {
        Ui.dialog(act)
                .setTitle("需要更新后继续使用")
                .setMessage("当前版本 " + currentVersion(act) + " 已低于最低可用版本 " + info.name + "。\n\n"
                        + "旧版本无法正常查看聊天中的图片与文件，请先更新。\n"
                        + "更新后聊天记录与主题设置保留。")
                .setPositiveButton("立即更新", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (info.apk != null) install(act, info.apk);
                        else download(act, info);
                    }
                })
                .show();
    }

    private static void showDialog(final Activity act, final Info info) {
        Ui.dialog(act)
                .setTitle("发现新版本 " + info.name)
                .setMessage("当前版本 " + currentVersion(act) + "\n\n"
                        + (info.note.length() > 0 ? info.note : "修复问题与体验优化")
                        + "\n\n更新后聊天记录与主题设置保留。\n首次更新需在系统安装界面依次点「继续安装」→「允许本次安装」。")
                .setNegativeButton("稍后", null)
                .setPositiveButton("立即更新", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (info.apk != null) install(act, info.apk);
                        else download(act, info);
                    }
                })
                .show();
    }

    // ---------------- 下载 ----------------

    private static void download(final Activity act, final Info info) {
        final ProgressDialog pd = new ProgressDialog(act);
        pd.setTitle("下载更新包");
        pd.setMessage("连接服务器…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();

        new Thread(new Runnable() {
            @Override public void run() {
                File dir = new File(act.getCacheDir(), "apk");
                if (!dir.exists()) dir.mkdirs();
                final File dst = new File(dir, ApkProvider.APK_NAME);
                final File part = new File(dir, ApkProvider.APK_NAME + ".part");
                String err = null;
                try {
                    // 断点续传：已有 .part 就从其长度处 Range 续传，最多重试 3 次
                    int total = -1;
                    Exception last = null;
                    for (int attempt = 0; attempt < 3; attempt++) {
                        long have = part.exists() ? part.length() : 0L;
                        HttpURLConnection conn = (HttpURLConnection) new URL(info.apkUrl).openConnection();
                        conn.setConnectTimeout(8000);
                        conn.setReadTimeout(15000);
                        conn.setRequestProperty("Cache-Control", "no-cache");
                        if (have > 0) conn.setRequestProperty("Range", "bytes=" + have + "-");
                        int code = conn.getResponseCode();
                        if (code != 200 && code != 206) throw new Exception("HTTP " + code);
                        if (code == 200) { have = 0L; if (part.exists()) part.delete(); }
                        long len = conn.getContentLengthLong();
                        if (code == 206 && len > 0) total = (int) (have + len);
                        else if (code == 200 && len > 0) total = (int) len;
                        InputStream in = conn.getInputStream();
                        OutputStream out = new FileOutputStream(part, true);
                        byte[] buf = new byte[8192];
                        int n, last_pct = -1;
                        long sum = have;
                        try {
                            while ((n = in.read(buf)) > 0) {
                                out.write(buf, 0, n);
                                sum += n;
                                if (total > 0) {
                                    final int p = (int) (sum * 100L / total);
                                    if (p != last_pct) {
                                        last_pct = p;
                                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                                            @Override public void run() { pd.setProgress(p); }
                                        });
                                    }
                                }
                            }
                        } finally {
                            try { in.close(); } catch (Exception ignored) {}
                            try { out.flush(); out.close(); } catch (Exception ignored) {}
                        }
                        conn.disconnect();
                        if (total <= 0 || part.length() >= total) { last = null; break; }
                        last = new Exception("连接中断，重试中");
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            @Override public void run() { pd.setMessage("网络中断，正在续传…"); }
                        });
                    }
                    if (last != null) throw last;
                    if (part.length() < 1024) throw new Exception("下载内容为空");
                    if (dst.exists()) dst.delete();
                    part.renameTo(dst);
                    // 在线通道强制完整性校验：清单缺哈希时不静默放行，拒绝安装
                    String expect = info.sha256 == null ? "" : info.sha256.trim();
                    if (expect.length() == 0) throw new Exception("更新包缺少完整性校验，已取消安装");
                    if (!expect.equalsIgnoreCase(sha256(dst))) throw new Exception("校验失败：文件可能被篡改");
                } catch (Exception e) {
                    err = e.getMessage();
                }

                final String ferr = err;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() {
                        pd.dismiss();
                        if (ferr != null) {
                            Toast.makeText(act, "下载失败：" + ferr, Toast.LENGTH_LONG).show();
                            return;
                        }
                        install(act, dst);
                    }
                });
            }
        }).start();
    }

    /** 计算文件 sha256（小写十六进制），出错返回空串。 */
    private static String sha256(File f) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------- 安装 ----------------

    public static void install(Activity act, File src) {
        try {
            if (!src.getAbsolutePath().contains(File.separator + "apk" + File.separator)) {
                File dir = new File(act.getCacheDir(), "apk");
                if (!dir.exists()) dir.mkdirs();
                File dst = new File(dir, ApkProvider.APK_NAME);
                if (dst.exists()) dst.delete();
                InputStream in = new FileInputStream(src);
                OutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                out.close();
            }
        } catch (Exception e) {
            Toast.makeText(act, "更新包复制失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        if (!act.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(act, "请先允许「云烨」安装应用，再回来点更新", Toast.LENGTH_LONG).show();
            try {
                Intent s = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + act.getPackageName()));
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                act.startActivity(s);
            } catch (Exception ignored) {}
            return;
        }

        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ApkProvider.apkUri(), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            act.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(act, "拉起安装器失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}

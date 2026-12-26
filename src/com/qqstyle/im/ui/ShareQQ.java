package com.qqstyle.im.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.ShareFiles;
import com.qqstyle.im.model.Msg;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 长按消息唤起本机 QQ 分享：文本直接发送；图片/文件先落缓存，经 ShareProvider 以 content URI 共享；
 * 语音与红包/转账/通话卡片降级为文本预览。不依赖外部 SDK。
 * 位于 ui 层：只依赖 data（Api/ShareFiles）与 model（Msg），不反向依赖 app 层 Provider。
 */
public final class ShareQQ {

    private ShareQQ() {}

    private static final String[] QQ_PKGS = {
            "com.tencent.mobileqq", "com.tencent.tim", "com.tencent.mobileqqi"
    };

    /** 本机是否装了 QQ（手Q / TIM / 轻聊版任一）。 */
    public static boolean installed(Activity act) {
        PackageManager pm = act.getPackageManager();
        for (String p : QQ_PKGS) {
            try { pm.getPackageInfo(p, 0); return true; }
            catch (PackageManager.NameNotFoundException ignored) { }
        }
        return false;
    }

    public static void share(final Activity act, final Msg m) {
        if (!installed(act)) {
            Toast.makeText(act, "未安装 QQ，无法分享", Toast.LENGTH_SHORT).show();
            return;
        }
        String kind = m.kind == null ? "text" : m.kind;
        if ("image".equals(kind) || "file".equals(kind)) {
            shareMedia(act, m, kind);
        } else {
            sendText(act, textOf(m));
        }
    }

    private static String textOf(Msg m) {
        String kind = m.kind == null ? "text" : m.kind;
        if ("voice".equals(kind)) return "语音消息（" + Math.max(1, m.mediaDur) + "″）";
        if ("image".equals(kind)) return "[图片]";
        if ("file".equals(kind)) return "文件：" + (m.mediaName == null || m.mediaName.length() == 0 ? "附件" : m.mediaName);
        if ("redpacket".equals(kind)) return "[红包]";
        if ("transfer".equals(kind)) return "[转账]";
        if ("call".equals(kind)) return "[通话记录]";
        String b = m.body == null ? "" : m.body;
        return b.length() == 0 ? "[消息]" : b;
    }

    private static void sendText(Activity act, String text) {
        if (text == null || text.length() == 0) text = "[消息]";
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        i.setPackage(QQ_PKGS[0]);
        try {
            act.startActivity(Intent.createChooser(i, "分享到 QQ"));
        } catch (Exception e) {
            Toast.makeText(act, "无法唤起 QQ", Toast.LENGTH_SHORT).show();
        }
    }

    private static void shareMedia(final Activity act, final Msg m, final String kind) {
        final String url = Api.absUrl(m.mediaUrl);
        if (url.length() == 0) { sendText(act, textOf(m)); return; }
        new Thread(new Runnable() {
            @Override public void run() {
                File f = null;
                try {
                    final String name = fileName(m, kind);
                    File dir = ShareFiles.shareDir(act);
                    f = new File(dir, name);
                    HttpURLConnection cn = (HttpURLConnection) new URL(url).openConnection();
                    cn.setConnectTimeout(8000);
                    cn.setReadTimeout(20000);
                    InputStream in = cn.getInputStream();
                    FileOutputStream out = new FileOutputStream(f);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.close();
                    in.close();
                    cn.disconnect();
                    final Uri uri = ShareFiles.shareUri(name);
                    act.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            Intent i = new Intent(Intent.ACTION_SEND);
                            i.setType(mime(kind, name));
                            i.putExtra(Intent.EXTRA_STREAM, uri);
                            i.putExtra(Intent.EXTRA_TEXT, textOf(m));
                            i.setPackage(QQ_PKGS[0]);
                            try {
                                act.startActivity(Intent.createChooser(i, "分享到 QQ"));
                            } catch (Exception e) {
                                Toast.makeText(act, "无法唤起 QQ", Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                } catch (final Exception e) {
                    act.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(act, "分享失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }, "yunye-share").start();
    }

    private static String fileName(Msg m, String kind) {
        String n = m.mediaName;
        if (n == null || n.length() == 0) {
            n = "yunye-" + kind + ("image".equals(kind) ? ".jpg" : ".bin");
        }
        return n.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private static String mime(String kind, String name) {
        String ext = MimeTypeMap.getFileExtensionFromUrl(name);
        String mt = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if (mt != null) return mt;
        return "image".equals(kind) ? "image/jpeg" : "application/octet-stream";
    }
}

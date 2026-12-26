package com.qqstyle.im.data;

import android.content.Context;
import android.net.Uri;

import java.io.File;

/**
 * 对外共享文件的统一目录与 content URI 构造（data 层，只依赖 Android 框架 Context/Uri，不碰 Activity/View）。
 * ShareProvider / ApkProvider 两个 ContentProvider 与 UI 层的 QQ 分享、应用内安装共用本类，
 * 使 UI 层不必反向依赖 app 层的 Provider 组件，保持 app → ui → data → model 的单向依赖。
 */
public final class ShareFiles {

    public static final String SHARE_AUTHORITY = "com.qqstyle.im.share";
    public static final String APK_AUTHORITY = "com.qqstyle.im.apks";
    public static final String APK_NAME = "update.apk";

    private ShareFiles() {}

    /** 长按消息分享给 QQ 时落地的缓存目录：cacheDir/qqshare。 */
    public static File shareDir(Context c) {
        File d = new File(c.getCacheDir(), "qqshare");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 经 ShareProvider 暴露的只读 content URI。 */
    public static Uri shareUri(String name) {
        return Uri.parse("content://" + SHARE_AUTHORITY + "/" + Uri.encode(name));
    }

    /** 应用内更新 APK 下载目录：cacheDir/apk。 */
    public static File apkDir(Context c) {
        File d = new File(c.getCacheDir(), "apk");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File apkFile(Context c) {
        return new File(apkDir(c), APK_NAME);
    }

    /** 经 ApkProvider 暴露给系统安装器的 content URI。 */
    public static Uri apkUri() {
        return Uri.parse("content://" + APK_AUTHORITY + "/" + APK_NAME);
    }
}

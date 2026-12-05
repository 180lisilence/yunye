package com.qqstyle.im.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** 媒体辅助：读本地 Uri 字节 / 名称 / 大小，下载并解码图片，播放语音。 */
public final class MediaUtil {

    private MediaUtil() {}

    /** 内存 LRU 缓存：按 URL 缓存已解码 Bitmap，避免列表滚动重复解码；约占堆 1/8。 */
    private static final android.util.LruCache<String, Bitmap> MEM =
            new android.util.LruCache<String, Bitmap>(Math.max(16 * 1024 * 1024,
                    (int) (Runtime.getRuntime().maxMemory() / 8))) {
                @Override protected int sizeOf(String k, Bitmap v) { return v.getByteCount(); }
            };

    public static byte[] readBytes(Context c, Uri uri) throws IOException {
        InputStream is = c.getContentResolver().openInputStream(uri);
        if (is == null) throw new IOException("无法读取该文件");
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) {
            bo.write(buf, 0, n);
            if (bo.size() > 25 * 1024 * 1024) { is.close(); throw new IOException("文件超过 25MB"); }
        }
        is.close();
        return bo.toByteArray();
    }

    public static String displayName(Context c, Uri uri) {
        String n = null;
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, null, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                int idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) n = cur.getString(idx);
            }
        } catch (Exception ignored) {
        } finally { if (cur != null) cur.close(); }
        if (n == null || n.length() == 0) {
            n = uri.getLastPathSegment();
            if (n == null) n = "file";
        }
        return n.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    public static Bitmap loadImage(final String url, final int maxW) {
        if (url == null || url.length() == 0) return null;
        Bitmap cached = MEM.get(url);
        if (cached != null) return cached;
        HttpURLConnection cn = null, cn2 = null;
        try {
            cn = (HttpURLConnection) new URL(url).openConnection();
            cn.setConnectTimeout(8000);
            cn.setReadTimeout(15000);
            InputStream is = cn.getInputStream();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(is, null, o);
            is.close();
            int maxH = maxW * 3;
            int scale = 1;
            // 宽高双限采样，避免超长/超高大图解码出超大 Bitmap 触发 OOM
            while (o.outWidth > 0 && o.outHeight > 0 && (o.outWidth / scale > maxW * 2 || o.outHeight / scale > maxH * 2))
                scale *= 2;
            cn.disconnect();
            cn2 = (HttpURLConnection) new URL(url).openConnection();
            cn2.setConnectTimeout(8000);
            cn2.setReadTimeout(20000);
            InputStream is2 = cn2.getInputStream();
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = scale;
            Bitmap bmp = BitmapFactory.decodeStream(is2, null, o2);
            is2.close();
            cn2.disconnect();
            if (bmp != null) MEM.put(url, bmp);
            return bmp;
        } catch (Exception e) {
            return null;
        } finally {
            try { if (cn != null) cn.disconnect(); } catch (Exception ignored) {}
            try { if (cn2 != null) cn2.disconnect(); } catch (Exception ignored) {}
        }
    }

    /** 释放语音播放器，避免页面退出后播放器继续占用音频与资源。 */
    public static void release(MediaPlayer mp) {
        if (mp == null) return;
        try { mp.stop(); } catch (Exception ignored) {}
        try { mp.release(); } catch (Exception ignored) {}
    }

    public static MediaPlayer playVoice(Context c, String url) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(url);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer m) { m.start(); }
            });
            mp.prepareAsync();
            return mp;
        } catch (Exception e) {
            return null;
        }
    }

    public static String humanSize(long b) {
        if (b < 1024) return b + "B";
        if (b < 1024 * 1024) return String.format("%.1fKB", b / 1024.0);
        return String.format("%.1fMB", b / 1024.0 / 1024.0);
    }
}

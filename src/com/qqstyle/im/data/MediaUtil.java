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
        try {
            HttpURLConnection cn = (HttpURLConnection) new URL(url).openConnection();
            cn.setConnectTimeout(8000);
            cn.setReadTimeout(15000);
            InputStream is = cn.getInputStream();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(is, null, o);
            is.close();
            int scale = 1;
            while (o.outWidth / scale > maxW * 2) scale *= 2;
            cn.disconnect();
            HttpURLConnection cn2 = (HttpURLConnection) new URL(url).openConnection();
            cn2.setConnectTimeout(8000);
            cn2.setReadTimeout(20000);
            InputStream is2 = cn2.getInputStream();
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = scale;
            Bitmap bmp = BitmapFactory.decodeStream(is2, null, o2);
            is2.close();
            cn2.disconnect();
            return bmp;
        } catch (Exception e) {
            return null;
        }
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

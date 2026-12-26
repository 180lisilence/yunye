package com.qqstyle.im;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.qqstyle.im.data.ShareFiles;

import java.io.File;
import java.io.FileNotFoundException;

/** 只给系统安装器读应用缓存里的 apk：content://com.qqstyle.im.apks/update.apk */
public class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = ShareFiles.APK_AUTHORITY;
    public static final String APK_NAME = ShareFiles.APK_NAME;

    public static Uri apkUri() {
        return ShareFiles.apkUri();
    }

    @Override public boolean onCreate() {
        return true;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || !name.equals(APK_NAME)) throw new FileNotFoundException("bad name");
        File f = ShareFiles.apkFile(getContext());
        if (!f.exists()) throw new FileNotFoundException(f.getAbsolutePath());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }

    @Override public Uri insert(Uri uri, ContentValues v) { return null; }

    @Override public int delete(Uri uri, String s, String[] a) { return 0; }

    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}

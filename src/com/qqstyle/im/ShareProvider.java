package com.qqstyle.im;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.webkit.MimeTypeMap;

import com.qqstyle.im.data.ShareFiles;

import java.io.File;
import java.io.FileNotFoundException;

/** 对外只读分享临时文件：content://com.qqstyle.im.share/<name>，目录 cacheDir/qqshare。 */
public class ShareProvider extends ContentProvider {

    public static final String AUTHORITY = ShareFiles.SHARE_AUTHORITY;

    public static File shareDir(Context c) {
        return ShareFiles.shareDir(c);
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.length() == 0 || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("bad name");
        }
        File f = new File(ShareFiles.shareDir(getContext()), name);
        if (!f.exists()) throw new FileNotFoundException(f.getAbsolutePath());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        String n = uri.getLastPathSegment();
        if (n == null) return "*/*";
        String ext = MimeTypeMap.getFileExtensionFromUrl(n);
        String mt = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mt == null ? "*/*" : mt;
    }

    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}

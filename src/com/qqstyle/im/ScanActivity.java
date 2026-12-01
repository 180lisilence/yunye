package com.qqstyle.im;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.qqstyle.im.ui.Ui;

/** 扫一扫：Camera1 预览回调 + ZXing core 解码，识别二维码/条形码。 */
public class ScanActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {

    private static final int REQ_CAM = 501;
    private SurfaceView preview;
    private Camera camera;
    private final MultiFormatReader reader = new MultiFormatReader();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean decoding = false;
    private volatile boolean done = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setFitsSystemWindows(true);

        preview = new SurfaceView(this);
        root.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        preview.getHolder().addCallback(this);

        LinearLayout overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER_HORIZONTAL);
        overlay.setPadding(Ui.dp(this, 20), Ui.dp(this, 40), Ui.dp(this, 20), Ui.dp(this, 30));

        TextView close = Ui.text(this, "‹ 关闭", 15, 0xFFFFFFFF);
        close.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        close.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { finish(); }
        });
        overlay.addView(close);

        TextView frame = Ui.text(this, "把二维码放进框内扫描", 15, 0xCCFFFFFF);
        frame.setGravity(Gravity.CENTER);
        frame.setPadding(0, Ui.dp(this, 120), 0, Ui.dp(this, 20));
        overlay.addView(frame);

        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM);
        }
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (req == REQ_CAM && (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED)) {
            Toast.makeText(this, "没有相机权限，扫不了", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override public void surfaceCreated(SurfaceHolder h) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            camera = Camera.open();
            Camera.Parameters ps = camera.getParameters();
            for (Camera.Size s : ps.getSupportedPreviewSizes()) {
                if (s.width >= 960 && s.height >= 540) {
                    ps.setPreviewSize(s.width, s.height);
                    break;
                }
            }
            try { ps.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE); } catch (Exception ignored) { }
            camera.setParameters(ps);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(h);
            camera.setPreviewCallback(this);
            camera.startPreview();
        } catch (Exception e) {
            Toast.makeText(this, "相机打不开：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }

    @Override public void surfaceDestroyed(SurfaceHolder h) { release(); }

    private void release() {
        if (camera != null) {
            try {
                camera.setPreviewCallback(null);
                camera.stopPreview();
                camera.release();
            } catch (Exception ignored) { }
            camera = null;
        }
    }

    @Override public void onPreviewFrame(final byte[] data, Camera cam) {
        if (done || decoding || data == null) return;
        decoding = true;
        final Camera.Size sz = cam.getParameters().getPreviewSize();
        new Thread(new Runnable() {
            @Override public void run() {
                String text = null;
                try {
                    PlanarYUVLuminanceSource src = new PlanarYUVLuminanceSource(data, sz.width, sz.height,
                            0, 0, sz.width, sz.height, false);
                    BinaryBitmap bmp = new BinaryBitmap(new HybridBinarizer(src));
                    Result r = reader.decodeWithState(bmp);
                    text = r.getText();
                } catch (Exception ignored) {
                } finally {
                    reader.reset();
                    decoding = false;
                }
                final String t = text;
                if (t != null && t.length() > 0) {
                    done = true;
                    ui.post(new Runnable() {
                        @Override public void run() { onScanned(t); }
                    });
                }
            }
        }, "yunye-scan").start();
    }

    /** 结果联动：是链接就打开，像云烨号就跳加好友，否则只给复制。 */
    private void onScanned(final String text) {
        release();
        boolean isUrl = text.startsWith("http://") || text.startsWith("https://");
        boolean isAccount = text.matches("[A-Za-z0-9_]{2,20}") && !isUrl;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("扫描结果")
                .setMessage(text);
        if (isUrl) {
            b.setNeutralButton("打开链接", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    try {
                        startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(text)));
                    } catch (Exception e) {
                        Toast.makeText(ScanActivity.this, "没有能打开链接的应用", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        } else if (isAccount) {
            b.setNeutralButton("加为好友", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    android.content.Intent i = new android.content.Intent(ScanActivity.this, AddFriendActivity.class);
                    i.putExtra("q", text);
                    startActivity(i);
                    finish();
                }
            });
        }
        b.setPositiveButton("复制", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("yunye", text));
                        Toast.makeText(ScanActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .setNeutralButton("再扫一次", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        done = false;
                        if (preview != null) surfaceCreated(preview.getHolder());
                    }
                })
                .setNegativeButton("关闭", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { finish(); }
                }).show();
    }

    @Override protected void onDestroy() {
        release();
        super.onDestroy();
    }
}

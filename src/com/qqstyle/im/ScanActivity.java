package com.qqstyle.im;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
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
    private static final int REQ_ALBUM = 502;
    private SurfaceView preview;
    private Camera camera;
    private android.view.View cornerView;
    private TextView torch;
    private boolean torchOn = false;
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

        // 取景框四角：画在预览之上，给出明确的扫描区域
        cornerView = new FrameView(this);
        root.addView(cornerView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // 底部操作：手电筒 + 相册
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        torch = Ui.text(this, "手电筒", 14, 0xCCFFFFFF);
        torch.setGravity(Gravity.CENTER);
        torch.setBackground(Ui.roundStroke(0x66000000, Ui.dp(this, 18), 0x66FFFFFF, Ui.dp(this, 1)));
        torch.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { toggleTorch(); }
        });
        actions.addView(torch, Ui.lp(Ui.dp(this, 96), Ui.dp(this, 36)));
        TextView album = Ui.text(this, "相册", 14, 0xCCFFFFFF);
        album.setGravity(Gravity.CENTER);
        album.setBackground(Ui.roundStroke(0x66000000, Ui.dp(this, 18), 0x66FFFFFF, Ui.dp(this, 1)));
        album.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { pickFromAlbum(); }
        });
        LinearLayout.LayoutParams alp = Ui.lp(Ui.dp(this, 96), Ui.dp(this, 36));
        alp.leftMargin = Ui.dp(this, 16);
        actions.addView(album, alp);
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        ap.bottomMargin = Ui.dp(this, 56);
        root.addView(actions, ap);

        setContentView(root);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM);
        }
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (req != REQ_CAM) return;
        if (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "没有相机权限，扫不了", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        // 授权是异步的：surfaceCreated 早于授权时会被跳过，这里补开预览
        if (preview != null) preview.post(new Runnable() {
            @Override public void run() { openCamera(); }
        });
        preview.postDelayed(new Runnable() {
            @Override public void run() { openCamera(); }
        }, 300);
    }

    /** 权限已给、Surface 已就绪才开相机；可重复调用，已经开着就直接返回。 */
    private void openCamera() {
        if (camera != null) return;
        if (preview == null) return;
        SurfaceHolder h = preview.getHolder();
        if (h == null || !h.getSurface().isValid()) return;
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
            camera.setDisplayOrientation(displayOrientation());
            camera.setPreviewDisplay(h);
            camera.setPreviewCallback(this);
            camera.startPreview();
        } catch (Throwable e) {
            release();
            Toast.makeText(this, "相机打不开：" + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    /** 按屏幕旋转与摄像头方向算预览角度，避免横着的画面。 */
    private int displayOrientation() {
        Camera.CameraInfo info = new Camera.CameraInfo();
        try { Camera.getCameraInfo(0, info); } catch (Throwable t) { return 90; }
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        int deg = 0;
        switch (rot) {
            case android.view.Surface.ROTATION_90: deg = 90; break;
            case android.view.Surface.ROTATION_180: deg = 180; break;
            case android.view.Surface.ROTATION_270: deg = 270; break;
            default: deg = 0; break;
        }
        if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            return (360 - (info.orientation + deg) % 360) % 360;
        }
        return (info.orientation - deg + 360) % 360;
    }

    @Override public void surfaceCreated(SurfaceHolder h) {
        openCamera();
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {
        openCamera();
    }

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
        AlertDialog.Builder b = Ui.dialog(this)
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
                        openCamera();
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

    /** 手电筒开关：走 Camera1 的 TORCH 模式，不额外申请权限。 */
    private void toggleTorch() {
        if (camera == null) { Toast.makeText(this, "相机还没准备好", Toast.LENGTH_SHORT).show(); return; }
        try {
            Camera.Parameters ps = camera.getParameters();
            ps.setFlashMode(torchOn ? Camera.Parameters.FLASH_MODE_OFF : Camera.Parameters.FLASH_MODE_TORCH);
            camera.setParameters(ps);
            torchOn = !torchOn;
            torch.setText(torchOn ? "关闭手电" : "手电筒");
            torch.setTextColor(torchOn ? 0xFF1A1A1A : 0xCCFFFFFF);
            torch.setBackground(Ui.roundStroke(torchOn ? 0xCCFFFFFF : 0x66000000, Ui.dp(this, 18),
                    torchOn ? 0xCCFFFFFF : 0x66FFFFFF, Ui.dp(this, 1)));
        } catch (Exception e) {
            Toast.makeText(this, "这台设备没有可用的闪光灯", Toast.LENGTH_SHORT).show();
        }
    }

    /** 从相册选图再解码：避免只能靠摄像头扫。 */
    private void pickFromAlbum() {
        try {
            Intent i = new Intent(Intent.ACTION_PICK,
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            i.setType("image/*");
            startActivityForResult(i, REQ_ALBUM);
        } catch (Exception e) {
            Toast.makeText(this, "打不开相册", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req, code, data);
        if (req != REQ_ALBUM || code != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri u = data.getData();
        try {
            java.io.InputStream in = getContentResolver().openInputStream(u);
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(in);
            if (in != null) in.close();
            if (bmp == null) { Toast.makeText(this, "这张图读不出来", Toast.LENGTH_SHORT).show(); return; }
            try {
                int w = bmp.getWidth(), h = bmp.getHeight();
                int[] px = new int[w * h];
                bmp.getPixels(px, 0, w, 0, 0, w, h);
                com.google.zxing.RGBLuminanceSource src = new com.google.zxing.RGBLuminanceSource(w, h, px);
                Result r = reader.decode(new BinaryBitmap(new HybridBinarizer(src)));
                onScanned(r.getText());
            } catch (Exception e) {
                Toast.makeText(this, "图里没有识别到二维码/条形码", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "读取图片失败", Toast.LENGTH_SHORT).show();
        }
    }

    /** 取景框：四个白色直角 + 半透明外部遮罩。 */
    private static class FrameView extends android.view.View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        FrameView(android.content.Context c) { super(c); }

        @Override protected void onDraw(android.graphics.Canvas cv) {
            int w = getWidth(), h = getHeight();
            float side = Math.min(w, h * 0.62f);
            float left = (w - side) / 2f;
            float top = (h - side) / 2f - h * 0.06f;
            float right = left + side, bottom = top + side;
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(0x33000000);
            cv.drawRect(0, 0, w, top, p);
            cv.drawRect(0, bottom, w, h, p);
            cv.drawRect(0, top, left, bottom, p);
            cv.drawRect(right, top, w, bottom, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dp(getContext(), 3));
            p.setColor(0xFFFFFFFF);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            float len = side * 0.18f;
            cv.drawLine(left, top, left + len, top, p);
            cv.drawLine(left, top, left, top + len, p);
            cv.drawLine(right, top, right - len, top, p);
            cv.drawLine(right, top, right, top + len, p);
            cv.drawLine(left, bottom, left + len, bottom, p);
            cv.drawLine(left, bottom, left, bottom - len, p);
            cv.drawLine(right, bottom, right - len, bottom, p);
            cv.drawLine(right, bottom, right, bottom - len, p);
        }
    }
}

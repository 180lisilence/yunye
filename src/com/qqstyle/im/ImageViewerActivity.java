package com.qqstyle.im;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.MediaUtil;

/** 图片全屏查看：双指缩放、拖动、长按保存到相册。 */
public class ImageViewerActivity extends Activity {

    private ImageView iv;
    private Matrix matrix = new Matrix();
    private float scale = 1f, dx = 0f, dy = 0f;
    private float lastX, lastY;
    private Bitmap bmp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.MATRIX);
        root.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView tip = new TextView(this);
        tip.setText("双指缩放 · 长按保存 · 点空白退出");
        tip.setTextSize(11);
        tip.setTextColor(0x99FFFFFF);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        tp.bottomMargin = 40;
        root.addView(tip, tp);
        setContentView(root);

        final String url = getIntent().getStringExtra("url");
        final float[] lastDist = new float[]{0f};
        final ScaleGestureDetector sd = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(ScaleGestureDetector d) {
                        float f = d.getScaleFactor();
                        scale = Math.max(0.5f, Math.min(5f, scale * f));
                        apply();
                        return true;
                    }
                });

        iv.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                sd.onTouchEvent(e);
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        lastX = e.getX(); lastY = e.getY();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (e.getPointerCount() == 1 && !sd.isInProgress()) {
                            dx += e.getX() - lastX; dy += e.getY() - lastY;
                            lastX = e.getX(); lastY = e.getY();
                            apply();
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        if (Math.abs(e.getX() - lastX) < 8 && Math.abs(e.getY() - lastY) < 8) finish();
                        break;
                }
                return true;
            }
        });

        iv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (bmp == null) return false;
                try {
                    MediaStore.Images.Media.insertImage(getContentResolver(), bmp, "yunye_" + System.currentTimeMillis(), "云烨图片");
                    Toast.makeText(ImageViewerActivity.this, "已保存到相册", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(ImageViewerActivity.this, "保存失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });

        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                final Bitmap lb = MediaUtil.loadImage(url, 1600);
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (lb == null) {
                            Toast.makeText(ImageViewerActivity.this, "图片加载失败", Toast.LENGTH_SHORT).show();
                            finish();
                            return;
                        }
                        bmp = lb;
                        iv.setImageBitmap(lb);
                        int vw = getResources().getDisplayMetrics().widthPixels;
                        int vh = getResources().getDisplayMetrics().heightPixels;
                        float fit = Math.min((float) vw / lb.getWidth(), (float) vh / lb.getHeight());
                        scale = fit;
                        dx = (vw - lb.getWidth() * fit) / 2f;
                        dy = (vh - lb.getHeight() * fit) / 2f;
                        apply();
                    }
                });
            }
        }, "yunye-viewer").start();
    }

    private void apply() {
        matrix.setScale(scale, scale);
        matrix.postTranslate(dx, dy);
        iv.setImageMatrix(matrix);
    }
}

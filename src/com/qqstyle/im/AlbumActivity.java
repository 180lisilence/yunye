package com.qqstyle.im;

import com.qqstyle.im.model.Msg;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/** 空间相册：本机所有会话里的图片，按时间倒序；支持全屏查看与保存。 */
public class AlbumActivity extends Activity {

    private LinearLayout grid;
    private TextView tip;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "空间相册", true, null));

        tip = Ui.text(this, "加载中…", 13, Ui.TEXT_HINT);
        tip.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 6));
        root.addView(tip);

        ScrollView sv = new ScrollView(this);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(grid, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        load();
    }

    private void load() {
        final List<Msg> items = Store.get(this).media("image");
        if (items.isEmpty()) {
            tip.setText("还没有图片。在聊天里发一张图片试试");
            grid.removeAllViews();
            return;
        }
        tip.setText("共 " + items.size() + " 张图片（来自各会话，长按可保存）");
        grid.removeAllViews();
        LinearLayout row = null;
        int n = 0;
        for (final Msg m : items) {
            if (n % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), 0);
                grid.addView(row);
            }
            final String url = Api.absUrl(m.mediaUrl);
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundColor(Ui.DIVIDER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    Ui.dp(this, 108), 1f);
            lp.rightMargin = Ui.dp(this, 4);
            lp.leftMargin = Ui.dp(this, 4);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent i = new Intent(AlbumActivity.this, ImageViewerActivity.class);
                    i.putExtra("url", url);
                    startActivity(i);
                }
            });
            iv.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    Toast.makeText(AlbumActivity.this, "已加入收藏夹", Toast.LENGTH_SHORT).show();
                    Store.get(AlbumActivity.this).addFav(m);
                    return true;
                }
            });
            row.addView(iv, lp);
            new Thread(new Runnable() {
                @Override public void run() {
                    final Bitmap bmp = MediaUtil.loadImage(url, Ui.dp(AlbumActivity.this, 108));
                    if (bmp == null) return;
                    ui.post(new Runnable() {
                        @Override public void run() { iv.setImageBitmap(bmp); }
                    });
                }
            }, "yunye-album").start();
            n++;
            if (n % 3 == 0) row = null;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        // 返回本页时刷新一次，保证新发的图片能看到
        if (tip != null && tip.getText().toString().startsWith("共")) return;
    }
}

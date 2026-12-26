package com.qqstyle.im;

import com.qqstyle.im.model.Msg;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 我的收藏：聊天里长按「收藏」的消息，保存在本机。 */
public class FavoritesActivity extends Activity {

    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);

        TextView clear = Ui.text(this, "清空", 13, 0xFFFFFFFF);
        clear.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.dialog(FavoritesActivity.this).setTitle("清空收藏")
                        .setMessage("删除本机全部收藏内容？")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                Store.get(FavoritesActivity.this).clearFavs();
                                render();
                                new Thread(new Runnable() {
                                    @Override public void run() {
                                        try { Api.favClear(FavoritesActivity.this); } catch (Exception ignored) { }
                                    }
                                }, "yunye-favclear").start();
                            }
                        }).show();
            }
        });
        root.addView(Ui.titleBar(this, "我的收藏", true, clear));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
        syncFromCloud();
    }

    /** 首次进入时从云端拉取收藏（本机为空才拉，避免覆盖本地新增）。 */
    private void syncFromCloud() {
        if (Store.get(this).favs().size() > 0) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONArray arr = Api.favs(FavoritesActivity.this);
                    if (arr == null || arr.length() == 0) return;
                    for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject o = arr.getJSONObject(i);
                        Msg m = new Msg();
                        m.conv = o.optLong("conv");
                        m.senderName = o.optString("sender");
                        m.body = o.optString("body");
                        m.mediaUrl = o.optString("media");
                        m.kind = o.optString("kind", "text");
                        m.at = o.optLong("at", System.currentTimeMillis());
                        m.mine = false;
                        Store.get(FavoritesActivity.this).addFav(m);
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() { render(); }
                    });
                } catch (Exception ignored) { }
            }
        }, "yunye-favsync").start();
    }

    /** 大小标注：图片收藏给个体积参考，避免只看到“[图片]”。 */
    private String sizeText(long size) {
        if (size <= 0) return "";
        if (size < 1024) return " · " + size + " B";
        if (size < 1024 * 1024) return String.format(Locale.CHINA, " · %.1f KB", size / 1024f);
        return String.format(Locale.CHINA, " · %.1f MB", size / (1024f * 1024f));
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        List<Msg> favs = Store.get(this).favs();
        if (favs.isEmpty()) {
            list.addView(Ui.empty(this, Ui.Ico.STAR, "还没有收藏", "在聊天里长按消息 → 收藏，换设备也能看到"));
            return;
        }
        for (final Msg m : favs) {
            String label = m.kind.equals("image") ? "[图片]" : (m.kind.equals("file") ? "[文件]" : (m.kind.equals("voice") ? "[语音]" : ""));
            LinearLayout r = new LinearLayout(this);
            if (m.kind.equals("image") && m.mediaUrl != null) {
                // 图片收藏给缩略图 + 大小，纯文字“[图片]”看不出收藏了什么
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setBackgroundColor(Ui.CARD_BG);
                r.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
                final android.widget.ImageView thumb = new android.widget.ImageView(this);
                thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                thumb.setBackground(Ui.round(Ui.blend(Ui.CARD_BG, Ui.DIVIDER, 0.6f), Ui.dp(this, 6)));
                r.addView(thumb, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56)));
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams clp = Ui.lpw(1);
                clp.leftMargin = Ui.dp(this, 12);
                col.addView(Ui.text(this, (m.senderName == null ? "" : m.senderName) + "  " + label + sizeText(m.mediaSize),
                        12, Ui.TEXT_SUB));
                col.addView(Ui.text(this, new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(m.at)),
                        11, Ui.TEXT_HINT));
                r.addView(col, clp);
                final String url = Api.absUrl(m.mediaUrl);
                new Thread(new Runnable() {
                    @Override public void run() {
                        final android.graphics.Bitmap bmp = MediaUtil.loadImage(url, 160);
                        if (bmp == null) return;
                        runOnUiThread(new Runnable() {
                            @Override public void run() { thumb.setImageBitmap(bmp); }
                        });
                    }
                }, "yunye-favthumb").start();
            } else {
                r.setOrientation(LinearLayout.VERTICAL);
                r.setBackgroundColor(Ui.CARD_BG);
                r.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
                r.addView(Ui.text(this, (m.senderName == null ? "" : m.senderName) + "  " + label, 12, Ui.TEXT_SUB));
                if (m.body != null && m.body.length() > 0) {
                    TextView body = Ui.text(this, m.body, 14.5f, Ui.TEXT_MAIN);
                    body.setPadding(0, Ui.dp(this, 4), 0, 0);
                    r.addView(body);
                }
                r.addView(Ui.text(this, new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(m.at)),
                        11, Ui.TEXT_HINT));
            }
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (m.kind.equals("image") && m.mediaUrl != null) {
                        Intent i = new Intent(FavoritesActivity.this, ImageViewerActivity.class);
                        i.putExtra("url", Api.absUrl(m.mediaUrl));
                        startActivity(i);
                    } else if (m.conv > 0) {
                        Intent i = new Intent(FavoritesActivity.this, ChatActivity.class);
                        i.putExtra("convId", m.conv);
                        startActivity(i);
                    }
                }
            });
            list.addView(r);
            list.addView(Ui.space(this, 1));
        }
        TextView hint = Ui.text(this, "共 " + favs.size() + " 条收藏", 12, Ui.TEXT_HINT);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        list.addView(hint);
    }
}

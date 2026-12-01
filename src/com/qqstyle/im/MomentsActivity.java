package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 动态（朋友圈）：发图文、点赞、评论。 */
public class MomentsActivity extends Activity {

    private LinearLayout feed;
    private Uri pendingImg;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.HEADER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "动态", true, null));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(Ui.CARD_BG);
        head.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        head.addView(new Ui.Avatar(this, Api.nickname(this), 0xFF3B7BFF, Ui.dp(this, 40)));
        TextView btn = Ui.boldText(this, "  发布新动态", 14, Ui.BLUE);
        head.addView(btn, Ui.lpw(1));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { compose(); }
        });
        root.addView(head);
        root.addView(Ui.divider(this));

        ScrollView sv = new ScrollView(this);
        feed = new LinearLayout(this);
        feed.setOrientation(LinearLayout.VERTICAL);
        sv.addView(feed, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        load();
        if (getIntent().getBooleanExtra("compose", false)) {
            ui.postDelayed(new Runnable() {
                @Override public void run() { compose(); }
            }, 400);
        }
    }

    private void load() {
        feed.removeAllViews();
        feed.addView(Ui.text(this, "加载中…", 13, Ui.TEXT_HINT));
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final JSONArray arr = Api.moments(MomentsActivity.this);
                    ui.post(new Runnable() {
                        @Override public void run() { render(arr); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            feed.removeAllViews();
                            feed.addView(Ui.text(MomentsActivity.this, msg, 13, Ui.TEXT_HINT));
                        }
                    });
                }
            }
        }, "yunye-moments").start();
    }

    private void render(JSONArray arr) {
        feed.removeAllViews();
        if (arr == null || arr.length() == 0) {
            feed.addView(Ui.empty(this, Ui.Ico.MOMENT, "还没有动态", "点右上角发布第一条，记录此刻"));
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                feed.addView(card(arr.getJSONObject(i)));
                feed.addView(Ui.divider(this));
            } catch (Exception ignored) { }
        }
    }

    private View card(final JSONObject m) {
        final long id = m.optLong("id");
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(Ui.CARD_BG);
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Ui.Avatar(this, m.optString("name"), m.optInt("color", 0xFF12B7F5), Ui.dp(this, 40)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.boldText(this, m.optString("name"), 14.5f, Ui.BLUE));
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(m.optLong("at")));
        col.addView(Ui.text(this, time, 11, Ui.TEXT_HINT));
        LinearLayout.LayoutParams cp = Ui.lpw(1);
        cp.leftMargin = Ui.dp(this, 10);
        top.addView(col, cp);
        c.addView(top);

        String body = m.optString("body");
        if (body.length() > 0) {
            TextView t = Ui.text(this, body, 15, Ui.TEXT_MAIN);
            t.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
            c.addView(t);
        }
        String img = m.optString("img", "");
        if (img.length() > 0) {
            final String url = Api.absUrl(img);
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setMinimumHeight(Ui.dp(this, 120));
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            iv.setLayoutParams(Ui.lp(Ui.dp(this, 200), Ui.dp(this, 120)));
            iv.setBackground(Ui.round(Ui.blend(Ui.CARD_BG, Ui.TEXT_HINT, 0.10f), Ui.dp(this, 6)));
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent i = new Intent(MomentsActivity.this, ImageViewerActivity.class);
                    i.putExtra("url", url);
                    startActivity(i);
                }
            });
            new Thread(new Runnable() {
                @Override public void run() {
                    final android.graphics.Bitmap bmp = MediaUtil.loadImage(url, 500);
                    if (bmp == null) return;
                    ui.post(new Runnable() {
                        @Override public void run() {
                            iv.setImageBitmap(bmp);
                            int w = bmp.getWidth();
                            int vw = Ui.dp(MomentsActivity.this, 200);
                            int vh = (int) (vw * bmp.getHeight() / (float) w);
                            if (vh > Ui.dp(MomentsActivity.this, 300)) vh = Ui.dp(MomentsActivity.this, 300);
                            iv.setLayoutParams(Ui.lp(vw, vh));
                        }
                    });
                }
            }, "yunye-mimg").start();
            c.addView(iv);
        }

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, Ui.dp(this, 8), 0, 0);
        final TextView like = Ui.text(this, (m.optBoolean("liked") ? "❤ " : "♡ ") + m.optInt("likes"), 13,
                m.optBoolean("liked") ? Ui.UNREAD : Ui.TEXT_SUB);
        like.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        like.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            final boolean liked = Api.likeMoment(MomentsActivity.this, id);
                            ui.post(new Runnable() {
                                @Override public void run() { load(); }
                            });
                        } catch (Exception e) {
                            ui.post(new Runnable() {
                                @Override public void run() { Toast.makeText(MomentsActivity.this, Api.friendly(e), Toast.LENGTH_SHORT).show(); }
                            });
                        }
                    }
                }, "yunye-like").start();
            }
        });
        bar.addView(like);
        TextView cm = Ui.text(this, "💬 " + m.optInt("comments"), 13, Ui.TEXT_SUB);
        cm.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        cm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showComments(id); }
        });
        bar.addView(cm);
        if (m.optBoolean("mine")) {
            TextView del = Ui.text(this, "删除", 12, Ui.TEXT_HINT);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Toast.makeText(MomentsActivity.this, "删除动态待下一版", Toast.LENGTH_SHORT).show();
                }
            });
            View spacer = new View(this);
            bar.addView(spacer, Ui.lpw(1));
            bar.addView(del);
        }
        c.addView(bar);
        return c;
    }

    private void showComments(final long mid) {
        new Thread(new Runnable() {
            @Override public void run() {
                String title = "评论";
                final StringBuilder sb = new StringBuilder();
                try {
                    JSONArray arr = Api.momentComments(MomentsActivity.this, mid);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        sb.append(o.optString("name")).append("：").append(o.optString("body")).append("\n");
                    }
                } catch (Exception e) {
                    sb.append(Api.friendly(e));
                }
                final String text = sb.length() == 0 ? "还没有评论，来抢沙发" : sb.toString();
                ui.post(new Runnable() {
                    @Override public void run() {
                        final EditText e = new EditText(MomentsActivity.this);
                        e.setHint("写条评论…");
                        e.setInputType(InputType.TYPE_CLASS_TEXT);
                        Ui.dialog(MomentsActivity.this)
                                .setTitle("评论")
                                .setMessage(text)
                                .setView(e)
                                .setPositiveButton("发送", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int w) {
                                        final String body = e.getText().toString().trim();
                                        if (body.length() == 0) return;
                                        new Thread(new Runnable() {
                                            @Override public void run() {
                                                try {
                                                    Api.commentMoment(MomentsActivity.this, mid, body);
                                                    ui.post(new Runnable() {
                                                        @Override public void run() { load(); }
                                                    });
                                                } catch (Exception ex) {
                                                    ui.post(new Runnable() {
                                                        @Override public void run() { Toast.makeText(MomentsActivity.this, Api.friendly(ex), Toast.LENGTH_SHORT).show(); }
                                                    });
                                                }
                                            }
                                        }, "yunye-cmt").start();
                                    }
                                })
                                .setNegativeButton("关闭", null)
                                .show();
                    }
                });
            }
        }, "yunye-cmts").start();
    }

    private void compose() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final EditText e = new EditText(this);
        e.setHint("此刻的想法…");
        e.setMinLines(3);
        box.addView(e);
        final TextView pic = Ui.text(this, pendingImg == null ? "＋ 添加图片" : "已选图片（点击更换）", 13, Ui.BLUE);
        pic.setPadding(0, Ui.dp(this, 8), 0, 0);
        pic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                startActivityForResult(i, 3001);
            }
        });
        box.addView(pic);
        Ui.dialog(this).setTitle("发布动态").setView(box)
                .setPositiveButton("发布", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final String body = e.getText().toString().trim();
                        final Uri u = pendingImg;
                        if (body.length() == 0 && u == null) return;
                        publish(body, u);
                        pendingImg = null;
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void publish(final String body, final Uri img) {
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                try {
                    String imgUrl = null;
                    if (img != null) {
                        byte[] bytes = MediaUtil.readBytes(MomentsActivity.this, img);
                        JSONObject o = Api.upload(MomentsActivity.this, bytes, "moment.jpg", "image");
                        imgUrl = o.optString("url");
                    }
                    Api.postMoment(MomentsActivity.this, body, imgUrl);
                    tip = "已发布";
                } catch (Exception e) {
                    tip = "发布失败：" + Api.friendly(e);
                }
                final String t = tip;
                ui.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MomentsActivity.this, t, Toast.LENGTH_SHORT).show();
                        load();
                    }
                });
            }
        }, "yunye-post").start();
    }
    @Override protected void onActivityResult(int req, int r, Intent data) {
        super.onActivityResult(req, r, data);
        if (req == 3001 && r == RESULT_OK && data != null && data.getData() != null) {
            pendingImg = data.getData();
            compose();
        }
    }
}
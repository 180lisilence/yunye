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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 动态（朋友圈）：发图文（最多 9 图九宫格）、点赞、评论。 */
public class MomentsActivity extends Activity {

    private LinearLayout feed;
    private List<Uri> pendingImgs = new ArrayList<Uri>();
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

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
        final LinearLayout c = new LinearLayout(this);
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
        String img = cleanImg(m.optString("img", ""));
        JSONArray imgs = m.optJSONArray("imgs");
        List<String> urls = new ArrayList<String>();
        if (imgs != null) {
            for (int i = 0; i < imgs.length(); i++) {
                String s = cleanImg(imgs.optString(i, ""));
                if (s.length() > 0) urls.add(s);
            }
        }
        if (urls.isEmpty() && img.length() > 0) urls.add(img);
        if (urls.size() == 1) {
            final String url = Api.absUrl(urls.get(0));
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
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (bmp == null) { c.removeView(iv); return; }
                            iv.setImageBitmap(bmp);
                            int w = bmp.getWidth();
                            int vw = Ui.dp(MomentsActivity.this, 200);
                            int full = (int) (vw * bmp.getHeight() / (float) w);
                            int cap = Ui.dp(MomentsActivity.this, 300);
                            // 长图（超过 2.4 倍宽）只显示上段，避免整体压缩成一条模糊色带
                            boolean tall = full > cap * 2.4f;
                            int vh = tall ? (int) (cap * 1.5f) : Math.min(full, cap);
                            iv.setLayoutParams(Ui.lp(vw, vh));
                            if (tall) {
                                iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                                TextView hint = Ui.text(MomentsActivity.this, "长图 · 点图查看全图 ›", 11.5f, Ui.BLUE);
                                hint.setPadding(0, Ui.dp(MomentsActivity.this, 4), 0, Ui.dp(MomentsActivity.this, 2));
                                hint.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        Intent i = new Intent(MomentsActivity.this, ImageViewerActivity.class);
                                        i.putExtra("url", url);
                                        startActivity(i);
                                    }
                                });
                                c.addView(hint);
                            }
                        }
                    });
                }
            }, "yunye-mimg").start();
            c.addView(iv);
        } else if (urls.size() > 1) {
            c.addView(buildImageGrid(urls));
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
            // 删除收进右侧「⋯」里，避免主操作区里误触；弹窗里再用红字强调风险
            TextView more = Ui.text(this, "⋯", 18, Ui.TEXT_SUB);
            more.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2));
            more.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    new android.app.AlertDialog.Builder(MomentsActivity.this)
                            .setTitle("这条动态")
                            .setItems(new String[]{"删除这条动态"}, new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int which) {
                                    confirmDelete(id);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                }
            });
            View spacer = new View(this);
            bar.addView(spacer, Ui.lpw(1));
            bar.addView(more);
        }
        c.addView(bar);
        return c;
    }

    /** 删除二次确认：红色确认按钮，避免误删。 */
    private void confirmDelete(final long mid) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("删除动态")
                .setMessage("删除后点赞与评论一并清除，不可恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    Api.deleteMoment(MomentsActivity.this, mid);
                                    ui.post(new Runnable() {
                                        @Override public void run() { load(); }
                                    });
                                } catch (Exception e) {
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            Toast.makeText(MomentsActivity.this, Api.friendly(e), Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                }
                            }
                        }, "yunye-delmoment").start();
                    }
                })
                .show();
    }

    /** 九宫格：3 列，按可选数量自动换行。 */
    private View buildImageGrid(List<String> urls) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 2));
        final int cell = Ui.dp(this, 96);
        final int gap = Ui.dp(this, 4);
        int n = Math.min(urls.size(), 9);
        for (int start = 0; start < n; start += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = start; i < Math.min(start + 3, n); i++) {
                final String url = Api.absUrl(urls.get(i));
                android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(Ui.round(Ui.blend(Ui.CARD_BG, Ui.TEXT_HINT, 0.10f), Ui.dp(this, 4)));
                LinearLayout.LayoutParams lp = Ui.lp(cell, cell);
                lp.rightMargin = gap;
                lp.bottomMargin = gap;
                iv.setLayoutParams(lp);
                iv.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Intent i = new Intent(MomentsActivity.this, ImageViewerActivity.class);
                        i.putExtra("url", url);
                        startActivity(i);
                    }
                });
                new Thread(new Runnable() {
                    @Override public void run() {
                        final android.graphics.Bitmap bmp = MediaUtil.loadImage(url, 240);
                        ui.post(new Runnable() {
                            @Override public void run() {
                                if (bmp == null) { row.removeView(iv); return; }
                                iv.setImageBitmap(bmp);
                            }
                        });
                    }
                }, "yunye-grid").start();
                row.addView(iv);
            }
            grid.addView(row);
        }
        return grid;
    }

    /** 规范化动态图片地址：剔除 JSON null 被 optString 转成的 "null"/"undefined" 与空白，避免无图动态挂出空白占位框。 */
    private static String cleanImg(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() == 0 || "null".equalsIgnoreCase(s) || "undefined".equalsIgnoreCase(s)) return "";
        return s;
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
        final String label = pendingImgs.isEmpty()
                ? "＋ 添加图片（最多 9 张）"
                : "已选 " + pendingImgs.size() + " 张，点击继续添加";
        final TextView pic = Ui.text(this, label, 13, Ui.BLUE);
        pic.setPadding(0, Ui.dp(this, 8), 0, 0);
        pic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pendingImgs.size() >= 9) {
                    Toast.makeText(MomentsActivity.this, "最多 9 张", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(i, 3001);
            }
        });
        box.addView(pic);
        if (!pendingImgs.isEmpty()) {
            TextView clear = Ui.text(this, "清空已选", 12, Ui.TEXT_HINT);
            clear.setPadding(0, Ui.dp(this, 6), 0, 0);
            clear.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pendingImgs.clear();
                    compose();
                }
            });
            box.addView(clear);
        }
        Ui.dialog(this).setTitle("发布动态").setView(box)
                .setPositiveButton("发布", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final String body = e.getText().toString().trim();
                        final List<Uri> pics = new ArrayList<Uri>(pendingImgs);
                        if (body.length() == 0 && pics.isEmpty()) return;
                        publish(body, pics);
                        pendingImgs = new ArrayList<Uri>();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void publish(final String body, final List<Uri> pics) {
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                try {
                    JSONArray imgs = new JSONArray();
                    String first = null;
                    for (Uri u : pics) {
                        byte[] bytes = MediaUtil.readBytes(MomentsActivity.this, u);
                        JSONObject o = Api.upload(MomentsActivity.this, bytes,
                                "moment_" + System.currentTimeMillis() + ".jpg", "image");
                        String url = o.optString("url");
                        if (url != null && url.length() > 0) {
                            if (first == null) first = url;
                            imgs.put(url);
                        }
                    }
                    Api.postMoment(MomentsActivity.this, body, first, imgs);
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
        if (req == 3001 && r == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                android.content.ClipData cd = data.getClipData();
                for (int i = 0; i < cd.getItemCount() && pendingImgs.size() < 9; i++) {
                    Uri u = cd.getItemAt(i).getUri();
                    if (u != null) pendingImgs.add(u);
                }
            } else if (data.getData() != null && pendingImgs.size() < 9) {
                pendingImgs.add(data.getData());
            }
            compose();
        }
    }
}
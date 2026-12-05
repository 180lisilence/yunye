package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 群设置：公告、成员、邀请/移出、改名、退群。 */
public class GroupActivity extends Activity {

    private long conv;
    private JSONObject info;
    private LinearLayout body;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int uploadKind = 1;
    private String memberFilter = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());
        conv = getIntent().getLongExtra("convId", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "群设置", true, null));

        ScrollView sv = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        load();
    }

    private void load() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final JSONObject o = Api.groupInfo(GroupActivity.this, conv);
                    ui.post(new Runnable() {
                        @Override public void run() { info = o; render(); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            body.addView(Ui.text(GroupActivity.this, msg, 13, Ui.TEXT_HINT));
                        }
                    });
                }
            }
        }, "yunye-ginfo").start();
    }

    private LinearLayout actionRow(String label, View.OnClickListener l) {
        LinearLayout r = Widgets.row(this);
        r.addView(Ui.text(this, label, 15.5f, Ui.TEXT_MAIN));
        LinearLayout.LayoutParams tip = Ui.lpw(1);
        r.addView(new View(this), tip);
        r.addView(Ui.text(this, "›", 20, Ui.TEXT_HINT));
        r.setOnClickListener(l);
        return r;
    }

    private void render() {
        body.removeAllViews();
        boolean owner = info.optLong("owner") == Api.uid(this);
        String name = info.optString("name");
        String ann = info.optString("announce", "");
        JSONArray mem = info.optJSONArray("members");

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(Ui.CARD_BG);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        int count = mem == null ? 0 : mem.length();
        head.addView(new Ui.Avatar(this, name, Ui.BLUE, Ui.dp(this, 56), true));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = Ui.boldText(this, name, 18, Ui.TEXT_MAIN);
        nameRow.addView(n);
        if (owner) {
            TextView ren = Ui.text(this, "  改群名", 12, Ui.BLUE);
            ren.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
            ren.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editName(); }
            });
            nameRow.addView(ren);
        }
        LinearLayout.LayoutParams nrp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nrp.topMargin = Ui.dp(this, 10);
        head.addView(nameRow, nrp);
        TextView cnt = Ui.text(this, count + " 位成员", 12, Ui.TEXT_HINT);
        LinearLayout.LayoutParams cp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = Ui.dp(this, 4);
        head.addView(cnt, cp);
        body.addView(head);
        body.addView(Ui.divider(this));

        /* 公告卡 */
        LinearLayout annBox = new LinearLayout(this);
        annBox.setOrientation(LinearLayout.VERTICAL);
        annBox.setBackgroundColor(Ui.CARD_BG);
        annBox.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        TextView ah = Ui.text(this, "群公告" + (owner ? "（点此编辑）" : ""), 13, Ui.TEXT_SUB);
        annBox.addView(ah);
        TextView av = Ui.text(this, ann.length() == 0 ? "暂无公告" : ann, 14,
                ann.length() == 0 ? Ui.TEXT_HINT : Ui.TEXT_MAIN);
        LinearLayout.LayoutParams avp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        avp.topMargin = Ui.dp(this, 6);
        annBox.addView(av, avp);
        annBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editAnnounce(); }
        });
        body.addView(annBox);
        body.addView(Ui.space(this, 10));
        LinearLayout menuCard = new LinearLayout(this);
        menuCard.setOrientation(LinearLayout.VERTICAL);
        menuCard.setBackgroundColor(Ui.CARD_BG);
        menuCard.addView(actionRow("群文件", new View.OnClickListener() {
            @Override public void onClick(View v) { mediaList("file"); }
        }));
        menuCard.addView(Ui.divider(this));
        menuCard.addView(actionRow("群相册", new View.OnClickListener() {
            @Override public void onClick(View v) { mediaList("image"); }
        }));
        if (owner) {
            menuCard.addView(Ui.divider(this));
            menuCard.addView(actionRow("＋ 邀请好友入群", new View.OnClickListener() {
                @Override public void onClick(View v) { invite(); }
            }));
        }
        body.addView(menuCard);
        body.addView(Ui.space(this, 10));

        /* 成员列表 */
        TextView mh = Ui.text(this, "群成员（" + count + "）" + (count > 0 ? "  ·  长按成员可禁言/移出/转让" : ""), 13, Ui.TEXT_SUB);
        mh.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 6));
        body.addView(mh);
        if (count > 8) {
            EditText find = new EditText(this);
            find.setHint("搜索成员昵称 / 云烨号");
            find.setTextSize(13);
            find.setSingleLine(true);
            find.setTextColor(Ui.TEXT_MAIN);
            find.setHintTextColor(Ui.TEXT_HINT);
            find.setBackground(Ui.roundStroke(Ui.CARD_BG, Ui.dp(this, 16), Ui.DIVIDER, Ui.dp(this, 1)));
            find.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            find.setText(memberFilter);
            find.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void afterTextChanged(android.text.Editable e) {
                    String v = e.toString().trim();
                    if (!v.equals(memberFilter)) { memberFilter = v; render(); }
                }
            });
            LinearLayout.LayoutParams fp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
            fp.leftMargin = Ui.dp(this, 16);
            fp.rightMargin = Ui.dp(this, 16);
            fp.bottomMargin = Ui.dp(this, 6);
            body.addView(find, fp);
        }
        if (mem != null) {
            for (int i = 0; i < mem.length(); i++) {
                try {
                    final JSONObject m = mem.getJSONObject(i);
                    final long uid = m.optLong("id");
                    final String nm = m.optString("name");
                    if (memberFilter.length() > 0) {
                        String acc2 = m.optString("account");
                        if (!nm.contains(memberFilter) && !acc2.contains(memberFilter)) continue;
                    }
                    LinearLayout r = Widgets.row(this);
                    r.addView(new Ui.Avatar(this, nm, Ui.BLUE, Ui.dp(this, 40)));
                    LinearLayout mid = new LinearLayout(this);
                    mid.setOrientation(LinearLayout.VERTICAL);
                    mid.addView(Ui.text(this, nm + (uid == Api.uid(this) ? "（我）" : ""), 15.5f, Ui.TEXT_MAIN));
                    mid.addView(Ui.text(this, "云烨号：" + m.optString("account")
                            + (uid == info.optLong("owner") ? " · 群主" : ""), 11, Ui.TEXT_HINT));
                    LinearLayout.LayoutParams tp = Ui.lpw(1);
                    tp.leftMargin = Ui.dp(this, 12);
                    r.addView(mid, tp);
                    if (owner && uid != Api.uid(this)) {
                        TextView kick = Ui.text(this, "移出", 12, Ui.UNREAD);
                        kick.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
                        r.addView(kick);
                        kick.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { confirmKick(uid, nm); }
                        });
                    }
                    r.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override public boolean onLongClick(View v) { memberActions(uid, nm); return true; }
                    });
                    body.addView(r);
                    body.addView(Ui.divider(this));
                } catch (Exception ignored) { }
            }
        }

        body.addView(Ui.space(this, 10));
        LinearLayout quit = new LinearLayout(this);
        quit.setGravity(Gravity.CENTER);
        TextView qt = Ui.text(this, "退出群聊", 15.5f, Ui.UNREAD);
        quit.addView(qt);
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmLeave(); }
        });
        quit.setBackgroundColor(Ui.CARD_BG);
        LinearLayout.LayoutParams qp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        qp.topMargin = Ui.dp(this, 12);
        qp.bottomMargin = Ui.dp(this, 24);
        body.addView(quit, qp);
    }

    private void editName() {
        final EditText e = new EditText(this);
        e.setText(info.optString("name"));
        Ui.dialog(this).setTitle("修改群名称").setView(e)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final String nm = e.getText().toString().trim();
                        if (nm.length() == 0) return;
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try { Api.groupRename(GroupActivity.this, conv, nm); tip = "群名已修改"; }
                                catch (Exception ex) { tip = Api.friendly(ex); }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show();
                                        load();
                                    }
                                });
                            }
                        }, "yunye-rename").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void editAnnounce() {
        if (info.optLong("owner") != Api.uid(this)) return;
        final EditText e = new EditText(this);
        e.setText(info.optString("announce"));
        Ui.dialog(this).setTitle("群公告").setView(e)
                .setPositiveButton("发布", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final String txt = e.getText().toString().trim();
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try { Api.groupAnnounce(GroupActivity.this, conv, txt); tip = "公告已更新"; }
                                catch (Exception ex) { tip = Api.friendly(ex); }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show();
                                        load();
                                    }
                                });
                            }
                        }, "yunye-ann").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void invite() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final JSONArray fs = Api.friends(GroupActivity.this);
                    final JSONArray mem = info.optJSONArray("members");
                    final List<Long> inGroup = new ArrayList<Long>();
                    if (mem != null) for (int i = 0; i < mem.length(); i++) inGroup.add(Long.valueOf(mem.getJSONObject(i).optLong("id")));
                    final List<Long> ids = new ArrayList<Long>();
                    final List<String> names = new ArrayList<String>();
                    if (fs != null) for (int i = 0; i < fs.length(); i++) {
                        JSONObject f = fs.getJSONObject(i);
                        if (inGroup.contains(Long.valueOf(f.optLong("id")))) continue;
                        ids.add(Long.valueOf(f.optLong("id")));
                        names.add(f.optString("name"));
                    }
                    ui.post(new Runnable() {
                        @Override public void run() { showInviteDialog(ids, names); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(GroupActivity.this, msg, Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }, "yunye-invite").start();
    }

    private void showInviteDialog(final List<Long> ids, final List<String> names) {
        if (ids.isEmpty()) { Toast.makeText(this, "没有可邀请的好友", Toast.LENGTH_SHORT).show(); return; }
        final boolean[] checked = new boolean[ids.size()];
        Ui.dialog(this).setTitle("选择要邀请的好友")
                .setMultiChoiceItems(names.toArray(new String[0]), checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override public void onClick(DialogInterface d, int which, boolean on) { checked[which] = on; }
                        })
                .setPositiveButton("邀请", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final List<Long> pick = new ArrayList<Long>();
                        for (int i = 0; i < checked.length; i++) if (checked[i]) pick.add(ids.get(i));
                        if (pick.isEmpty()) return;
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try { Api.groupInvite(GroupActivity.this, conv, pick); tip = "已发送邀请"; }
                                catch (Exception ex) { tip = Api.friendly(ex); }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show();
                                        load();
                                    }
                                });
                            }
                        }, "yunye-inv").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void confirmKick(final long uid, String nm) {
        Ui.dialog(this).setTitle("移出成员").setMessage("确定将「" + nm + "」移出群聊？")
                .setPositiveButton("移出", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try { Api.groupKick(GroupActivity.this, conv, uid); tip = "已移出"; }
                                catch (Exception ex) { tip = Api.friendly(ex); }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show();
                                        load();
                                    }
                                });
                            }
                        }, "yunye-kick").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void confirmLeave() {
        Ui.dialog(this).setTitle("退出群聊").setMessage("退出后将不再接收该群消息，确定退出？")
                .setPositiveButton("退出", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try {
                                    Api.groupLeave(GroupActivity.this, conv);
                                    tip = "已退出群聊";
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            Toast.makeText(GroupActivity.this, tip, Toast.LENGTH_SHORT).show();
                                            finish();
                                        }
                                    });
                                } catch (Exception ex) {
                                    final String t = Api.friendly(ex);
                                    ui.post(new Runnable() {
                                        @Override public void run() { Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show(); }
                                    });
                                }
                            }
                        }, "yunye-leave").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void mediaList(final String kind) {
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                String[] items = new String[0];
                final List<String> urls = new ArrayList<String>();
                final List<String> names = new ArrayList<String>();
                try {
                    JSONArray arr = Api.groupMedia(GroupActivity.this, conv, kind);
                    if (arr != null) for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        urls.add(o.optString("url"));
                        names.add((kind.equals("image") ? "图片 " : "") + o.optString("name") + "  "
                                + new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
                                        .format(new java.util.Date(o.optLong("at"))));
                    }
                    items = names.toArray(new String[0]);
                } catch (Exception e) {
                    err = Api.friendly(e);
                }
                final String e2 = err;
                final String[] its = items;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (e2 != null) { Toast.makeText(GroupActivity.this, e2, Toast.LENGTH_SHORT).show(); return; }
                        if (its.length == 0) {
                            Ui.dialog(GroupActivity.this)
                                    .setTitle(kind.equals("image") ? "群相册还是空的" : "群文件还是空的")
                                    .setNegativeButton("关闭", null)
                                    .setPositiveButton("上传" + (kind.equals("image") ? "图片" : "文件"), new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface d, int w) { pickUpload(kind); }
                                    }).show();
                            return;
                        }
                        Ui.dialog(GroupActivity.this)
                                .setTitle(kind.equals("image") ? "群相册" : "群文件")
                                .setItems(its, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        String url = Api.absUrl(urls.get(which));
                                        if (kind.equals("image")) {
                                            Intent i = new Intent(GroupActivity.this, ImageViewerActivity.class);
                                            i.putExtra("url", url);
                                            startActivity(i);
                                        } else {
                                            android.app.DownloadManager dm = (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                                            android.net.Uri u = android.net.Uri.parse(url);
                                            android.app.DownloadManager.Request req = new android.app.DownloadManager.Request(u);
                                            req.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                                            req.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, urls.get(which).substring(urls.get(which).lastIndexOf('/') + 1));
                                            dm.enqueue(req);
                                            Toast.makeText(GroupActivity.this, "开始下载", Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                })
                                .setNeutralButton("上传" + (kind.equals("image") ? "图片" : "文件"), new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int w) { pickUpload(kind); }
                                })
                                .setNegativeButton("关闭", null).show();
                    }
                });
            }
        }, "yunye-gmedia").start();
    }

    private void memberActions(final long uid, final String nm) {
        if (uid == Api.uid(this)) {
            Toast.makeText(this, "这是你自己", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean owner = info.optLong("owner") == Api.uid(this);
        String[] acts = owner
                ? new String[]{"查看资料", "禁言 10 分钟", "禁言 1 小时", "解除禁言", "移出群聊", "转让群主"}
                : new String[]{"查看资料"};
        Ui.dialog(this).setTitle(nm).setItems(acts, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                if (which == 0) {
                    Intent i = new Intent(GroupActivity.this, ProfileActivity.class);
                    i.putExtra("convId", conv);
                    i.putExtra("name", nm);
                    startActivity(i);
                } else if (which == 1) mute(uid, nm, 10);
                else if (which == 2) mute(uid, nm, 60);
                else if (which == 3) mute(uid, nm, 0);
                else if (which == 4) confirmKick(uid, nm);
                else if (which == 5) transfer(uid, nm);
            }
        }).show();
    }

    private void mute(final long uid, final String nm, final int minutes) {
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                try {
                    Api.groupMute(GroupActivity.this, conv, uid, minutes);
                    tip = minutes == 0 ? "已解除禁言" : ("已禁言「" + nm + "」" + minutes + " 分钟");
                } catch (Exception e) {
                    tip = "操作失败：" + Api.friendly(e);
                }
                final String t = tip;
                ui.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show();
                        load();
                    }
                });
            }
        }, "yunye-mute").start();
    }

    private void transfer(final long uid, final String nm) {
        Ui.dialog(this).setTitle("转让群主")
                .setMessage("把群主转让给「" + nm + "」？转让后你将成为普通成员。")
                .setPositiveButton("转让", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try {
                                    Api.groupTransfer(GroupActivity.this, conv, uid);
                                    tip = "群主已转让";
                                } catch (Exception e) {
                                    tip = "转让失败：" + Api.friendly(e);
                                }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(GroupActivity.this, t, Toast.LENGTH_SHORT).show();
                                        load();
                                    }
                                });
                            }
                        }, "yunye-transfer").start();
                    }
                }).setNegativeButton("取消", null).show();
    }
    /** 选文件/图片并上传到群里（发一条媒体消息，群文件列表即从消息表读取）。 */
    private void pickUpload(String kind) {
        uploadKind = kind.equals("image") ? 2 : 1;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType(kind.equals("image") ? "image/*" : "*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, 301);
    }

    @Override protected void onActivityResult(int req, int rc, Intent data) {
        super.onActivityResult(req, rc, data);
        if (req != 301 || rc != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        final String kind = uploadKind == 2 ? "image" : "file";
        Toast.makeText(this, "上传中…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                try {
                    java.io.InputStream is = getContentResolver().openInputStream(uri);
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
                    is.close();
                    byte[] bytes = bo.toByteArray();
                    if (bytes.length > 28 * 1024 * 1024) throw new Exception("文件超过 28MB，换个小一点的");
                    String ext = kind.equals("image") ? ".jpg" : ".bin";
                    String name = "yunye-" + System.currentTimeMillis() + ext;
                    JSONObject up = Api.upload(GroupActivity.this, bytes, name, kind);
                    String url = up.optString("url");
                    Api.sendMedia(GroupActivity.this, conv, kind, name, url, name, bytes.length, 0,
                            "g" + System.currentTimeMillis());
                } catch (Exception e) {
                    err = Api.friendly(e);
                }
                final String e2 = err;
                ui.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(GroupActivity.this, e2 == null ? "已上传到群文件" : e2, Toast.LENGTH_SHORT).show();
                        if (e2 == null) mediaList(kind);
                    }
                });
            }
        }, "yunye-gupload").start();
    }
}
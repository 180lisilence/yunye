package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Db;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.data.ShareQQ;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 聊天页：文本/表情/图片(多选/拍摄)/文件/语音，支持长按菜单、撤回、重发、搜索、加载更早。 */
public class ChatActivity extends Activity implements Store.Listener {

    /** 其他成员各自的已读位置（uid -> lastId），用于「已读 / 已读 N 人」。 */
    private final java.util.Map<Long, Long> peerReads = new java.util.HashMap<Long, Long>();
    private final java.util.Set<Long> callPrompted = new java.util.HashSet<Long>();
    private long lastTypingAt = 0;
    private final android.os.Handler typingHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean typingPolling = false;
    private volatile boolean readsBusy = false;

    private static final int REQ_IMAGES = 1001;
    private static final int REQ_FILE = 1002;
    private static final int REQ_AUDIO_PERM = 1003;
    private static final int REQ_CAMERA = 1004;

    private LinearLayout msgBox, panel;
    private LinearLayout inputBar, rootView;
    private final java.util.Map<Long, Store.Msg> renderedMsgs = new java.util.HashMap<Long, Store.Msg>();
    private ScrollView sv;
    private EditText input;
    private TextView send, voiceHint, moreBtn;
    private long convId;
    private String name = "好友";
    private int color = 0xFF12B7F5;
    private boolean group;
    private Store store;
    private long renderedMax = 0;
    private int pageSize = 60;
    /** 进会话是否已从服务端补拉过历史（多端漫游：换设备/清缓存后云端历史不丢）。 */
    private boolean historySynced = false;
    private final List<String[]> pending = new ArrayList<String[]>();
    /** 未拿到回执的本地乐观消息，只活在内存里，渲染时接在历史消息之后。 */
    private final List<Store.Msg> optimistic = new ArrayList<Store.Msg>();
    /** 正在上传的图片/文件：先占位显示缩略图 + 进度条，传完才真正发送。 */
    private final List<UploadTask> uploads = new ArrayList<UploadTask>();
    /** 多选模式：长按任意气泡进入，点气泡勾选，底部条批量转发/删除。 */
    private boolean selecting = false;
    private final java.util.Set<Long> selectedIds = new java.util.HashSet<Long>();
    private LinearLayout selectBar;
    private TextView selCount;

    private static class UploadTask {
        long id;
        Uri uri;
        String kind;
        String name;
        String body;
        long size;
        int dur;
        int pct;
        int state;          // 1 上传中，2 上传失败
        byte[] bytes;
        View holder;        // 整个气泡行
        ProgressBar bar;
        TextView label;
        boolean busy;
    }
    private MediaPlayer player;
    private MediaRecorder recorder;
    private File recFile;
    private long recStart;
    private boolean recording;
    private Uri cameraUri;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        store = Store.get(this);
        convId = getIntent().getLongExtra("convId", 0);
        name = getIntent().getStringExtra("name");
        if (name == null) name = "好友";
        color = getIntent().getIntExtra("color", 0xFF12B7F5);
        group = getIntent().getBooleanExtra("group", false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.CHAT_BG);
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.titleBar(this, name, true, null);
        moreBtn = new TextView(this);
        moreBtn.setText("⋯");
        moreBtn.setTextSize(22);
        moreBtn.setTextColor(Color.WHITE);
        moreBtn.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 4), 0);
        bar.addView(moreBtn);
        TextView callBtn = Ui.text(this, "📞", 17, Color.WHITE);
        callBtn.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 4), 0);
        callBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickCall(); }
        });
        bar.removeView(moreBtn);
        bar.addView(callBtn);
        bar.addView(moreBtn);
        root.addView(bar);
        if (group) loadAnnounceBanner(root);

        sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        sv.addView(msgBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);

        LinearLayout bar2 = new LinearLayout(this);
        bar2.setOrientation(LinearLayout.HORIZONTAL);
        bar2.setGravity(Gravity.CENTER_VERTICAL);
        bar2.setBackgroundColor(Ui.CARD_BG);
        bar2.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        root.addView(bar2, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));
        inputBar = bar2;
        rootView = root;

        final Ui.Ico voice = new Ui.Ico(this, Ui.Ico.VOICE, Ui.dp(this, 24)).tint(0xFF444444);
        bar2.addView(voice);

        voiceHint = Ui.text(this, "", 14, Ui.BLUE);
        voiceHint.setVisibility(View.GONE);

        input = new EditText(this);
        input.setHint("输入消息");
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                long t = System.currentTimeMillis();
                if (t - lastTypingAt < 3000) return;
                if (e.toString().trim().length() == 0) return;
                lastTypingAt = t;
                new Thread(new Runnable() {
                    @Override public void run() {
                        try { Api.typing(ChatActivity.this, convId); } catch (Exception ignored) { }
                    }
                }, "yunye-typing").start();
            }
        });
        input.setTextSize(15);
        input.setHintTextColor(Ui.TEXT_HINT);
        input.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, Ui.BUBBLE_RADIUS + 10)));
        input.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        input.setSingleLine(false);
        input.setMaxLines(4);
        LinearLayout.LayoutParams ip = Ui.lpw(1);
        ip.leftMargin = Ui.dp(this, 6);
        ip.rightMargin = Ui.dp(this, 6);
        bar2.addView(input, ip);

        final Ui.Ico emoji = new Ui.Ico(this, Ui.Ico.EMOJI, Ui.dp(this, 24)).tint(0xFF444444);
        bar2.addView(emoji);
        final Ui.Ico plus = new Ui.Ico(this, Ui.Ico.PLUS, Ui.dp(this, 24)).tint(0xFF444444);
        LinearLayout.LayoutParams pp = Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24));
        pp.leftMargin = Ui.dp(this, 8);
        bar2.addView(plus, pp);

        send = Ui.boldText(this, "发送", 14, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 16)));
        send.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 30));
        sp.leftMargin = Ui.dp(this, 6);
        send.setVisibility(View.GONE);
        bar2.addView(send, sp);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Ui.CARD_BG);
        panel.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 10));
        panel.setVisibility(View.GONE);
        root.addView(panel, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                boolean has = s.toString().trim().length() > 0;
                send.setVisibility(has ? View.VISIBLE : View.GONE);
                emoji.setVisibility(has ? View.GONE : View.VISIBLE);
                plus.setVisibility(has ? View.GONE : View.VISIBLE);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = input.getText().toString().trim();
                if (t.length() == 0) return;
                pending.add(new String[]{t, String.valueOf(System.currentTimeMillis())});
                store.send(convId, t);
                input.setText("");
                com.qqstyle.im.data.Drafts.clear(ChatActivity.this, convId);
            }
        });
        emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEmojiPanel(); }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMorePanel(); }
        });
        voice.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleRecord(); }
        });
        moreBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showChatMenu(); }
        });

        setContentView(root);
        // 窗口是 edge-to-edge 绘制，底部输入栏会画到导航栏底下，导致"+"、表情、语音点不到：
        // 这里按系统底部 inset 让出导航栏高度，保证输入栏整体可点
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom = insets.getSystemWindowInsetBottom();
                if (v.getPaddingBottom() != bottom) v.setPadding(0, 0, 0, bottom);
                return insets;
            }
        });
        root.requestApplyInsets();
        root.post(new Runnable() {
            @Override public void run() {
                WindowInsets ins = root.getRootWindowInsets();
                if (ins != null && ins.getSystemWindowInsetBottom() > 0) {
                    root.setPadding(0, 0, 0, ins.getSystemWindowInsetBottom());
                }
            }
        });
        // 恢复上次没发出去的草稿（进来先清掉标记，出去没发再存回）
        String draft = com.qqstyle.im.data.Drafts.get(this, convId);
        if (draft.length() > 0) {
            input.setText(draft);
            input.setSelection(draft.length());
            com.qqstyle.im.data.Drafts.clear(this, convId);
        }
        store.setActiveConv(convId);
        store.markRead(convId);
        NotifyService.clearFor(this, convId);
        store.addListener(this);
        renderHistory();
    }

    private void showChatMenu() {
        String[] items = group ? new String[]{"搜索聊天记录", "查看群设置"} : new String[]{"搜索聊天记录", "查看资料"};
        Ui.dialog(this).setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                if (which == 0) searchChat();
                else {
                    Intent i = new Intent(ChatActivity.this, group ? GroupActivity.class : ProfileActivity.class);
                    i.putExtra("convId", convId);
                    i.putExtra("name", name);
                    i.putExtra("color", color);
                    i.putExtra("group", group);
                    startActivity(i);
                }
            }
        }).show();
    }

    private void searchChat() {
        final EditText e = new EditText(this);
        e.setHint("输入关键词，搜本会话记录");
        Ui.dialog(this).setTitle("搜索聊天记录").setView(e)
                .setPositiveButton("搜索", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String kw = e.getText().toString().trim();
                        if (kw.length() == 0) return;
                        showSearchResult(kw);
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void showSearchResult(String kw) {
        List<Store.Msg> found = Db.get(this).searchMsgs(convId, kw);
        if (found.isEmpty()) {
            Toast.makeText(this, "没有找到包含「" + kw + "」的消息", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] lines = new String[found.size()];
        for (int i = 0; i < found.size(); i++) {
            Store.Msg m = found.get(i);
            lines[i] = timeOf(m.at) + "  " + whoName(m) + "：" + m.preview();
        }
        Ui.dialog(this).setTitle("共 " + found.size() + " 条").setItems(lines, null)
                .setPositiveButton("关闭", null).show();
    }

    private String timeOf(long at) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(at));
    }

    private TextView panelItem(String label, View.OnClickListener l) {
        TextView t = Ui.text(this, label, 14, Ui.TEXT_MAIN);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, 10)));
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18));
        t.setOnClickListener(l);
        return t;
    }

    private static final String[] EMOJI_ALL = {
            "😀", "😄", "😁", "😆", "😅", "😂", "🙂", "😊", "😍", "🥰", "😘", "😜",
            "🤔", "😎", "😭", "😡", "🤣", "🥲", "😴", "😇", "🤩", "😏", "🙄", "😬",
            "👍", "👎", "👏", "🙏", "💪", "🤝", "👌", "✌️", "🎉", "🎊", "❤️", "💔",
            "🔥", "✨", "🌹", "🍺", "☕", "🎂", "🎁", "🌙", "☀️", "⚡", "💤", "🐶"
    };

    private void showEmojiPanel() {
        panel.removeAllViews();
        panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        if (panel.getVisibility() != View.VISIBLE) return;

        java.util.List<String> recent = recentEmojis();
        if (!recent.isEmpty()) {
            panel.addView(Ui.text(this, "最近使用", 11.5f, Ui.TEXT_HINT));
            panel.addView(emojiRow(recent));
        }
        panel.addView(Ui.text(this, "常用表情", 11.5f, Ui.TEXT_HINT));
        java.util.List<String> all = new java.util.ArrayList<String>();
        for (String s : EMOJI_ALL) all.add(s);
        for (int i = 0; i < all.size(); i += 8) {
            final java.util.List<String> slice = all.subList(i, Math.min(i + 8, all.size()));
            panel.addView(emojiRow(slice));
        }
    }

    private LinearLayout emojiRow(java.util.List<String> es) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 8; i++) {
            if (i < es.size()) {
                final String em = es.get(i);
                TextView t = Ui.text(this, em, 22, Ui.TEXT_MAIN);
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        input.getText().insert(input.getSelectionStart(), em);
                        rememberEmoji(em);
                    }
                });
                row.addView(t, Ui.lpw(1));
            } else {
                View pad = new View(this);
                row.addView(pad, Ui.lpw(1));
            }
        }
        return row;
    }

    private java.util.List<String> recentEmojis() {
        String s = getSharedPreferences("yunye_emoji", MODE_PRIVATE).getString("recent", "");
        java.util.List<String> l = new java.util.ArrayList<String>();
        if (s.length() == 0) return l;
        for (String p : s.split("\u0001")) if (p.length() > 0) l.add(p);
        return l;
    }

    private void rememberEmoji(String em) {
        java.util.List<String> l = recentEmojis();
        l.remove(em);
        l.add(0, em);
        while (l.size() > 8) l.remove(l.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String p : l) { if (sb.length() > 0) sb.append('\u0001'); sb.append(p); }
        getSharedPreferences("yunye_emoji", MODE_PRIVATE).edit().putString("recent", sb.toString()).apply();
    }

    private void showMorePanel() {
        panel.removeAllViews();
        panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        if (panel.getVisibility() != View.VISIBLE) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(row);
        LinearLayout.LayoutParams lp = Ui.lpw(1);
        lp.leftMargin = Ui.dp(this, 3);
        lp.rightMargin = Ui.dp(this, 3);
        row.addView(panelItem("图片", new View.OnClickListener() {
            @Override public void onClick(View v) { panel.setVisibility(View.GONE); pickImages(); }
        }), lp);
        row.addView(panelItem("拍摄", new View.OnClickListener() {
            @Override public void onClick(View v) { panel.setVisibility(View.GONE); takePhoto(); }
        }), lp);
        row.addView(panelItem("文件", new View.OnClickListener() {
            @Override public void onClick(View v) {
                panel.setVisibility(View.GONE);
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*");
                startActivityForResult(Intent.createChooser(i, "选择文件"), REQ_FILE);
            }
        }), lp);
        row.addView(panelItem("语音", new View.OnClickListener() {
            @Override public void onClick(View v) { panel.setVisibility(View.GONE); toggleRecord(); }
        }), lp);

        // 第二行：红包常驻（单聊/群聊都可发），单聊再给转账，群聊给 @提醒
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams p2 = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p2.topMargin = Ui.dp(this, 6);
        panel.addView(row2, p2);
        row2.addView(panelItem("红包", new View.OnClickListener() {
            @Override public void onClick(View v) { panel.setVisibility(View.GONE); showRedPacketDialog(); }
        }), lp);
        if (group) {
            row2.addView(panelItem("@提醒", new View.OnClickListener() {
                @Override public void onClick(View v) { panel.setVisibility(View.GONE); pickMention(); }
            }), lp);
        } else {
            row2.addView(panelItem("转账", new View.OnClickListener() {
                @Override public void onClick(View v) { panel.setVisibility(View.GONE); showTransferDialog(); }
            }), lp);
        }
    }

    /** 发红包：金额 + 个数 + 备注，走服务端站内零钱，群/单聊都可用。 */
    private void showRedPacketDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        final EditText amount = new EditText(this);
        amount.setHint("总金额（积分）");
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setTextSize(15);
        final EditText count = new EditText(this);
        count.setHint("红包个数（默认 1）");
        count.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        count.setTextSize(15);
        final EditText note = new EditText(this);
        note.setHint("祝福语（可选）");
        note.setTextSize(15);
        box.addView(amount);
        box.addView(count);
        box.addView(note);

        final Runnable doSend = new Runnable() {
            @Override public void run() {
                double amt;
                int cnt;
                try { amt = Double.parseDouble(amount.getText().toString().trim()); }
                catch (Exception e) { Toast.makeText(ChatActivity.this, "金额格式不对", Toast.LENGTH_SHORT).show(); return; }
                try { cnt = Integer.parseInt(count.getText().toString().trim()); }
                catch (Exception e) { cnt = 1; }
                if (amt <= 0) { Toast.makeText(ChatActivity.this, "金额要大于 0", Toast.LENGTH_SHORT).show(); return; }
                if (cnt < 1 || cnt > 50) { Toast.makeText(ChatActivity.this, "个数需在 1–50 之间", Toast.LENGTH_SHORT).show(); return; }
                if (amt * 100 < cnt) { Toast.makeText(ChatActivity.this, "每个红包至少 0.01 积分", Toast.LENGTH_SHORT).show(); return; }
                final int fc = cnt;
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            Api.redPacket(ChatActivity.this, convId, amt, fc, note.getText().toString().trim());
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    store.syncAsync();
                                    renderHistory();
                                    Toast.makeText(ChatActivity.this, "红包已发出", Toast.LENGTH_SHORT).show();
                                }
                            });
                        } catch (Exception e) {
                            final String msg = Api.friendly(e);
                            runOnUiThread(new Runnable() {
                                @Override public void run() { Toast.makeText(ChatActivity.this, msg, Toast.LENGTH_LONG).show(); }
                            });
                        }
                    }
                }, "yunye-redpacket").start();
            }
        };

        Ui.dialog(this).setTitle("发红包").setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("塞进红包", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { doSend.run(); }
                }).show();
    }

    /** 抢红包：点卡片调 /wallet/grab，抢到弹金额。 */
    private void grabRedPacket(final Store.Msg m) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    org.json.JSONObject r = Api.grabRedPacket(ChatActivity.this, m.id);
                    final String amt = r.optString("amountText", "0.00");
                    final String nb = r.optString("body", m.body);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            m.body = nb;
                            store.syncAsync();
                            renderHistory();
                            Ui.dialog(ChatActivity.this).setTitle("抢到啦")
                                    .setMessage(amt + " 积分已存入零钱")
                                    .setPositiveButton("知道了", null).show();
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    runOnUiThread(new Runnable() {
                        @Override public void run() { Toast.makeText(ChatActivity.this, msg, Toast.LENGTH_LONG).show(); }
                    });
                }
            }
        }, "yunye-grab").start();
    }

    /** 转账：输入金额 + 备注，走服务端站内零钱，对方点卡片收款。 */
    private void showTransferDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        final EditText amount = new EditText(this);
        amount.setHint("金额（积分）");
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setTextSize(15);
        final EditText note = new EditText(this);
        note.setHint("备注（可选）");
        note.setTextSize(15);
        box.addView(amount);
        box.addView(note);

        final Runnable doTransfer = new Runnable() {
            @Override public void run() {
                double amt;
                try { amt = Double.parseDouble(amount.getText().toString().trim()); }
                catch (Exception e) { Toast.makeText(ChatActivity.this, "金额格式不对", Toast.LENGTH_SHORT).show(); return; }
                if (amt <= 0) { Toast.makeText(ChatActivity.this, "金额要大于 0", Toast.LENGTH_SHORT).show(); return; }
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            Api.transfer(ChatActivity.this, convId, amt, note.getText().toString().trim());
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    store.syncAsync();
                                    renderHistory();
                                    Toast.makeText(ChatActivity.this, "转账已发出，等对方收款", Toast.LENGTH_SHORT).show();
                                }
                            });
                        } catch (Exception e) {
                            final String msg = Api.friendly(e);
                            runOnUiThread(new Runnable() {
                                @Override public void run() { Toast.makeText(ChatActivity.this, msg, Toast.LENGTH_LONG).show(); }
                            });
                        }
                    }
                }, "yunye-transfer").start();
            }
        };

        Ui.dialog(this).setTitle("转账给 " + name).setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("转账", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { doTransfer.run(); }
                }).show();
    }

    /** 收到对方的转账卡片：点一下确认收款。 */
    private void acceptTransfer(final Store.Msg m) {
        Ui.dialog(this).setTitle("确认收款").setMessage(m.body)
                .setNegativeButton("稍后", null)
                .setPositiveButton("收款", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    org.json.JSONObject r = Api.acceptTransfer(ChatActivity.this, m.id);
                                    final String nb = r.optString("body", m.body);
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            m.body = nb;
                                            store.syncAsync();
                                            renderHistory();
                                            Toast.makeText(ChatActivity.this, "已收款", Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                } catch (Exception e) {
                                    final String msg = Api.friendly(e);
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() { Toast.makeText(ChatActivity.this, msg, Toast.LENGTH_LONG).show(); }
                                    });
                                }
                            }
                        }, "yunye-accept").start();
                    }
                }).show();
    }

    /** 群里 @ 某人：拉成员列表，选中把 @昵称 插到输入框光标处。 */
    private void pickMention() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONObject info = Api.groupInfo(ChatActivity.this, convId);
                    final org.json.JSONArray mem = info.optJSONArray("members");
                    final List<String> names = new ArrayList<String>();
                    if (mem != null) for (int i = 0; i < mem.length(); i++) {
                        String n = mem.getJSONObject(i).optString("name");
                        if (n != null && n.length() > 0 && !n.equals(Api.nickname(ChatActivity.this))) names.add(n);
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (names.size() == 0) {
                                Toast.makeText(ChatActivity.this, "群里没有其他人可以提醒", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            Ui.dialog(ChatActivity.this).setTitle("提醒谁看")
                                    .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface d, int which) {
                                            String at = "@" + names.get(which);
                                            int pos = input.getSelectionStart();
                                            if (pos < 0) pos = input.getText().length();
                                            String cur = input.getText().toString();
                                            input.setText(cur.substring(0, pos) + at + " " + cur.substring(pos));
                                            input.setSelection(pos + at.length() + 1);
                                            input.requestFocus();
                                        }
                                    }).show();
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    runOnUiThread(new Runnable() {
                        @Override public void run() { Toast.makeText(ChatActivity.this, msg, Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }, "yunye-mention").start();
    }

    private void pickImages() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(Intent.createChooser(i, "选择图片"), REQ_IMAGES); }
        catch (Exception e) { Toast.makeText(this, "没有可用的图片选择器", Toast.LENGTH_SHORT).show(); }
    }

    private void takePhoto() {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "yunye_" + System.currentTimeMillis() + ".jpg");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cameraUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
            startActivityForResult(i, REQ_CAMERA);
        } catch (Exception e) {
            Toast.makeText(this, "打不开相机：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int req, int r, Intent data) {
        super.onActivityResult(req, r, data);
        if (r != RESULT_OK) return;
        if (req == REQ_IMAGES) {
            List<Uri> uris = new ArrayList<Uri>();
            if (data != null) {
                if (data.getClipData() != null) {
                    int n = Math.min(9, data.getClipData().getItemCount());
                    for (int i = 0; i < n; i++) uris.add(data.getClipData().getItemAt(i).getUri());
                } else if (data.getData() != null) {
                    uris.add(data.getData());
                }
            }
            for (Uri u : uris) uploadUri(u, "image");
            return;
        }
        if (req == REQ_FILE && data != null && data.getData() != null) {
            uploadUri(data.getData(), "file");
            return;
        }
        if (req == REQ_CAMERA && cameraUri != null) {
            uploadUri(cameraUri, "image");
            cameraUri = null;
        }
    }

    private void uploadUri(final Uri uri, final String kind) {
        Toast.makeText(this, kind.equals("image") ? "正在准备上传图片…" : "正在准备上传文件…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final byte[] bytes = MediaUtil.readBytes(ChatActivity.this, uri);
                    final String fname = MediaUtil.displayName(ChatActivity.this, uri);
                    final String body = kind.equals("image") ? "[图片]" : "[文件] " + fname;
                    queueUpload(bytes, fname, kind, body, 0);
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(ChatActivity.this, "读取文件失败：" + msg, Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }, "yunye-prepare").start();
    }

    /** 统一入口：建占位气泡、开始上传。图片/文件/语音都走这里。 */
    private void queueUpload(final byte[] bytes, final String name, final String kind,
                             final String body, final int dur) {
        final UploadTask t = new UploadTask();
        t.id = -(System.currentTimeMillis() + 7919L);
        t.kind = kind;
        t.name = name;
        t.bytes = bytes;
        t.size = bytes.length;
        t.pct = 0;
        t.state = 1;
        t.body = body;
        t.dur = dur;
        ui.post(new Runnable() {
            @Override public void run() {
                if (isFinishing()) return;
                uploads.add(t);
                addUploadBubble(t);
                scrollToBottom();
                startUpload(t);
            }
        });
    }

    /** 上传中/失败的气泡：缩略图或文件名 + 进度条。传完才真正发消息。 */
    private void addUploadBubble(final UploadTask t) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(rp);

        Ui.Avatar av = new Ui.Avatar(this, "我", 0xFF3B7BFF, Ui.dp(this, 38), false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.RIGHT);

        if (t.kind.equals("image")) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(Ui.MY_BUBBLE, Ui.dp(this, 8)));
            iv.setMinimumWidth(Ui.dp(this, 90));
            iv.setMinimumHeight(Ui.dp(this, 90));
            iv.setImageAlpha(200);
            iv.setLayoutParams(Ui.lp(Ui.dp(this, 140), Ui.dp(this, 140)));
            final byte[] bytes = t.bytes;
            final ImageView target = iv;
            new Thread(new Runnable() {
                @Override public void run() {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                    int sample = 1;
                    while (o.outWidth / (sample * 2) >= 400) sample *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = sample;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o2);
                    if (bmp == null) return;
                    ui.post(new Runnable() {
                        @Override public void run() { target.setImageBitmap(bmp); }
                    });
                }
            }, "yunye-thumb").start();
            col.addView(iv);
        } else if (t.kind.equals("voice")) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
            card.setBackground(Ui.round(Ui.MY_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
            int dur = t.dur > 0 ? t.dur : 1;
            card.addView(Ui.text(this, "🔊 " + dur + "″", 13, Ui.MY_BUBBLE_TEXT));
            card.setLayoutParams(Ui.lp(Ui.dp(this, Math.min(180, 60 + dur * 12)),
                                      ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(card);
        } else {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
            card.setBackground(Ui.round(Ui.MY_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
            String fname = t.name == null || t.name.length() == 0 ? "文件" : t.name;
            card.addView(Ui.text(this, "📄 " + fname, 13, Ui.MY_BUBBLE_TEXT));
            card.addView(Ui.text(this, MediaUtil.humanSize(t.size), 11, 0xFF9AA0AA));
            card.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(this, 244), View.MeasureSpec.AT_MOST),
                         View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            card.setLayoutParams(Ui.lp(Math.min(card.getMeasuredWidth(), Ui.dp(this, 244)),
                                       card.getMeasuredHeight()));
            col.addView(card);
        }

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(t.state == 2 ? 0 : t.pct);
        bar.setProgressDrawable(progressDrawable());
        bar.setVisibility(t.state == 2 ? View.GONE : View.VISIBLE);
        LinearLayout.LayoutParams bp = Ui.lp(Ui.dp(this, 140), Ui.dp(this, 4));
        bp.topMargin = Ui.dp(this, 5);
        col.addView(bar, bp);

        final TextView label = Ui.text(this, uploadLabel(t), 10,
                t.state == 2 ? 0xFFE05B5B : Ui.TEXT_HINT);
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 3);
        if (t.state == 2) {
            label.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { retryUpload(t); }
            });
        }
        col.addView(label, lp);

        row.addView(col);
        LinearLayout.LayoutParams avp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        avp.leftMargin = Ui.dp(this, 8);
        row.addView(av, avp);

        t.holder = row;
        t.bar = bar;
        t.label = label;
        msgBox.addView(row);
    }

    private android.graphics.drawable.Drawable progressDrawable() {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Ui.blend(Ui.CARD_BG, Ui.TEXT_MAIN, 0.10f));
        bg.setCornerRadius(Ui.dp(this, 2));
        android.graphics.drawable.ClipDrawable clip = new android.graphics.drawable.ClipDrawable(
                new android.graphics.drawable.ColorDrawable(Ui.BLUE),
                Gravity.LEFT, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bg, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        return ld;
    }

    private String uploadLabel(UploadTask t) {
        if (t.state == 2) return "⚠ 上传失败，点击重试";
        return t.pct >= 100 ? "上传完成，正在发送…" : "上传中 " + t.pct + "%";
    }

    private void startUpload(final UploadTask t) {
        if (t.busy) return;
        t.busy = true;
        final byte[] bytes = t.bytes;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = Api.upload(ChatActivity.this, bytes, t.name, t.kind,
                            new Api.Progress() {
                                @Override public void on(final int pct) {
                                    if (pct < t.pct) return;
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            t.pct = pct;
                                            if (t.bar != null) t.bar.setProgress(pct);
                                            if (t.label != null) t.label.setText(uploadLabel(t));
                                        }
                                    });
                                }
                            });
                    final String url = o.optString("url");
                    final long size = o.optLong("size", bytes.length);
                    ui.post(new Runnable() {
                        @Override public void run() { finishUpload(t, url, size); }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { failUpload(t, msg); }
                    });
                }
            }
        }, "yunye-upload").start();
    }

    private void finishUpload(UploadTask t, String url, long size) {
        if (isFinishing()) return;
        t.busy = false;
        uploads.remove(t);
        if (t.holder != null) msgBox.removeView(t.holder);
        t.holder = null;
        pending.add(new String[]{t.body, String.valueOf(System.currentTimeMillis())});
        store.sendMedia(convId, t.kind, t.body, url, t.name, size, t.dur);
    }

    private void failUpload(UploadTask t, String msg) {
        t.busy = false;
        t.state = 2;
        if (t.bar != null) t.bar.setVisibility(View.GONE);
        if (t.label != null) {
            t.label.setText(uploadLabel(t));
            t.label.setTextColor(0xFFE05B5B);
            t.label.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { retryUpload(t); }
            });
        }
        Toast.makeText(this, "上传失败：" + msg, Toast.LENGTH_SHORT).show();
    }

    private void retryUpload(UploadTask t) {
        if (t.busy) return;
        t.state = 1;
        t.pct = 0;
        if (t.bar != null) { t.bar.setVisibility(View.VISIBLE); t.bar.setProgress(0); }
        if (t.label != null) {
            t.label.setText(uploadLabel(t));
            t.label.setTextColor(Ui.TEXT_HINT);
            t.label.setOnClickListener(null);
        }
        startUpload(t);
    }

    private void scrollToBottom() {
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private void toggleRecord() {
        if (recording) { stopRecord(); return; }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_AUDIO_PERM);
            return;
        }
        startRecord();
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_AUDIO_PERM) {
            if (res != null && res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) startRecord();
            else Toast.makeText(this, "需要麦克风权限才能发语音", Toast.LENGTH_SHORT).show();
        }
    }

    private void startRecord() {
        try {
            recFile = new File(getCacheDir(), "voice_" + System.currentTimeMillis() + ".m4a");
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(64000);
            recorder.setAudioSamplingRate(22050);
            recorder.setOutputFile(recFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            recording = true;
            recStart = System.currentTimeMillis();
            input.setVisibility(View.GONE);
            voiceHint.setVisibility(View.VISIBLE);
            voiceHint.setText("● 录音中，再点麦克风结束");
        } catch (Exception e) {
            recording = false;
            Toast.makeText(this, "无法开始录音：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRecord() {
        if (recorder == null) return;
        final int dur = (int) Math.max(1, (System.currentTimeMillis() - recStart) / 1000);
        try { recorder.stop(); } catch (Exception ignored) { }
        try { recorder.release(); } catch (Exception ignored) { }
        recorder = null;
        recording = false;
        input.setVisibility(View.VISIBLE);
        voiceHint.setVisibility(View.GONE);
        final File f = recFile;
        if (f == null || !f.exists() || f.length() == 0) {
            Toast.makeText(this, "录音太短", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    byte[] bytes = readAll(f);
                    queueUpload(bytes, f.getName(), "voice", "[语音] " + dur + "″", dur);
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(ChatActivity.this, "语音上传失败：" + msg, Toast.LENGTH_SHORT).show(); }
                    });
                } finally { f.delete(); }
            }
        }, "yunye-voice").start();
    }

    private byte[] readAll(File f) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private void renderHistory() {
        refreshReads();
        if (!historySynced) { historySynced = true; syncHistoryFromServer(); }
        // 从库里补回待发/失败消息（首次进入、杀进程重启后仍能重发）
        for (Store.Msg p : Db.get(this).loadPending(convId)) {
            boolean has = false;
            for (Store.Msg q : optimistic) if (q.id == p.id) { has = true; break; }
            if (!has) optimistic.add(p);
        }
        List<Store.Msg> msgs = Db.get(this).loadMsgs(convId, pageSize);
        msgBox.removeAllViews();
        renderedMsgs.clear();
        renderedMax = 0;
        if (msgs.size() >= pageSize) {
            TextView older = Ui.text(this, "查看更早的消息", 12, Ui.BLUE);
            older.setGravity(Gravity.CENTER);
            older.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
            older.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pageSize += 40; renderHistory(); }
            });
            msgBox.addView(older);
        }
        if (msgs.isEmpty()) {
            addTimeHeader("会话已建立，发条消息试试");
            renderPendingBubbles();
            scrollToBottom();
            return;
        }
        long lastAt = msgs.get(0).at;
        for (Store.Msg m : msgs) {
            if (!sameDay(lastAt, m.at) || m.at - lastAt > 10 * 60 * 1000L) addTimeHeader(dayOf(m.at));
            lastAt = m.at;
            addBubble(m);
            if ("call".equals(m.kind)) handleCallMessage(m);
            if (m.id > renderedMax) renderedMax = m.id;
        }
        renderPendingBubbles();
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }

    /** 首次进会话从服务端补拉最近历史落库，再重绘（多端漫游：换设备/清缓存后云端历史不丢）。 */
    private void syncHistoryFromServer() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    List<Store.Msg> remote = Api.messages(ChatActivity.this, convId, 0, pageSize);
                    if (remote != null) {
                        for (Store.Msg m : remote) Db.get(ChatActivity.this).insertMsg(m);
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() { renderHistory(); }
                    });
                } catch (Exception ignored) { }
            }
        }, "yunye-sync-history").start();
    }

    /** 待回执/失败消息 + 上传中的占位气泡，接在历史消息之后。 */
    private void renderPendingBubbles() {        for (Store.Msg p : optimistic) addBubble(p);
        for (UploadTask t : uploads) {                 // 上传中的占位气泡，重绘后按当前进度重建
            t.holder = null;
            t.bar = null;
            t.label = null;
            addUploadBubble(t);
        }
    }

    private boolean sameDay(long a, long b) {
        java.util.Calendar c1 = java.util.Calendar.getInstance();
        java.util.Calendar c2 = java.util.Calendar.getInstance();
        c1.setTimeInMillis(a);
        c2.setTimeInMillis(b);
        return c1.get(java.util.Calendar.YEAR) == c2.get(java.util.Calendar.YEAR)
                && c1.get(java.util.Calendar.DAY_OF_YEAR) == c2.get(java.util.Calendar.DAY_OF_YEAR);
    }

    private String dayOf(long at) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.CHINA);
        SimpleDateFormat df = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        return System.currentTimeMillis() - at < 86400000L ? "今天 " + f.format(new Date(at)) : df.format(new Date(at));
    }

    private void addTimeHeader(String text) {
        TextView time = Ui.text(this, text, 11, Ui.TEXT_HINT);
        time.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(this, 4);
        tp.bottomMargin = Ui.dp(this, 10);
        msgBox.addView(time, tp);
    }

    private String whoName(Store.Msg m) {
        if (m.mine) return "我";
        return m.senderName != null && m.senderName.length() > 0 ? m.senderName : name;
    }

    private void addBubble(Store.Msg m) {
        if (m.revoked()) {
            TextView t = Ui.text(this, (m.mine ? "你" : whoName(m)) + " 撤回了一条消息", 11.5f, Ui.TEXT_HINT);
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.dp(this, 8);
            msgBox.addView(t, p);
            return;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(m.mine ? Gravity.RIGHT : Gravity.LEFT);
        if (m.mine && m.id > 0) row.setTag(Long.valueOf(m.id));
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(rp);

        int ac = m.mine ? 0xFF3B7BFF : color;
        Ui.Avatar av = new Ui.Avatar(this, whoName(m), ac, Ui.dp(this, 38), !m.mine && group);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(m.mine ? Gravity.RIGHT : Gravity.LEFT);

        final View content = buildContent(m);
        content.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { messageMenu(m); return true; }
        });
        col.addView(content);

        // 双击头像 = 拍一拍（QQ 的老玩法），只拍对方，不拍自己
        if (!m.mine) {
            av.setOnClickListener(new View.OnClickListener() {
                long lastTapAt = 0;
                @Override public void onClick(View v) {
                    long now = System.currentTimeMillis();
                    if (now - lastTapAt < 400) { lastTapAt = 0; sendPat(whoName(m)); return; }
                    lastTapAt = now;
                    Toast.makeText(ChatActivity.this, "再点一下头像可以拍一拍", Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (m.mine && m.status == Store.Msg.STATUS_SENDING) {
            TextView st = Ui.text(this, "发送中…", 10, Ui.TEXT_HINT);
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.dp(this, 3);
            col.addView(st, p);
        } else if (m.mine && m.status == Store.Msg.STATUS_SENT && m.id > 0) {
            TextView st = Ui.text(this, readLabel(m.id), 10,
                    readCount(m.id) > 0 ? Ui.TEXT_SUB : Ui.TEXT_HINT);
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.dp(this, 3);
            final long midForLabel = m.id;
            st.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showReadList(midForLabel); }
            });
            col.addView(st, p);
        } else if (m.mine && m.status == Store.Msg.STATUS_FAILED) {
            TextView st = Ui.text(this, "⚠ 发送失败，点击重发", 10, 0xFFE05B5B);
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.dp(this, 3);
            st.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { resend(m); }
            });
            col.addView(st, p);
        }

        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(this, 8);
        bp.rightMargin = Ui.dp(this, 8);
        if (selecting && m.id > 0) {
            renderedMsgs.put(Long.valueOf(m.id), m);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Long k = Long.valueOf(m.id);
                    if (selectedIds.contains(k)) selectedIds.remove(k); else selectedIds.add(k);
                    updateSelectBar();
                    renderHistory();
                }
            });
            if (selectedIds.contains(Long.valueOf(m.id))) row.setBackgroundColor(Ui.blend(Ui.BLUE, Ui.CARD_BG, 0.25f));
        }
        if (m.mine) { row.addView(col, bp); row.addView(av); }
        else { row.addView(av); row.addView(col, bp); }
        msgBox.addView(row);
        if (m.id > renderedMax) renderedMax = m.id;
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }

    /** 群公告横幅：有公告才显示，点一下看全文。 */
    private void loadAnnounceBanner(final LinearLayout root) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONObject info = Api.groupInfo(ChatActivity.this, convId);
                    final String ann = info.optString("announce");
                    if (ann == null || ann.trim().length() == 0) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() { showAnnounceBanner(root, ann); }
                    });
                } catch (Exception ignored) { }
            }
        }, "yunye-ann").start();
    }

    private void showAnnounceBanner(LinearLayout root, final String ann) {
        final TextView banner = Ui.text(this, "📌 群公告：" + ann, 12, Ui.TEXT_SUB);
        banner.setSingleLine(true);
        banner.setEllipsize(android.text.TextUtils.TruncateAt.END);
        banner.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        banner.setBackgroundColor(Ui.blend(Ui.BLUE, Ui.CARD_BG, 0.12f));
        banner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { Ui.dialog(ChatActivity.this).setTitle("群公告").setMessage(ann).setPositiveButton("知道了", null).show(); }
        });
        root.addView(banner, 1);
    }

    /** 选语音还是视频（都只走信令）。 */
    private void pickCall() {
        // 媒体通道还没接 WebRTC，两边只会响铃听不到声音，先明确告知，不假装能用
        Ui.dialog(this).setTitle("通话暂不可用")
                .setMessage("音视频通道还在开发中，现在发起通话双方只会响铃、听不到声音。\n要现在邀请对方试一下响铃吗？")
                .setNegativeButton("知道了", null)
                .setPositiveButton("仍然试一下", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { pickCallType(); }
                }).show();
    }

    private void pickCallType() {
        String[] items = {"语音通话（仅响铃）", "视频通话（仅响铃）"};
        Ui.dialog(this).setTitle("发起通话").setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                startCall(w == 0 ? "voice" : "video", true);
            }
        }).show();
    }

    private void startCall(String type, boolean outgoing) {
        Intent i = new Intent(this, CallActivity.class);
        i.putExtra(CallActivity.EXT_CONV, convId);
        i.putExtra(CallActivity.EXT_NAME, name);
        i.putExtra(CallActivity.EXT_COLOR, color);
        i.putExtra(CallActivity.EXT_OUT, outgoing);
        i.putExtra(CallActivity.EXT_TYPE, type);
        startActivity(i);
    }

    /** 收到通话邀请时弹接听框。 */
    private void handleCallMessage(Store.Msg m) {
        if (m.mine) return;
        String state = "";
        String type = "voice";
        try {
            org.json.JSONObject o = new org.json.JSONObject(m.body == null ? "{}" : m.body);
            state = o.optString("state");
            type = o.optString("call", "voice");
        } catch (Exception ignored) { }
        if (state.startsWith("ring") && !callPrompted.contains(Long.valueOf(m.id))) {
            callPrompted.add(Long.valueOf(m.id));
            final String t = type;
            Ui.dialog(this)
                    .setTitle((type.equals("video") ? "视频" : "语音") + "通话邀请")
                    .setMessage(name + " 邀请你通话（当前版本仅信令，不含音视频）")
                    .setNegativeButton("拒绝", null)
                    .setPositiveButton("接听", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { startCall(t, false); }
                    }).show();
        }
    }

    /** 拉取会话回执（节流，失败静默）。 */
    private void refreshReads() {
        if (readsBusy) return;
        readsBusy = true;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final org.json.JSONArray arr = Api.reads(ChatActivity.this, convId);
                    final java.util.Map<Long, Long> next = new java.util.HashMap<Long, Long>();
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.getJSONObject(i);
                            next.put(o.optLong("uid"), o.optLong("lastId"));
                        }
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            peerReads.clear();
                            peerReads.putAll(next);
                            updateReadLabels();
                        }
                    });
                } catch (Exception ignored) {
                } finally {
                    readsBusy = false;
                }
            }
        }, "yunye-reads").start();
    }

    /** 轮询对方「正在输入」，有就改输入框提示。 */
    private void startTypingPoll() {
        if (typingPolling) return;
        typingPolling = true;
        typingHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (isFinishing() || isDestroyed()) { typingPolling = false; return; }
                new Thread(new Runnable() {
                    @Override public void run() {
                        boolean typing = false;
                        try {
                            org.json.JSONArray arr = Api.typingPeers(ChatActivity.this, convId);
                            typing = arr != null && arr.length() > 0;
                        } catch (Exception ignored) { }
                        final boolean t = typing;
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (input == null) return;
                                String txt = input.getText().toString();
                                if (t && txt.length() == 0) input.setHint("对方正在输入…");
                                else if (!t && input.getHint() != null
                                        && input.getHint().toString().startsWith("对方正在输入")) input.setHint("输入消息");
                            }
                        });
                    }
                }, "yunye-typingpoll").start();
                typingHandler.postDelayed(this, 4000);
            }
        }, 2000);
    }

    /** 点「已读」看具体谁读了。 */
    private void showReadList(final long mid) {
        new Thread(new Runnable() {
            @Override public void run() {
                final StringBuilder sb = new StringBuilder();
                int n = 0;
                try {
                    org.json.JSONArray arr = Api.reads(ChatActivity.this, convId);
                    java.util.Map<Long, String> names = new java.util.HashMap<Long, String>();
                    if (group) {
                        org.json.JSONObject info = Api.groupInfo(ChatActivity.this, convId);
                        org.json.JSONArray mem = info.optJSONArray("members");
                        if (mem != null) for (int i = 0; i < mem.length(); i++) {
                            org.json.JSONObject o = mem.getJSONObject(i);
                            names.put(o.optLong("id"), o.optString("name"));
                        }
                    }
                    if (arr != null) for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject o = arr.getJSONObject(i);
                        long uid = o.optLong("uid");
                        if (o.optLong("lastId") >= mid) {
                            String nm = names.get(uid);
                            sb.append("· ").append(nm == null || nm.length() == 0 ? ("用户 " + uid) : nm).append("\n");
                            n++;
                        }
                    }
                } catch (Exception ignored) { }
                final String text = n == 0 ? "还没有人读到这条消息" : ("已读 " + n + " 人\n\n" + sb.toString());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        Ui.dialog(ChatActivity.this).setTitle("已读状态").setMessage(text)
                                .setPositiveButton("关闭", null).show();
                    }
                });
            }
        }, "yunye-readlist").start();
    }

    /** 有多少人已读到这条消息。 */
    private int readCount(long mid) {
        int n = 0;
        for (Long v : peerReads.values()) if (v != null && v >= mid) n++;
        return n;
    }

    private String readLabel(long mid) {
        int n = readCount(mid);
        if (n <= 0) return "未读";
        return group ? (n + " 人已读") : "已读";
    }

    /** 回执变化时原地刷新，不整体重绘。 */
    private void updateReadLabels() {
        if (msgBox == null) return;
        for (int i = 0; i < msgBox.getChildCount(); i++) {
            View row = msgBox.getChildAt(i);
            if (!(row instanceof LinearLayout)) continue;
            LinearLayout r = (LinearLayout) row;
            Object tag = r.getTag();
            if (tag instanceof Long) {
                long mid = (Long) tag;
                // col 是倒数第二个子 View（mine 时），里面最后一个 TextView 就是回执
                if (r.getChildCount() < 2) continue;
                View colv = r.getChildAt(0);
                if (!(colv instanceof LinearLayout)) continue;
                LinearLayout col = (LinearLayout) colv;
                View last = col.getChildCount() > 0 ? col.getChildAt(col.getChildCount() - 1) : null;
                if (last instanceof TextView) {
                    TextView tv = (TextView) last;
                    tv.setText(readLabel(mid));
                    tv.setTextColor(readCount(mid) > 0 ? Ui.TEXT_SUB : Ui.TEXT_HINT);
                }
            }
        }
    }

    private void resend(Store.Msg m) {
        optimistic.remove(m);
        Db.get(this).deletePending(m.id);
        Db.get(this).deleteMsg(m.id);
        renderHistory();
        if (m.kind == null || m.kind.equals("text")) store.send(convId, m.body);
        else store.sendMedia(convId, m.kind, m.body, m.mediaUrl, m.mediaName, m.mediaSize, m.mediaDur);
    }

    private void messageMenu(final Store.Msg m) {
        boolean canRecall = m.mine && m.id > 0 && System.currentTimeMillis() - m.at < 5 * 60 * 1000L && !m.revoked();
        boolean canEdit = m.mine && m.id > 0 && (m.kind == null || m.kind.equals("text"))
                && System.currentTimeMillis() - m.at < 5 * 60 * 1000L && !m.revoked();
        List<String> items = new ArrayList<String>();
        if (canEdit) items.add("编辑");
        if (m.kind != null && m.kind.equals("text")) items.add("复制");
        if (canRecall) items.add("撤回");
        items.add("收藏");
        items.add("引用回复");
        items.add("转发");
        items.add("分享到 QQ");
        items.add("多选");
        items.add("删除");
        final String[] arr = items.toArray(new String[0]);
        Ui.dialog(this).setItems(arr, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                String act = arr[which];
                if (act.equals("编辑")) {
                    final EditText et = new EditText(ChatActivity.this);
                    et.setText(m.body);
                    et.setSelection(m.body == null ? 0 : m.body.length());
                    Ui.dialog(ChatActivity.this).setTitle("编辑消息").setView(et)
                            .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int w) {
                                    String t = et.getText().toString().trim();
                                    if (t.length() == 0) {
                                        Toast.makeText(ChatActivity.this, "内容不能为空", Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    store.editMessage(convId, m.id, t);
                                }
                            }).setNegativeButton("取消", null).show();
                } else if (act.equals("复制")) {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("yunye", m.body));
                    Toast.makeText(ChatActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                } else if (act.equals("撤回")) {
                    store.recall(convId, m.id);
                    m.kind = "recalled";
                    Db.get(ChatActivity.this).insertMsg(m);
                    renderHistory();
                    Toast.makeText(ChatActivity.this, "已撤回", Toast.LENGTH_SHORT).show();
                } else if (act.equals("收藏")) {
                    store.addFav(m);
                    final Store.Msg fm = m;
                    new Thread(new Runnable() {
                        @Override public void run() {
                            try {
                                com.qqstyle.im.data.Api.favAdd(ChatActivity.this, fm.conv, fm.senderName,
                                        fm.body, fm.mediaUrl, fm.kind, fm.at);
                            } catch (Exception ignored) { }
                        }
                    }, "yunye-fav").start();
                    Toast.makeText(ChatActivity.this, "已收藏，可在「我的收藏」查看", Toast.LENGTH_SHORT).show();
                } else if (act.equals("引用回复")) {
                    input.setText("「" + whoName(m) + "：" + m.preview() + "」\n");
                    input.setSelection(input.getText().length());
                } else if (act.equals("删除")) {
                    Db.get(ChatActivity.this).deleteMsg(m.id);
                    renderHistory();
                } else if (act.equals("转发")) {
                    forward(m);
                } else if (act.equals("分享到 QQ")) {
                    ShareQQ.share(ChatActivity.this, m);
                } else if (act.equals("多选")) {
                    enterSelectMode();
                }
            }
        }).show();
    }

    /** ------------------------ 多选批量操作 ------------------------ */

    private void enterSelectMode() {
        selecting = true;
        selectedIds.clear();
        if (selectBar == null) selectBar = buildSelectBar();
        if (selectBar.getParent() == null && rootView != null && inputBar != null) {
            int idx = rootView.indexOfChild(inputBar);
            rootView.addView(selectBar, idx < 0 ? rootView.getChildCount() : idx);
        }
        selectBar.setVisibility(View.VISIBLE);
        updateSelectBar();
        renderHistory();
    }

    private void exitSelectMode() {
        selecting = false;
        selectedIds.clear();
        if (selectBar != null) selectBar.setVisibility(View.GONE);
        renderHistory();
    }

    private LinearLayout buildSelectBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.CARD_BG);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));

        TextView cancel = Ui.text(this, "取消", 14, Ui.TEXT_SUB);
        cancel.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exitSelectMode(); }
        });
        bar.addView(cancel);

        selCount = Ui.text(this, "已选 0 条", 13, Ui.TEXT_SUB);
        LinearLayout.LayoutParams cp = Ui.lpw(1);
        cp.leftMargin = Ui.dp(this, 6);
        bar.addView(selCount, cp);

        TextView fwd = Ui.boldText(this, "转发", 14, Ui.BLUE);
        fwd.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        fwd.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { batchForward(); }
        });
        bar.addView(fwd);

        TextView del = Ui.boldText(this, "删除", 14, 0xFFE05B5B);
        del.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { batchDelete(); }
        });
        bar.addView(del);
        return bar;
    }

    private void updateSelectBar() {
        if (selCount == null) return;
        selCount.setText(selectedIds.size() == 0 ? "点气泡选择要操作的消息"
                : "已选 " + selectedIds.size() + " 条");
    }

    /** 选中的消息按 id 排序取出，保证转发顺序和界面一致。 */
    private List<Store.Msg> selectedMsgs() {
        List<Long> ids = new ArrayList<Long>(selectedIds);
        java.util.Collections.sort(ids);
        List<Store.Msg> out = new ArrayList<Store.Msg>();
        for (Long id : ids) {
            Store.Msg m = renderedMsgs.get(id);
            if (m != null) out.add(m);
        }
        return out;
    }

    private void batchForward() {
        final List<Store.Msg> picked = selectedMsgs();
        if (picked.size() == 0) {
            Toast.makeText(this, "先选几条消息", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<Store.Conv> targets = new ArrayList<Store.Conv>();
        for (Store.Conv c : store.convs()) if (c.id != convId) targets.add(c);
        if (targets.size() == 0) {
            Toast.makeText(this, "没有可转发的会话", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[targets.size()];
        for (int i = 0; i < names.length; i++) names[i] = (targets.get(i).group ? "👥 " : "") + targets.get(i).name;
        Ui.dialog(this).setTitle("转发 " + picked.size() + " 条到").setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                Store.Conv t = targets.get(which);
                int ok = 0;
                for (Store.Msg m : picked) {
                    String kind = m.kind == null ? "text" : m.kind;
                    if (kind.equals("text")) {
                        if (m.body == null || m.body.trim().length() == 0) continue;
                        store.send(t.id, m.body);
                        ok++;
                    } else if (kind.equals("image") || kind.equals("file") || kind.equals("voice")) {
                        store.sendMedia(t.id, kind, m.body, m.mediaUrl, m.mediaName, m.mediaSize, m.mediaDur);
                        ok++;
                    }
                }
                exitSelectMode();
                Toast.makeText(ChatActivity.this, "已转发 " + ok + " 条到「" + t.name + "」", Toast.LENGTH_SHORT).show();
            }
        }).show();
    }

    private void batchDelete() {
        final List<Store.Msg> picked = selectedMsgs();
        if (picked.size() == 0) {
            Toast.makeText(this, "先选几条消息", Toast.LENGTH_SHORT).show();
            return;
        }
        Ui.dialog(this).setTitle("删除 " + picked.size() + " 条消息")
                .setMessage("只删除本机记录，服务端与对方都不受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        for (Store.Msg m : picked) Db.get(ChatActivity.this).deleteMsg(m.id);
                        exitSelectMode();
                        Toast.makeText(ChatActivity.this, "已删除 " + picked.size() + " 条", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    /** 转发：选一个已有会话，文本按原样重发，图片/文件/语音带上原 media 信息。 */
    private void forward(final Store.Msg m) {
        final List<Store.Conv> targets = new ArrayList<Store.Conv>();
        for (Store.Conv c : store.convs()) {
            if (c.id != convId) targets.add(c);
        }
        if (targets.size() == 0) {
            Toast.makeText(this, "没有可转发的会话", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[targets.size()];
        for (int i = 0; i < names.length; i++) {
            Store.Conv c = targets.get(i);
            names[i] = (c.group ? "👥 " : "") + c.name;
        }
        Ui.dialog(this).setTitle("转发到").setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                Store.Conv t = targets.get(which);
                String kind = m.kind == null ? "text" : m.kind;
                if (kind.equals("text")) {
                    String body = m.body == null ? "" : m.body;
                    if (body.trim().length() == 0) return;
                    store.send(t.id, body);
                } else if (kind.equals("image") || kind.equals("file") || kind.equals("voice")) {
                    store.sendMedia(t.id, kind, m.body, m.mediaUrl, m.mediaName, m.mediaSize, m.mediaDur);
                } else {
                    Toast.makeText(ChatActivity.this, "这条消息不支持转发", Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(ChatActivity.this, "已转发到「" + t.name + "」", Toast.LENGTH_SHORT).show();
            }
        }).show();
    }

    /** 拍一拍：走 pat 消息类型，双方都显示成一条居中小字提示。 */
    private void sendPat(String target) {
        String me = Api.nickname(this);
        if (me == null || me.length() == 0) me = "我";
        store.sendMedia(convId, "pat", me + " 拍了拍 " + target, null, null, 0, 0);
    }

    /** 从红包/转账 body 里取金额数字，兼容旧版「¥12.00」与新版「12.00 积分」。 */
    private static String moneyOf(String body) {
        if (body == null) return "0.00";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("[0-9]+(?:\\.[0-9]+)?").matcher(body);
        if (!m.find()) return "0.00";
        String s = m.group();
        try { return String.format(java.util.Locale.CHINA, "%.2f", Double.parseDouble(s)); }
        catch (Exception e) { return "0.00"; }
    }

    /** 转账卡片：橙黄色块 + 金额/备注 + 状态，对方待收款时点一下收款。 */
    private View buildTransferCard(final Store.Msg m) {
        String body = m.body == null ? "转账" : m.body;
        boolean pending = body.contains("待收款");
        String amt = moneyOf(body) + " 积分";
        String note = "";
        try {
            int bar = body.indexOf('｜');
            if (bar >= 0) note = body.substring(bar + 1).trim();
        } catch (Exception ignored) { }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        card.setBackground(Ui.round(0xFFFFF3E0, Ui.dp(this, 10)));
        card.setMinimumWidth(Ui.dp(this, 150));

        TextView a = Ui.boldText(this, amt, 20, 0xFFE08A00);
        card.addView(a);
        if (note.length() > 0) {
            TextView n = Ui.text(this, note, 12, 0xFF7A6A50);
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.dp(this, 4);
            card.addView(n, p);
        }
        String st = pending ? (m.mine ? "等你收款·对方确认" : "点击收款") : "已收款";
        TextView s = Ui.text(this, "转账 · " + st, 11, pending ? 0xFFE05B00 : 0xFF8A8A8A);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 6);
        card.addView(s, sp);

        if (pending && !m.mine && m.id > 0) {
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { acceptTransfer(m); }
            });
        }
        fixBubbleSize(card);
        return card;
    }

    /** 红包卡片：红金配色，左「开」圆钮 + 金额/个数/状态，未抢完时点卡片抢。 */
    private View buildRedPacketCard(final Store.Msg m) {
        String body = m.body == null ? "红包" : m.body;
        boolean done = body.contains("已抢完");
        String amt = moneyOf(body) + " 积分", cnt = "", note = "";
        try {
            int gi = body.indexOf("个", body.indexOf('·') + 1);
            if (gi >= 0) {
                int st = gi;
                while (st > 0 && (Character.isDigit(body.charAt(st - 1)) || body.charAt(st - 1) == ' ')) st--;
                cnt = body.substring(st, gi + 1).trim();
            }
            int bar = body.indexOf('｜');
            if (bar >= 0) note = body.substring(bar + 1).trim();
        } catch (Exception ignored) { }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        card.setBackground(Ui.round(done ? 0xFFE8A08E : 0xFFE4453B, Ui.dp(this, 10)));
        card.setMinimumWidth(Ui.dp(this, 210));

        TextView btn = Ui.boldText(this, done ? "完" : "開", 15, done ? 0xFFB57A62 : 0xFFE4453B);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.round(done ? 0xFFF6D9CF : 0xFFFFE0B2, Ui.dp(this, 18)));
        LinearLayout.LayoutParams bp = Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40));
        bp.rightMargin = Ui.dp(this, 12);
        card.addView(btn, bp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        card.addView(col);

        TextView a = Ui.boldText(this, amt, 16, done ? 0xFFFFF0EA : 0xFFFFF3D6);
        a.setSingleLine(true);
        col.addView(a);
        String sub = cnt.length() > 0 ? cnt + " · " + (done ? "已抢完" : "手慢无") : (done ? "已抢完" : "手慢无");
        TextView s = Ui.text(this, sub, 12, done ? 0xFFFFD9CC : 0xFFFFDCA8);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 3);
        col.addView(s, sp);
        if (note.length() > 0) {
            TextView n = Ui.text(this, note, 11, done ? 0xFFFFD9CC : 0xFFFFDCA8);
            LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            np.topMargin = Ui.dp(this, 2);
            col.addView(n, np);
        }

        if (!done && m.id > 0) {
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { grabRedPacket(m); }
            });
        }
        fixBubbleSize(card);
        return card;
    }

    private View buildContent(Store.Msg m) {
        String kind = m.kind == null ? "text" : m.kind;
        if (kind.equals("redpacket")) {
            return buildRedPacketCard(m);
        }
        if (kind.equals("pat")) {
            String t = m.body == null ? "" : m.body;
            if (t.length() > 64) t = t.substring(0, 64) + "…";
            TextView tv = Ui.text(this, t, 12, Ui.TEXT_SUB);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(false);
            return tv;
        }
        if (kind.equals("transfer")) {
            return buildTransferCard(m);
        }
        if (kind.equals("call")) {
            String label = "通话记录";
            try {
                org.json.JSONObject o = new org.json.JSONObject(m.body == null ? "{}" : m.body);
                String st = o.optString("state");
                String type = o.optString("call", "voice");
                label = (type.equals("video") ? "视频通话" : "语音通话");
                if (st.startsWith("end:")) {
                    label += " · 已结束 " + st.substring(4) + "s";
                } else if (st.startsWith("ring")) {
                    label += " · 邀请";
                }
            } catch (Exception ignored) { }
            TextView t = Ui.text(this, label, 13, Ui.TEXT_SUB);
            t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
            t.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, 8)));
            fixBubbleSize(t);
            return t;
        }
        if (kind.equals("image")) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, 8)));
            iv.setMinimumWidth(Ui.dp(this, 90));
            iv.setMinimumHeight(Ui.dp(this, 90));
            final String url = Api.absUrl(m.mediaUrl);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (url.length() == 0) return;
                    Intent i = new Intent(ChatActivity.this, ImageViewerActivity.class);
                    i.putExtra("url", url);
                    startActivity(i);
                }
            });
            if (url.length() > 0) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        Bitmap bmp = MediaUtil.loadImage(url, 400);
                        if (bmp == null) return;
                        final Bitmap fb = bmp;
                        ui.post(new Runnable() {
                            @Override public void run() {
                                iv.setImageBitmap(fb);
                                int w = fb.getWidth(), h = fb.getHeight();
                                int maxW = Ui.dp(ChatActivity.this, 190);
                                int vw = Math.max(Ui.dp(ChatActivity.this, 90), Math.min(maxW, w));
                                int vh = (int) (vw * (float) h / (float) w);
                                iv.setLayoutParams(Ui.lp(vw, Math.min(vh, Ui.dp(ChatActivity.this, 240))));
                            }
                        });
                    }
                }, "yunye-img").start();
            }
            return iv;
        }
        if (kind.equals("voice")) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
            box.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
            int dur = m.mediaDur > 0 ? m.mediaDur : 1;
            box.addView(Ui.text(this, "🔊", 16, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT));
            box.addView(Ui.text(this, " " + dur + "″", 13, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT));
            box.setLayoutParams(Ui.lp(Ui.dp(this, Math.min(180, 60 + dur * 12)), ViewGroup.LayoutParams.WRAP_CONTENT));
            box.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String url = Api.absUrl(m.mediaUrl);
                    if (url.length() == 0) return;
                    if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
                    player = MediaUtil.playVoice(ChatActivity.this, url);
                    if (player == null) Toast.makeText(ChatActivity.this, "播放失败", Toast.LENGTH_SHORT).show();
                }
            });
            return box;
        }
        if (kind.equals("file")) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            box.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, 8)));
            String fname = m.mediaName == null || m.mediaName.length() == 0 ? "文件" : m.mediaName;
            TextView t1 = Ui.text(this, "📄 " + fname, 14, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
            t1.setMaxWidth(Ui.dp(this, 220));
            t1.setSingleLine(true);
            box.addView(t1);
            box.addView(Ui.text(this, MediaUtil.humanSize(m.mediaSize) + "  点击下载", 11,
                    m.mine ? 0xFFEFF5FF : Ui.TEXT_HINT));
            box.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { download(m); }
            });
            // 父容器宽度约束不稳定，手动量一次，避免被挤成竖条
            box.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(this, 244), View.MeasureSpec.AT_MOST),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            box.setLayoutParams(Ui.lp(Math.min(box.getMeasuredWidth(), Ui.dp(this, 244)),
                                      box.getMeasuredHeight()));
            return box;
        }
        String bodyText = m.body == null ? "" : m.body;
        if (m.edited) bodyText = bodyText + "（已编辑）";
        TextView body = Ui.text(this, bodyText, 15, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
        body.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        body.setMaxWidth(Ui.dp(this, 252));
        body.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
        fixBubbleSize(body);
        return body;
    }

    /** 手动测量一次，避免父容器给一个过窄的宽度约束，把文字挤成竖条。 */
    private void fixBubbleSize(View v) {
        int maxW = Ui.dp(this, 252);
        v.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                  View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = Math.min(v.getMeasuredWidth(), maxW);
        v.setLayoutParams(Ui.lp(w, v.getMeasuredHeight()));
    }

    private void download(Store.Msg m) {
        String url = Api.absUrl(m.mediaUrl);
        if (url.length() == 0) return;
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            String fname = m.mediaName == null || m.mediaName.length() == 0 ? "yunye-file" : m.mediaName;
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fname);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            dm.enqueue(r);
            Toast.makeText(this, "已开始下载到「下载」目录", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "下载失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onConvsChanged() { }

    @Override public void onNewMessages(List<Store.Msg> msgs) {
        boolean touched = false;
        for (Store.Msg m : msgs) {
            if (m.conv != convId) continue;
            if (m.id < 0) {
                // 本地乐观消息：进内存队列，状态由 1 发送中 → 2 发送失败原地更新
                if (!containsOptimistic(m)) optimistic.add(m);
            } else {
                // 服务器回执/新消息：移除同内容的乐观气泡，再按库重绘
                for (int i = optimistic.size() - 1; i >= 0; i--) {
                    Store.Msg p = optimistic.get(i);
                    if (p.mine && p.preview().equals(m.preview())) {
                        Db.get(this).deletePending(p.id);
                        optimistic.remove(i);
                    }
                }
            }
            if ("call".equals(m.kind)) handleCallMessage(m);
            touched = true;
        }
        if (touched) {
            renderHistory();
            store.markRead(convId);
        }
    }

    private boolean containsOptimistic(Store.Msg m) {
        for (Store.Msg p : optimistic) if (p == m) return true;
        return false;
    }

    private boolean consumePending(String body, long at) {
        for (int i = 0; i < pending.size(); i++) {
            String[] p = pending.get(i);
            if (body.equals(p[0]) && Math.abs(at - Long.parseLong(p[1])) < 120000L) {
                pending.remove(i);
                return true;
            }
        }
        return false;
    }

    @Override public void onSyncError(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override public void onRead(long conv, long uid, long lastId) {
        if (conv != convId) return;
        Long prev = peerReads.get(uid);
        long cur = prev == null ? 0L : prev;
        if (lastId > cur) peerReads.put(uid, lastId);
        updateReadLabels();
    }

    @Override public void onRecalled(long conv, long id) {
        if (conv != convId) return;
        renderHistory();
    }

    @Override public void onEdited(long conv, long id, String body) {
        if (conv != convId) return;
        renderHistory();
    }

    @Override public void onTyping(long conv, long uid, boolean active) {
        if (conv != convId || uid == Api.uid(this)) return;
        if (input == null) return;
        if (active) {
            if (input.getText().length() == 0) input.setHint("对方正在输入…");
        } else if (input.getHint() != null && input.getHint().toString().startsWith("对方正在输入")) {
            input.setHint("输入消息");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        com.qqstyle.im.data.Foreground.enter();
        if (store != null) { store.setActiveConv(convId); store.markRead(convId); }
    }

    @Override protected void onPause() {
        super.onPause();
        com.qqstyle.im.data.Foreground.leave();
        if (input != null) com.qqstyle.im.data.Drafts.put(this, convId, input.getText().toString());
        // 离开聊天页即停掉正在播放的语音，避免后台继续出声
        if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (recorder != null) { try { recorder.release(); } catch (Exception ignored) { } recorder = null; }
        if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
        if (store != null) {
            store.removeListener(this);
            store.setActiveConv(0);
            store.markRead(convId);
        }
    }
}

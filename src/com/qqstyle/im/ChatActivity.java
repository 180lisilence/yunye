package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Db;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 聊天页：文本 + 表情 + 图片 + 文件 + 语音，收发都走服务端，长轮询实时上屏。 */
public class ChatActivity extends Activity implements Store.Listener {

    private static final int REQ_IMAGE = 1001;
    private static final int REQ_FILE = 1002;
    private static final int REQ_AUDIO_PERM = 1003;

    private LinearLayout msgBox, panel;
    private ScrollView sv;
    private EditText input;
    private TextView send, voiceHint;
    private long convId;
    private String name = "好友";
    private int color = 0xFF12B7F5;
    private boolean group;
    private Store store;
    private long renderedMax = 0;
    private final java.util.List<String[]> pending = new java.util.ArrayList<String[]>();
    private MediaPlayer player;
    private MediaRecorder recorder;
    private File recFile;
    private long recStart;
    private boolean recording;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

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
        final Ui.Ico more = new Ui.Ico(this, Ui.Ico.MORE, Ui.dp(this, 24)).tint(Color.WHITE);
        bar.addView(more);
        root.addView(bar);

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
        bar2.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        root.addView(bar2, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        final Ui.Ico voice = new Ui.Ico(this, Ui.Ico.VOICE, Ui.dp(this, 26)).tint(0xFF444444);
        bar2.addView(voice);

        voiceHint = Ui.text(this, "", 14, Ui.BLUE);
        voiceHint.setVisibility(View.GONE);

        input = new EditText(this);
        input.setHint("输入消息");
        input.setTextSize(15);
        input.setHintTextColor(Ui.TEXT_HINT);
        input.setBackground(Ui.round(Ui.PAGE_BG, Ui.dp(this, Ui.BUBBLE_RADIUS + 10)));
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        input.setSingleLine(false);
        input.setMaxLines(4);
        LinearLayout.LayoutParams ip = Ui.lpw(1);
        ip.leftMargin = Ui.dp(this, 8);
        ip.rightMargin = Ui.dp(this, 8);
        bar2.addView(input, ip);

        final Ui.Ico emoji = new Ui.Ico(this, Ui.Ico.EMOJI, Ui.dp(this, 26)).tint(0xFF444444);
        bar2.addView(emoji);
        final Ui.Ico plus = new Ui.Ico(this, Ui.Ico.PLUS, Ui.dp(this, 26)).tint(0xFF444444);
        LinearLayout.LayoutParams pp = Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26));
        pp.leftMargin = Ui.dp(this, 10);
        bar2.addView(plus, pp);

        send = Ui.boldText(this, "发送", 14, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 16)));
        send.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32));
        sp.leftMargin = Ui.dp(this, 8);
        send.setVisibility(View.GONE);
        bar2.addView(send, sp);

        /* 表情/更多面板 */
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
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(ChatActivity.this, group ? GroupActivity.class : ProfileActivity.class);
                i.putExtra("convId", convId);
                i.putExtra("name", name);
                i.putExtra("color", color);
                i.putExtra("group", group);
                startActivity(i);
            }
        });

        setContentView(root);

        store.setActiveConv(convId);
        store.markRead(convId);
        store.addListener(this);
        renderHistory();
    }

    /* ---------------- 面板 ---------------- */

    private TextView panelItem(String label, View.OnClickListener l) {
        TextView t = Ui.text(this, label, 14, 0xFF333333);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(0xFFF2F3F5, Ui.dp(this, 10)));
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22));
        t.setOnClickListener(l);
        return t;
    }

    private void showEmojiPanel() {
        panel.removeAllViews();
        panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        if (panel.getVisibility() != View.VISIBLE) return;
        String[] es = {"😀", "😄", "😁", "😆", "😅", "😂", "🙂", "😊", "😍", "🥰", "😘", "😜",
                "🤔", "😎", "😭", "😡", "👍", "👎", "👏", "🙏", "💪", "🎉", "❤️", "🔥"};
        LinearLayout row = null;
        for (int i = 0; i < es.length; i++) {
            if (i % 8 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                panel.addView(row);
            }
            final String e = es[i];
            TextView t = Ui.text(this, e, 22, 0xFF333333);
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = Ui.lpw(1);
            lp.topMargin = Ui.dp(this, 4);
            lp.bottomMargin = Ui.dp(this, 4);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    input.getText().insert(input.getSelectionStart(), e);
                }
            });
            row.addView(t, lp);
        }
    }

    private void showMorePanel() {
        panel.removeAllViews();
        panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        if (panel.getVisibility() != View.VISIBLE) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(row);
        LinearLayout.LayoutParams lp = Ui.lpw(1);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        row.addView(panelItem("图片", new View.OnClickListener() {
            @Override public void onClick(View v) {
                panel.setVisibility(View.GONE);
                pick(REQ_IMAGE, "image/*");
            }
        }), lp);
        row.addView(panelItem("文件", new View.OnClickListener() {
            @Override public void onClick(View v) {
                panel.setVisibility(View.GONE);
                pick(REQ_FILE, "*/*");
            }
        }), lp);
        row.addView(panelItem("语音", new View.OnClickListener() {
            @Override public void onClick(View v) { panel.setVisibility(View.GONE); toggleRecord(); }
        }), lp);
        row.addView(panelItem("位置", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(ChatActivity.this, "位置共享还没开通", Toast.LENGTH_SHORT).show();
            }
        }), lp);
    }

    private void pick(int req, String type) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType(type);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "选择文件"), req);
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------------- 上传发送 ---------------- */

    @Override protected void onActivityResult(int req, int r, Intent data) {
        super.onActivityResult(req, r, data);
        if (r != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final boolean isImage = req == REQ_IMAGE;
        Toast.makeText(this, isImage ? "正在上传图片…" : "正在上传文件…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    byte[] bytes = MediaUtil.readBytes(ChatActivity.this, uri);
                    String fname = MediaUtil.displayName(ChatActivity.this, uri);
                    JSONObject o = Api.upload(ChatActivity.this, bytes, fname, isImage ? "image" : "file");
                    final String url = o.optString("url");
                    final long size = o.optLong("size", bytes.length);
                    final String kind = isImage ? "image" : "file";
                    final String body = isImage ? "[图片]" : "[文件] " + fname;
                    ui.post(new Runnable() {
                        @Override public void run() {
                            pending.add(new String[]{body, String.valueOf(System.currentTimeMillis())});
                            store.sendMedia(convId, kind, body, url, fname, size, 0);
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(ChatActivity.this, "上传失败：" + msg, Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }, "yunye-upload").start();
    }

    /* ---------------- 语音 ---------------- */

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
            voiceHint.setText("● 正在录音…再点麦克风结束");
            panel.setVisibility(View.GONE);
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
        Toast.makeText(this, "正在上传语音…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    byte[] bytes = readAll(f);
                    JSONObject o = Api.upload(ChatActivity.this, bytes, f.getName(), "voice");
                    final String url = o.optString("url");
                    final long size = o.optLong("size", bytes.length);
                    final String body = "[语音] " + dur + "″";
                    ui.post(new Runnable() {
                        @Override public void run() {
                            pending.add(new String[]{body, String.valueOf(System.currentTimeMillis())});
                            store.sendMedia(convId, "voice", body, url, f.getName(), size, dur);
                        }
                    });
                } catch (Exception e) {
                    final String msg = Api.friendly(e);
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(ChatActivity.this, "语音上传失败：" + msg, Toast.LENGTH_SHORT).show(); }
                    });
                } finally {
                    f.delete();
                }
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

    /* ---------------- 渲染 ---------------- */

    private void renderHistory() {
        List<Store.Msg> msgs = Db.get(this).loadMsgs(convId, 60);
        msgBox.removeAllViews();
        renderedMax = 0;
        if (msgs.isEmpty()) {
            addTimeHeader("会话已建立，发条消息试试");
            return;
        }
        long lastAt = msgs.get(0).at;
        for (Store.Msg m : msgs) {
            if (m.at - lastAt > 6 * 60 * 1000L) addTimeHeader(dayOf(m.at));
            lastAt = m.at;
            addBubble(m);
            if (m.id > renderedMax) renderedMax = m.id;
        }
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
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

    private void addBubble(Store.Msg m) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(m.mine ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(rp);

        String who = m.mine ? "我" : (m.senderName != null && m.senderName.length() > 0 ? m.senderName : name);
        int ac = m.mine ? 0xFF3B7BFF : color;
        Ui.Avatar av = new Ui.Avatar(this, who, ac, Ui.dp(this, 38), !m.mine && group);

        View content = buildContent(m);
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(this, 8);
        bp.rightMargin = Ui.dp(this, 8);
        if (m.mine) { row.addView(content, bp); row.addView(av); }
        else { row.addView(av); row.addView(content, bp); }
        msgBox.addView(row);
        if (m.id > renderedMax) renderedMax = m.id;

        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(View.FOCUS_DOWN); }
        });
    }

    /** 按类型生成气泡内容。 */
    private View buildContent(Store.Msg m) {
        String kind = m.kind == null ? "text" : m.kind;
        if (kind.equals("image")) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, 8)));
            iv.setMaxWidth(Ui.dp(this, 190));
            iv.setMaxHeight(Ui.dp(this, 240));
            iv.setMinimumWidth(Ui.dp(this, 90));
            iv.setMinimumHeight(Ui.dp(this, 90));
            final String url = Api.absUrl(m.mediaUrl);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (url.length() == 0) return;
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Exception ignored) { }
                }
            });
            if (url.length() > 0) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        Bitmap bmp = MediaUtil.loadImage(url, 400);
                        if (bmp != null) ui.post(new Runnable() {
                            @Override public void run() {
                                iv.setImageBitmap(bmp);
                                int w = bmp.getWidth(), h = bmp.getHeight();
                                int maxW = Ui.dp(ChatActivity.this, 190);
                                int vw = Math.max(Ui.dp(ChatActivity.this, 90), Math.min(maxW, w));
                                int vh = (int) (vw * (float) h / (float) w);
                                int maxH = Ui.dp(ChatActivity.this, 240);
                                if (vh > maxH) vh = maxH;
                                iv.setLayoutParams(Ui.lp(vw, vh));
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
            TextView icon = Ui.text(this, "🔊", 16, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
            int dur = m.mediaDur > 0 ? m.mediaDur : 1;
            int w = Ui.dp(this, Math.min(180, 60 + dur * 12));
            TextView len = Ui.text(this, " " + dur + "″", 13, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
            box.addView(icon);
            box.addView(len);
            box.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String url = Api.absUrl(m.mediaUrl);
                    if (url.length() == 0) return;
                    if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
                    player = MediaUtil.playVoice(ChatActivity.this, url);
                    if (player == null) Toast.makeText(ChatActivity.this, "播放失败", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams lp = Ui.lp(w, ViewGroup.LayoutParams.WRAP_CONTENT);
            box.setLayoutParams(lp);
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
            TextView t2 = Ui.text(this, MediaUtil.humanSize(m.mediaSize) + "  点击下载", 11,
                    m.mine ? 0xFFEFF5FF : Ui.TEXT_HINT);
            box.addView(t1);
            box.addView(t2);
            box.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String url = Api.absUrl(m.mediaUrl);
                    if (url.length() == 0 || m.mediaUrl == null) return;
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        String ext = MimeTypeMap.getFileExtensionFromUrl(url);
                        String mime = ext == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase(Locale.ROOT));
                        if (mime != null) i.setDataAndType(Uri.parse(url), mime);
                        startActivity(i);
                    } catch (Exception e) {
                        Toast.makeText(ChatActivity.this, "没有可打开该文件的应用，链接：" + url, Toast.LENGTH_LONG).show();
                    }
                }
            });
            return box;
        }
        TextView body = Ui.text(this, m.body, 15, m.mine ? Ui.MY_BUBBLE_TEXT : Ui.OTHER_BUBBLE_TEXT);
        body.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        body.setMaxWidth(Ui.dp(this, 252));
        body.setBackground(Ui.round(m.mine ? Ui.MY_BUBBLE : Ui.OTHER_BUBBLE, Ui.dp(this, Ui.BUBBLE_RADIUS)));
        return body;
    }

    /* ---------------- Store.Listener ---------------- */

    @Override public void onConvsChanged() { }

    @Override public void onNewMessages(List<Store.Msg> msgs) {
        boolean appended = false;
        for (Store.Msg m : msgs) {
            if (m.conv != convId) continue;
            if (m.id < 0) {
                addBubble(m);
                appended = true;
                continue;
            }
            if (m.id == renderedMax) continue;
            if (m.mine && consumePending(m.preview(), m.at)) {
                if (m.id > renderedMax) renderedMax = m.id;
                continue;
            }
            addBubble(m);
            appended = true;
        }
        if (appended) store.markRead(convId);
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

    @Override protected void onResume() {
        super.onResume();
        com.qqstyle.im.data.Foreground.enter();
        if (store != null) { store.setActiveConv(convId); store.markRead(convId); }
    }

    @Override protected void onPause() {
        super.onPause();
        com.qqstyle.im.data.Foreground.leave();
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

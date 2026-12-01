package com.qqstyle.im;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;

/** 通话页：目前是通话信令（呼叫 / 接听 / 挂断 / 时长记录），不含音视频流。 */
public class CallActivity extends Activity {

    public static final String EXT_CONV = "convId";
    public static final String EXT_NAME = "name";
    public static final String EXT_COLOR = "color";
    public static final String EXT_OUT = "outgoing";
    public static final String EXT_TYPE = "type";

    private long conv, startedAt;
    private String peer, type = "voice";
    private boolean outgoing;
    private TextView status, timer;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean ended = false;
    private Ringtone ringtone;
    private Vibrator vibrator;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        conv = getIntent().getLongExtra(EXT_CONV, 0);
        peer = getIntent().getStringExtra(EXT_NAME);
        outgoing = getIntent().getBooleanExtra(EXT_OUT, true);
        type = getIntent().getStringExtra(EXT_TYPE);
        if (type == null) type = "voice";
        int color = getIntent().getIntExtra(EXT_COLOR, Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(Ui.dp(this, 24), Ui.dp(this, 70), Ui.dp(this, 24), Ui.dp(this, 50));

        root.addView(new Ui.Avatar(this, peer, color, Ui.dp(this, 92)));

        TextView nm = Ui.boldText(this, peer, 20, Ui.TEXT_MAIN);
        root.addView(nm, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        status = Ui.text(this, outgoing ? "正在呼叫…" : "来电 · 等待接听", 13, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 8);
        root.addView(status, sp);

        timer = Ui.text(this, "00:00", 15, Ui.TEXT_HINT);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(this, 6);
        root.addView(timer, tp);

        TextView note = Ui.text(this, "当前版本只做通话信令与记录，音视频流尚未接入", 11, Ui.TEXT_HINT);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(this, 4);
        root.addView(note, np);

        root.addView(ViewHelper.spacer(this, 40));

        TextView hang = Ui.boldText(this, "挂断", 16, 0xFFFFFFFF);
        hang.setGravity(Gravity.CENTER);
        hang.setBackground(Ui.round(Ui.UNREAD, Ui.dp(this, 34)));
        hang.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finishCall(); }
        });
        root.addView(hang, Ui.lp(Ui.dp(this, 180), Ui.dp(this, 52)));

        TextView cancel = Ui.text(this, "返回聊天", 13, Ui.TEXT_SUB);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, Ui.dp(this, 14), 0, 0);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        root.addView(cancel);

        setContentView(root);

        startedAt = System.currentTimeMillis();
        startRinging();
        sendSignal("ring");
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (!ended) status.setText(outgoing ? "呼叫中，等待对方接听" : "已接听");
            }
        }, 1500);
        tick();
    }

    private void tick() {
        if (ended) return;
        long s = (System.currentTimeMillis() - startedAt) / 1000;
        timer.setText(String.format(java.util.Locale.CHINA, "%02d:%02d", s / 60, s % 60));
        ui.postDelayed(new Runnable() { @Override public void run() { tick(); } }, 1000);
    }

    /** 呼叫阶段：响铃 + 震动，接听/挂断/页面销毁时停掉。 */
    private void startRinging() {
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            ringtone = RingtoneManager.getRingtone(this, uri);
            if (ringtone != null) {
                if (android.os.Build.VERSION.SDK_INT >= 28) ringtone.setLooping(true);
                ringtone.play();
            }
        } catch (Exception ignored) { }
        try {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(new long[]{0, 600, 600}, 0);
            }
        } catch (Exception ignored) { }
    }

    private void stopRinging() {
        try { if (ringtone != null && ringtone.isPlaying()) ringtone.stop(); } catch (Exception ignored) { }
        try { if (vibrator != null) vibrator.cancel(); } catch (Exception ignored) { }
        ringtone = null;
        vibrator = null;
    }

    private void finishCall() {
        if (ended) return;
        ended = true;
        stopRinging();
        long dur = (System.currentTimeMillis() - startedAt) / 1000;
        sendSignal("end:" + dur);
        finish();
    }

    private void sendSignal(final String state) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String body = "{\"call\":\"" + type + "\",\"state\":\"" + state + "\"}";
                    Api.sendMedia(CallActivity.this, conv, "call", body, "", "", 0, 0,
                            "c" + System.currentTimeMillis());
                } catch (Exception ignored) { }
            }
        }, "yunye-call").start();
    }

    @Override public void onBackPressed() {
        finishCall();
    }

    /** 小工具：占位间距。 */
    static final class ViewHelper {
        static View spacer(android.content.Context c, int dp) {
            View v = new View(c);
            v.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, dp)));
            return v;
        }
    }
}

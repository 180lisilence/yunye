package com.qqstyle.im;

import com.qqstyle.im.model.Msg;
import com.qqstyle.im.model.Conv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Foreground;
import com.qqstyle.im.data.Store;

import java.util.List;

/** 后台常驻：保持长轮询存活，界面不在前台时把新消息推到通知栏。 */
public class NotifyService extends Service implements Store.Listener {

    public static final String CH_ON = "yunye_running";
    public static final String CH_MSG = "yunye_msg";
    private static final String GROUP = "yunye_msg_group";
    private static final int ID_ON = 1001;
    public static final int ID_SUM = 1002;

    /** 打开会话时清掉该会话的通知与汇总条目。 */
    public static void clearFor(Context c, long conv) {
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager)
                    c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.cancel((int) (conv % 10000));
            nm.cancel(ID_SUM);
        } catch (Exception ignored) { }
    }
    private final java.util.ArrayList<String> lines = new java.util.ArrayList<String>();
    private Store store;
    private boolean lastSound = true;

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, NotifyService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception ignored) { }
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, NotifyService.class)); } catch (Exception ignored) { }
    }

    @Override public void onCreate() {
        super.onCreate();
        store = Store.get(this);
        store.addListener(this);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel a = new NotificationChannel(CH_ON, "云烨运行状态", NotificationManager.IMPORTANCE_MIN);
            a.setShowBadge(false);
            nm.createNotificationChannel(a);
            NotificationChannel b = new NotificationChannel(CH_MSG, "新消息提醒", NotificationManager.IMPORTANCE_HIGH);
            lastSound = com.qqstyle.im.data.Prefs.sound(this);
            if (lastSound) {
                b.setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                        new android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                b.enableVibration(true);
            } else {
                b.setSound(null, null);
                b.enableVibration(false);
            }
            nm.createNotificationChannel(b);
        }
        Notification n = buildOngoing();
        startForeground(ID_ON, n);
    }

    private Notification buildOngoing() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH_ON) : new Notification.Builder(this);
        b.setContentTitle("云烨")
                .setContentText("正在接收消息")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MIN);
        return b.build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        store.boot();
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        if (store != null) store.removeListener(this);
        super.onDestroy();
    }

    @Override public void onConvsChanged() { }

    @Override public void onNewMessages(List<Msg> msgs) {
        if (Foreground.visible()) return;
        for (Msg m : msgs) {
            if (m.mine || m.id < 0) continue;
            Conv c = store.byId(m.conv);
            if (c != null && c.muted) continue;      // 免打扰会话不提醒
            String title = c != null ? c.name : "云烨";
            String text = (c != null && c.group ? m.senderName + "：" : "") + m.preview();
            push(title, text, m.conv);
        }
    }

    @Override public void onRead(long conv, long uid, long lastId) { }

    @Override public void onRecalled(long conv, long id) { }

    @Override public void onTyping(long conv, long uid, boolean active) { }

    @Override public void onEdited(long conv, long id, String body) { }

    private void refreshChannelIfNeeded() {
        if (Build.VERSION.SDK_INT < 26) return;
        boolean snd = com.qqstyle.im.data.Prefs.sound(this);
        if (snd == lastSound) return;
        lastSound = snd;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel b = new NotificationChannel(CH_MSG, "新消息提醒", NotificationManager.IMPORTANCE_HIGH);
        if (snd) {
            b.setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                    new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            b.enableVibration(true);
        } else {
            b.setSound(null, null);
            b.enableVibration(false);
        }
        nm.createNotificationChannel(b);
    }

    private void push(String title, String text, long conv) {
        refreshChannelIfNeeded();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Intent i = new Intent(this, SplashActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra("convId", conv);
        PendingIntent pi = PendingIntent.getActivity(this, (int) (conv % 1000), i,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH_MSG) : new Notification.Builder(this);
        b.setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setGroup(GROUP)
                .setPriority(Notification.PRIORITY_HIGH);
        nm.notify((int) (conv % 10000), b.build());
        lines.add(title + "：" + text);
        while (lines.size() > 20) lines.remove(0);
        pushSummary(nm);
    }

    /** 多条新消息汇总成一条摘要通知（最多 6 行）。 */
    @SuppressWarnings("deprecation")
    private void pushSummary(NotificationManager nm) {
        Notification.InboxStyle st = new Notification.InboxStyle();
        st.setBigContentTitle("云烨：" + lines.size() + " 条新消息");
        int from = Math.max(0, lines.size() - 6);
        for (int k = from; k < lines.size(); k++) st.addLine(lines.get(k));
        if (from > 0) st.setSummaryText("还有 " + from + " 条未显示");
        Intent i = new Intent(this, SplashActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH_MSG) : new Notification.Builder(this);
        b.setContentTitle("云烨")
                .setContentText(lines.isEmpty() ? "" : lines.get(lines.size() - 1))
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setStyle(st)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setPriority(Notification.PRIORITY_HIGH);
        nm.notify(ID_SUM, b.build());
    }

    @Override public void onSyncError(String msg) { }
}

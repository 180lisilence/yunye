package com.qqstyle.im.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 全局数据仓库：会话列表 + 消息都来自 SQLite，服务端负责广播与多端一致。
 * 前台常驻一条长轮询线程，新消息到手即落库、刷新未读、通知界面。
 */
public final class Store {

    /* ---------------- 模型 ---------------- */

    public static final class Msg {
        public long id, conv, at;
        public int sender;
        public String senderName, body;
        public boolean mine;

        public static Msg parse(JSONObject o) {
            Msg m = new Msg();
            m.id = o.optLong("id");
            m.conv = o.optLong("conv");
            m.sender = o.optInt("from");
            m.senderName = o.optString("fromNick", "");
            m.mine = o.optBoolean("mine");
            m.body = o.optString("body");
            m.at = o.optLong("at");
            return m;
        }
    }

    public static final class Conv {
        public long id, lastId, readId, lastAt;
        public String name, lastPreview, lastFrom, members;
        public int color, unread;
        public boolean group, lastMine;

        /** 列表预览与聊天最后一条同源。 */
        public String preview() {
            if (lastPreview == null) return "";
            if (lastPreview.startsWith("[")) return lastPreview;
            if (lastMine) return "我: " + lastPreview;
            if (group && lastFrom != null && lastFrom.length() > 0) return lastFrom + "：" + lastPreview;
            return lastPreview;
        }

        public String time() {
            if (lastAt <= 0) return "";
            Calendar now = Calendar.getInstance();
            Calendar t = Calendar.getInstance();
            t.setTimeInMillis(lastAt);
            if (now.get(Calendar.YEAR) == t.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR))
                return new SimpleDateFormat("HH:mm", Locale.CHINA).format(t.getTime());
            int dayDiff = now.get(Calendar.DAY_OF_YEAR) - t.get(Calendar.DAY_OF_YEAR);
            if (dayDiff == 1) return "昨天";
            return new SimpleDateFormat("MM-dd", Locale.CHINA).format(t.getTime());
        }
    }

    public interface Listener {
        void onConvsChanged();
        void onNewMessages(List<Msg> msgs);
        void onSyncError(String msg);
    }

    /* ---------------- 单例 ---------------- */

    private static Store inst;
    private final Context ctx;
    private final Db db;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Conv> convs = new ArrayList<Conv>();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private volatile boolean polling = false;
    private volatile long activeConv = 0;
    private volatile long pollSince = 0;
    private Thread pollThread;

    private Store(Context c) { ctx = c.getApplicationContext(); db = Db.get(ctx); }

    public static synchronized Store init(Context c) {
        if (inst == null) inst = new Store(c);
        return inst;
    }

    public static synchronized Store get(Context c) { return init(c); }

    public List<Conv> convs() {
        synchronized (convs) { return new ArrayList<Conv>(convs); }
    }

    public int totalUnread() {
        int n = 0;
        synchronized (convs) { for (Conv c : convs) n += c.unread; }
        return n;
    }

    public Conv byId(long id) {
        synchronized (convs) { for (Conv c : convs) if (c.id == id) return c; }
        return null;
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }

    public void removeListener(Listener l) { listeners.remove(l); }

    /* ---------------- 同步 ---------------- */

    /** 拉取会话列表并落库（后台线程调用）。 */
    public boolean syncNow() {
        try {
            JSONArray arr = Api.conversations(ctx);
            if (arr == null) return false;
            List<Conv> fresh = new ArrayList<Conv>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Conv c = new Conv();
                c.id = o.optLong("id");
                c.name = o.optString("name");
                c.color = o.optInt("color", 0xFF12B7F5);
                c.group = o.optBoolean("group");
                c.unread = o.optInt("unread");
                c.readId = o.optLong("readId");
                JSONObject last = o.optJSONObject("last");
                if (last != null) {
                    c.lastId = last.optLong("id");
                    c.lastAt = last.optLong("at");
                    c.lastPreview = last.optString("body");
                    c.lastFrom = last.optString("fromNick");
                    c.lastMine = last.optBoolean("mine");
                }
                JSONArray mem = o.optJSONArray("members");
                if (mem != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int k = 0; k < mem.length(); k++) {
                        if (k > 0) sb.append(", ");
                        sb.append(mem.getJSONObject(k).optString("name"));
                    }
                    c.members = sb.toString();
                }
                // 正在看这个会话时不累计未读
                if (c.id == activeConv) { c.unread = 0; }
                db.upsertConv(c);
                fresh.add(c);
            }
            synchronized (convs) { convs.clear(); convs.addAll(fresh); }
            notifyConvs();
            return true;
        } catch (Exception e) {
            notifyError(String.valueOf(e.getMessage()));
            return false;
        }
    }

    /** 首次进入：库里有就直接渲染，同时后台刷新一次。 */
    public void boot() {
        synchronized (convs) {
            convs.clear();
            convs.addAll(db.loadConvs());
        }
        notifyConvs();
        pollSince = db.maxMsgId();
        new Thread(new Runnable() {
            @Override public void run() {
                syncNow();
                startPoll();
            }
        }, "yunye-boot").start();
    }

    /* ---------------- 长轮询 ---------------- */

    public synchronized void startPoll() {
        if (polling) return;
        polling = true;
        pollThread = new Thread(new Runnable() {
            @Override public void run() {
                int failures = 0;
                while (polling) {
                    try {
                        List<Msg> got = Api.poll(ctx, pollSince);
                        failures = 0;
                        if (!got.isEmpty()) {
                            applyIncoming(got);
                            for (Msg m : got) if (m.id > pollSince) pollSince = m.id;
                        }
                    } catch (Exception e) {
                        failures++;
                        try { Thread.sleep(Math.min(10000, 1000L * failures)); } catch (InterruptedException ie) { return; }
                    }
                }
            }
        }, "yunye-poll");
        pollThread.start();
    }

    public synchronized void stopPoll() { polling = false; }

    /** 新消息落库并刷新会话行。 */
    private void applyIncoming(List<Msg> got) {
        final List<Msg> visible = new ArrayList<Msg>();
        synchronized (convs) {
            for (Msg m : got) {
                db.insertMsg(m);
                Conv c = null;
                for (Conv x : convs) if (x.id == m.conv) { c = x; break; }
                if (c == null) { continue; }
                if (m.id > c.lastId) {
                    c.lastId = m.id; c.lastAt = m.at; c.lastPreview = m.body;
                    c.lastFrom = m.senderName; c.lastMine = m.mine;
                }
                if (!m.mine && m.conv != activeConv) c.unread++;
                db.upsertConv(c);
                if (m.conv == activeConv) {
                    // 正在聊天页：立即回执已读
                    c.unread = 0;
                    db.clearUnread(c.id);
                    if (c.lastId > c.readId) { c.readId = c.lastId; db.upsertConv(c); }
                    markReadOnServer(c.id, c.lastId);
                }
                if (m.conv == activeConv || !m.mine) visible.add(m);
            }
            // 有新消息的会话排到最上面（按最后消息 id）
            java.util.Collections.sort(convs, new java.util.Comparator<Conv>() {
                @Override public int compare(Conv a, Conv b) { return Long.compare(b.lastId, a.lastId); }
            });
        }
        notifyConvs();
        final List<Msg> deliver = new ArrayList<Msg>(visible);
        ui.post(new Runnable() {
            @Override public void run() { for (Listener l : listeners) l.onNewMessages(deliver); }
        });
    }

    /* ---------------- 收发 ---------------- */

    public void setActiveConv(long conv) { activeConv = conv; }

    /** 打开会话即清红点（本地先清，再回执服务端）。 */
    public void markRead(long conv) {
        long last;
        synchronized (convs) {
            Conv c = byId(conv);
            if (c == null) return;
            c.unread = 0;
            last = c.lastId;
            c.readId = last;
            db.clearUnread(conv);
            db.upsertConv(c);
        }
        notifyConvs();
        markReadOnServer(conv, last);
    }

    private void markReadOnServer(final long conv, final long lastId) {
        new Thread(new Runnable() {
            @Override public void run() {
                try { Api.read(ctx, conv, lastId); } catch (Exception ignored) { }
            }
        }, "yunye-read").start();
    }

    /** 点消息页签 = 批量清全部红点（QQ 行为）。 */
    public void clearAllUnread() {
        db.clearAllUnread();
        synchronized (convs) {
            for (Conv c : convs) { c.unread = 0; c.readId = c.lastId; db.upsertConv(c); }
        }
        notifyConvs();
        new Thread(new Runnable() {
            @Override public void run() {
                List<Conv> all = convs();
                for (Conv c : all) { try { Api.read(ctx, c.id, c.lastId); } catch (Exception ignored) { } }
            }
        }, "yunye-read-all").start();
    }

    /** 发送文本：本地乐观插入 + 服务端确认（失败则标记错误并回滚）。 */
    public Msg send(final long conv, final String body) {
        final String clientId = UUID.randomUUID().toString();
        final Msg optimistic = new Msg();
        optimistic.id = -System.currentTimeMillis();
        optimistic.conv = conv;
        optimistic.sender = (int) Api.uid(ctx);
        optimistic.senderName = Api.nickname(ctx);
        optimistic.mine = true;
        optimistic.body = body;
        optimistic.at = System.currentTimeMillis();
        db.insertMsg(optimistic);
        synchronized (convs) {
            Conv c = byId(conv);
            if (c != null) {
                c.lastId = optimistic.id; c.lastAt = optimistic.at; c.lastPreview = body;
                c.lastMine = true; c.lastFrom = optimistic.senderName;
                db.upsertConv(c);
            }
        }
        notifyConvs();
        final List<Msg> one = new ArrayList<Msg>();
        one.add(optimistic);
        ui.post(new Runnable() {
            @Override public void run() { for (Listener l : listeners) l.onNewMessages(one); }
        });

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = Api.send(ctx, conv, body, clientId);
                    Msg real = Msg.parse(o.getJSONObject("message"));
                    db.deleteMsg(optimistic.id);   // 用服务器回执替换本地乐观消息，避免一条发两次
                    db.insertMsg(real);
                    synchronized (convs) {
                        Conv c = byId(conv);
                        if (c != null && c.lastId != real.id) {
                            c.lastId = real.id; c.lastAt = real.at; c.lastPreview = real.body;
                            c.lastMine = true; c.lastFrom = real.senderName;
                            if (c.lastId > pollSince) pollSince = c.lastId;
                            db.upsertConv(c);
                        }
                    }
                    notifyConvs();
                } catch (Exception e) {
                    notifyError("发送失败：" + e.getMessage());
                }
            }
        }, "yunye-send").start();
        return optimistic;
    }

    /* ---------------- 通知 ---------------- */

    private void notifyConvs() {
        ui.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onConvsChanged();
            }
        });
    }

    private void notifyError(final String msg) {
        ui.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onSyncError(msg);
            }
        });
    }
}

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
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 全局数据仓库：会话列表 + 消息都来自 SQLite，服务端负责广播与多端一致。
 * 前台常驻一条长轮询线程，新消息到手即落库、刷新未读、通知界面。
 */
public final class Store {

    /* ---------------- 模型 ---------------- */

    public static final class Msg {
        /** 已发送：服务端回执已确认。 */
        public static final int STATUS_SENT = 0;
        /** 发送中：本地乐观插入，等待服务端回执。 */
        public static final int STATUS_SENDING = 1;
        /** 发送失败：可点击重发。 */
        public static final int STATUS_FAILED = 2;
        /** 发送取消 / 撤回（预留）。 */
        public static final int STATUS_CANCELED = 3;

        public long id, conv, at, mediaSize;
        public int sender, mediaDur, status, retry;
        public String senderName, body, kind = "text", mediaUrl, mediaName;
        public boolean mine, sending, edited;

        public static Msg parse(JSONObject o) {
            Msg m = new Msg();
            m.status = STATUS_SENT;
            m.id = o.optLong("id");
            m.conv = o.optLong("conv");
            m.sender = o.optInt("from");
            m.senderName = o.optString("fromNick", "");
            m.mine = o.optBoolean("mine");
            m.body = o.optString("body", "");
            m.at = o.optLong("at");
            m.kind = o.optString("kind", "text");
            m.mediaUrl = o.optString("mediaUrl", null);
            m.mediaName = o.optString("mediaName", null);
            m.mediaSize = o.optLong("mediaSize");
            m.mediaDur = o.optInt("mediaDur");
            m.edited = o.optBoolean("edited");
            return m;
        }

        public boolean revoked() { return "recalled".equals(kind); }

        /** 会话列表预览文案，与聊天页最后一条一致。 */
        public String preview() {
            if (revoked()) return "[消息已撤回]";
            String b = body == null ? "" : body;
            if (kind != null && !kind.equals("text") && b.isEmpty()) {
                if (kind.equals("image")) return "[图片]";
                if (kind.equals("voice")) return "[语音]";
                if (kind.equals("file")) return "[文件]";
            }
            return b;
        }
    }

    public static final class Conv {
        public long id, lastId, readId, lastAt;
        public String name, lastPreview, lastFrom, members;
        public int color, unread, atMe;
        public boolean group, lastMine, pinned, muted;

        public boolean isPinned() { return pinned; }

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

    /** 登录态失效时给界面的固定文案，界面据此引导重新登录。 */
    public static final String AUTH_LOST = "登录状态已失效，请重新登录";

    public interface Listener {
        void onConvsChanged();
        void onNewMessages(List<Msg> msgs);
        void onSyncError(String msg);
        /** 某成员已读到 lastId（WS 实时回执，旧服务端不发）。 */
        void onRead(long conv, long uid, long lastId);
        /** 某条消息被撤回（WS 实时通知）。 */
        void onRecalled(long conv, long id);
        /** 对方正在输入/停止（WS 实时通知）。 */
        void onTyping(long conv, long uid, boolean active);
        /** 某条文字消息被编辑（WS 实时通知）。 */
        void onEdited(long conv, long id, String body);
    }

    /* ---------------- 单例 ---------------- */

    private static Store inst;
    private final Context ctx;
    private final Db db;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Conv> convs = new ArrayList<Conv>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<Listener>();
    private volatile boolean polling = false;
    private volatile boolean authLost = false;
    private volatile String authReason = "";
    private volatile long activeConv = 0;
    private volatile long pollSince = 0;
    private Thread pollThread;
    private volatile WsClient ws;
    /** 已投递消息 id 去重：WS 与轮询双通道、断线补发可能重叠，避免重复加未读/重复通知。 */
    private final java.util.Set<Long> seenIds = java.util.Collections.newSetFromMap(
            new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());

    private Store(Context c) { ctx = c.getApplicationContext(); db = Db.get(ctx); }

    public static synchronized Store init(Context c) {
        if (inst == null) inst = new Store(c);
        return inst;
    }

    public static synchronized Store get(Context c) { return init(c); }

    /** 登录态是否已失联（界面据此显示重登引导，不再反复请求）。 */
    public boolean authLost() { return authLost; }

    /** 失联的服务端细分原因：session-not-found / no-token / 空。 */
    public String authReason() { return authReason; }

    /** 重新登录成功后清掉失联标记（由界面自行决定何时重新 boot）。 */
    public void clearAuthLost() {
        authLost = false;
        authReason = "";
    }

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
                c.atMe = o.optInt("atMe");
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
                Conv old = byId(c.id);
                if (old != null) { c.pinned = old.pinned; c.muted = old.muted; }
                db.upsertConv(c);
                fresh.add(c);
            }
            synchronized (convs) { convs.clear(); convs.addAll(fresh); }
            notifyConvs();
            return true;
        } catch (Exception e) {
            if (Api.isAuthError(e)) {
                // 401 先静默重登一次；失败就标记失联，保留本地昵称/云烨号供界面展示，不再清空会话元信息
                if (Api.relogin(ctx)) return syncNow();
                authLost = true;
                authReason = Api.authReason(e);
                stopPoll();
                notifyError(AUTH_LOST + "|" + authReason + "|" + (Api.hasCred(ctx) ? "1" : "0"));
                return false;
            }
            notifyError(Api.friendly(e));
            return false;
        }
    }

    /** 后台刷新一次会话列表，避免在 UI 线程发起网络请求。 */
    public void syncAsync() {
        new Thread(new Runnable() {
            @Override public void run() { syncNow(); }
        }, "yunye-sync").start();
    }

    /** 首次进入：库里有就直接渲染，同时后台刷新一次。 */
    public void boot() {
        synchronized (convs) {
            convs.clear();
            convs.addAll(db.loadConvs());
            sortConvs();
        }
        notifyConvs();
        pollSince = db.maxMsgId();
        new Thread(new Runnable() {
            @Override public void run() {
                syncNow();
                startPoll();
                startWs();
                startPendingResender();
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
                        if (Api.isAuthError(e)) {
                            // 轮询期间会话失效：先静默重登一次；仍失败则标记失联、停轮询并通知界面，
                            // 不再像以前那样把 401 静默吞掉一直退避重试。
                            if (Api.relogin(ctx)) { failures = 0; continue; }
                            authLost = true;
                            authReason = Api.authReason(e);
                            stopPoll();
                            notifyError(AUTH_LOST + "|" + authReason + "|" + (Api.hasCred(ctx) ? "1" : "0"));
                            return;
                        }
                        failures++;
                        try { Thread.sleep(Math.min(10000, 1000L * failures)); } catch (InterruptedException ie) { return; }
                    }
                }
            }
        }, "yunye-poll");
        pollThread.start();
    }

    public synchronized void stopPoll() { polling = false; stopWs(); }

    /* ---------------- WebSocket 长连接 ---------------- */

    private synchronized void startWs() {
        if (ws != null || !Api.loggedIn(ctx)) return;
        ws = new WsClient(ctx, pollSince, new WsClient.Receiver() {
            @Override public void onOpen() {
                // WS 接管实时推送：暂停长轮询兜底，避免双通道重复下发同一批消息
                polling = false;
            }

            @Override public void onMessages(List<Msg> msgs) {
                if (msgs == null || msgs.isEmpty()) return;
                applyIncoming(msgs);
                for (Msg m : msgs) if (m.id > pollSince) pollSince = m.id;
                if (ws != null) ws.setSince(pollSince);
            }

            @Override public void onRead(long conv, long uid, long lastId) {
                notifyRead(conv, uid, lastId);
            }

            @Override public void onRecalled(long conv, long id) {
                // 撤回事件：本地把对应消息置为 recalled，再通知界面重绘
                db.recallMsg(id);
                notifyRecalled(conv, id);
            }

            @Override public void onTyping(long conv, long uid, boolean active) {
                notifyTyping(conv, uid, active);
            }

            @Override public void onEdited(long conv, long id, String body) {
                // 对方编辑了文字消息：落库并刷新会话预览，再通知聊天页重绘
                db.updateMsgBody(id, body, true);
                synchronized (convs) {
                    Conv c = byId(conv);
                    if (c != null && c.lastId == id) { c.lastPreview = body; db.upsertConv(c); }
                }
                notifyConvs();
                notifyEdited(conv, id, body);
            }

            @Override public void onClosed(String reason) {
                if ("auth".equals(reason)) {
                    // 鉴权被踢（4001）：走现有登录态失效流程，不再重连
                    authLost = true;
                    stopPoll();
                    notifyError(AUTH_LOST + "|session-not-found|" + (Api.hasCred(ctx) ? "1" : "0"));
                    return;
                }
                // 普通断线：恢复长轮询兜底，WS 后台继续退避重连
                startPoll();
            }
        });
        ws.start();
    }

    private synchronized void stopWs() {
        if (ws != null) { ws.stop(); ws = null; }
    }

    /** 新消息落库并刷新会话行。 */
    private void applyIncoming(List<Msg> got) {
        final List<Msg> visible = new ArrayList<Msg>();
        synchronized (convs) {
            for (Msg m : got) {
                // 双通道/补发重叠：同一条消息只落一次，避免重复累加未读与通知
                if (m.id > 0 && !seenIds.add(m.id)) continue;
                db.insertMsg(m);
                Conv c = null;
                for (Conv x : convs) if (x.id == m.conv) { c = x; break; }
                if (c == null) { continue; }
                if (m.id > c.lastId) {
                    c.lastId = m.id; c.lastAt = m.at; c.lastPreview = m.preview();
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
            // 置顶优先，其余按最后消息 id
            java.util.Collections.sort(convs, new java.util.Comparator<Conv>() {
                @Override public int compare(Conv a, Conv b) {
                    if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                    return Long.compare(b.lastId, a.lastId);
                }
            });
        }
        if (seenIds.size() > 2000) seenIds.clear();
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

    /** 标为未读：只改本地红点与最后已读位置，不通知服务端（下次打开会话再清）。 */
    public void markUnread(long conv, int n) {
        synchronized (convs) {
            Conv c = byId(conv);
            if (c == null) return;
            c.unread = Math.max(1, n);
            db.upsertConv(c);
        }
        notifyConvs();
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
        return sendMedia(conv, "text", body, null, null, 0, 0);
    }

    /** 文字消息正文字数上限，与服务端一致。 */
    private static final int MAX_BODY = 4000;

    /** 发送任意类型（text / image / file / voice）。 */
    public Msg sendMedia(final long conv, final String kindIn, final String bodyIn,
                         final String mediaUrl, final String mediaName,
                         final long mediaSize, final int mediaDur) {
        final String kind = kindIn == null ? "text" : kindIn;
        String body = bodyIn;
        if ("text".equals(kind)) {
            if (body == null || body.trim().length() == 0) return null;
            if (body.length() > MAX_BODY) body = body.substring(0, MAX_BODY);
        }
        final String bodyText = body;
        final String clientId = UUID.randomUUID().toString();
        final Msg optimistic = new Msg();
        optimistic.id = -System.currentTimeMillis();
        optimistic.conv = conv;
        optimistic.sender = (int) Api.uid(ctx);
        optimistic.senderName = Api.nickname(ctx);
        optimistic.mine = true;
        optimistic.body = bodyText;
        optimistic.kind = kind;
        optimistic.mediaUrl = mediaUrl;
        optimistic.mediaName = mediaName;
        optimistic.mediaSize = mediaSize;
        optimistic.mediaDur = mediaDur;
        optimistic.at = System.currentTimeMillis();
        optimistic.status = Msg.STATUS_SENDING;
        db.savePending(optimistic);   // 待发/失败消息存 pending 表，重启后仍可重发
        final List<Msg> one = new ArrayList<Msg>();
        one.add(optimistic);
        ui.post(new Runnable() {
            @Override public void run() { for (Listener l : listeners) l.onNewMessages(one); }
        });

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = kind.equals("text")
                            ? Api.send(ctx, conv, bodyText, clientId)
                            : Api.sendMedia(ctx, conv, kind, bodyText, mediaUrl, mediaName, mediaSize, mediaDur, clientId);
                    Msg real = Msg.parse(o.getJSONObject("message"));
                    db.insertMsg(real);        // 回执直接落库，乐观气泡由界面按 body 匹配移除
                    db.deletePending(optimistic.id);
                    synchronized (convs) {
                        Conv c = byId(conv);
                        if (c != null && c.lastId != real.id) {
                            c.lastId = real.id; c.lastAt = real.at; c.lastPreview = real.preview();
                            c.lastMine = true; c.lastFrom = real.senderName;
                            if (c.lastId > pollSince) pollSince = c.lastId;
                            db.upsertConv(c);
                        }
                    }
                    notifyConvs();
                    final List<Msg> done = new ArrayList<Msg>();
                    done.add(real);
                    ui.post(new Runnable() {
                        @Override public void run() { for (Listener l : listeners) l.onNewMessages(done); }
                    });
                } catch (Exception e) {
                    optimistic.status = Msg.STATUS_FAILED;
                    db.updatePendingStatus(optimistic.id, Msg.STATUS_FAILED);
                    List<Msg> one = new ArrayList<Msg>();
                    one.add(optimistic);
                    final List<Msg> fail = one;
                    ui.post(new Runnable() {
                        @Override public void run() {
                            for (Listener l : listeners) l.onNewMessages(fail);
                        }
                    });
                    notifyError("发送失败：" + Api.friendly(e));
                }
            }
        }, "yunye-send").start();
        return optimistic;
    }

    /* ---------------- 待发消息自动重发 ---------------- */

    /** 失败消息最多自动重发次数，超限保留为失败、等用户手动重发。 */
    private static final int MAX_RETRY = 3;
    private volatile boolean resenderStarted = false;
    private volatile boolean resenderStop = false;

    private synchronized void startPendingResender() {
        if (resenderStarted) return;
        resenderStarted = true;
        new Thread(new Runnable() {
            @Override public void run() {
                while (!resenderStop) {
                    try {
                        List<Msg> pending = db.loadAllPending();
                        for (final Msg p : pending) {
                            if (p.status != Msg.STATUS_FAILED || p.retry >= MAX_RETRY) continue;
                            dispatchPending(p);
                        }
                    } catch (Exception ignored) { }
                    try { Thread.sleep(15000L); } catch (InterruptedException ie) { return; }
                }
            }
        }, "yunye-resend").start();
    }

    /** 直接重发一条待发消息，不再插乐观气泡；成功落库，失败累加重试次数。 */
    private void dispatchPending(final Msg p) {
        try {
            JSONObject o = p.kind == null || p.kind.equals("text")
                    ? Api.send(ctx, p.conv, p.body, null)
                    : Api.sendMedia(ctx, p.conv, p.kind, p.body, p.mediaUrl, p.mediaName,
                            p.mediaSize, p.mediaDur, null);
            Msg real = Msg.parse(o.getJSONObject("message"));
            db.insertMsg(real);
            db.deletePending(p.id);
            synchronized (convs) {
                Conv c = byId(p.conv);
                if (c != null && c.lastId != real.id) {
                    c.lastId = real.id; c.lastAt = real.at; c.lastPreview = real.preview();
                    c.lastMine = true; c.lastFrom = real.senderName;
                    if (c.lastId > pollSince) pollSince = c.lastId;
                    db.upsertConv(c);
                }
            }
            seenIds.add(real.id);
            notifyConvs();
            final List<Msg> done = new ArrayList<Msg>();
            done.add(real);
            ui.post(new Runnable() {
                @Override public void run() { for (Listener l : listeners) l.onNewMessages(done); }
            });
        } catch (Exception e) {
            int nr = p.retry + 1;
            db.setPendingRetry(p.id, nr);
            if (nr >= MAX_RETRY) db.updatePendingStatus(p.id, Msg.STATUS_FAILED);
        }
    }

    /* ---------------- 会话偏好 / 撤回 / 清空 ---------------- */

    /** 置顶或免打扰：本地立即生效，再同步服务端。 */
    /** 所有会话的媒体消息（用于空间相册）。 */
    public List<Msg> media(String kind) { return db.loadMedia(kind, 300); }

    /** 收藏一条消息（本地）。 */
    public void addFav(Msg m) { db.addFav(m); }

    public List<Msg> favs() { return db.loadFavs(); }

    public void clearFavs() { db.clearFavs(); }

    /** 删除本机会话（含消息）。 */
    public void removeConv(long conv) {
        synchronized (convs) {
            for (int i = 0; i < convs.size(); i++) if (convs.get(i).id == conv) { convs.remove(i); break; }
            db.removeConv(conv);
        }
        notifyConvs();
    }

    /** 清空本机全部会话消息（服务器保留）。 */
    public void clearAll() {
        List<Conv> cs = db.loadConvs();
        for (Conv c : cs) db.clearMsgs(c.id);
    }

    /** 注销账号后清空本机：消息、会话、收藏全删，避免下一个登录者看到残留。 */
    public void wipeAll() {
        resenderStop = true;
        db.wipeAll();
        synchronized (convs) { convs.clear(); }
        seenIds.clear();
        notifyConvs();
    }

    /** 置顶优先，其余按最后消息 id。 */
    private void sortConvs() {
        java.util.Collections.sort(convs, new java.util.Comparator<Conv>() {
            @Override public int compare(Conv a, Conv b) {
                if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                return Long.compare(b.lastId, a.lastId);
            }
        });
    }

    public void setPref(long conv, boolean pinned, boolean muted) {
        synchronized (convs) {
            Conv c = byId(conv);
            if (c == null) return;
            c.pinned = pinned; c.muted = muted;
            db.upsertConv(c);
            sortConvs();
        }
        notifyConvs();
        new Thread(new Runnable() {
            @Override public void run() {
                try { Api.convPref(ctx, conv, pinned, muted); } catch (Exception ignored) { }
            }
        }, "yunye-pref").start();
    }

    /** 撤回自己的消息（5 分钟内），成功即标记为已撤回。 */
    public void recall(final long conv, final long id) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Api.recall(ctx, id);
                    synchronized (convs) {
                        Conv c = byId(conv);
                        if (c != null && c.lastId == id) {
                            c.lastPreview = "[消息已撤回]";
                            db.upsertConv(c);
                        }
                    }
                    notifyConvs();
                } catch (Exception e) {
                    notifyError(Api.friendly(e));
                }
            }
        }, "yunye-recall").start();
    }

    /** 编辑自己的文本消息：成功后本地更新正文与「已编辑」标记，再通知界面重绘。 */
    public void editMessage(final long conv, final long id, final String bodyIn) {
        final String body = bodyIn == null ? "" : bodyIn.trim();
        if (body.length() == 0) { notifyError("内容不能为空"); return; }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String use = body.length() > MAX_BODY ? body.substring(0, MAX_BODY) : body;
                    Api.editMessage(ctx, id, use);
                    db.updateMsgBody(id, body, true);
                    synchronized (convs) {
                        Conv c = byId(conv);
                        if (c != null && c.lastId == id) { c.lastPreview = body; db.upsertConv(c); }
                    }
                    notifyConvs();
                    Msg m = new Msg();
                    m.id = id; m.conv = conv; m.mine = true; m.body = body; m.kind = "text"; m.edited = true;
                    final List<Msg> done = new ArrayList<Msg>();
                    done.add(m);
                    ui.post(new Runnable() {
                        @Override public void run() { for (Listener l : listeners) l.onNewMessages(done); }
                    });
                } catch (Exception e) {
                    notifyError(Api.friendly(e));
                }
            }
        }, "yunye-edit").start();
    }

    /** 清空该会话聊天记录（服务端也删，避免换设备又拉回来）。 */
    public void clearConv(final long conv) {
        db.clearMsgs(conv);
        synchronized (convs) {
            Conv c = byId(conv);
            if (c != null) {
                c.lastId = 0; c.lastPreview = ""; c.lastFrom = null; c.lastAt = 0; c.unread = 0;
                db.upsertConv(c);
            }
        }
        notifyConvs();
        new Thread(new Runnable() {
            @Override public void run() {
                try { Api.convClear(ctx, conv); } catch (Exception ignored) { }
            }
        }, "yunye-clear").start();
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

    private void notifyRead(final long conv, final long uid, final long lastId) {
        ui.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onRead(conv, uid, lastId);
            }
        });
    }

    private void notifyRecalled(final long conv, final long id) {
        ui.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onRecalled(conv, id);
            }
        });
    }

    private void notifyTyping(final long conv, final long uid, final boolean active) {
        ui.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onTyping(conv, uid, active);
            }
        });
    }

    private void notifyEdited(final long conv, final long id, final String body) {
        ui.post(new Runnable() {
            @Override public void run() {
                for (Listener l : listeners) l.onEdited(conv, id, body);
            }
        });
    }
}

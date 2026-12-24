package com.qqstyle.im.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 本地消息存储：会话表 + 消息表，SQLite 落盘，杀进程/升级都不丢。 */
public final class Db extends SQLiteOpenHelper {

    private static final String NAME = "yunye.db";
    private static final int VERSION = 6;
    private static Db inst;

    public static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }

    private Db(Context c) { super(c, NAME, null, VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE convs(id INTEGER PRIMARY KEY, name TEXT, color INTEGER, is_group INTEGER,"
                + " unread INTEGER DEFAULT 0, last_id INTEGER DEFAULT 0, read_id INTEGER DEFAULT 0,"
                + " last_body TEXT, last_from TEXT, last_at INTEGER DEFAULT 0, last_mine INTEGER DEFAULT 0,"
                + " members TEXT, pinned INTEGER DEFAULT 0, muted INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE msgs(id INTEGER PRIMARY KEY, conv INTEGER, sender INTEGER, sender_name TEXT,"
                + " mine INTEGER, body TEXT, at INTEGER, kind TEXT, media_url TEXT, media_name TEXT,"
                + " media_size INTEGER DEFAULT 0, media_dur INTEGER DEFAULT 0, status INTEGER DEFAULT 0,"
                + " edited INTEGER DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_msg_conv ON msgs(conv, id)");
        db.execSQL("CREATE TABLE IF NOT EXISTS favs(id INTEGER PRIMARY KEY AUTOINCREMENT, conv INTEGER, sender_name TEXT,"
                + " body TEXT, media_url TEXT, kind TEXT, at INTEGER)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 2) {
            db.execSQL("ALTER TABLE msgs ADD COLUMN kind TEXT");
            db.execSQL("ALTER TABLE msgs ADD COLUMN media_url TEXT");
            db.execSQL("ALTER TABLE msgs ADD COLUMN media_name TEXT");
            db.execSQL("ALTER TABLE msgs ADD COLUMN media_size INTEGER DEFAULT 0");
            db.execSQL("ALTER TABLE msgs ADD COLUMN media_dur INTEGER DEFAULT 0");
        }
        if (o < 3) {
            db.execSQL("ALTER TABLE msgs ADD COLUMN status INTEGER DEFAULT 0");
            db.execSQL("ALTER TABLE convs ADD COLUMN pinned INTEGER DEFAULT 0");
            db.execSQL("ALTER TABLE convs ADD COLUMN muted INTEGER DEFAULT 0");
        }
        if (o < 4) {
            try { db.execSQL("ALTER TABLE msgs ADD COLUMN edited INTEGER DEFAULT 0"); } catch (Exception ignored) { }
            try { db.execSQL("ALTER TABLE pending ADD COLUMN retry INTEGER DEFAULT 0"); } catch (Exception ignored) { }
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS favs(id INTEGER PRIMARY KEY AUTOINCREMENT, conv INTEGER, sender_name TEXT,"
                + " body TEXT, media_url TEXT, kind TEXT, at INTEGER)");
    }

    @Override public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        // 待发/失败消息单独存 pending 表：msgs 只放服务器确认过的消息
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS pending(id INTEGER PRIMARY KEY, conv INTEGER, sender INTEGER,"
                    + " sender_name TEXT, mine INTEGER, body TEXT, at INTEGER, kind TEXT, media_url TEXT,"
                    + " media_name TEXT, media_size INTEGER DEFAULT 0, media_dur INTEGER DEFAULT 0,"
                    + " status INTEGER DEFAULT 1, retry INTEGER DEFAULT 0)");
            db.execSQL("ALTER TABLE pending ADD COLUMN retry INTEGER DEFAULT 0");
        } catch (Exception ignored) { }
        try { db.execSQL("ALTER TABLE msgs ADD COLUMN edited INTEGER DEFAULT 0"); } catch (Exception ignored) { }
        try { db.delete("msgs", "id < 0", null); } catch (Exception ignored) { }
        // pending 只保留 7 天：失败消息长期堆积会拖慢首屏渲染
        try {
            long cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000;
            db.delete("pending", "at < ?", new String[]{String.valueOf(cutoff)});
        } catch (Exception ignored) { }
    }

    // ---------------- 待发/失败消息（pending） ----------------

    public void savePending(Store.Msg m) {
        ContentValues v = new ContentValues();
        v.put("id", m.id);
        v.put("conv", m.conv);
        v.put("sender", m.sender);
        v.put("sender_name", m.senderName);
        v.put("mine", m.mine ? 1 : 0);
        v.put("body", m.body);
        v.put("at", m.at);
        v.put("kind", m.kind);
        v.put("media_url", m.mediaUrl);
        v.put("media_name", m.mediaName);
        v.put("media_size", m.mediaSize);
        v.put("media_dur", m.mediaDur);
        v.put("status", m.status);
        getWritableDatabase().insertWithOnConflict("pending", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void updatePendingStatus(long id, int status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        getWritableDatabase().update("pending", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setPendingRetry(long id, int retry) {
        ContentValues v = new ContentValues();
        v.put("retry", retry);
        getWritableDatabase().update("pending", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deletePending(long id) {
        getWritableDatabase().delete("pending", "id=?", new String[]{String.valueOf(id)});
    }

    public List<Store.Msg> loadPending(long conv) {
        List<Store.Msg> out = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,conv,sender,sender_name,mine,body,at,kind,media_url,media_name,media_size,media_dur,status,retry"
                        + " FROM pending WHERE conv=? ORDER BY at", new String[]{String.valueOf(conv)});
        try {
            while (c.moveToNext()) {
                Store.Msg m = new Store.Msg();
                m.id = c.getLong(0);
                m.conv = c.getLong(1);
                m.sender = c.getInt(2);
                m.senderName = c.getString(3);
                m.mine = c.getInt(4) == 1;
                m.body = c.getString(5);
                m.at = c.getLong(6);
                m.kind = c.getString(7);
                m.mediaUrl = c.getString(8);
                m.mediaName = c.getString(9);
                m.mediaSize = c.getLong(10);
                m.mediaDur = c.getInt(11);
                m.status = c.getInt(12);
                m.retry = c.getInt(13);
                out.add(m);
            }
        } finally { c.close(); }
        return out;
    }

    /** 全部会话的待发/失败消息（启动后自动重发用）。 */
    public List<Store.Msg> loadAllPending() {
        List<Store.Msg> out = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,conv,sender,sender_name,mine,body,at,kind,media_url,media_name,media_size,media_dur,status,retry"
                        + " FROM pending ORDER BY at", null);
        try {
            while (c.moveToNext()) {
                Store.Msg m = new Store.Msg();
                m.id = c.getLong(0);
                m.conv = c.getLong(1);
                m.sender = c.getInt(2);
                m.senderName = c.getString(3);
                m.mine = c.getInt(4) == 1;
                m.body = c.getString(5);
                m.at = c.getLong(6);
                m.kind = c.getString(7);
                m.mediaUrl = c.getString(8);
                m.mediaName = c.getString(9);
                m.mediaSize = c.getLong(10);
                m.mediaDur = c.getInt(11);
                m.status = c.getInt(12);
                m.retry = c.getInt(13);
                out.add(m);
            }
        } finally { c.close(); }
        return out;
    }

    public void deleteMsg(long id) {
        getWritableDatabase().delete("msgs", "id=?", new String[]{String.valueOf(id)});
    }

    /** 本地把一条消息标记为撤回（服务端撤回事件落地）。 */
    public void recallMsg(long id) {        ContentValues v = new ContentValues();
        v.put("kind", "recalled");
        v.put("body", "");
        v.put("media_url", (String) null);
        v.put("media_name", (String) null);
        v.put("media_size", 0);
        v.put("media_dur", 0);
        getWritableDatabase().update("msgs", v, "id=?", new String[]{String.valueOf(id)});
    }

    /** 本地更新消息正文与「已编辑」标记。 */
    public void updateMsgBody(long id, String body, boolean edited) {
        ContentValues v = new ContentValues();
        v.put("body", body == null ? "" : body);
        v.put("edited", edited ? 1 : 0);
        getWritableDatabase().update("msgs", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setMsgStatus(long id, int status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        getWritableDatabase().update("msgs", v, "id=?", new String[]{String.valueOf(id)});
    }

    /* ---------------- 会话 ---------------- */

    public void upsertConv(Store.Conv c) {
        ContentValues v = new ContentValues();
        v.put("id", c.id);
        v.put("name", c.name);
        v.put("color", c.color);
        v.put("is_group", c.group ? 1 : 0);
        v.put("unread", c.unread);
        v.put("last_id", c.lastId);
        v.put("read_id", c.readId);
        v.put("last_body", c.lastPreview);
        v.put("last_from", c.lastFrom);
        v.put("last_at", c.lastAt);
        v.put("last_mine", c.lastMine ? 1 : 0);
        v.put("members", c.members);
        v.put("pinned", c.pinned ? 1 : 0);
        v.put("muted", c.muted ? 1 : 0);
        getWritableDatabase().insertWithOnConflict("convs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<Store.Conv> loadConvs() {
        List<Store.Conv> l = new ArrayList<Store.Conv>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,color,is_group,unread,last_id,read_id,last_body,last_from,last_at,last_mine,members,"
                        + "pinned,muted FROM convs ORDER BY pinned DESC, last_id DESC", null);
        try {
            while (c.moveToNext()) {
                Store.Conv x = new Store.Conv();
                x.id = c.getLong(0); x.name = c.getString(1); x.color = c.getInt(2); x.group = c.getInt(3) == 1;
                x.unread = c.getInt(4); x.lastId = c.getLong(5); x.readId = c.getLong(6);
                x.lastPreview = c.getString(7);
                x.lastFrom = c.getString(8);
                x.lastAt = c.getLong(9);
                x.lastMine = c.getInt(10) == 1;
                x.members = c.getString(11);
                x.pinned = c.getInt(12) == 1;
                x.muted = c.getInt(13) == 1;
                l.add(x);
            }
        } finally { c.close(); }
        return l;
    }

    /** 所有会话里的媒体消息（图片/文件/语音）。 */
    public List<Store.Msg> loadMedia(String kind, int limit) {
        limit = clampLimit(limit);
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(COLS + " WHERE kind=? AND media_url IS NOT NULL AND LENGTH(media_url)>0"
                + " ORDER BY at DESC LIMIT " + limit, new String[]{kind});
        try {
            while (c.moveToNext()) l.add(read(c));
        } finally { c.close(); }
        return l;
    }

    public void addFav(Store.Msg m) {
        ContentValues v = new ContentValues();
        v.put("conv", m.conv);
        v.put("sender_name", m.senderName);
        v.put("body", m.body);
        v.put("media_url", m.mediaUrl);
        v.put("kind", m.kind);
        v.put("at", m.at);
        getWritableDatabase().insert("favs", null, v);
    }

    public List<Store.Msg> loadFavs() {
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery("SELECT sender_name,body,media_url,kind,at,conv FROM favs ORDER BY at DESC", null);
        try {
            while (c.moveToNext()) {
                Store.Msg m = new Store.Msg();
                m.senderName = c.getString(0); m.body = c.getString(1); m.mediaUrl = c.getString(2);
                m.kind = c.getString(3); m.at = c.getLong(4); m.conv = c.getLong(5); m.mine = false; m.id = 0;
                l.add(m);
            }
        } finally { c.close(); }
        return l;
    }

    public void clearFavs() { getWritableDatabase().delete("favs", null, null); }

    /** 注销账号后彻底清空本机数据：消息、会话、收藏、待发队列。 */
    public void wipeAll() {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("msgs", null, null);
        d.delete("convs", null, null);
        d.delete("favs", null, null);
        try { d.delete("pending", null, null); } catch (Exception ignored) { }
    }

    public void clearUnread(long conv) {
        ContentValues v = new ContentValues();
        v.put("unread", 0);
        getWritableDatabase().update("convs", v, "id=?", new String[]{String.valueOf(conv)});
    }

    public void clearAllUnread() {
        ContentValues v = new ContentValues();
        v.put("unread", 0);
        getWritableDatabase().update("convs", v, null, null);
    }

    public void removeConv(long conv) {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("convs", "id=?", new String[]{String.valueOf(conv)});
        d.delete("msgs", "conv=?", new String[]{String.valueOf(conv)});
        try { d.delete("pending", "conv=?", new String[]{String.valueOf(conv)}); } catch (Exception ignored) { }
        try { d.delete("favs", "conv=?", new String[]{String.valueOf(conv)}); } catch (Exception ignored) { }
    }

    public void clearMsgs(long conv) {
        getWritableDatabase().delete("msgs", "conv=?", new String[]{String.valueOf(conv)});
    }

    /* ---------------- 消息 ---------------- */

    public void insertMsg(Store.Msg m) {
        ContentValues v = new ContentValues();
        v.put("id", m.id);
        v.put("conv", m.conv);
        v.put("sender", m.sender);
        v.put("sender_name", m.senderName);
        v.put("mine", m.mine ? 1 : 0);
        v.put("body", m.body);
        v.put("at", m.at);
        v.put("kind", m.kind);
        v.put("media_url", m.mediaUrl);
        v.put("media_name", m.mediaName);
        v.put("media_size", m.mediaSize);
        v.put("media_dur", m.mediaDur);
        v.put("status", m.status);
        v.put("edited", m.edited ? 1 : 0);
        getWritableDatabase().insertWithOnConflict("msgs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private Store.Msg read(Cursor c) {
        Store.Msg m = new Store.Msg();
        m.id = c.getLong(0); m.conv = c.getLong(1); m.sender = c.getInt(2);
        m.senderName = c.getString(3); m.mine = c.getInt(4) == 1;
        m.body = c.getString(5); m.at = c.getLong(6);
        m.kind = c.getString(7); m.mediaUrl = c.getString(8);
        m.mediaName = c.getString(9); m.mediaSize = c.getLong(10); m.mediaDur = c.getInt(11);
        m.status = c.getInt(12);
        m.edited = c.getInt(13) == 1;
        return m;
    }

    private static final String COLS = "SELECT id,conv,sender,sender_name,mine,body,at,kind,media_url,"
            + "media_name,media_size,media_dur,status,edited FROM msgs";

    /** 升序返回最近 limit 条。 */
    public List<Store.Msg> loadMsgs(long conv, int limit) {
        limit = clampLimit(limit);
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(COLS + " WHERE conv=? ORDER BY id DESC LIMIT " + limit,
                new String[]{String.valueOf(conv)});
        try {
            while (c.moveToNext()) l.add(0, read(c));
        } finally { c.close(); }
        return l;
    }

    /** 拉更早的历史（id 小于 before）。 */
    public List<Store.Msg> loadBefore(long conv, long before, int limit) {
        limit = clampLimit(limit);
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(COLS + " WHERE conv=? AND id<? ORDER BY id DESC LIMIT " + limit,
                new String[]{String.valueOf(conv), String.valueOf(before)});
        try {
            while (c.moveToNext()) l.add(0, read(c));
        } finally { c.close(); }
        return l;
    }

    /** 分页条数侧限：1..200，避免异常入参拼出超大 LIMIT。 */
    private static int clampLimit(int limit) {
        if (limit < 1) limit = 1;
        if (limit > 200) limit = 200;
        return limit;
    }

    private static String likeArg(String kw) {
        StringBuilder sb = new StringBuilder("%");
        if (kw != null) for (char ch : kw.toCharArray()) {
            if (ch == '%' || ch == '_' || ch == '\\') sb.append('\\');
            sb.append(ch);
        }
        return sb.append('%').toString();
    }

    public List<Store.Msg> searchMsgs(long conv, String kw) {
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(
                COLS + " WHERE conv=? AND kind<>'recalled' AND body LIKE ? ESCAPE '\\' ORDER BY id DESC LIMIT 60",
                new String[]{String.valueOf(conv), likeArg(kw)});
        try {
            while (c.moveToNext()) l.add(read(c));
        } finally { c.close(); }
        return l;
    }

    /** 跨会话搜索本地已同步的消息（首页全局搜索用）。 */
    public List<Store.Msg> searchAllMsgs(String kw) {
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(
                COLS + " WHERE kind<>'recalled' AND body LIKE ? ESCAPE '\\' ORDER BY id DESC LIMIT 80",
                new String[]{likeArg(kw)});
        try {
            while (c.moveToNext()) l.add(read(c));
        } finally { c.close(); }
        return l;
    }

    public long maxMsgId() {
        Cursor c = getReadableDatabase().rawQuery("SELECT MAX(id) FROM msgs", null);
        long id = 0;
        try { if (c.moveToNext()) id = c.getLong(0); } finally { c.close(); }
        return id;
    }

    public long maxMsgId(long conv) {
        Cursor c = getReadableDatabase().rawQuery("SELECT MAX(id) FROM msgs WHERE conv=?",
                new String[]{String.valueOf(conv)});
        long id = 0;
        try { if (c.moveToNext()) id = c.getLong(0); } finally { c.close(); }
        return id;
    }
}

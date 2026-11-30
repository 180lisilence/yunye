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
    private static final int VERSION = 1;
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
                + " members TEXT)");
        db.execSQL("CREATE TABLE msgs(id INTEGER PRIMARY KEY, conv INTEGER, sender INTEGER, sender_name TEXT,"
                + " mine INTEGER, body TEXT, at INTEGER)");
        db.execSQL("CREATE INDEX idx_msg_conv ON msgs(conv, id)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) { }

    @Override public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        // 历史遗留的乐观消息（id 为负数）在启动时清掉，避免与服务器回执重复
        try { db.delete("msgs", "id < 0", null); } catch (Exception ignored) { }
    }

    public void deleteMsg(long id) {
        getWritableDatabase().delete("msgs", "id=?", new String[]{String.valueOf(id)});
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
        getWritableDatabase().insertWithOnConflict("convs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<Store.Conv> loadConvs() {
        List<Store.Conv> l = new ArrayList<Store.Conv>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,color,is_group,unread,last_id,read_id,last_body,last_from,last_at,last_mine,members"
                        + " FROM convs ORDER BY last_id DESC", null);
        while (c.moveToNext()) {
            Store.Conv x = new Store.Conv();
            x.id = c.getLong(0); x.name = c.getString(1); x.color = c.getInt(2); x.group = c.getInt(3) == 1;
            x.unread = c.getInt(4); x.lastId = c.getLong(5); x.readId = c.getLong(6);
            x.lastPreview = c.getString(7);
            x.lastFrom = c.getString(8);
            x.lastAt = c.getLong(9);
            x.lastMine = c.getInt(10) == 1;
            x.members = c.getString(11);
            l.add(x);
        }
        c.close();
        return l;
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
        getWritableDatabase().insertWithOnConflict("msgs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** 升序返回最近 limit 条。 */
    public List<Store.Msg> loadMsgs(long conv, int limit) {
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,conv,sender,sender_name,mine,body,at FROM msgs WHERE conv=? ORDER BY id DESC LIMIT " + limit,
                new String[]{String.valueOf(conv)});
        while (c.moveToNext()) {
            Store.Msg m = new Store.Msg();
            m.id = c.getLong(0); m.conv = c.getLong(1); m.sender = c.getInt(2);
            m.senderName = c.getString(3); m.mine = c.getInt(4) == 1;
            m.body = c.getString(5); m.at = c.getLong(6);
            l.add(0, m);
        }
        c.close();
        return l;
    }

    public long maxMsgId() {
        Cursor c = getReadableDatabase().rawQuery("SELECT MAX(id) FROM msgs", null);
        long id = 0;
        if (c.moveToNext()) id = c.getLong(0);
        c.close();
        return id;
    }

    public long maxMsgId(long conv) {
        Cursor c = getReadableDatabase().rawQuery("SELECT MAX(id) FROM msgs WHERE conv=?",
                new String[]{String.valueOf(conv)});
        long id = 0;
        if (c.moveToNext()) id = c.getLong(0);
        c.close();
        return id;
    }
}

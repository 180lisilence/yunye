package com.qqstyle.im.model;

import org.json.JSONObject;

/**
 * 消息模型：服务端 JSON 与本地 SQLite 共用的纯数据对象。
 * 位于最底层 model 层，不依赖 data / ui / app 任何业务类，供 Db / Api / WsClient / Store 与界面共同使用。
 */
public final class Msg {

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

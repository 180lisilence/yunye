package com.qqstyle.im.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** 云烨 API 客户端：域名优先，IP 直连回退；token 存本地 SharedPreferences。 */
public final class Api {

    public static final String[] BASE = {
            "https://lizyi.asia/yunye/api/",
            "http://206.187.214.190/yunye/api/"
    };

    /** 官网入口（应用市场外的统一介绍/下载页），全工程唯一出处，避免多处写死域名。 */
    public static final String OFFICIAL_URL = "https://lizyi.asia/yunye/official/";

    private static int baseIdx = 0;

    /** 用户在设置页填的自定义服务器地址（逃生口）：域名/IP 被墙、换机房、走备用通道时用。 */
    private static volatile String overrideBase = null;
    private static volatile android.content.Context appCtx = null;

    /** 由界面在启动时调用一次，之后所有请求都先试自定义基址再试内置基址。 */
    public static void attach(android.content.Context c) {
        appCtx = c.getApplicationContext();
        overrideBase = normalizeBase(sp(c).getString("api_base", ""));
    }

    public static void setBaseOverride(android.content.Context c, String url) {
        String v = normalizeBase(url);
        sp(c).edit().putString("api_base", v).apply();
        overrideBase = v;
        baseIdx = 0;
    }

    public static String baseOverride(android.content.Context c) {
        return overrideBase == null ? "" : overrideBase;
    }

    /** 统一补 /api/ 结尾，避免用户少打一段导致 404。 */
    private static String normalizeBase(String url) {
        if (url == null) return "";
        String u = url.trim();
        if (u.length() == 0) return "";
        if (!u.startsWith("http://") && !u.startsWith("https://")) return "";
        if (!u.endsWith("/")) u = u + "/";
        if (!u.endsWith("/api/")) u = u + "api/";
        return u;
    }

    /** 实际尝试的基址序列：自定义优先，其次内置三条轮转。 */
    private static String[] bases() {
        String o = overrideBase;
        if (o == null || o.length() == 0) return BASE;
        String[] all = new String[BASE.length + 1];
        all[0] = o;
        System.arraycopy(BASE, 0, all, 1, BASE.length);
        return all;
    }

    private Api() {}

    /* ---------------- 会话 ---------------- */

    /** 最近一次读取到的 token，供 absUrl 拼接媒体鉴权参数（避免每个调用点都传 Context）。 */
    private static String tokCache = "";

    public static String token(Context c) {
        String enc = sp(c).getString("tokenE", "");
        if (enc.length() > 0) {
            String t = Secure.decrypt(c, enc);
            if (t.length() > 0) { tokCache = t; return t; }
        }
        // 兼容旧版本明文 token：读到后迁移为加密存储
        String legacy = sp(c).getString("token", "");
        if (legacy.length() > 0) {
            String e = Secure.encrypt(c, legacy);
            if (e != null) sp(c).edit().putString("tokenE", e).remove("token").apply();
        }
        tokCache = legacy;
        return legacy;
    }

    public static long uid(Context c) {
        return sp(c).getLong("uid", 0);
    }

    public static String nickname(Context c) {
        return sp(c).getString("nickname", "云烨用户");
    }

    public static String account(Context c) {
        return sp(c).getString("account", "");
    }

    public static int color(Context c) {
        return sp(c).getInt("color", 0xFF3B7BFF);
    }

    public static String avatar(Context c) {
        return sp(c).getString("avatar", "");
    }

    /** 长期登录令牌（注册/补发时服务端下发，退出登录保留，注销才清除）。 */
    public static String loginToken(Context c) {
        String enc = sp(c).getString("loginTokenE", "");
        if (enc.length() > 0) {
            String t = Secure.decrypt(c, enc);
            if (t.length() > 0) return t;
        }
        return sp(c).getString("loginToken", "");
    }

    /** 角色：admin / user。 */
    public static String role(Context c) {
        return sp(c).getString("role", "user");
    }

    public static boolean isAdmin(Context c) {
        return "admin".equals(role(c));
    }

    public static boolean loggedIn(Context c) {
        return token(c).length() > 0 && uid(c) > 0;
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("yunye", Context.MODE_PRIVATE);
    }

    public static void saveSession(Context c, String sessionToken, String loginToken, JSONObject user) {
        SharedPreferences.Editor e = sp(c).edit();
        String enc = Secure.encrypt(c, sessionToken);
        if (enc != null) { e.putString("tokenE", enc); e.remove("token"); }
        else e.putString("token", sessionToken);
        if (loginToken != null && loginToken.length() > 0) {
            String lt = Secure.encrypt(c, loginToken);
            if (lt != null) { e.putString("loginTokenE", lt); e.remove("loginToken"); }
            else e.putString("loginToken", loginToken);
        }
        e.putLong("uid", user.optLong("id", 0));
        e.putString("nickname", user.optString("nickname", "云烨用户"));
        e.putString("account", user.optString("account"));
        e.putString("role", user.optString("role", "user"));
        e.putInt("color", user.optInt("color", 0xFF3B7BFF));
        e.putString("avatar", user.optString("avatar", ""));
        e.apply();
    }

    /**
     * 退出登录：只清会话凭证（session token/uid），保留长期登录令牌与昵称/头像等展示信息，
     * 下次回到登录页可凭令牌静默换回会话。
     */
    public static void clearSession(Context c) {
        tokCache = "";
        sp(c).edit().remove("tokenE").remove("token").remove("uid").apply();
    }

    /** 完全清除本地资料（注销令牌/彻底切换时用）：会话、长期令牌与展示信息一并清空。 */
    public static void wipeSession(Context c) {
        tokCache = "";
        sp(c).edit().clear().apply();
    }

    /* ---------------- 上次登录（一键登录卡片展示信息，退出后保留） ---------------- */

    /** 记录上次登录账号的展示信息：账号/昵称/头像/头像色；不在这里写 token，token 走会话缓存。 */
    public static void rememberLast(Context c, String account, String nickname, String avatar, int color) {
        sp(c).edit()
                .putString("last_account", account == null ? "" : account)
                .putString("last_nickname", nickname == null ? "" : nickname)
                .putString("last_avatar", avatar == null ? "" : avatar)
                .putInt("last_color", color)
                .apply();
    }

    public static String lastAccount(Context c) { return sp(c).getString("last_account", ""); }
    public static String lastNickname(Context c) { return sp(c).getString("last_nickname", ""); }
    public static String lastAvatar(Context c) { return sp(c).getString("last_avatar", ""); }
    public static int lastColor(Context c) { return sp(c).getInt("last_color", 0xFF3B7BFF); }

    /** 是否存在可展示的上次登录记录（有账号或昵称即可，token 另行校验）。 */
    public static boolean hasLast(Context c) {
        return lastAccount(c).length() > 0 || lastNickname(c).length() > 0;
    }

    /** 退出/切换时只清上次记录的展示信息；正常退出保留，便于下次展示。 */
    public static void clearLast(Context c) {
        sp(c).edit().remove("last_account").remove("last_nickname")
                .remove("last_avatar").remove("last_color").apply();
    }

    /** 登录态失效时用本地长期令牌静默换回会话，成功返回 true。 */
    public static boolean relogin(Context c) {
        String lt = loginToken(c);
        if (lt.length() == 0) return false;
        try {
            JSONObject o = login(lt);
            saveSession(c, o.optString("token"), lt, o.optJSONObject("user"));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 判断是否为登录态失效类错误。 */
    public static boolean isAuthError(Exception e) {
        return e instanceof ApiException && ((ApiException) e).code == 401;
    }

    /** 401 的服务端细分原因：session-not-found / no-token，其它情况返回空串。 */
    public static String authReason(Exception e) {
        return e instanceof ApiException && ((ApiException) e).reason != null ? ((ApiException) e).reason : "";
    }

    /** 本机是否还留着可静默重登的长期令牌。 */
    public static boolean hasCred(Context c) {
        return loginToken(c).length() > 0;
    }

    /** 登录态自检：有 token 但服务端不认时返回 false。 */
    public static boolean sessionAlive(Context c) {
        if (!loggedIn(c)) return false;
        try {
            get("session/state", token(c), 12000);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /* ---------------- 鉴权 ---------------- */

    /** 凭长期令牌登录，换取本次会话凭证。 */
    public static JSONObject login(String loginToken) throws IOException, JSONException {
        return post("login", new JSONObject().put("token", loginToken)
                .put("device", deviceLabel()), null);
    }

    /** 设备型号：登录时上报，设备管理页才能显示「Xiaomi 13」而不是一串 token 前缀。 */
    public static String deviceLabel() {
        String m = android.os.Build.MANUFACTURER;
        String mo = android.os.Build.MODEL;
        if (mo == null || mo.length() == 0) return "";
        if (m == null || m.length() == 0) return mo;
        return (mo.toLowerCase().startsWith(m.toLowerCase()) ? mo : m + " " + mo).trim();
    }

    /** 凭一次性准入口令注册，返回长期令牌 loginToken 与会话凭证。 */
    public static JSONObject register(String invite, String nickname) throws IOException, JSONException {
        return post("register", new JSONObject().put("invite", invite)
                .put("nickname", nickname).put("device", deviceLabel()), null);
    }

    /* ---------------- 业务 ---------------- */

    public static JSONArray conversations(Context c) throws IOException, JSONException {
        JSONObject o = get("conversations", token(c));
        return o.optJSONArray("conversations");
    }

    public static List<Store.Msg> messages(Context c, long conv, long before, int limit) throws IOException, JSONException {
        JSONObject o = get("messages?conv=" + conv + "&before=" + (before <= 0 ? Long.MAX_VALUE : before)
                + "&limit=" + limit, token(c));
        JSONArray a = o.optJSONArray("messages");
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        if (a != null) for (int i = 0; i < a.length(); i++) l.add(Store.Msg.parse(a.getJSONObject(i)));
        return l;
    }

    public static JSONObject send(Context c, long conv, String body, String clientId) throws IOException, JSONException {
        return post("messages", new JSONObject().put("conv", conv).put("body", body).put("clientId", clientId), token(c));
    }

    public static void read(Context c, long conv, long lastId) throws IOException, JSONException {
        post("read", new JSONObject().put("conv", conv).put("lastId", lastId), token(c));
    }

    /** 长轮询：无新消息时服务端挂起最多 25 秒。 */
    public static List<Store.Msg> poll(Context c, long since) throws IOException, JSONException {
        JSONObject o = get("poll?since=" + since, token(c), 35000);
        JSONArray a = o.optJSONArray("messages");
        List<Store.Msg> l = new ArrayList<Store.Msg>();
        if (a != null) for (int i = 0; i < a.length(); i++) l.add(Store.Msg.parse(a.getJSONObject(i)));
        return l;
    }

    public static JSONArray searchUsers(Context c, String q) throws IOException, JSONException {
        return get("users?q=" + enc(q), token(c)).optJSONArray("users");
    }

    public static long direct(Context c, long to) throws IOException, JSONException {
        return post("direct", new JSONObject().put("to", to), token(c)).getLong("conv");
    }

    /* ---------------- 收藏（云端同步） ---------------- */

    /** 上报「正在输入」。 */
    public static void typing(Context c, long conv) throws IOException, JSONException {
        post("typing", new JSONObject().put("conv", conv), token(c));
    }

    /** 8 秒内正在输入的其他成员 uid 列表。 */
    public static JSONArray typingPeers(Context c, long conv) throws IOException, JSONException {
        return get("typing?conv=" + conv, token(c)).optJSONArray("items");
    }

    /** 会话回执：其他成员各自读到哪条。 */
    public static JSONArray reads(Context c, long conv) throws IOException, JSONException {
        return get("reads?conv=" + conv, token(c)).optJSONArray("items");
    }

    public static JSONObject favAdd(Context c, long conv, String senderName, String body,
                                   String mediaUrl, String kind, long at) throws IOException, JSONException {
        JSONObject b = new JSONObject().put("conv", conv).put("sender", senderName)
                .put("body", body == null ? "" : body)
                .put("media", mediaUrl == null ? "" : mediaUrl)
                .put("kind", kind == null ? "" : kind)
                .put("at", at);
        return post("favs", b, token(c));
    }

    public static JSONArray favs(Context c) throws IOException, JSONException {
        return get("favs", token(c)).optJSONArray("items");
    }

    public static void favClear(Context c) throws IOException, JSONException {
        post("favs/clear", new JSONObject(), token(c));
    }

    public static JSONObject me(Context c) throws IOException, JSONException {
        return get("me", token(c)).optJSONObject("user");
    }

    /* ---------------- 媒体与好友/群（1.9.0） ---------------- */

    /** 暴露当前生效的基址序列（自定义优先 + 内置轮转），供更新器等模块复用，避免第二份写死的服务器地址。 */
    public static String[] basesPublic() { return bases(); }

    /** 从内置首条基址推导站点 origin，作为最后兜底，不在此重复写死主域名。 */
    private static String fallbackOrigin() {
        String b = BASE[0];
        int i = b.indexOf("/yunye/api/");
        return i > 0 ? b.substring(0, i) : b;
    }

    /** 从当前基址推导站点 origin，避免媒体链接硬编码主域名。 */
    private static String currentOrigin() {
        for (String b : bases()) {
            if (b != null && b.startsWith("http")) {
                int i = b.indexOf("/yunye/api/");
                return i > 0 ? b.substring(0, i) : b;
            }
        }
        return fallbackOrigin();
    }

    /** 由 API 基址推导 WebSocket 地址：https→wss、http→ws，路径 /yunye/ws，带 token 与 since 游标。 */
    public static String[] wsUrls(Context c, long since) {
        List<String> out = new ArrayList<String>();
        String t = token(c);
        for (String b : bases()) {
            if (b == null || !b.startsWith("http")) continue;
            int i = b.indexOf("/yunye/api/");
            if (i <= 0) continue;
            String origin = b.substring(0, i);
            boolean secure = origin.startsWith("https://");
            String rest = secure ? origin.substring(8) : origin.substring(7);
            String scheme = secure ? "wss://" : "ws://";
            out.add(scheme + rest + "/yunye/ws?token=" + enc(t) + "&since=" + since);
        }
        return out.toArray(new String[0]);
    }

    /** 媒体相对路径（/yunye/files/x.png）转可访问绝对地址：改走带鉴权的 /api/file，防止裸链直取。 */
    public static String absUrl(String path) {
        if (path == null || path.length() == 0) return "";
        if (path.startsWith("http")) return path;
        String origin = currentOrigin();
        String fn = path.startsWith("/yunye/files/") ? path.substring("/yunye/files/".length()) : null;
        if (fn != null) {
            String t = tokCache.length() > 0 ? tokCache : "";
            return origin + "/yunye/api/file/" + enc(fn) + (t.length() > 0 ? "?t=" + enc(t) : "");
        }
        return origin + path;
    }

    public static JSONObject sendMedia(Context c, long conv, String kind, String body,
                                       String mediaUrl, String mediaName, long mediaSize, int dur,
                                       String clientId) throws IOException, JSONException {
        JSONObject media = new JSONObject().put("url", mediaUrl).put("name", mediaName)
                .put("size", mediaSize).put("dur", dur);
        return post("messages", new JSONObject().put("conv", conv).put("kind", kind).put("body", body)
                .put("clientId", clientId).put("media", media), token(c));
    }

    /** 上传进度回调，pct 为 0-100。 */
    public interface Progress { void on(int pct); }

    /** 上传原始字节到服务器，返回 {url,name,size}。 */
    public static JSONObject upload(Context c, byte[] data, String name, String kind) throws IOException, JSONException {
        return upload(c, data, name, kind, null);
    }

    /** 带进度回调的上传：分块写出，每跨过一个百分比回调一次。 */
    public static JSONObject upload(Context c, byte[] data, String name, String kind,
                                    Progress cb) throws IOException, JSONException {
        IOException last = null;
        String[] bs = bases(); for (int i = 0; i < bs.length; i++) {
            int idx = (baseIdx + i) % bs.length;
            try {
                JSONObject r = requestRaw(bs[idx] + "upload?kind=" + enc(kind) + "&name=" + enc(name),
                        data, token(c), cb);
                baseIdx = idx;
                return r;
            } catch (ApiException e) {
                throw e;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("network");
    }

    public static JSONArray friends(Context c) throws IOException, JSONException {
        return get("friends", token(c)).optJSONArray("friends");
    }

    public static int friendPending(Context c) throws IOException, JSONException {
        return get("friends", token(c)).optInt("pending", 0);
    }

    public static JSONArray friendRequests(Context c) throws IOException, JSONException {
        return get("friends/requests", token(c)).optJSONArray("requests");
    }

    public static JSONObject addFriend(Context c, long to) throws IOException, JSONException {
        return post("friends/request", new JSONObject().put("to", to), token(c));
    }

    public static void acceptFriend(Context c, long from) throws IOException, JSONException {
        post("friends/accept", new JSONObject().put("from", from), token(c));
    }

    public static void removeFriend(Context c, long uid) throws IOException, JSONException {
        post("friends/remove", new JSONObject().put("uid", uid), token(c));
    }

    public static long createGroup(Context c, String name, List<Long> members) throws IOException, JSONException {
        JSONArray a = new JSONArray();
        for (Long m : members) a.put(m.longValue());
        return post("groups", new JSONObject().put("name", name).put("members", a), token(c)).getLong("conv");
    }

    public static JSONObject groupInfo(Context c, long conv) throws IOException, JSONException {
        return get("groups?conv=" + conv, token(c));
    }

    public static void groupInvite(Context c, long conv, List<Long> members) throws IOException, JSONException {
        JSONArray a = new JSONArray();
        for (Long m : members) a.put(m.longValue());
        post("groups/invite", new JSONObject().put("conv", conv).put("members", a), token(c));
    }

    public static void groupKick(Context c, long conv, long uid) throws IOException, JSONException {
        post("groups/kick", new JSONObject().put("conv", conv).put("uid", uid), token(c));
    }

    public static void groupLeave(Context c, long conv) throws IOException, JSONException {
        post("groups/leave", new JSONObject().put("conv", conv), token(c));
    }

    public static void groupRename(Context c, long conv, String name) throws IOException, JSONException {
        post("groups/rename", new JSONObject().put("conv", conv).put("name", name), token(c));
    }

    public static void groupAnnounce(Context c, long conv, String text) throws IOException, JSONException {
        post("groups/announce", new JSONObject().put("conv", conv).put("text", text), token(c));
    }

    /* ---------------- 2.0：撤回/搜索/偏好/备注/禁言/动态/资料 ---------------- */

    public static void recall(Context c, long id) throws IOException, JSONException {
        post("messages/recall", new JSONObject().put("id", id), token(c));
    }

    /** 编辑自己发的文本消息（服务端限本人、5 分钟内）。 */
    public static JSONObject editMessage(Context c, long id, String body) throws IOException, JSONException {
        return post("messages/edit", new JSONObject().put("id", id).put("body", body), token(c));
    }

    public static JSONArray search(Context c, String kw) throws IOException, JSONException {
        return get("search?q=" + enc(kw), token(c)).optJSONArray("messages");
    }

    /* ---------------- 2.8：站内零钱 / 转账 ---------------- */

    public static JSONObject wallet(Context c) throws IOException, JSONException {
        return get("wallet", token(c));
    }

    public static JSONObject transfer(Context c, long conv, double amount, String note)
            throws IOException, JSONException {
        return post("wallet/transfer", new JSONObject().put("conv", conv)
                .put("amount", amount).put("note", note == null ? "" : note), token(c));
    }

    public static JSONObject acceptTransfer(Context c, long msg) throws IOException, JSONException {
        return post("wallet/accept", new JSONObject().put("msg", msg), token(c));
    }

    public static JSONObject redPacket(Context c, long conv, double amount, int count, String note)
            throws IOException, JSONException {
        return post("wallet/redpacket", new JSONObject().put("conv", conv).put("amount", amount)
                .put("count", count).put("note", note == null ? "" : note), token(c));
    }

    public static JSONObject grabRedPacket(Context c, long msg) throws IOException, JSONException {
        return post("wallet/grab", new JSONObject().put("msg", msg), token(c));
    }

    public static void convPref(Context c, long conv, boolean pinned, boolean muted) throws IOException, JSONException {
        post("convs/pref", new JSONObject().put("conv", conv).put("pinned", pinned).put("muted", muted), token(c));
    }

    public static void convClear(Context c, long conv) throws IOException, JSONException {
        post("convs/clear", new JSONObject().put("conv", conv), token(c));
    }

    public static void friendRemark(Context c, long uid, String remark, String grp) throws IOException, JSONException {
        post("friends/remark", new JSONObject().put("uid", uid).put("remark", remark).put("grp", grp), token(c));
    }

    public static void friendBlock(Context c, long uid, boolean blocked) throws IOException, JSONException {
        post("friends/block", new JSONObject().put("uid", uid).put("blocked", blocked), token(c));
    }

    public static org.json.JSONArray groupMedia(android.content.Context c, long conv, String kind) throws java.io.IOException, org.json.JSONException {
        return get("groups/media?conv=" + conv + "&kind=" + kind, token(c)).optJSONArray("items");
    }

    public static void groupMute(Context c, long conv, long uid, int minutes) throws IOException, JSONException {
        post("groups/mute", new JSONObject().put("conv", conv).put("uid", uid).put("minutes", minutes), token(c));
    }

    public static void groupTransfer(Context c, long conv, long uid) throws IOException, JSONException {
        post("groups/transfer", new JSONObject().put("conv", conv).put("uid", uid), token(c));
    }

    public static JSONArray moments(Context c) throws IOException, JSONException {
        return get("moments", token(c)).optJSONArray("moments");
    }

    public static long postMoment(Context c, String body, String img, JSONArray imgs) throws IOException, JSONException {
        JSONObject o = new JSONObject().put("body", body);
        if (img != null) o.put("img", img);
        if (imgs != null && imgs.length() > 0) o.put("imgs", imgs);
        return post("moments", o, token(c)).optLong("id");
    }

    public static long postMoment(Context c, String body, String img) throws IOException, JSONException {
        return postMoment(c, body, img, null);
    }

    public static boolean likeMoment(Context c, long id) throws IOException, JSONException {
        return post("moments/like", new JSONObject().put("id", id), token(c)).optBoolean("liked");
    }

    public static void commentMoment(Context c, long id, String body) throws IOException, JSONException {
        post("moments/comment", new JSONObject().put("id", id).put("body", body), token(c));
    }

    public static JSONArray momentComments(Context c, long id) throws IOException, JSONException {
        return get("moments/comments?id=" + id, token(c)).optJSONArray("comments");
    }

    /** 删除自己的动态（服务端仅允许作者本人）。 */
    public static void deleteMoment(Context c, long id) throws IOException, JSONException {
        delete("moments/" + id, null, token(c));
    }

    public static void saveProfile(Context c, String nickname, String avatar) throws IOException, JSONException {
        JSONObject o = new JSONObject();
        if (nickname != null) o.put("nickname", nickname);
        if (avatar != null) o.put("avatar", avatar);
        post("me/profile", o, token(c)).optBoolean("ok");
        SharedPreferences.Editor e = sp(c).edit();
        if (nickname != null) e.putString("nickname", nickname);
        if (avatar != null) e.putString("avatar", avatar);
        e.apply();
    }

    public static JSONArray sessions(Context c) throws IOException, JSONException {
        return get("sessions", token(c)).optJSONArray("sessions");
    }

    /** 崩溃上报：鉴权用当前登录 token，服务端落 crashes 表；面板读取另需管理员 Key。 */
    public static void reportCrash(Context c, String file, String text) throws IOException, JSONException {
        post("crash", new JSONObject().put("file", file).put("text", text), token(c));
    }

    public static void kickSession(Context c, String token) throws IOException, JSONException {
        post("sessions/kick", new JSONObject().put("token", token), token(c));
    }

    /** 注销当前长期令牌（账号与数据保留）：令牌作废、清空该账号会话。 */
    public static void revokeToken(Context c) throws IOException, JSONException {
        post("me/revoke-token", new JSONObject(), token(c));
    }

    /** 管理员：注册人数 / 在线人数。 */
    public static JSONObject adminStats(Context c) throws IOException, JSONException {
        return get("admin/stats", token(c));
    }

    /** 管理员：发放一次性准入口令（24 小时有效）。 */
    public static JSONObject adminInvite(Context c) throws IOException, JSONException {
        return post("admin/invite", new JSONObject(), token(c));
    }

    /** 管理员：为指定用户补发新令牌，旧令牌直接作废。 */
    public static JSONObject adminIssueToken(Context c, long uid) throws IOException, JSONException {
        return post("admin/issue-token", new JSONObject().put("uid", uid), token(c));
    }

    /** 带业务码的异常：界面据此给出中文提示。 */
    public static final class ApiException extends IOException {
        public final int code;
        public final String hint;
        /** 服务端附带的细分原因，401 时用于区分会话失效/未带 token。 */
        public final String reason;
        public ApiException(int code, String hint) {
            this(code, hint, null);
        }
        public ApiException(int code, String hint, String reason) {
            super(code + " " + hint);
            this.code = code;
            this.hint = hint;
            this.reason = reason;
        }
    }

    /** 把各种异常翻译成一句人话。 */
    public static String friendly(Exception e) {
        if (e instanceof ApiException) {
            ApiException ae = (ApiException) e;
            if (ae.code == 401) return "登录状态已失效，请重新登录";
            if (ae.code == 409) return "该账号已被注册，换个账号或直接登录";
            if (ae.code == 400) return ae.hint != null && ae.hint.length() > 0 ? ae.hint : "账号或密码格式不对";
            if (ae.code == 403) return "没有权限访问该会话";
            if (ae.code == 404) return "找不到该用户";
            if (ae.code >= 500) return "服务器开小差了，请稍后重试";
            return ae.hint != null && ae.hint.length() > 0 ? ae.hint : "请求失败（HTTP " + ae.code + "）";
        }
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (m.contains("timeout") || m.contains("Timeout") || m.contains("timed out")) return "网络超时，请检查网络后重试";
        if (m.contains("UnknownHost") || m.contains("Unable to resolve")) return "找不到服务器，请检查网络是否可用";
        if (m.contains("SSL") || m.contains("Certificate") || m.contains("Handshake")) return "与服务器的安全连接失败，请稍后重试";
        if (m.contains("connect") || m.contains("Connect") || m.contains("ECONN")) return "连不上服务器，请检查网络后重试";
        return "网络异常，请稍后重试";
    }
    /* ---------------- HTTP ---------------- */

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    public static JSONObject post(String path, JSONObject body, String token) throws IOException, JSONException {
        IOException last = null;
        String[] bs = bases(); for (int i = 0; i < bs.length; i++) {
            int idx = (baseIdx + i) % bs.length;
            try {
                JSONObject r = request("POST", bs[idx] + path, body.toString(), token, 20000);
                baseIdx = idx;
                return r;
            } catch (ApiException e) {
                throw e;   // 已经拿到服务器响应，不再换通道重试
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("network");
    }

    /** DELETE 带 JSON body（HttpURLConnection 需要 setDoOutput 才发得出体）。 */
    public static JSONObject delete(String path, JSONObject body, String token) throws IOException, JSONException {
        IOException last = null;
        String[] bs = bases(); for (int i = 0; i < bs.length; i++) {
            int idx = (baseIdx + i) % bs.length;
            try {
                JSONObject r = request("DELETE", bs[idx] + path, body.toString(), token, 20000);
                baseIdx = idx;
                return r;
            } catch (ApiException e) {
                throw e;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("network");
    }

    public static JSONObject get(String path, String token) throws IOException, JSONException {
        return get(path, token, 20000);
    }

    public static JSONObject get(String path, String token, int timeout) throws IOException, JSONException {
        IOException last = null;
        String[] bs = bases(); for (int i = 0; i < bs.length; i++) {
            int idx = (baseIdx + i) % bs.length;
            try {
                JSONObject r = request("GET", bs[idx] + path, null, token, timeout);
                baseIdx = idx;
                return r;
            } catch (ApiException e) {
                throw e;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("network");
    }

    private static JSONObject request(String method, String urlStr, String body, String token, int timeout)
            throws IOException, JSONException {
        HttpURLConnection cn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            cn.setRequestMethod(method);
            cn.setConnectTimeout(8000);
            cn.setReadTimeout(timeout);
            cn.setDoInput(true);
            cn.setRequestProperty("Accept", "application/json");
            if (token != null && token.length() > 0) cn.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                cn.setDoOutput(true);
                cn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                OutputStream os = cn.getOutputStream();
                try {
                    os.write(body.getBytes("UTF-8"));
                    os.flush();
                } finally { os.close(); }
            }
            int code = cn.getResponseCode();
            InputStream is = code >= 400 ? cn.getErrorStream() : cn.getInputStream();
            String text = read(is);
            if (text.length() == 0) throw new IOException("HTTP " + code);
            if (!looksJson(text)) {
                throw new ApiException(code, code >= 500 ? "服务器开小差了，请稍后重试" : "接口返回异常（HTTP " + code + "）");
            }
            JSONObject o = new JSONObject(text);
            if (code >= 400) {
                throw new ApiException(code, o.optString("hint", o.optString("error")), o.optString("reason", ""));
            }
            return o;
        } finally {
            cn.disconnect();
        }
    }

    private static JSONObject requestRaw(String urlStr, byte[] data, String token) throws IOException, JSONException {
        return requestRaw(urlStr, data, token, null);
    }

    private static JSONObject requestRaw(String urlStr, byte[] data, String token, Progress cb) throws IOException, JSONException {
        HttpURLConnection cn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            cn.setRequestMethod("POST");
            cn.setConnectTimeout(8000);
            cn.setReadTimeout(60000);
            cn.setDoOutput(true);
            cn.setDoInput(true);
            cn.setRequestProperty("Content-Type", "application/octet-stream");
            if (token != null && token.length() > 0) cn.setRequestProperty("Authorization", "Bearer " + token);
            // 定长模式才能边写边报进度，避免整包缓存
            if (data.length > 0) cn.setFixedLengthStreamingMode(data.length);
            else cn.setFixedLengthStreamingMode(0);
            OutputStream os = cn.getOutputStream();
            try {
                int total = data.length;
                int step = Math.max(2048, total / 50);
                int sent = 0, lastPct = -1;
                while (sent < total) {
                    int n = Math.min(step, total - sent);
                    os.write(data, sent, n);
                    sent += n;
                    int pct = (int) ((long) sent * 100L / total);
                    if (cb != null && pct != lastPct) {
                        lastPct = pct;
                        try { cb.on(pct); } catch (Exception ignored) { }
                    }
                }
                os.flush();
            } finally { os.close(); }
            int code = cn.getResponseCode();
            InputStream is = code >= 400 ? cn.getErrorStream() : cn.getInputStream();
            String text = read(is);
            if (text.length() == 0) throw new IOException("HTTP " + code);
            if (!looksJson(text)) throw new ApiException(code, "接口返回异常（HTTP " + code + "）");
            JSONObject o = new JSONObject(text);
            if (code >= 400) throw new ApiException(code, o.optString("hint", o.optString("error")));
            return o;
        } finally {
            cn.disconnect();
        }
    }

    /** 网关出错时可能返回 HTML/纯文本，先判断再解析，避免抛出 org.json 的原始报错。 */
    private static boolean looksJson(String s) {
        for (int i = 0; i < s.length() && i < 40; i++) {
            char ch = s.charAt(i);
            if (ch == ' ' || ch == '\n' || ch == '\r' || ch == '\t' || ch == '\uFEFF') continue;
            return ch == '{' || ch == '[';
        }
        return false;
    }

    private static String read(InputStream is) throws IOException {
        if (is == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        try {
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        } finally {
            is.close();
        }
        return new String(bo.toByteArray(), "UTF-8");
    }
}


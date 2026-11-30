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
            "http://206.187.214.190/yunye/api/",
            "http://lizyi.asia/yunye/api/"
    };
    private static int baseIdx = 0;

    private Api() {}

    /* ---------------- 会话 ---------------- */

    public static String token(Context c) {
        return sp(c).getString("token", "");
    }

    public static long uid(Context c) {
        return sp(c).getLong("uid", 0);
    }

    public static String nickname(Context c) {
        return sp(c).getString("nickname", "云烨用户");
    }

    public static int color(Context c) {
        return sp(c).getInt("color", 0xFF3B7BFF);
    }

    public static boolean loggedIn(Context c) {
        return token(c).length() > 0 && uid(c) > 0;
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("yunye", Context.MODE_PRIVATE);
    }

    public static void saveSession(Context c, String token, JSONObject user) throws JSONException {
        SharedPreferences.Editor e = sp(c).edit();
        e.putString("token", token);
        e.putLong("uid", user.getLong("id"));
        e.putString("nickname", user.getString("nickname"));
        e.putString("account", user.optString("account"));
        e.putInt("color", user.optInt("color", 0xFF3B7BFF));
        e.apply();
    }

    public static void clearSession(Context c) {
        sp(c).edit().clear().apply();
    }

    /* ---------------- 鉴权 ---------------- */

    public static JSONObject login(String account, String password) throws IOException, JSONException {
        return post("login", new JSONObject().put("account", account).put("password", password), null);
    }

    public static JSONObject register(String account, String password, String nickname) throws IOException, JSONException {
        return post("register", new JSONObject().put("account", account).put("password", password)
                .put("nickname", nickname), null);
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

    public static JSONObject me(Context c) throws IOException, JSONException {
        return get("me", token(c)).getJSONObject("user");
    }

    /** 带业务码的异常：界面据此给出中文提示。 */
    public static final class ApiException extends IOException {
        public final int code;
        public final String hint;
        public ApiException(int code, String hint) {
            super(code + " " + hint);
            this.code = code;
            this.hint = hint;
        }
    }

    /** 把各种异常翻译成一句人话。 */
    public static String friendly(Exception e) {
        if (e instanceof ApiException) {
            ApiException ae = (ApiException) e;
            if (ae.code == 401) return "账号或密码不正确";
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
        for (int i = 0; i < BASE.length; i++) {
            int idx = (baseIdx + i) % BASE.length;
            try {
                JSONObject r = request("POST", BASE[idx] + path, body.toString(), token, 20000);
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

    public static JSONObject get(String path, String token) throws IOException, JSONException {
        return get(path, token, 20000);
    }

    public static JSONObject get(String path, String token, int timeout) throws IOException, JSONException {
        IOException last = null;
        for (int i = 0; i < BASE.length; i++) {
            int idx = (baseIdx + i) % BASE.length;
            try {
                JSONObject r = request("GET", BASE[idx] + path, null, token, timeout);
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
            os.write(body.getBytes("UTF-8"));
            os.flush();
            os.close();
        }
        int code = cn.getResponseCode();
        InputStream is = code >= 400 ? cn.getErrorStream() : cn.getInputStream();
        String text = read(is);
        cn.disconnect();
        if (text.length() == 0) throw new IOException("HTTP " + code);
        JSONObject o = new JSONObject(text);
        if (code >= 400) {
            throw new ApiException(code, o.optString("hint", o.optString("error")));
        }
        return o;
    }

    private static String read(InputStream is) throws IOException {
        if (is == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        is.close();
        return new String(bo.toByteArray(), "UTF-8");
    }
}

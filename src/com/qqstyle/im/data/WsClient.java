package com.qqstyle.im.data;

import com.qqstyle.im.model.Msg;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.SSLSocketFactory;

/**
 * 极简 WebSocket 客户端（RFC 6455 文本帧）。
 *
 * 本工程命令行手工编译、无 Maven/外部 WS 库，Android 框架也不带内置 WS 客户端，
 * 这里用裸 Socket 实现：HTTP Upgrade 握手 + 掩码文本帧 + ping/pong 心跳 + 指数退避重连。
 *
 * 云烨服务端只发三类文本帧：{type:hello}、{type:pong}、{type:messages}；
 * 客户端只发 {type:ping} 文本帧与协议层 ping，不使用二进制/分片大帧。
 */
public final class WsClient {

    public interface Receiver {
        /** 握手升级成功，连接已就绪。 */
        void onOpen();

        /** 收到一批服务端消息。 */
        void onMessages(List<Msg> msgs);

        /** 某成员已读到 lastId。 */
        void onRead(long conv, long uid, long lastId);

        /** 某条消息被撤回。 */
        void onRecalled(long conv, long id);

        /** 对方正在输入 / 停止。 */
        void onTyping(long conv, long uid, boolean active);

        /** 某条文字消息被编辑。 */
        void onEdited(long conv, long id, String body);

        /**
         * 连接已断开。
         * reason: "auth" 鉴权被踢（4001，不再重连，走登录态失效流程）；
         *         "lost" 普通断线（内部稍后继续重连，上层可恢复长轮询兜底）。
         */
        void onClosed(String reason);
    }

    private final Context ctx;
    private final Receiver receiver;
    private final SecureRandom rnd = new SecureRandom();
    private volatile boolean running = false;
    private Thread thread;
    private volatile Socket socket;
    private volatile long since;

    private static final String TAG = "yunye-ws";
    private static final int PING_INTERVAL_MS = 30000;
    private static final int READ_TIMEOUT_MS = 25000;
    private static final int CONNECT_TIMEOUT_MS = 8000;
    /** 单帧最大载荷 1MB，超出直接断开，避免不可信对端超大帧撑爆内存。 */
    private static final long MAX_FRAME_BYTES = 1L << 20;

    /** 服务端鉴权失败关闭码（server.js: ws.close(4001, 'unauthorized')）。 */
    private static final int CLOSE_UNAUTHORIZED = 4001;

    public WsClient(Context ctx, long since, Receiver receiver) {
        this.ctx = ctx.getApplicationContext();
        this.since = since;
        this.receiver = receiver;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() { loop(); }
        }, "yunye-ws");
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        safeClose();
        Thread t = thread;
        if (t != null) t.interrupt();
    }

    /** 重连前刷新增量游标。 */
    public void setSince(long since) { this.since = since; }

    /* ---------------- 连接循环 ---------------- */

    private void loop() {
        int failures = 0;
        while (running) {
            String[] urls = Api.wsUrls(ctx, since);
            boolean connected = false;
            for (String u : urls) {
                if (!running) return;
                try {
                    connectOnce(u);
                    connected = true;
                    break;
                } catch (WsAuthException auth) {
                    running = false;
                    safeClose();
                    receiver.onClosed("auth");
                    return;
                } catch (Exception e) {
                    Log.w(TAG, "fail " + e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
            if (!running) return;
            if (connected) {
                // 对端关闭或异常退出：通知上层恢复轮询兜底，本线程短暂等待后重连
                receiver.onClosed("lost");
                sleep(2000);
            } else {
                failures++;
                long back = Math.min(10000, 1000L * failures);
                Log.d(TAG, "retry in " + back + "ms");
                sleep(back);
            }
        }
    }

    private void connectOnce(String urlStr) throws Exception {
        // java.net.URL 不识别 ws/wss 协议，这里手写解析 scheme/host/port/path/query。
        boolean secure;
        String rest;
        if (urlStr.startsWith("wss://")) { secure = true; rest = urlStr.substring(6); }
        else if (urlStr.startsWith("ws://")) { secure = false; rest = urlStr.substring(5); }
        else throw new IOException("ws: bad scheme");

        int slash = rest.indexOf('/');
        String hostPort = slash >= 0 ? rest.substring(0, slash) : rest;
        String pathQuery = slash >= 0 ? rest.substring(slash) : "/";
        String host;
        int port = -1;
        int colon = hostPort.indexOf(':');
        if (colon >= 0) {
            host = hostPort.substring(0, colon);
            port = Integer.parseInt(hostPort.substring(colon + 1));
        } else {
            host = hostPort;
        }
        if (port < 0) port = secure ? 443 : 80;
        int q = pathQuery.indexOf('?');
        String pathOnly = q >= 0 ? pathQuery.substring(0, q) : pathQuery;
        String query = q >= 0 ? pathQuery.substring(q + 1) : null;
        String path = query != null && query.length() > 0 ? pathOnly + "?" + query : pathOnly;
        if (pathOnly == null || pathOnly.length() == 0) pathOnly = "/";

        Socket s = secure
                ? ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket()
                : new Socket();
        // 日志只打主机/路径，不回显 query 里的 token
        Log.d(TAG, "connect " + (secure ? "wss" : "ws") + "://" + host + ":" + port + pathOnly);
        s.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        s.setSoTimeout(READ_TIMEOUT_MS);
        socket = s;

        OutputStream out = s.getOutputStream();
        InputStream in = s.getInputStream();

        // --- RFC6455 握手 ---
        byte[] key = new byte[16];
        rnd.nextBytes(key);
        String wsKey = Base64.encodeToString(key, Base64.NO_WRAP);
        boolean defaultPort = port == (secure ? 443 : 80);
        String hostHeader = defaultPort ? host : host + ":" + port;

        StringBuilder req = new StringBuilder();
        req.append("GET ").append(path).append(" HTTP/1.1\r\n");
        req.append("Host: ").append(hostHeader).append("\r\n");
        req.append("Upgrade: websocket\r\n");
        req.append("Connection: Upgrade\r\n");
        req.append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n");
        req.append("Sec-WebSocket-Version: 13\r\n");
        req.append("User-Agent: yunye-android\r\n");
        req.append("\r\n");
        out.write(req.toString().getBytes("UTF-8"));
        out.flush();

        String statusLine = readLine(in);
        if (statusLine == null) throw new IOException("ws: no handshake response");
        if (!statusLine.contains(" 101 ")) {
            Log.w(TAG, "handshake reject: " + statusLine);
            throw new IOException("ws: handshake " + statusLine);
        }
        String line;
        while ((line = readLine(in)) != null && line.length() > 0) { /* 丢弃响应头 */ }

        Log.d(TAG, "open");
        receiver.onOpen();

        // --- 读帧循环 ---
        long lastPing = System.currentTimeMillis();
        ByteArrayOutputStream textBuf = new ByteArrayOutputStream();
        while (running) {
            try {
                int b0 = in.read();
                if (b0 < 0) throw new EOFException("ws: eof");
                int b1 = in.read();
                if (b1 < 0) throw new EOFException("ws: eof");

                boolean fin = (b0 & 0x80) != 0;
                int opcode = b0 & 0x0f;
                boolean masked = (b1 & 0x80) != 0;
                long len = b1 & 0x7f;
                if (len == 126) {
                    len = ((long) readByte(in) << 8) | readByte(in);
                } else if (len == 127) {
                    len = 0;
                    for (int k = 0; k < 8; k++) len = (len << 8) | readByte(in);
                }
                if (len > MAX_FRAME_BYTES) throw new IOException("ws: frame too large");

                byte[] mask = null;
                if (masked) { mask = new byte[4]; readN(in, mask, 0, 4); }
                byte[] payload = new byte[(int) len];
                if (len > 0) readN(in, payload, 0, (int) len);
                if (masked) {
                    for (int k = 0; k < payload.length; k++) payload[k] ^= mask[k & 3];
                }

                switch (opcode) {
                    case 0: // 延续帧
                        textBuf.write(payload);
                        if (fin) dispatch(textBuf);
                        break;
                    case 1: // 文本帧
                        textBuf.reset();
                        textBuf.write(payload);
                        if (fin) dispatch(textBuf);
                        break;
                    case 9: // 服务端 ping -> 回 pong
                        sendFrame(out, 10, payload);
                        break;
                    case 10: // pong
                        break;
                    case 8: // close
                        int code = 1000;
                        if (payload.length >= 2) {
                            code = ((payload[0] & 0xff) << 8) | (payload[1] & 0xff);
                        }
                        if (code == CLOSE_UNAUTHORIZED || code == 4002) {
                            Log.w(TAG, "close " + code + " unauthorized/kicked");
                            throw new WsAuthException();
                        }
                        Log.w(TAG, "close " + code);
                        throw new IOException("ws: close " + code);
                    default:
                        break;
                }

                long now = System.currentTimeMillis();
                if (now - lastPing >= PING_INTERVAL_MS) {
                    sendFrame(out, 9, new byte[0]);
                    lastPing = now;
                }
            } catch (SocketTimeoutException ste) {
                // 读超时不等于断线：发一次协议层 ping 保活，继续读
                try {
                    sendFrame(out, 9, new byte[0]);
                    lastPing = System.currentTimeMillis();
                } catch (Exception sendFail) {
                    throw ste;
                }
            }
        }
    }

    /** 解析一帧完整文本消息，投递到上层。 */
    private void dispatch(ByteArrayOutputStream buf) throws Exception {
        String text = buf.toString("UTF-8");
        buf.reset();
        if (text.length() == 0) return;
        JSONObject o = new JSONObject(text);
        String type = o.optString("type");
        if ("kicked".equals(type)) throw new WsAuthException(); // 重复登录/注销被踢下线
        if ("read".equals(type)) {
            receiver.onRead(o.optLong("conv"), o.optLong("uid"), o.optLong("lastId"));
            return;
        }
        if ("recalled".equals(type)) {
            receiver.onRecalled(o.optLong("conv"), o.optLong("id"));
            return;
        }
        if ("edited".equals(type)) {
            receiver.onEdited(o.optLong("conv"), o.optLong("id"), o.optString("body", ""));
            return;
        }
        if ("typing".equals(type)) {
            receiver.onTyping(o.optLong("conv"), o.optLong("uid"), o.optBoolean("active", true));
            return;
        }
        if (!"messages".equals(type)) return; // hello / pong 忽略
        JSONArray a = o.optJSONArray("messages");
        List<Msg> msgs = new ArrayList<Msg>();
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                msgs.add(Msg.parse(a.getJSONObject(i)));
            }
        }
        if (!msgs.isEmpty()) {
            Log.d(TAG, "messages=" + msgs.size());
            receiver.onMessages(msgs);
        }
    }

    /** 写一帧（客户端→服务端必须掩码）。 */
    private void sendFrame(OutputStream out, int opcode, byte[] payload) throws IOException {
        int len = payload.length;
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        head.write(0x80 | opcode); // FIN + opcode
        byte[] mask = new byte[4];
        rnd.nextBytes(mask);
        if (len < 126) {
            head.write(0x80 | len);
        } else if (len <= 0xffff) {
            head.write(0x80 | 126);
            head.write((len >> 8) & 0xff);
            head.write(len & 0xff);
        } else {
            head.write(0x80 | 127);
            for (int k = 7; k >= 0; k--) head.write((len >>> (8 * k)) & 0xff);
        }
        head.write(mask);
        out.write(head.toByteArray());
        byte[] masked = new byte[len];
        for (int k = 0; k < len; k++) masked[k] = (byte) (payload[k] ^ mask[k & 3]);
        out.write(masked);
        out.flush();
    }

    /* ---------------- 读取辅助 ---------------- */

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) throw new IOException("ws: header too long");
        }
        if (c < 0 && b.size() == 0) return null;
        return b.toString("UTF-8").trim();
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new EOFException("ws: eof");
        return b;
    }

    private static void readN(InputStream in, byte[] dst, int off, int len) throws IOException {
        int read = 0;
        while (read < len) {
            int n = in.read(dst, off + read, len - read);
            if (n < 0) throw new EOFException("ws: eof");
            read += n;
        }
    }

    private void safeClose() {
        Socket s = socket;
        if (s != null) {
            try { s.close(); } catch (Exception ignored) { }
        }
        socket = null;
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ie) { running = false; }
    }

    /** 鉴权被服务端关闭（4001）：区别于普通网络断线，不做退避重连。 */
    private static final class WsAuthException extends IOException {
        WsAuthException() { super("ws: 4001 unauthorized"); }
    }
}

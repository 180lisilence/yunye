package com.qqstyle.im;

import android.content.Context;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.BufferedReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.List;

/** 崩溃落盘与补报：未捕获异常先同步写 files/crash-*.txt，登记待报清单；下次启动联网补报。 */
public final class CrashLog {
    private CrashLog() {}

    private static File dir(Context app) {
        File d = app.getExternalFilesDir(null);
        return d == null ? app.getFilesDir() : d;
    }

    private static File pendingFile(Context app) {
        return new File(dir(app), "crash-pending.txt");
    }

    private static List<String> readPending(Context app) {
        List<String> out = new ArrayList<String>();
        File f = pendingFile(app);
        if (!f.exists()) return out;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.length() > 0 && !out.contains(line)) out.add(line);
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) {}
        }
        return out;
    }

    private static void writePending(Context app, List<String> items) {
        FileWriter w = null;
        try {
            w = new FileWriter(pendingFile(app), false);
            for (String s : items) w.write(s + "\n");
        } catch (Throwable ignored) {
        } finally {
            try { if (w != null) w.close(); } catch (Throwable ignored) {}
        }
    }

    private static String stackToString(Thread t, Throwable e) {
        StringBuilder sb = new StringBuilder();
        sb.append("thread=").append(t.getName()).append('\n');
        Throwable cur = e;
        while (cur != null) {
            sb.append(cur.toString()).append('\n');
            for (StackTraceElement s : cur.getStackTrace()) sb.append("  at ").append(s).append('\n');
            cur = cur.getCause();
            if (cur != null) sb.append("caused by: ").append(cur).append('\n');
        }
        return sb.toString();
    }

    public static void install(final Context app) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                String name = null;
                try {
                    name = "crash-" + new SimpleDateFormat("MMdd-HHmmss", Locale.CHINA).format(new Date()) + ".txt";
                    FileWriter w = new FileWriter(new File(dir(app), name));
                    w.write(stackToString(t, e));
                    w.close();
                    List<String> pending = readPending(app);
                    if (!pending.contains(name)) { pending.add(name); writePending(app, pending); }
                } catch (Throwable ignored) { }
                // 尽力即时上报；失败则保留在清单，下次启动补报
                final String fname = name;
                new Thread(new Runnable() {
                    @Override public void run() { reportOne(app, fname); }
                }).start();
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
        // 启动时补报上次遗留的崩溃
        new Thread(new Runnable() {
            @Override public void run() { flushPending(app); }
        }).start();
    }

    /** 上报单个崩溃文件；成功则从清单移除并删文件。 */
    private static boolean reportOne(Context app, String name) {
        if (name == null || !com.qqstyle.im.data.Api.loggedIn(app)) return false;
        File f = new File(dir(app), name);
        if (!f.exists()) return false;
        StringBuilder sb = new StringBuilder();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            com.qqstyle.im.data.Api.reportCrash(app, name, sb.toString().trim());
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) {}
        }
    }

    /** 扫描待报清单，逐个补报；成功的从清单移除并删除本地文件。 */
    public static void flushPending(Context app) {
        try {
            List<String> pending = readPending(app);
            if (pending.isEmpty()) return;
            List<String> left = new ArrayList<String>();
            for (String name : pending) {
                if (reportOne(app, name)) {
                    try { new File(dir(app), name).delete(); } catch (Throwable ignored) {}
                } else {
                    left.add(name);
                }
            }
            writePending(app, left);
        } catch (Throwable ignored) { }
    }
}

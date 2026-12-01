package com.qqstyle.im;

import android.content.Context;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 崩溃落盘：未捕获异常写入 files/crash-*.txt，方便真机偶发闪退定位。 */
public final class CrashLog {
    private CrashLog() {}

    public static void install(final Context app) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    File dir = app.getExternalFilesDir(null);
                    if (dir == null) dir = app.getFilesDir();
                    String name = "crash-" + new SimpleDateFormat("MMdd-HHmmss", Locale.CHINA).format(new Date()) + ".txt";
                    FileWriter w = new FileWriter(new File(dir, name));
                    w.write("thread=" + t.getName() + "\n");
                    w.write(e.toString() + "\n\n");
                    for (StackTraceElement s : e.getStackTrace()) w.write("  at " + s + "\n");
                    Throwable c = e.getCause();
                    while (c != null) {
                        w.write("\ncaused by: " + c + "\n");
                        for (StackTraceElement s : c.getStackTrace()) w.write("  at " + s + "\n");
                        c = c.getCause();
                    }
                    w.close();
                    final String text = "thread=" + t.getName() + "\n" + e.toString() + "\n"
                            + (e.getStackTrace().length > 0 ? e.getStackTrace()[0].toString() : "");
                    final Context ctx = app;
                    new Thread(new Runnable() {
                        @Override public void run() {
                            try {
                                if (com.qqstyle.im.data.Api.loggedIn(ctx)) {
                                    com.qqstyle.im.data.Api.reportCrash(ctx, name, text);
                                }
                            } catch (Throwable ignored) { }
                        }
                    }).start();
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }
}
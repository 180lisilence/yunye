package com.qqstyle.im.data;

/** 前台计数：界面可见时不再弹通知栏提醒。 */
public final class Foreground {

    private static int count = 0;

    private Foreground() {}

    public static synchronized void enter() { count++; }

    public static synchronized void leave() { if (count > 0) count--; }

    public static synchronized boolean visible() { return count > 0; }
}

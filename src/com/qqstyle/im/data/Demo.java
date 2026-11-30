package com.qqstyle.im.data;

import java.util.ArrayList;
import java.util.List;

/** 演示数据：会话与消息同一份数据，列表预览永远取聊天最后一条，避免预览不一致。 */
public final class Demo {

    public static class Msg {
        public final boolean mine;
        public final String text;
        public final String sender;

        public Msg(boolean mine, String text) { this(mine, text, null); }

        public Msg(boolean mine, String text, String sender) {
            this.mine = mine;
            this.text = text;
            this.sender = sender;
        }
    }

    public static class Conv {
        public final String name;
        public final int color;
        public final boolean group;
        public String time;
        public int unread;
        public final List<Msg> msgs;

        public Conv(String name, int color, boolean group, String time, int unread, List<Msg> msgs) {
            this.name = name;
            this.color = color;
            this.group = group;
            this.time = time;
            this.unread = unread;
            this.msgs = msgs;
        }

        public Msg last() {
            return msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
        }

        /** 预览与聊天最后一条同源。 */
        public String preview() {
            Msg m = last();
            if (m == null) return "";
            if (m.text.startsWith("[")) return m.text;
            if (m.mine) return "我: " + m.text;
            if (m.sender != null && m.sender.length() > 0) return m.sender + "：" + m.text;
            return m.text;
        }

        public void append(Msg m) {
            msgs.add(m);
            time = "现在";
            unread = 0;
        }
    }

    public static class Contact {
        public final String name, section;
        public final int color;

        public Contact(String n, String s, int c) { name = n; section = s; color = c; }
    }

    private static final List<Conv> CONVS = new ArrayList<Conv>();

    private Demo() {}

    private static List<Msg> build(Msg... m) {
        List<Msg> l = new ArrayList<Msg>();
        for (Msg x : m) l.add(x);
        return l;
    }

    static {
        CONVS.add(new Conv("文件传输助手", 0xFF4C8DFF, false, "10:24", 0,
                build(new Msg(false, "项目资料已经打包好了"),
                        new Msg(true, "收到"),
                        new Msg(true, "[文件] 项目资料.zip"))));

        CONVS.add(new Conv("软件研发部", 0xFF12B7F5, true, "10:12", 12,
                build(new Msg(false, "构建又挂了", "陈晨"),
                        new Msg(true, "我看下日志"),
                        new Msg(false, "今天的构建已经过了", "李工"))));

        CONVS.add(new Conv("妈妈", 0xFFFF9F43, false, "09:58", 2,
                build(new Msg(false, "在忙吗"),
                        new Msg(true, "在开会，稍后回"),
                        new Msg(false, "晚上回来吃饭吗"))));

        CONVS.add(new Conv("张宇航", 0xFF7C5CFF, false, "09:31", 0,
                build(new Msg(false, "那个 aapt2 报错你遇到了吗"),
                        new Msg(true, "遇到了，版本不对"),
                        new Msg(false, "收到，我看下代码再回你"))));

        CONVS.add(new Conv("云烨 团队", 0xFF12B7F5, true, "08:47", 0,
                build(new Msg(false, "各位好"),
                        new Msg(true, "好"),
                        new Msg(false, "云烨新版已发布，欢迎体验"))));

        CONVS.add(new Conv("王思远", 0xFF36C5A0, false, "昨天", 1,
                build(new Msg(true, "最近忙什么"),
                        new Msg(false, "还在改界面"),
                        new Msg(false, "周末一起去看展？"))));

        CONVS.add(new Conv("大学同学群", 0xFFEF6C6C, true, "昨天", 99,
                build(new Msg(false, "周末聚一下？", "刘一帆"),
                        new Msg(true, "我可能不在"),
                        new Msg(false, "毕业照我发群里了", "陈晨"))));

        CONVS.add(new Conv("刘一帆", 0xFF8E7CFF, false, "昨天", 0,
                build(new Msg(false, "语音说比较快"),
                        new Msg(false, "[语音] 12秒"))));

        CONVS.add(new Conv("游戏开黑群", 0xFF52B26B, true, "前天", 0,
                build(new Msg(false, "今天谁在", "老李"),
                        new Msg(true, "我在"),
                        new Msg(false, "晚上八点上线", "老李"))));

        CONVS.add(new Conv("赵敏", 0xFFFFA94D, false, "前天", 0,
                build(new Msg(false, "资料什么时候要"),
                        new Msg(true, "今天下班前"),
                        new Msg(false, "文件已发送，注意查收"))));

        CONVS.add(new Conv("笔记收藏", 0xFF4C8DFF, false, "11-27", 0,
                build(new Msg(true, "记一下 aapt2 版本坑"),
                        new Msg(true, "本周待办清单"))));

        CONVS.add(new Conv("孙浩然", 0xFFB07CFF, false, "11-26", 0,
                build(new Msg(false, "明天见面吗"),
                        new Msg(true, "行"),
                        new Msg(false, "好的，明天见"))));
    }

    public static List<Conv> convs() { return CONVS; }

    public static int totalUnread() {
        int n = 0;
        for (Conv c : CONVS) n += c.unread;
        return n;
    }

    public static void clearAllUnread() {
        for (Conv c : CONVS) c.unread = 0;
    }

    public static List<Contact> contacts() {
        List<Contact> l = new ArrayList<Contact>();
        l.add(new Contact("陈晨", "C", 0xFFEF6C6C));
        l.add(new Contact("曹昕", "C", 0xFF36C5A0));
        l.add(new Contact("李工", "L", 0xFF12B7F5));
        l.add(new Contact("刘一帆", "L", 0xFF8E7CFF));
        l.add(new Contact("妈妈", "M", 0xFFFF9F43));
        l.add(new Contact("孙浩然", "S", 0xFFB07CFF));
        l.add(new Contact("王思远", "W", 0xFF36C5A0));
        l.add(new Contact("张宇航", "Z", 0xFF7C5CFF));
        l.add(new Contact("赵敏", "Z", 0xFFFFA94D));
        return l;
    }

    public static List<String> dynRows() {
        List<String> l = new ArrayList<String>();
        l.add("好友动态");
        l.add("空间相册");
        l.add("小世界");
        l.add("视频号");
        l.add("游戏中心");
        return l;
    }
}

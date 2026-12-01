package com.qqstyle.im.ui;

/** 汉字首字母：基于 GB2312 一级汉字按拼音排序的区码区间表。 */
public final class Pinyin {
    private Pinyin() {}

    private static final int[] START = {
            0xB0A1, 0xB0C5, 0xB2C1, 0xB4EE, 0xB6EA, 0xB7A2, 0xB8C1, 0xB9FE,
            0xBBF7, 0xBFA6, 0xC0AC, 0xC2E8, 0xC4C3, 0xC5B6, 0xC5BE, 0xC6DA,
            0xC8BB, 0xC8F6, 0xCBFA, 0xCDDA, 0xCEF4, 0xD1B9, 0xD4D1, 0xD7FA
    };
    private static final String LETTERS = "ABCDEFGHJKLMNOPQRSTWXYZ";

    /** 返回 A-Z 或 #（非汉字/生僻字）。 */
    public static String initial(char ch) {
        if (ch >= 'A' && ch <= 'Z') return String.valueOf(ch);
        if (ch >= 'a' && ch <= 'z') return String.valueOf((char) (ch - 32));
        if (ch < 0x4E00 || ch > 0x9FFF) return "#";
        try {
            byte[] b = String.valueOf(ch).getBytes("GBK");
            if (b.length < 2) return "#";
            int code = (b[0] & 0xFF) * 256 + (b[1] & 0xFF);
            if (code < 0xB0A1 || code > 0xD7F9) return "#";
            int i = 0;
            for (int k = 0; k < LETTERS.length(); k++) {
                if (code >= START[k]) i = k; else break;
            }
            return String.valueOf(LETTERS.charAt(i));
        } catch (Exception e) {
            return "#";
        }
    }

    /** 取名字首字的首字母；ASCII 优先。 */
    public static String initialOf(String name) {
        if (name == null || name.length() == 0) return "#";
        return initial(name.charAt(0));
    }
}
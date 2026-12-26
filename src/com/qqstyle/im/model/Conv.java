package com.qqstyle.im.model;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * 会话（会话列表项）模型：纯数据 + 预览/时间格式化，不依赖任何业务层。
 */
public final class Conv {

    public long id, lastId, readId, lastAt;
    public String name, lastPreview, lastFrom, members;
    public int color, unread, atMe;
    public boolean group, lastMine, pinned, muted;

    public boolean isPinned() { return pinned; }

    /** 列表预览与聊天最后一条同源。 */
    public String preview() {
        if (lastPreview == null) return "";
        if (lastPreview.startsWith("[")) return lastPreview;
        if (lastMine) return "我: " + lastPreview;
        if (group && lastFrom != null && lastFrom.length() > 0) return lastFrom + "：" + lastPreview;
        return lastPreview;
    }

    public String time() {
        if (lastAt <= 0) return "";
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(lastAt);
        if (now.get(Calendar.YEAR) == t.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR))
            return new SimpleDateFormat("HH:mm", Locale.CHINA).format(t.getTime());
        int dayDiff = now.get(Calendar.DAY_OF_YEAR) - t.get(Calendar.DAY_OF_YEAR);
        if (dayDiff == 1) return "昨天";
        return new SimpleDateFormat("MM-dd", Locale.CHINA).format(t.getTime());
    }
}

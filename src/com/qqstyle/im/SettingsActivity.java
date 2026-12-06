package com.qqstyle.im;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.Prefs;
import com.qqstyle.im.data.Store;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.Updater;
import com.qqstyle.im.ui.Widgets;

import org.json.JSONArray;
import org.json.JSONObject;

/** 设置页：搜索框 + 账号与安全 / 功能 / 隐私 / 关于 / 退出当前账号 分组卡片。 */
public class SettingsActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());

    /** 搜索过滤用：每个设置行记一条，含所属卡片与分组标题。 */
    private static class Entry {
        View row; String key; LinearLayout card;
    }
    private static class Group {
        LinearLayout card; TextView label;
    }
    private final java.util.ArrayList<Entry> entries = new java.util.ArrayList<>();
    private final java.util.ArrayList<Group> groups = new java.util.ArrayList<>();
    private LinearLayout list;
    private TextView emptyHint;

    /** 把最近一次崩溃日志展示出来，可一键复制反馈。 */
    private void exportCrash() {
        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            java.io.File[] fs = dir.listFiles(new java.io.FilenameFilter() {
                @Override public boolean accept(java.io.File d, String n) { return n.startsWith("crash-"); }
            });
            if (fs == null || fs.length == 0) {
                Ui.dialog(this).setTitle("崩溃日志").setMessage("没有发现崩溃记录，运行正常").setPositiveButton("好", null).show();
                return;
            }
            java.util.Arrays.sort(fs, new java.util.Comparator<java.io.File>() {
                @Override public int compare(java.io.File a, java.io.File b) { return b.getName().compareTo(a.getName()); }
            });
            StringBuilder sb = new StringBuilder();
            int shown = Math.min(3, fs.length);
            sb.append("共 ").append(fs.length).append(" 个记录，展示最近 ").append(shown).append(" 个\n\n");
            for (int i = 0; i < shown; i++) {
                sb.append("=== ").append(fs[i].getName()).append(" ===\n");
                byte[] buf = new byte[(int) fs[i].length()];
                java.io.FileInputStream in = new java.io.FileInputStream(fs[i]);
                in.read(buf);
                in.close();
                sb.append(new String(buf, "UTF-8")).append("\n");
            }
            final String text = sb.toString();
            Ui.dialog(this).setTitle("崩溃日志")
                    .setMessage(text.length() > 4000 ? text.substring(0, 4000) + "\n…" : text)
                    .setNegativeButton("关闭", null)
                    .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            android.content.ClipboardManager cm =
                                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("yunye-crash", text));
                            Toast.makeText(SettingsActivity.this, "已复制，可直接粘贴给开发者", Toast.LENGTH_SHORT).show();
                        }
                    }).show();
        } catch (Exception e) {
            Toast.makeText(this, "读取失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        Ui.statusBar(this, Ui.headerTop());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "设置", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 28));
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list.addView(searchBox());
        list.addView(Ui.space(this, 12));

        // 账号与安全：单独一张卡，右侧显示头像
        LinearLayout card = card();
        LinearLayout row = Widgets.row(this);
        row.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 14), 0);
        row.addView(new Ui.Ico(this, Ui.Ico.CONTACT, Ui.dp(this, 22)).tint(Ui.TEXT_SUB));
        TextView t = Ui.text(this, "账号与安全", 15.5f, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams tp = Ui.lpw(1);
        tp.leftMargin = Ui.dp(this, 12);
        row.addView(t, tp);
        row.addView(new Ui.Avatar(this, Api.nickname(this), 0xFF3B7BFF, Ui.dp(this, 30)));
        TextView arrow = Ui.text(this, "›", 16, Ui.TEXT_HINT);
        arrow.setPadding(Ui.dp(this, 8), 0, 0, 0);
        row.addView(arrow);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ProfileActivity.class)); }
        });
        card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 62)));
        entry(card, row, "账号与安全");
        list.addView(card);
        list.addView(Ui.space(this, 14));

        // 功能
        LinearLayout fn = group("功能");
        addSetting(fn, Ui.Ico.BELL, 0xFFFF9F43, "消息通知",
                Prefs.sound(this) ? "提示音开" : "提示音关", false, new View.OnClickListener() {
            @Override public void onClick(View v) { notifyDialog(); }
        });
        addSetting(fn, Ui.Ico.SETTINGS, 0xFF6C7BFF, "模式选择", modeLabel(), false, new View.OnClickListener() {
            @Override public void onClick(View v) { modeDialog(); }
        });
        addSetting(fn, Ui.Ico.TSHIRT, 0xFFE4733A, "个性装扮与特权外显", ThemeManager.active(this).name, false, new View.OnClickListener() {
            @Override public void onClick(View v) { dressDialog(); }
        });
        addSetting(fn, Ui.Ico.SETTINGS, 0xFF12B7F5, "通用", generalLabel(), true, new View.OnClickListener() {
            @Override public void onClick(View v) { generalDialog(); }
        });

        // 隐私
        LinearLayout pv = group("隐私");
        addSetting(pv, Ui.Ico.LOCK, 0xFF36C5A0, "隐私设置", "本机加密", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.dialog(SettingsActivity.this).setTitle("隐私设置")
                        .setMessage("登录凭据用 AndroidKeyStore 加密后存本机，服务端只保存会话令牌。\n"
                                + "消息内容仅经自有服务器转发，服务器不接入任何第三方统计或推送 SDK。\n"
                                + "录屏、截屏、剪贴板内容均不会被上传。")
                        .setNegativeButton("关闭", null)
                        .setPositiveButton("设备管理", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { showSessions(); }
                        }).show();
            }
        });
        addSetting(pv, Ui.Ico.DOC, 0xFF8E7CFF, "个人信息收集清单", null, false, new View.OnClickListener() {
            @Override public void onClick(View v) { collectList(); }
        });
        addSetting(pv, Ui.Ico.GROUP, 0xFF2F7DD1, "第三方个人信息共享清单", "无第三方", false, new View.OnClickListener() {
            @Override public void onClick(View v) { thirdPartyList(); }
        });
        addSetting(pv, Ui.Ico.IDCARD, 0xFF7A9BFF, "个人信息保护设置", null, true, new View.OnClickListener() {
            @Override public void onClick(View v) { protectDialog(); }
        });

        // 关于
        LinearLayout ab = group("关于");
        addSetting(ab, Ui.Ico.INFO_CIRCLE, 0xFF2F7DD1, "关于云烨与帮助", "v" + Updater.currentVersion(this), true, new View.OnClickListener() {
            @Override public void onClick(View v) { aboutDialog(); }
        });
        addSetting(ab, Ui.Ico.DOC, 0xFF8E7CFF, "用户协议", null, true, new View.OnClickListener() {
            @Override public void onClick(View v) { LegalActivity.open(SettingsActivity.this, LegalActivity.DOC_TERMS); }
        });
        addSetting(ab, Ui.Ico.LOCK, 0xFF36C5A0, "隐私政策", null, true, new View.OnClickListener() {
            @Override public void onClick(View v) { LegalActivity.open(SettingsActivity.this, LegalActivity.DOC_PRIVACY); }
        });
        // 逃生口：默认三条内置基址之外，允许自填服务器地址（换机房/域名不可达时用）
        addSetting(ab, Ui.Ico.INFO_CIRCLE, 0xFF6B7A8F, "服务器地址",
                Api.baseOverride(this).length() > 0 ? Api.baseOverride(this) : "默认（内置域名与 IP 直连）", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { editServerBase(); }
                });

        // 管理员后台：仅 admin 角色可见
        if (Api.isAdmin(this)) {
            LinearLayout adminCard = card();
            TextView admin = Ui.text(this, "管理员后台", 15.5f, Ui.BLUE);
            admin.setGravity(Gravity.CENTER);
            admin.setBackground(Widgets.ripple(SettingsActivity.this, Ui.CARD_BG));
            admin.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(SettingsActivity.this, AdminActivity.class));
                }
            });
            adminCard.addView(admin, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
            entry(adminCard, admin, "管理员后台");
            list.addView(adminCard);
            list.addView(Ui.space(this, 10));
        }

        // 注销令牌：作废当前长期令牌，账号与聊天记录保留
        LinearLayout delCard = card();
        TextView del = Ui.text(this, "注销令牌", 15.5f, Ui.UNREAD);
        del.setGravity(Gravity.CENTER);
        del.setBackground(Widgets.ripple(SettingsActivity.this, Ui.CARD_BG));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(); }
        });
        delCard.addView(del, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        entry(delCard, del, "注销令牌");
        list.addView(delCard);
        list.addView(Ui.space(this, 10));

        // 退出：独立卡片、红字、无箭头
        LinearLayout quitCard = card();
        TextView quit = Ui.text(this, "退出当前账号", 15.5f, Ui.UNREAD);
        quit.setGravity(Gravity.CENTER);
        quit.setBackground(Widgets.ripple(SettingsActivity.this, Ui.CARD_BG));
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmQuit(); }
        });
        quitCard.addView(quit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        entry(quitCard, quit, "退出当前账号");
        list.addView(quitCard);

        emptyHint = Ui.text(this, "没有匹配的设置项", 13, Ui.TEXT_HINT);
        emptyHint.setGravity(Gravity.CENTER);
        emptyHint.setPadding(0, Ui.dp(this, 28), 0, 0);
        emptyHint.setVisibility(View.GONE);
        list.addView(emptyHint);

        root.addView(sv);
        setContentView(root);
    }

    // ---------- 布局拼装 ----------

    private LinearLayout searchBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.round(Ui.CARD_BG, Ui.dp(this, 22)));
        box.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        box.addView(new Ui.Ico(this, Ui.Ico.SEARCH, Ui.dp(this, 17)).tint(Ui.TEXT_HINT));
        EditText et = new EditText(this);
        et.setHint("搜索");
        et.setTextSize(14.5f);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setBackground(null);
        et.setTextColor(Ui.TEXT_MAIN);
        et.setHintTextColor(Ui.TEXT_HINT);
        et.setPadding(Ui.dp(this, 10), 0, 0, 0);
        LinearLayout.LayoutParams ep = Ui.lpw(1);
        box.addView(et, ep);
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(s.toString()); }
            @Override public void afterTextChanged(Editable s) { }
        });
        box.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        return box;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.round(Ui.CARD_BG, Ui.dp(this, 12)));
        if (android.os.Build.VERSION.SDK_INT >= 21) c.setClipToOutline(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        c.setLayoutParams(p);
        return c;
    }

    /** 灰色分组标题 + 圆角卡片。 */
    private LinearLayout group(String label) {
        TextView t = Widgets.section(this, label);
        t.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        list.addView(t);
        LinearLayout c = card();
        list.addView(c);
        list.addView(Ui.space(this, 14));
        Group g = new Group();
        g.card = c;
        g.label = t;
        groups.add(g);
        return c;
    }

    /** 设置行：图标 + 标题 + 右侧值 + 箭头，行间 1dp 分割线。 */
    private void addSetting(LinearLayout card, int ico, int color, String title, String value,
                           boolean last, View.OnClickListener click) {
        LinearLayout r = Widgets.row(this);
        r.addView(Widgets.iconBox(this, ico, color, 28));
        TextView t = Ui.text(this, title, 15, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams tp = Ui.lpw(1);
        tp.leftMargin = Ui.dp(this, 12);
        r.addView(t, tp);
        if (value != null) r.addView(Ui.text(this, value, 13, Ui.TEXT_SUB));
        TextView arrow = Ui.text(this, "›", 16, Ui.TEXT_HINT);
        arrow.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 2), 0);
        r.addView(arrow);
        r.setOnClickListener(click);
        card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        if (!last) {
            View d = Ui.divider(this);
            LinearLayout.LayoutParams dp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1)));
            dp.leftMargin = Ui.dp(this, 54);
            card.addView(d, dp);
        }
        entry(card, r, title);
    }

    private void entry(LinearLayout card, View row, String key) {
        Entry e = new Entry();
        e.row = row;
        e.key = key == null ? "" : key;
        e.card = card;
        entries.add(e);
    }

    private void applyFilter(String raw) {
        String q = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.CHINA);
        boolean anyAll = false;
        for (Entry e : entries) {
            boolean show = q.isEmpty() || e.key.toLowerCase(java.util.Locale.CHINA).contains(q);
            e.row.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) anyAll = true;
        }
        for (Group g : groups) {
            boolean any = false;
            for (Entry e : entries) {
                if (e.card == g.card && e.row.getVisibility() == View.VISIBLE) { any = true; break; }
            }
            g.card.setVisibility(any ? View.VISIBLE : View.GONE);
            if (g.label != null) g.label.setVisibility(any ? View.VISIBLE : View.GONE);
        }
        if (emptyHint != null) emptyHint.setVisibility(anyAll ? View.GONE : View.VISIBLE);
    }

    // ---------- 各分项 ----------

    private String modeLabel() {
        float f = Prefs.font(this);
        if (f >= 1.25f) return "超大模式";
        if (f >= 1.1f) return "大字体模式";
        return "普通模式";
    }

    private void modeDialog() {
        final String[] names = {"普通模式", "大字体模式", "超大模式"};
        final float[] vals = {1.0f, 1.12f, 1.25f};
        int cur = 0;
        float f = Prefs.font(this);
        if (f >= 1.25f) cur = 2; else if (f >= 1.1f) cur = 1;
        Ui.dialog(this).setTitle("模式选择")
                .setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        Prefs.setFont(SettingsActivity.this, vals[which]);
                        d.dismiss();
                        Toast.makeText(SettingsActivity.this, "已切换为" + names[which], Toast.LENGTH_SHORT).show();
                        recreate();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void notifyDialog() {
        final String s1 = Prefs.sound(this) ? "提示音：开" : "提示音：关";
        final String s2 = Prefs.sound(this) ? "关闭提示音" : "开启提示音";
        Ui.dialog(this).setTitle("消息通知")
                .setMessage("当前：" + s1 + "\n新消息通知由系统通知通道发出，同一个会话的多条消息会合并成一条摘要。")
                .setNegativeButton("关闭", null)
                .setNeutralButton("系统通知设置", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openNotifySettings(); }
                })
                .setPositiveButton(s2, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Prefs.setSound(SettingsActivity.this, !Prefs.sound(SettingsActivity.this));
                        Toast.makeText(SettingsActivity.this, Prefs.sound(SettingsActivity.this) ? "提示音已开启" : "提示音已关闭",
                                Toast.LENGTH_SHORT).show();
                        recreate();
                    }
                }).show();
    }

    private void openNotifySettings() {
        try {
            Intent i = new Intent("android.settings.APP_NOTIFICATION_SETTINGS");
            i.putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "当前系统不支持跳转通知设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void dressDialog() {
        Ui.dialog(this).setTitle("个性装扮与特权外显")
                .setMessage("当前主题：" + ThemeManager.active(this).name + "\n可导入外部主题包，或切换内置配色。")
                .setNegativeButton("关闭", null)
                .setPositiveButton("主题包管理", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(SettingsActivity.this, ThemeActivity.class));
                    }
                }).show();
    }

    private String generalLabel() {
        int dm = Prefs.darkMode(this);
        String dark = dm == 1 ? "深色" : (dm == 2 ? "跟随系统" : "浅色");
        return dark + " · 字体" + fontLabel();
    }

    private void generalDialog() {
        final String[] items = {
                "深色模式：" + Prefs.darkModeLabel(this),
                "字体大小：" + fontLabel(),
                "清理缓存（" + cacheLabel() + "）",
                "清空本机聊天记录",
                "检查更新（当前 " + Updater.currentVersion(this) + "）",
                "导出崩溃日志"
        };
        Ui.dialog(this).setTitle("通用").setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                switch (which) {
                    case 0: {
                        int next = (Prefs.darkMode(SettingsActivity.this) + 1) % 3;
                        Prefs.setDarkMode(SettingsActivity.this, next);
                        Toast.makeText(SettingsActivity.this, "深色模式：" + Prefs.darkModeLabel(SettingsActivity.this),
                                Toast.LENGTH_SHORT).show();
                        recreate();
                        break;
                    }
                    case 1: pickFont(); break;
                    case 2: confirmClearCache(); break;
                    case 3: confirmClearAll(); break;
                    case 4: Updater.check(SettingsActivity.this, true); break;
                    case 5: exportCrash(); break;
                    default: break;
                }
            }
        }).setNegativeButton("关闭", null).show();
    }

    private void collectList() {
        Ui.dialog(this).setTitle("个人信息收集清单")
                .setMessage("为了完成即时通讯功能，本机与自有服务器会处理以下信息：\n\n"
                        + "1. 账号信息：云烨号、昵称、头像，用于登录与展示。\n"
                        + "2. 消息内容：文本、图片、文件、语音，仅在你与对方之间，经自有服务器转发。\n"
                        + "3. 联系人关系：好友、群成员，用于会话列表与群聊。\n"
                        + "4. 设备信息：登录设备标识与时间，用于设备管理。\n"
                        + "5. 崩溃日志：仅存本机，不自动上传，由你手动复制反馈。\n\n"
                        + "以上信息不用于广告、画像或任何第三方分析。")
                .setPositiveButton("好", null).show();
    }

    private void thirdPartyList() {
        Ui.dialog(this).setTitle("第三方个人信息共享清单")
                .setMessage("本应用未接入任何第三方 SDK（无广告、无统计、无厂商推送、无第三方登录）。\n\n"
                        + "因此不存在向第三方共享、转让或公开披露个人信息的情况。\n"
                        + "唯一的外部访问是更新检查与官网，只会携带版本号请求自有服务器。")
                .setPositiveButton("好", null).show();
    }

    private void protectDialog() {
        Ui.dialog(this).setTitle("个人信息保护设置")
                .setMessage("凭据已用 AndroidKeyStore 加密存储；登录失效自动静默重登，不落明文密码。")
                .setNegativeButton("关闭", null)
                .setNeutralButton("清空聊天记录", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { confirmClearAll(); }
                })
                .setPositiveButton("设备管理", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { showSessions(); }
                }).show();
    }

    private void aboutDialog() {
        Ui.dialog(this).setTitle("云烨 v" + Updater.currentVersion(this))
                .setMessage("一个可自持的即时通讯客户端：多设备登录、图片/文件/语音消息、群聊、动态与主题包。\n\n"
                        + "开发者可在设置里查看服务端与存储实现，普通使用无需关心。")
                .setNegativeButton("导出日志", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { exportCrash(); }
                })
                .setNeutralButton("检查更新", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { Updater.check(SettingsActivity.this, true); }
                })
                .setPositiveButton("访问官方网站", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openOfficial(); }
                }).show();
    }

    /** 注销令牌：作废当前长期令牌并清空会话；账号、绑定信息与聊天记录保留，需凭口令重新领取。 */
    private void confirmDelete() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 4));
        TextView warn = Ui.text(this, "注销后当前登录令牌立即作废，本机会话退出；账号与聊天记录保留，需要时凭准入口令重新领取令牌。", 12.5f, Ui.UNREAD);
        warn.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(warn);
        Ui.dialog(this)
                .setTitle("注销令牌")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("确认注销", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dlg, int which) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    Api.revokeToken(SettingsActivity.this);
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            Store s = Store.get(SettingsActivity.this);
                                            s.stopPoll();
                                            s.wipeAll();
                                            NotifyService.stop(SettingsActivity.this);
                                            Api.wipeSession(SettingsActivity.this);
                                            Api.clearLast(SettingsActivity.this);
                                            com.qqstyle.im.data.Prefs.clearCred(SettingsActivity.this);
                                            Toast.makeText(SettingsActivity.this, "令牌已注销", Toast.LENGTH_LONG).show();
                                            Intent i = new Intent(SettingsActivity.this, LoginActivity.class);
                                            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                            startActivity(i);
                                            finishAffinity();
                                        }
                                    });
                                } catch (Exception e) {
                                    final String msg = Api.friendly(e);
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            Toast.makeText(SettingsActivity.this, msg, Toast.LENGTH_LONG).show();
                                        }
                                    });
                                }
                            }
                        }, "yunye-revoke").start();
                    }
                }).show();
    }

    /** 自定义服务器地址：留空即恢复内置轮转。改动后重连由下一次请求生效。 */
    private void editServerBase() {
        final EditText et = new EditText(this);
        et.setText(Api.baseOverride(this));
        et.setHint("https://example.com/yunye/api/");
        et.setSingleLine(true);
        et.setTextSize(14);
        et.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        Ui.dialog(this)
                .setTitle("服务器地址")
                .setMessage("留空表示使用内置的三条基址（域名 / IP 直连 / 备用域名）。换了机房或域名解析不通时，在这里填新地址可继续登录。")
                .setView(et)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String v = et.getText().toString().trim();
                        if (v.length() > 0 && !v.startsWith("http://") && !v.startsWith("https://")) {
                            Toast.makeText(SettingsActivity.this, "地址要以 http:// 或 https:// 开头", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Api.setBaseOverride(SettingsActivity.this, v);
                        Toast.makeText(SettingsActivity.this,
                                v.length() == 0 ? "已恢复默认基址" : "已保存，下次请求生效", Toast.LENGTH_SHORT).show();
                        recreate();
                    }
                }).show();
    }

    private void confirmQuit() {
        Ui.dialog(this)
                .setTitle("退出当前账号")
                .setMessage("退出后长期令牌保留在本机，下次可凭令牌直接进入；聊天记录会保留。")
                .setNegativeButton("取消", null)
                .setPositiveButton("退出", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dlg, int which) {
                        Store.get(SettingsActivity.this).stopPoll();
                        NotifyService.stop(SettingsActivity.this);
                        // 退出：清会话凭证，保留长期令牌（供一键登录静默换回）与昵称/头像展示信息
                        Api.clearSession(SettingsActivity.this);
                        Intent i = new Intent(SettingsActivity.this, LoginActivity.class);
                        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(i);
                        finishAffinity();
                    }
                }).show();
    }

    @Override protected void onResume() {
        super.onResume();
    }

    private void openOfficial() {
        String url = com.qqstyle.im.data.Api.OFFICIAL_URL;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            startActivity(i);
        } catch (Exception e) {
            // 没有浏览器时退化为复制链接
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("yunye", url));
            Toast.makeText(this, "没有可用浏览器，链接已复制：" + url, Toast.LENGTH_LONG).show();
        }
    }

    private String fontLabel() {
        float f = Prefs.font(this);
        if (f <= 0.9f) return "小";
        if (f >= 1.25f) return "大";
        if (f >= 1.1f) return "较大";
        return "标准";
    }

    private void pickFont() {
        final String[] names = {"小", "标准", "较大", "大"};
        final float[] vals = {0.88f, 1.0f, 1.12f, 1.25f};
        Ui.dialog(this).setTitle("字体大小").setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                Prefs.setFont(SettingsActivity.this, vals[which]);
                Toast.makeText(SettingsActivity.this, "字体：" + names[which], Toast.LENGTH_SHORT).show();
                recreate();
            }
        }).show();
    }

    /** 缓存目录（语音临时文件、更新包、主题导入临时文件）体积。 */
    private String cacheLabel() {
        long kb = dirKb(getCacheDir());
        if (kb < 1024) return kb + " KB";
        return String.format(java.util.Locale.CHINA, "%.1f MB", kb / 1024.0);
    }

    private long dirKb(java.io.File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length() / 1024;
        long n = 0;
        java.io.File[] cs = f.listFiles();
        if (cs != null) for (java.io.File c : cs) n += dirKb(c);
        return n;
    }

    private void confirmClearCache() {
        Ui.dialog(this).setTitle("清理缓存")
                .setMessage("当前缓存 " + cacheLabel() + "，包含语音临时文件、更新包与主题导入临时文件。\n聊天记录与登录状态不受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清理", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        deleteTree(getCacheDir());
                        getCacheDir().mkdirs();
                        Toast.makeText(SettingsActivity.this, "缓存已清理", Toast.LENGTH_SHORT).show();
                        recreate();
                    }
                }).show();
    }

    private void deleteTree(java.io.File f) {
        if (f == null || !f.exists()) return;
        java.io.File[] cs = f.listFiles();
        if (cs != null) for (java.io.File c : cs) deleteTree(c);
        if (f.isFile()) f.delete();
        else if (!getCacheDir().equals(f)) f.delete();
    }

    private void confirmClearAll() {
        Ui.dialog(this).setTitle("清空聊天记录")
                .setMessage("将删除本机所有会话消息（服务器记录保留），确定？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Store.get(SettingsActivity.this).clearAll();
                        Toast.makeText(SettingsActivity.this, "已清空本机聊天记录", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void showSessions() {
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                String[] items = new String[0];
                try {
                    JSONArray arr = Api.sessions(SettingsActivity.this);
                    if (arr != null) {
                        items = new String[arr.length()];
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.getJSONObject(i);
                            items[i] = "设备 " + o.optString("token", "?") + "  ·  "
                                    + new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
                                            .format(new java.util.Date(o.optLong("at")))
                                    + (o.optInt("current") == 1 ? "（本机）" : "");
                        }
                    }
                } catch (Exception e) {
                    err = Api.friendly(e);
                }
                final String[] its = items;
                final String e2 = err;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (e2 != null && its.length == 0) {
                            Toast.makeText(SettingsActivity.this, e2, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        ArrayAdapter<String> ad = new ArrayAdapter<String>(SettingsActivity.this,
                                android.R.layout.simple_list_item_1, its);
                        Ui.dialog(SettingsActivity.this)
                                .setTitle("在线设备（点击可下线其他设备）")
                                .setAdapter(ad, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        if (its[which].contains("（本机）")) {
                                            Toast.makeText(SettingsActivity.this, "当前设备不能踢下线", Toast.LENGTH_SHORT).show();
                                            return;
                                        }
                                        kick(which);
                                    }
                                })
                                .setNegativeButton("关闭", null).show();
                    }
                });
            }
        }, "yunye-sessions").start();
    }

    private void kick(final int idx) {
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                try {
                    JSONArray arr = Api.sessions(SettingsActivity.this);
                    if (arr == null || idx < 0 || idx >= arr.length()) { tip = "设备列表已刷新，请重试"; }
                    else {
                        Api.kickSession(SettingsActivity.this, arr.getJSONObject(idx).optString("full"));
                        tip = "已下线该设备";
                    }
                } catch (Exception e) {
                    tip = "操作失败：" + Api.friendly(e);
                }
                final String t = tip;
                ui.post(new Runnable() {
                    @Override public void run() { Toast.makeText(SettingsActivity.this, t, Toast.LENGTH_SHORT).show(); }
                });
            }
        }, "yunye-kick").start();
    }
}

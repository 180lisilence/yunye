package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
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

/** 我的 / 设置页。 */
public class SettingsActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView nameView, noView;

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
        Ui.statusBar(this, Ui.HEADER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "设置", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundColor(Ui.CARD_BG);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18));
        card.addView(new Ui.Avatar(this, Api.nickname(this), 0xFF3B7BFF, Ui.dp(this, 58)));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = Ui.lpw(1);
        mp.leftMargin = Ui.dp(this, 14);
        nameView = Ui.boldText(this, Api.nickname(this), 18, Ui.TEXT_MAIN);
        mid.addView(nameView);
        noView = Ui.text(this, "云烨号：" + Api.account(this), 12.5f, Ui.TEXT_SUB);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(this, 5);
        mid.addView(noView, np);
        card.addView(mid, mp);
        card.addView(Ui.text(this, "›", 20, Ui.TEXT_HINT));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, ProfileActivity.class));
            }
        });
        list.addView(card);
        list.addView(Ui.space(this, 8));

        list.addView(Widgets.section(this, "账号"));
        list.addView(Widgets.settingRow(this, Ui.Ico.LOCK, 0xFF12B7F5, "修改密码 / 昵称", null, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ProfileActivity.class)); }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.QR, 0xFF36C5A0, "登录设备管理", "查看在线设备", new View.OnClickListener() {
            @Override public void onClick(View v) { showSessions(); }
        }));
        list.addView(Ui.space(this, 8));

        list.addView(Widgets.section(this, "通用"));
        list.addView(Widgets.settingRow(this, Ui.Ico.BELL, 0xFFFF9F43,
                "消息提示音", Prefs.sound(this) ? "已开启" : "已关闭", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setSound(SettingsActivity.this, !Prefs.sound(SettingsActivity.this));
                Toast.makeText(SettingsActivity.this, Prefs.sound(SettingsActivity.this) ? "提示音已开启" : "提示音已关闭", Toast.LENGTH_SHORT).show();
                recreate();
            }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.STAR, 0xFFE4733A, "主题与外观", ThemeManager.active(this).name, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ThemeActivity.class)); }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.SETTINGS, 0xFF6C7BFF,
                "深色模式", Prefs.darkModeLabel(this), new View.OnClickListener() {
            @Override public void onClick(View v) {
                int next = (Prefs.darkMode(SettingsActivity.this) + 1) % 3;
                Prefs.setDarkMode(SettingsActivity.this, next);
                Toast.makeText(SettingsActivity.this, "深色模式：" + Prefs.darkModeLabel(SettingsActivity.this),
                        Toast.LENGTH_SHORT).show();
                recreate();
            }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.CONTACT, 0xFF36C5A0, "字体大小", fontLabel(), new View.OnClickListener() {
            @Override public void onClick(View v) { pickFont(); }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.FOLDER, 0xFF8E7CFF, "清空所有聊天记录", null, new View.OnClickListener() {
            @Override public void onClick(View v) { confirmClearAll(); }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.DOC, 0xFF36C5A0, "清理缓存", cacheLabel(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { confirmClearCache(); }
                }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.INFO, 0xFF9B7BFF, "导出崩溃日志", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { exportCrash(); }
                }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.REFRESH, 0xFF2F7DD1, "检查更新", "当前 " + Updater.currentVersion(this), new View.OnClickListener() {
            @Override public void onClick(View v) { Updater.check(SettingsActivity.this, true); }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.INFO_CIRCLE, 0xFF2F7DD1, "关于 云烨", "v" + Updater.currentVersion(this), new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.dialog(SettingsActivity.this).setTitle("云烨 v" + Updater.currentVersion(SettingsActivity.this))
                        .setMessage("一个自建即时通讯客户端。\n服务端 Node + SQLite，支持多设备登录、图片/文件/语音消息、群聊、动态与主题包。\n\n官网：" + OFFICIAL_URL)
                        .setNegativeButton("关闭", null)
                        .setPositiveButton("打开官网", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { openOfficial(); }
                        }).show();
            }
        }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.INFO, 0xFF12B7F5, "官方网站", "lizyi.asia/yunye/official", new View.OnClickListener() {
            @Override public void onClick(View v) { openOfficial(); }
        }));
        list.addView(Ui.space(this, 24));

        TextView quit = Ui.text(this, "退出登录", 15.5f, Ui.UNREAD);
        quit.setGravity(Gravity.CENTER);
        quit.setBackgroundColor(Ui.CARD_BG);
        quit.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.dialog(SettingsActivity.this)
                        .setTitle("退出登录")
                        .setMessage("退出后需要重新输入账号密码，本机聊天记录会保留。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("退出", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dlg, int which) {
                                Store.get(SettingsActivity.this).stopPoll();
                                NotifyService.stop(SettingsActivity.this);
                                Api.clearSession(SettingsActivity.this);
                                Intent i = new Intent(SettingsActivity.this, LoginActivity.class);
                                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(i);
                                finishAffinity();
                            }
                        })
                        .show();
            }
        });
        list.addView(quit);

        root.addView(sv);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        if (nameView != null) nameView.setText(Api.nickname(this));
        if (noView != null) noView.setText("云烨号：" + Api.account(this));
    }

    /** 官网地址：应用市场外，用户了解与下载的统一入口。 */
    private static final String OFFICIAL_URL = "https://lizyi.asia/yunye/official/";

    private void openOfficial() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(OFFICIAL_URL));
            startActivity(i);
        } catch (Exception e) {
            // 没有浏览器时退化为复制链接
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("yunye", OFFICIAL_URL));
            Toast.makeText(this, "没有可用浏览器，链接已复制：" + OFFICIAL_URL, Toast.LENGTH_LONG).show();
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
                    items = new String[arr.length()];
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        items[i] = "设备 " + o.optString("token", "?") + "  ·  "
                                + new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
                                        .format(new java.util.Date(o.optLong("at")))
                                + (o.optInt("current") == 1 ? "（本机）" : "");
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
                    Api.kickSession(SettingsActivity.this, arr.getJSONObject(idx).optString("full"));
                    tip = "已下线该设备";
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

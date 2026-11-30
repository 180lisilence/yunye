package com.qqstyle.im;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.qqstyle.im.data.Api;
import com.qqstyle.im.data.MediaUtil;
import com.qqstyle.im.ui.Ui;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Widgets;

import org.json.JSONArray;
import org.json.JSONObject;

/** 资料页：好友备注/拉黑/删除，自己则改昵称、密码、头像。 */
public class ProfileActivity extends Activity {

    private long convId, peerUid = 0;
    private String name = "云烨用户", account = "";
    private int color = 0xFF3B7BFF;
    private boolean group, self;
    private LinearLayout list;
    private TextView nameView, subView;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);
        convId = getIntent().getLongExtra("convId", 0);
        name = getIntent().getStringExtra("name");
        if (name == null || name.length() == 0) name = "云烨用户";
        color = getIntent().getIntExtra("color", 0xFF3B7BFF);
        group = getIntent().getBooleanExtra("group", false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "个人资料", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv);
        setContentView(root);

        renderBasic();
        resolvePeer();
    }

    private void renderBasic() {
        list.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setBackgroundColor(Ui.CARD_BG);
        head.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 24));
        head.addView(new Ui.Avatar(this, name, color, Ui.dp(this, 72)));
        nameView = Ui.boldText(this, name, 18, Ui.TEXT_MAIN);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(this, 10);
        head.addView(nameView, np);
        subView = Ui.text(this, account.length() == 0 ? "云烨号：—" : "云烨号：" + account, 12, Ui.TEXT_SUB);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 4);
        head.addView(subView, sp);
        list.addView(head);
        list.addView(Ui.space(this, 8));
    }

    private void resolvePeer() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    if (convId > 0) {
                        JSONArray convs = Api.conversations(ProfileActivity.this);
                        for (int i = 0; i < convs.length(); i++) {
                            JSONObject c = convs.getJSONObject(i);
                            if (c.optLong("id") == convId) {
                                JSONArray mem = c.optJSONArray("members");
                                if (mem != null) {
                                    for (int k = 0; k < mem.length(); k++) {
                                        JSONObject m = mem.getJSONObject(k);
                                        if (m.optLong("id") != Api.uid(ProfileActivity.this)) {
                                            peerUid = m.optLong("id");
                                            name = m.optString("name", name);
                                            account = m.optString("account", "");
                                            color = m.optInt("color", color);
                                        }
                                    }
                                    if (peerUid == 0 && mem.length() > 0) {
                                        JSONObject m0 = mem.getJSONObject(0);
                                        peerUid = m0.optLong("id");
                                        account = m0.optString("account", "");
                                    }
                                }
                                break;
                            }
                        }
                    }
                    if (peerUid == 0) {
                        JSONObject me = Api.me(ProfileActivity.this);
                        peerUid = me.optLong("id");
                        name = me.optString("nickname", name);
                        account = me.optString("account", "");
                        color = me.optInt("color", color);
                    }
                    self = peerUid == Api.uid(ProfileActivity.this);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            renderBasic();
                            renderActions();
                        }
                    });
                } catch (Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(ProfileActivity.this, Api.friendly(e), Toast.LENGTH_SHORT).show();
                            self = true;
                            renderActions();
                        }
                    });
                }
            }
        }, "yunye-profile").start();
    }

    private void renderActions() {
        View.OnClickListener sendMsg = new View.OnClickListener() {
            @Override public void onClick(View v) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            final long conv = Api.direct(ProfileActivity.this, peerUid);
                            ui.post(new Runnable() {
                                @Override public void run() {
                                    Intent it = new Intent(ProfileActivity.this, ChatActivity.class);
                                    it.putExtra("convId", conv);
                                    it.putExtra("name", name);
                                    it.putExtra("color", color);
                                    startActivity(it);
                                    finish();
                                }
                            });
                        } catch (Exception e) {
                            ui.post(new Runnable() {
                                @Override public void run() { Toast.makeText(ProfileActivity.this, Api.friendly(e), Toast.LENGTH_SHORT).show(); }
                            });
                        }
                    }
                }, "yunye-direct2").start();
            }
        };

        TextView btn = Ui.boldText(this, self ? "编辑资料" : "发消息", 14, Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 20)));
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 42));
        bp.leftMargin = Ui.dp(this, 20);
        bp.rightMargin = Ui.dp(this, 20);
        bp.topMargin = Ui.dp(this, 12);
        btn.setOnClickListener(sendMsg);
        list.addView(btn, bp);
        list.addView(Ui.space(this, 10));

        if (self) {
            list.addView(Widgets.settingRow(this, Ui.Ico.CONTACT, 0xFF12B7F5, "修改昵称", name,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { editNickname(); }
                    }));
            list.addView(Ui.divider(this));
            list.addView(Widgets.settingRow(this, Ui.Ico.CAMERA, 0xFF6C7BFF, "更换头像", "选张图片上传",
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                            i.setType("image/*");
                            startActivityForResult(i, 2001);
                        }
                    }));
            list.addView(Ui.divider(this));
            list.addView(Widgets.settingRow(this, Ui.Ico.LOCK, 0xFFFF9F43, "修改密码", null,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { changePassword(); }
                    }));
            list.addView(Ui.divider(this));
            return;
        }

        list.addView(Widgets.settingRow(this, Ui.Ico.INFO, 0xFF36C5A0, "设置备注", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { editRemark(); }
                }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.LOCK, 0xFFFF9F43, "加入黑名单", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        runApi(new ApiCall() {
                            @Override public void run() throws Exception {
                                Api.friendBlock(ProfileActivity.this, peerUid, true);
                            }
                        }, "已加入黑名单", "操作失败");
                    }
                }));
        list.addView(Ui.divider(this));
        list.addView(Widgets.settingRow(this, Ui.Ico.STAR, 0xFFE05B5B, "删除好友", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { confirmDelete(); }
                }));
        list.addView(Ui.divider(this));
    }

    private interface ApiCall { void run() throws Exception; }

    private void runApi(final ApiCall call, final String okMsg, final String failMsg) {
        new Thread(new Runnable() {
            @Override public void run() {
                String tip;
                try { call.run(); tip = okMsg; } catch (Exception e) { tip = failMsg + "：" + Api.friendly(e); }
                final String t = tip;
                ui.post(new Runnable() {
                    @Override public void run() { Toast.makeText(ProfileActivity.this, t, Toast.LENGTH_SHORT).show(); }
                });
            }
        }, "yunye-profile-call").start();
    }

    private void editNickname() {
        final EditText e = new EditText(this);
        e.setText(name);
        new AlertDialog.Builder(this).setTitle("修改昵称").setView(e)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final String nm = e.getText().toString().trim();
                        if (nm.length() == 0) return;
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try { Api.saveProfile(ProfileActivity.this, nm, null); tip = "昵称已更新"; }
                                catch (Exception ex) { tip = "失败：" + Api.friendly(ex); }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(ProfileActivity.this, t, Toast.LENGTH_SHORT).show();
                                        name = nm;
                                        renderBasic();
                                    }
                                });
                            }
                        }, "yunye-nick").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void changePassword() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        final EditText oldP = new EditText(this);
        oldP.setHint("原密码");
        final EditText newP = new EditText(this);
        newP.setHint("新密码（至少 6 位）");
        box.addView(oldP);
        box.addView(newP);
        new AlertDialog.Builder(this).setTitle("修改密码").setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        runApi(new ApiCall() {
                            @Override public void run() throws Exception {
                                Api.changePassword(ProfileActivity.this, oldP.getText().toString(), newP.getText().toString());
                            }
                        }, "密码已修改，其他设备已下线", "修改失败");
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void editRemark() {
        final EditText e = new EditText(this);
        e.setHint("备注名，如 老王");
        new AlertDialog.Builder(this).setTitle("设置备注").setView(e)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        final String r = e.getText().toString().trim();
                        runApi(new ApiCall() {
                            @Override public void run() throws Exception {
                                Api.friendRemark(ProfileActivity.this, peerUid, r, null);
                            }
                        }, "备注已保存", "保存失败");
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this).setTitle("删除好友")
                .setMessage("删除后将不再互为好友，聊天记录保留，确定删除？")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String tip;
                                try { Api.removeFriend(ProfileActivity.this, peerUid); tip = "已删除好友"; }
                                catch (Exception e) { tip = "删除失败：" + Api.friendly(e); }
                                final String t = tip;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(ProfileActivity.this, t, Toast.LENGTH_SHORT).show();
                                        finish();
                                    }
                                });
                            }
                        }, "yunye-del-friend").start();
                    }
                }).setNegativeButton("取消", null).show();
    }

    @Override protected void onActivityResult(int req, int r, Intent data) {
        super.onActivityResult(req, r, data);
        if (req == 2001 && r == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            Toast.makeText(this, "正在上传头像…", Toast.LENGTH_SHORT).show();
            new Thread(new Runnable() {
                @Override public void run() {
                    String tip;
                    try {
                        byte[] bytes = MediaUtil.readBytes(ProfileActivity.this, uri);
                        JSONObject o = Api.upload(ProfileActivity.this, bytes, "avatar.jpg", "image");
                        Api.saveProfile(ProfileActivity.this, null, o.optString("url"));
                        tip = "头像已更新";
                    } catch (Exception e) {
                        tip = "头像上传失败：" + Api.friendly(e);
                    }
                    final String t = tip;
                    ui.post(new Runnable() {
                        @Override public void run() { Toast.makeText(ProfileActivity.this, t, Toast.LENGTH_SHORT).show(); }
                    });
                }
            }, "yunye-avatar").start();
        }
    }
}

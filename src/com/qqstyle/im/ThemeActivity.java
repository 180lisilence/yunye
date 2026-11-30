package com.qqstyle.im;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qqstyle.im.ui.Theme;
import com.qqstyle.im.ui.ThemeManager;
import com.qqstyle.im.ui.Ui;

/** 主题与外观：内置预设、外部 theme.zip 导入、即时切换。 */
public class ThemeActivity extends Activity {

    private static final int REQ_PICK = 1001;

    private LinearLayout listBox;
    private TextView tip;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeManager.init(this);
        getWindow().setStatusBarColor(Ui.BLUE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.PAGE_BG);
        root.setFitsSystemWindows(true);
        root.addView(Ui.titleBar(this, "主题与外观", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        sv.addView(wrap);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setBackgroundColor(Ui.CARD_BG);
        LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpb.topMargin = Ui.dp(this, 10);
        wrap.addView(listBox, lpb);

        tip = Ui.text(this, "把 theme.json 放进压缩包根目录，改后缀为 .zip 即可导入；外部包解压在应用私有目录，卸载即清理。", 12, Ui.TEXT_SUB);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        LinearLayout.LayoutParams tpp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tpp.topMargin = Ui.dp(this, 10);
        tpp.leftMargin = Ui.dp(this, 16);
        tpp.rightMargin = Ui.dp(this, 16);
        wrap.addView(tip, tpp);
        wrap.addView(Ui.space(this, 16));

        root.addView(sv);

        TextView imp = Ui.boldText(this, "导入主题包（.zip）", 15.5f, 0xFFFFFFFF);
        imp.setGravity(Gravity.CENTER);
        imp.setBackground(Ui.round(Ui.BLUE, Ui.dp(this, 6)));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46));
        ip.leftMargin = Ui.dp(this, 16);
        ip.rightMargin = Ui.dp(this, 16);
        ip.topMargin = Ui.dp(this, 8);
        ip.bottomMargin = Ui.dp(this, 18);
        imp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(i, REQ_PICK);
                } catch (Exception e) {
                    ThemeManager.toast(ThemeActivity.this, "没有可用的文件选择器");
                }
            }
        });
        root.addView(imp, ip);

        setContentView(root);
        refresh();
    }

    private void refresh() {
        listBox.removeAllViews();
        String activeId = ThemeManager.activeId(this);
        for (final Theme t : ThemeManager.all(this)) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(Ui.CARD_BG);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));

            Swatch sw = new Swatch(this, t);
            row.addView(sw, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44)));

            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mp = Ui.lpw(1);
            mp.leftMargin = Ui.dp(this, 12);
            mid.addView(Ui.boldText(this, t.name, 15, Ui.TEXT_MAIN));
            String sub = (ThemeManager.isBuiltin(t.id) ? "内置" : "外部导入") + " · " + t.id;
            mid.addView(Ui.text(this, sub, 11.5f, Ui.TEXT_SUB));
            row.addView(mid, mp);

            if (t.id.equals(activeId)) {
                TextView on = Ui.text(this, "使用中", 12.5f, Ui.TEXT_SUB);
                row.addView(on);
            } else {
                TextView ap = Ui.text(this, "应用", 13, Ui.BLUE);
                ap.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { applyTheme(t); }
                });
                row.addView(ap);
            }

            if (!ThemeManager.isBuiltin(t.id)) {
                TextView del = Ui.text(this, "删除", 12.5f, Ui.UNREAD);
                LinearLayout.LayoutParams dp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dp.leftMargin = Ui.dp(this, 12);
                del.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        ThemeManager.delete(ThemeActivity.this, t.id);
                        ThemeManager.toast(ThemeActivity.this, "已删除「" + t.name + "」");
                        refresh();
                    }
                });
                row.addView(del, dp);
            }

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyTheme(t); }
            });
            listBox.addView(row);
            listBox.addView(Ui.divider(this));
        }
    }

    private void applyTheme(Theme t) {
        if (t.id.equals(ThemeManager.activeId(this))) {
            ThemeManager.toast(this, "已经是当前主题");
            return;
        }
        ThemeManager.setActive(this, t.id);
        ThemeManager.init(this);
        ThemeManager.toast(this, "已应用「" + t.name + "」，界面即将刷新");
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                Intent i = new Intent(ThemeActivity.this, SplashActivity.class);
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() {
                        android.os.Process.killProcess(android.os.Process.myPid());
                    }
                }, 400);
            }
        }, 300);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            Theme t = ThemeManager.install(this, uri);
            ThemeManager.toast(this, "导入成功：「" + t.name + "」，点「应用」即可生效");
            refresh();
        } catch (Exception e) {
            ThemeManager.toast(this, "导入失败：" + e.getMessage());
        }
    }

    /** 主题色块预览：左主色、右页面底色、右下角红点色。 */
    static class Swatch extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Theme t;

        Swatch(android.content.Context c, Theme t) {
            super(c);
            this.t = t;
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), r = Ui.dp(getContext(), 8);
            p.setColor(t.primary);
            cv.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
            p.setColor(t.cardBg);
            cv.drawRect(w / 2, r, w - r, h - r, p);
            p.setColor(t.pageBg);
            cv.drawRect(w / 2, r, w - r, h * 0.62f, p);
            p.setColor(t.unread);
            cv.drawCircle(w * 0.78f, h * 0.8f, w * 0.1f, p);
        }
    }
}

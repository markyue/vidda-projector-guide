package tv.c3s.guide.home;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import tv.c3s.guide.display.UhdStage;

/**
 * 设置页：开机进入（轻桌面 / 看电视直播）、功能开关（中央搜索框、搜索热搜、遥控器搜索快捷键、
 * 电视直播优先）以及从这里进入的其它入口。
 */
public final class LauncherSettings extends Activity {
    private float scale;
    private TextView homeOption, liveOption, modeNote;
    private TextView toggleSearchBox, toggleHot, toggleKey, toggleLive, toggleClock;

    private int px(float n) { return Math.round(n * scale); }
    private int color(String hex) { return Color.parseColor(hex); }

    private TextView label(String text, int size, String hex, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(0, px(size));
        v.setTextColor(color(hex));
        v.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        return v;
    }

    private GradientDrawable solid(String hex, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(hex));
        d.setCornerRadius(px(radius));
        return d;
    }

    private TextView rowButton(String text, String description, Runnable action) {
        TextView b = label(text, 32, "#F0F4F9", true);
        StateListDrawable fill = new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_focused}, solid("#83E6C2", 20));
        fill.addState(new int[]{android.R.attr.state_pressed}, solid("#60CDA6", 20));
        fill.addState(new int[]{}, solid("#253951", 20));
        b.setBackground(fill);
        b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}},
            new int[]{color("#092524"), color("#F0F4F9")}));
        b.setDefaultFocusHighlightEnabled(false);
        b.setFilterTouchesWhenObscured(true);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setClickable(true);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(description);
        b.setOnClickListener(v -> action.run());
        b.setOnFocusChangeListener((v, focused) -> v.animate().scaleX(focused ? 1.035f : 1f)
            .scaleY(focused ? 1.035f : 1f).setDuration(120).start());
        return b;
    }

    private TextView option(String text) {
        TextView b = label("", 36, "#F0F4F9", true);
        b.setDefaultFocusHighlightEnabled(false);
        b.setFilterTouchesWhenObscured(true);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setClickable(true);
        b.setGravity(Gravity.CENTER);
        b.setOnFocusChangeListener((v, focused) -> v.animate().scaleX(focused ? 1.035f : 1f)
            .scaleY(focused ? 1.035f : 1f).setDuration(120).start());
        return b;
    }

    private void styleOption(TextView v, boolean selected) {
        StateListDrawable fill = new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_focused}, solid("#83E6C2", 22));
        fill.addState(new int[]{}, solid(selected ? "#2C7468" : "#253951", 22));
        v.setBackground(fill);
        v.setTextColor(new ColorStateList(
            new int[][]{{android.R.attr.state_focused}, {}},
            new int[]{color("#092524"), color(selected ? "#E9FFF8" : "#F0F4F9")}));
        v.setSelected(selected);
    }

    private void styleToggle(TextView v, String name, boolean on) {
        v.setText(name + "　" + (on ? "✓ 开" : "关"));
        v.setContentDescription(name + (on ? "已开启" : "已关闭"));
        styleOption(v, on);
    }

    private void refresh() {
        boolean live = BootMode.bootsLive(this);
        homeOption.setText(live ? "轻桌面" : "✓ 轻桌面");
        liveOption.setText(live ? "✓ 看电视直播" : "看电视直播");
        styleOption(homeOption, !live);
        styleOption(liveOption, live);
        modeNote.setText("当前：开机进入" + (live ? "看电视直播" : "轻桌面") + "。修改后下次开机生效。");
        styleToggle(toggleSearchBox, "中央搜索框", FeatureToggles.searchBox(this));
        styleToggle(toggleHot, "搜索热搜推荐", FeatureToggles.hotWords(this));
        styleToggle(toggleKey, "遥控器搜索/爱心键", FeatureToggles.searchShortcut(this));
        styleToggle(toggleLive, "电视直播优先模式", live);
        styleToggle(toggleClock, "时钟与天气", FeatureToggles.clockWeather(this));
    }

    private void choose(String mode) {
        if (!mode.equals(BootMode.get(this))) {
            BootMode.set(this, mode);
            refresh();
            toast(BootMode.LIVE.equals(mode) ? "已保存：下次开机直接进入看电视直播" : "已保存：下次开机进入轻桌面");
        } else refresh();
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    private void open(Intent intent, String fallback) {
        try { startActivity(intent); }
        catch (RuntimeException unavailable) { toast(fallback); }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        scale = Math.min(getResources().getDisplayMetrics().widthPixels / 1920f,
            getResources().getDisplayMetrics().heightPixels / 1080f);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{color("#112D3B"), color("#111E31"), color("#0C1423")});
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(px(144), px(56), px(120), px(48));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(bg);
        scroll.addView(content, new ScrollView.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        UhdStage stage = new UhdStage(this);
        stage.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        setContentView(stage);
        if (stage.active()) getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        int full = LinearLayout.LayoutParams.MATCH_PARENT;

        content.addView(label("轻桌面     /     设置", 26, "#97B9C7", true), new LinearLayout.LayoutParams(full, px(44)));
        content.addView(label("设置", 72, "#F4F8FB", true), new LinearLayout.LayoutParams(full, px(100)));
        content.addView(label("开机进入、功能开关、传安装包、开屏助手和系统设置都在这里。", 30, "#C1D5E3", false),
            new LinearLayout.LayoutParams(full, px(52)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(20)));

        content.addView(label("开机进入", 38, "#F1F8FB", true), new LinearLayout.LayoutParams(full, px(58)));
        homeOption = option("轻桌面");
        liveOption = option("看电视直播");
        homeOption.setContentDescription("开机进入轻桌面");
        liveOption.setContentDescription("开机进入看电视直播");
        homeOption.setOnClickListener(v -> choose(BootMode.HOME));
        liveOption.setOnClickListener(v -> choose(BootMode.LIVE));
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams optionLp = new LinearLayout.LayoutParams(0, px(104), 1f);
        optionLp.rightMargin = px(24);
        modes.addView(homeOption, optionLp);
        modes.addView(liveOption, new LinearLayout.LayoutParams(0, px(104), 1f));
        content.addView(modes, new LinearLayout.LayoutParams(full, px(104)));
        modeNote = label("", 28, "#8FE7CB", true);
        content.addView(modeNote, new LinearLayout.LayoutParams(full, px(48)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(20)));

        // ---- 功能开关
        content.addView(label("功能开关", 38, "#F1F8FB", true), new LinearLayout.LayoutParams(full, px(58)));
        toggleSearchBox = option("");
        toggleHot = option("");
        toggleKey = option("");
        toggleLive = option("");
        toggleClock = option("");
        toggleSearchBox.setOnClickListener(v -> {
            boolean next = !FeatureToggles.searchBox(this);
            FeatureToggles.set(this, FeatureToggles.KEY_SEARCH_BOX, next);
            refresh();
            toast(next ? "已显示中央搜索框" : "已隐藏中央搜索框");
        });
        toggleHot.setOnClickListener(v -> {
            boolean next = !FeatureToggles.hotWords(this);
            FeatureToggles.set(this, FeatureToggles.KEY_HOT_WORDS, next);
            refresh();
            toast(next ? "已开启搜索热搜推荐" : "已关闭搜索热搜推荐");
        });
        toggleKey.setOnClickListener(v -> {
            boolean next = !FeatureToggles.searchShortcut(this);
            FeatureToggles.set(this, FeatureToggles.KEY_SEARCH_SHORTCUT, next);
            refresh();
            toast(next ? "已开启遥控器搜索/爱心键直达" : "已关闭遥控器搜索/爱心键直达");
        });
        toggleLive.setOnClickListener(v -> {
            boolean next = !BootMode.bootsLive(this);
            BootMode.set(this, next ? BootMode.LIVE : BootMode.HOME);
            refresh();
            toast(next ? "已开启电视直播优先：下次开机进入看电视直播" : "已关闭电视直播优先：下次开机进入轻桌面");
        });
        toggleClock.setOnClickListener(v -> {
            boolean next = !FeatureToggles.clockWeather(this);
            FeatureToggles.set(this, FeatureToggles.KEY_CLOCK_WEATHER, next);
            refresh();
            toast(next ? "已显示时钟与天气" : "已隐藏时钟与天气");
        });
        LinearLayout toggleRow1 = new LinearLayout(this);
        toggleRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, px(96), 1f);
        tlp.rightMargin = px(24);
        toggleRow1.addView(toggleSearchBox, tlp);
        toggleRow1.addView(toggleHot, new LinearLayout.LayoutParams(0, px(96), 1f));
        content.addView(toggleRow1, new LinearLayout.LayoutParams(full, px(96)));
        LinearLayout toggleRow2 = new LinearLayout(this);
        toggleRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(0, px(96), 1f);
        tlp2.rightMargin = px(24);
        toggleRow2.addView(toggleKey, tlp2);
        toggleRow2.addView(toggleLive, new LinearLayout.LayoutParams(0, px(96), 1f));
        LinearLayout.LayoutParams row2lp = new LinearLayout.LayoutParams(full, px(96));
        row2lp.topMargin = px(14);
        content.addView(toggleRow2, row2lp);
        LinearLayout toggleRow3 = new LinearLayout(this);
        toggleRow3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp3 = new LinearLayout.LayoutParams(0, px(96), 1f);
        tlp3.rightMargin = px(24);
        toggleRow3.addView(toggleClock, tlp3);
        View blank = new View(this);
        toggleRow3.addView(blank, new LinearLayout.LayoutParams(0, px(96), 1f));
        LinearLayout.LayoutParams row3lp = new LinearLayout.LayoutParams(full, px(96));
        row3lp.topMargin = px(14);
        content.addView(toggleRow3, row3lp);
        TextView switchNote = label("修改立即生效；未配置聚好看会话时搜索框与遥控快捷键自动隐藏（见 docs/Search.md）。电视直播优先与上方「开机进入」联动（下次开机生效）。",
            25, "#A5BDCC", false);
        switchNote.setSingleLine(false);
        switchNote.setPadding(0, px(6), 0, px(6));
        content.addView(switchNote, new LinearLayout.LayoutParams(full, px(76)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(18)));

        content.addView(label("工具与入口", 38, "#F1F8FB", true), new LinearLayout.LayoutParams(full, px(58)));
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        TextView transfer = rowButton("传安装包", "传安装包", () -> open(new Intent(this, Transfer.class), "无法打开传安装包"));
        TextView helper = rowButton("开屏助手", "开屏助手", () -> open(new Intent(this, Main.class), "无法打开开屏助手"));
        TextView system = rowButton("系统设置", "系统设置", () -> open(new Intent(Settings.ACTION_SETTINGS), "系统设置无法打开"));
        LinearLayout.LayoutParams toolLp = new LinearLayout.LayoutParams(0, px(96), 1f);
        toolLp.rightMargin = px(24);
        tools.addView(transfer, toolLp);
        tools.addView(helper, new LinearLayout.LayoutParams(0, px(96), 1f));
        tools.addView(system, toolLp);
        content.addView(tools, new LinearLayout.LayoutParams(full, px(96)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(24)));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = rowButton("返回桌面", "返回桌面", this::finish);
        bottom.addView(back, new LinearLayout.LayoutParams(px(280), px(80)));
        TextView hint = label("修改会立即保存到本机；按返回键也可回到桌面。", 26, "#A5BDCC", false);
        hint.setPadding(px(30), 0, 0, 0);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        bottom.addView(hint, new LinearLayout.LayoutParams(0, px(80), 1f));
        content.addView(bottom, new LinearLayout.LayoutParams(full, px(80)));

        refresh();
        if (BootMode.bootsLive(this)) liveOption.requestFocus(); else homeOption.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        SkipService.stopWatching();
        refresh();
    }
}

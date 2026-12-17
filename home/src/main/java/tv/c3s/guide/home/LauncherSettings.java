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
import android.widget.TextView;
import android.widget.Toast;
import tv.c3s.guide.display.UhdStage;

/**
 * 设置页：开机进入（轻桌面 / 看电视直播）和从这里进入的其它入口。
 * The home screen only keeps 看电视, 影视点播 and this 设置 gear; 传安装包,
 * 开屏助手 and the system settings live here.
 */
public final class LauncherSettings extends Activity {
    private float scale;
    private TextView homeOption, liveOption, modeNote;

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

    private void refresh() {
        boolean live = BootMode.bootsLive(this);
        homeOption.setText(live ? "轻桌面" : "✓ 轻桌面");
        liveOption.setText(live ? "✓ 看电视直播" : "看电视直播");
        styleOption(homeOption, !live);
        styleOption(liveOption, live);
        modeNote.setText("当前：开机进入" + (live ? "看电视直播" : "轻桌面") + "。修改后下次开机生效。");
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
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{color("#112D3B"), color("#111E31"), color("#0C1423")}));
        content.setPadding(px(144), px(64), px(120), px(48));
        UhdStage stage = new UhdStage(this);
        stage.addView(content, new LinearLayout.LayoutParams(-1, -1));
        setContentView(stage);
        if (stage.active()) getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        int full = LinearLayout.LayoutParams.MATCH_PARENT;

        content.addView(label("轻桌面     /     设置", 26, "#97B9C7", true), new LinearLayout.LayoutParams(full, px(44)));
        content.addView(label("设置", 72, "#F4F8FB", true), new LinearLayout.LayoutParams(full, px(108)));
        content.addView(label("开机进入、传安装包、开屏助手和系统设置都在这里。", 30, "#C1D5E3", false),
            new LinearLayout.LayoutParams(full, px(56)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(26)));

        content.addView(label("开机进入", 38, "#F1F8FB", true), new LinearLayout.LayoutParams(full, px(64)));
        homeOption = option("轻桌面");
        liveOption = option("看电视直播");
        homeOption.setContentDescription("开机进入轻桌面");
        liveOption.setContentDescription("开机进入看电视直播");
        homeOption.setOnClickListener(v -> choose(BootMode.HOME));
        liveOption.setOnClickListener(v -> choose(BootMode.LIVE));
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams optionLp = new LinearLayout.LayoutParams(0, px(108), 1f);
        optionLp.rightMargin = px(24);
        modes.addView(homeOption, optionLp);
        modes.addView(liveOption, new LinearLayout.LayoutParams(0, px(108), 1f));
        content.addView(modes, new LinearLayout.LayoutParams(full, px(108)));
        modeNote = label("", 28, "#8FE7CB", true);
        content.addView(modeNote, new LinearLayout.LayoutParams(full, px(52)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(22)));

        content.addView(label("工具与入口", 38, "#F1F8FB", true), new LinearLayout.LayoutParams(full, px(64)));
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        TextView transfer = rowButton("传安装包", "传安装包", () -> open(new Intent(this, Transfer.class), "无法打开传安装包"));
        TextView helper = rowButton("开屏助手", "开屏助手", () -> open(new Intent(this, Main.class), "无法打开开屏助手"));
        TextView system = rowButton("系统设置", "系统设置", () -> open(new Intent(Settings.ACTION_SETTINGS), "系统设置无法打开"));
        LinearLayout.LayoutParams toolLp = new LinearLayout.LayoutParams(0, px(108), 1f);
        toolLp.rightMargin = px(24);
        tools.addView(transfer, toolLp);
        tools.addView(helper, new LinearLayout.LayoutParams(0, px(108), 1f));
        tools.addView(system, toolLp);
        content.addView(tools, new LinearLayout.LayoutParams(full, px(108)));
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(full, px(30)));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = rowButton("返回桌面", "返回桌面", this::finish);
        bottom.addView(back, new LinearLayout.LayoutParams(px(280), px(84)));
        TextView hint = label("修改会立即保存到本机；按返回键也可回到桌面。", 26, "#A5BDCC", false);
        hint.setPadding(px(30), 0, 0, 0);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        bottom.addView(hint, new LinearLayout.LayoutParams(0, px(84), 1f));
        content.addView(bottom, new LinearLayout.LayoutParams(full, px(84)));

        refresh();
        if (BootMode.bootsLive(this)) liveOption.requestFocus(); else homeOption.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        SkipService.stopWatching();
        refresh();
    }
}

package cn.suisheng.prompt;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import static cn.suisheng.prompt.Ui.*;

final class Controls {
    private static final int[] COLORS = {Color.WHITE, 0xffff858a, 0xffffb75e, 0xffffdc53,
            0xff8fe883, 0xffd67aff};
    private static final String[] NAMES = {"白色", "珊瑚红", "橙色", "黄色", "绿色", "紫色"};
    private final Ui ui;
    private final SharedPreferences prefs;
    private final Runnable changed;
    private final LinearLayout body;
    private TextView ai, timed;
    private final java.util.List<TextView> options = new java.util.ArrayList<>();
    private View speed, models;
    private boolean writing;

    Controls(Ui ui, SharedPreferences prefs, Runnable changed) {
        this.ui = ui;
        this.prefs = prefs;
        this.changed = changed;
        body = ui.column();
        ui.pad(body, 16, 8);
        body.setBackground(ui.box(ui.card, 22));
        populate();
    }

    LinearLayout view() { return body; }
    boolean writing() { return writing; }

    private void save(SharedPreferences.Editor edit) {
        writing = true;
        try {
            edit.apply();
        } finally {
            writing = false;
        }
        changed.run();
    }

    void populate() {
        body.removeAllViews();
        options.clear();
        LinearLayout heading = ui.row();
        flex(heading, ui.label("提词设置", 17, ui.ink, true));
        ImageView reset = ui.icon(R.drawable.reset, "恢复默认设置", 10);
        reset.setColorFilter(ui.muted);
        reset.setOnClickListener(v -> {
            save(prefs.edit().remove("font").remove("spacing").remove("color")
                    .remove("opacity").remove("speed").remove("timed").remove("loop").remove("model"));
            populate();
        });
        heading.addView(reset, ui.dp(42), ui.dp(42));
        body.addView(heading, MATCH, WRAP);

        LinearLayout modes = row("提词模式");
        ai = option("AI 跟读", R.drawable.bot, "timed", false);
        timed = option("匀速模式", R.drawable.speed, "timed", true);
        flex(modes, ai);
        modes.addView(new View(ui.context), ui.dp(6), 1);
        flex(modes, timed);
        LinearLayout choices = row("识别模型");
        LinearLayout grid = ui.column();
        LinearLayout pair = null;
        for (String id : Models.IDS) {
            if (!Models.available(ui.context, id)) continue;
            if (options.size() % 2 == 0) {
                pair = ui.row();
                ui.line(grid, pair, 5);
            } else pair.addView(new View(ui.context), ui.dp(6), 1);
            TextView button = ui.label(Models.name(id), 13, ui.ink, true);
            button.setTag(id);
            button.setGravity(Gravity.CENTER);
            button.setMinHeight(ui.dp(38));
            button.setSingleLine();
            button.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            button.setOnClickListener(v -> {
                save(prefs.edit().putString("model", id));
                reflectMode();
            });
            flex(pair, button);
            options.add(button);
        }
        flex(choices, grid);
        models = choices;
        LinearLayout repeat = row("台本循环");
        Switch toggle = new Switch(ui.context);
        toggle.setContentDescription("台本循环");
        toggle.setChecked(prefs.getBoolean("loop", false));
        toggle.setOnCheckedChangeListener((b, checked) -> save(prefs.edit().putBoolean("loop", checked)));
        repeat.addView(toggle);
        speed = slider("滚动速度", "speed", 60, 600, 240);
        slider("字体大小", "font", 16, 36, 25);
        slider("行间距", "spacing", 0, 24, 8);
        LinearLayout colors = row("字体颜色");
        for (int i = 0; i < COLORS.length; i++) {
            LinearLayout holder = ui.row();
            holder.setGravity(Gravity.CENTER);
            View dot = new View(ui.context);
            dot.setContentDescription(NAMES[i]);
            holder.addView(dot, ui.dp(28), ui.dp(28));
            final int color = COLORS[i];
            holder.setOnClickListener(v -> {
                save(prefs.edit().putInt("color", color));
                paintColors(colors);
            });
            colors.addView(holder, new LinearLayout.LayoutParams(0, ui.dp(42), 1));
        }
        paintColors(colors);
        slider("背景透明", "opacity", 0, 75, 32);
        reflectMode();
    }

    private void paintColors(LinearLayout row) {
        for (int i = 0; i < COLORS.length; i++) {
            View dot = ((LinearLayout) row.getChildAt(i + 1)).getChildAt(0);
            boolean selected = prefs.getInt("color", Color.WHITE) == COLORS[i];
            GradientDrawable swatch = ui.box(COLORS[i], 16);
            swatch.setStroke(ui.dp(selected ? 3 : 1), selected ? ui.card : 0x17000000);
            dot.setBackground(swatch);
            GradientDrawable ring = ui.box(Color.TRANSPARENT, 16);
            if (selected) ring.setStroke(ui.dp(1.5f), ui.tint);
            dot.setForeground(ring);
            dot.setSelected(selected);
        }
    }

    private LinearLayout row(String title) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(46));
        row.addView(ui.label(title, 14, ui.muted, false), ui.dp(76), WRAP);
        body.addView(row, MATCH, WRAP);
        return row;
    }

    private TextView option(String title, int icon, String key, boolean value) {
        TextView label = ui.label(title, 14, INK, true);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine();
        label.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        label.setMinHeight(ui.dp(40));
        label.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0);
        label.setCompoundDrawablePadding(ui.dp(3));
        ui.pad(label, 7, 4);
        label.setOnClickListener(v -> {
            save(prefs.edit().putBoolean(key, value));
            reflectMode();
        });
        return label;
    }

    private void reflectMode() {
        boolean fixed = prefs.getBoolean("timed", false);
        speed.setVisibility(fixed ? View.VISIBLE : View.GONE);
        models.setVisibility(fixed ? View.GONE : View.VISIBLE);
        highlight(ai, !fixed);
        highlight(timed, fixed);
        for (TextView label : options) highlight(label, Models.selected(prefs).equals(label.getTag()));
    }

    private void highlight(TextView label, boolean selected) {
            label.setSelected(selected);
            label.setTextColor(selected ? Color.WHITE : ui.muted);
            label.setCompoundDrawableTintList(ColorStateList.valueOf(label.getCurrentTextColor()));
            label.setBackground(ui.box(selected ? BLUE : ui.background, 24));
    }

    private LinearLayout slider(String title, String key, int min, int max, int defaultValue) {
        LinearLayout row = row(title);
        boolean percent = key.equals("opacity");
        int value = percent ? 100 - prefs.getInt(key, 100 - defaultValue) : prefs.getInt(key, defaultValue);
        SeekBar seek = new SeekBar(ui.context);
        seek.setContentDescription(title);
        seek.setMin(min);
        seek.setMax(max);
        seek.setProgress(value);
        seek.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        seek.setProgressTintList(ColorStateList.valueOf(BLUE));
        seek.setMinHeight(ui.dp(44));
        flex(row, seek);
        String unit = percent ? "%" : "";
        TextView number = ui.label(value + unit, 14, ui.ink, false);
        number.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.addView(number, ui.dp(40), WRAP);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (!user) return;
                number.setText(progress + unit);
                save(prefs.edit().putInt(key, percent ? 100 - progress : progress));
            }
        });
        return row;
    }
}

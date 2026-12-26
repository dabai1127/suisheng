package cn.suisheng.prompt;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.FrameLayout;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import static cn.suisheng.prompt.Ui.*;

public final class MainActivity extends Activity {
    private Ui ui;
    private SharedPreferences prefs;
    private EditText editor, draftTitle, search;
    private Drafts drafts;
    private LinearLayout library, editorPage, preferences, list, launchBar, modelList;
    private ScrollView scroll;
    private TextView heading, transfer;
    private int screen;
    private final TextView[] tabs = new TextView[3];
    private TextView count, preview, start;
    private LinearLayout sample;
    private Controls controls;
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsChanged = (p, key) -> {
        if (Models.STATE.equals(key)) {
            transfer.setText(modelStatus());
            if (!Models.busy) {
                refreshModels();
                controls.populate();
            }
            return;
        }
        if (!controls.writing() && java.util.Arrays.asList("model","font","spacing","color","loop",
                "timed","speed","opacity").contains(key)) {
            controls.populate();
            if (screen == 2 && "model".equals(key)) refreshModels();
            update();
        }
    };
    private boolean waiting;
    private long connectionStarted;
    private final Runnable checkConnection = this::checkConnection;
    private final Runnable save = () -> drafts.save(draftTitle.getText().toString(), editor.getText().toString());

    @Override protected void onCreate(Bundle state) {
        ui = new Ui(this);
        setTheme(ui.dark ? R.style.Theme : R.style.Light);
        super.onCreate(state);
        prefs = getSharedPreferences("prompt", MODE_PRIVATE);
        waiting = state != null && state.getBoolean("waiting");
        drafts = new Drafts(prefs);
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.background);
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = ui.column();
        ui.pad(body, 18, 14);
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        LinearLayout title = ui.row();
        title.addView(ui.icon(R.drawable.logo, null, 0), ui.dp(35), ui.dp(35));
        heading = ui.label("随声提词", 25, ui.ink, true);
        ui.pad(heading, 10, 0);
        flex(title, heading);
        ImageView help = ui.icon(R.drawable.help, "使用说明", 9);
        help.setColorFilter(ui.tint);
        help.setOnClickListener(v -> help());
        title.addView(help, ui.dp(42), ui.dp(42));
        ui.line(body, title, 0);
        library = ui.column();
        editorPage = ui.column();
        preferences = ui.column();
        ui.line(body, library, 10);
        ui.line(body, editorPage, 0);
        ui.line(body, preferences, 10);
        setupLibrary();
        setupSettings();
        LinearLayout paper = ui.column();
        paper.setBackground(ui.box(ui.card, 22));
        ui.pad(paper, 16, 10);
        LinearLayout tools = ui.row();
        draftTitle = new EditText(this);
        draftTitle.setText(drafts.title(drafts.current));
        draftTitle.setHint("台本标题");
        draftTitle.setHintTextColor(ui.muted);
        draftTitle.setSingleLine();
        draftTitle.setTextColor(ui.ink);
        draftTitle.setTextSize(18);
        draftTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        draftTitle.setBackground(null);
        ui.pad(draftTitle, 0, 8);
        flex(tools, draftTitle);
        count = ui.label("", 12, ui.muted, false);
        ui.pad(count, 8, 0);
        count.setSingleLine();
        count.setGravity(Gravity.START);
        TextView clear = ui.label("清空", 14, ui.muted, false);
        ui.pad(clear, 10, 10);
        clear.setOnClickListener(v -> {
            if (editor.length() > 0) new AlertDialog.Builder(this)
                .setTitle("清空当前稿件？").setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> editor.setText("")).show();
        });
        tools.addView(clear);
        TextView paste = ui.label("粘贴", 14, ui.tint, true);
        paste.setBackground(ui.box(ui.fill, 11));
        paste.setCompoundDrawablesWithIntrinsicBounds(R.drawable.paste, 0, 0, 0);
        paste.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ui.tint));
        paste.setCompoundDrawablePadding(ui.dp(3));
        ui.pad(paste, 9, 6);
        paste.setOnClickListener(v -> paste());
        tools.addView(paste);
        ui.line(paper, tools, 0);
        editor = new EditText(this);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setHint("在这里输入或粘贴要读的稿件…");
        editor.setHintTextColor(0xff9194a1);
        editor.setTextColor(ui.ink);
        editor.setTextSize(17);
        editor.setBackground(null);
        editor.setLineSpacing(ui.dp(4), 1);
        ui.pad(editor, 0, 8);
        editor.setVerticalScrollBarEnabled(true);
        editor.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        editor.setOnTouchListener((v, e) -> {
            if (v.canScrollVertically(1) || v.canScrollVertically(-1))
                v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        editor.setText(prefs.getString("script", ""));
        int height = getResources().getDisplayMetrics().heightPixels;
        paper.addView(editor, MATCH, Math.max(ui.dp(120), Math.min(ui.dp(270), height / 5)));
        ui.line(paper, count, 4);
        ui.line(editorPage, paper, 16);

        LinearLayout previewHeading = ui.row();
        flex(previewHeading, ui.label("悬浮窗预览", 17, ui.ink, true));
        previewHeading.addView(ui.label("已读文字变灰", 12, ui.muted, false));
        ui.line(editorPage, previewHeading, 22);
        sample = ui.column();
        ui.pad(sample, 16, 12);
        LinearLayout bar = ui.row();
        bar.addView(ui.icon(R.drawable.wave, null, 0), ui.dp(17), ui.dp(17));
        TextView status = ui.label("悬浮提词", 12, INK, true);
        ui.pad(status, 6, 0);
        flex(bar, status);
        bar.addView(ui.icon(R.drawable.handle, null, 0), ui.dp(20), ui.dp(20));
        sample.addView(bar);
        preview = ui.label("", 25, Color.WHITE, true);
        preview.setLines(2);
        preview.setLineSpacing(ui.dp(3), 1);
        preview.setGravity(Gravity.TOP);
        ui.line(sample, preview, 7);
        FrameLayout scene = new FrameLayout(this);
        scene.setBackground(ui.box(CARD, 18));
        scene.setClipToOutline(true);
        ImageView dunes = new ImageView(this);
        dunes.setImageResource(R.drawable.dunes);
        dunes.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(dunes, MATCH, MATCH);
        scene.addView(sample, MATCH, WRAP);
        ui.line(editorPage, scene, 10);
        controls = new Controls(ui, prefs, this::update);
        ui.line(editorPage, controls.view(), 14);

        LinearLayout foot = ui.column();
        launchBar = foot;
        ui.pad(foot, 18, 12);
        start = ui.label("开启悬浮跟读", 17, Color.WHITE, true);
        start.setGravity(Gravity.CENTER);
        start.setMinHeight(ui.dp(54));
        start.setCompoundDrawablesWithIntrinsicBounds(R.drawable.play, 0, 0, 0);
        start.setCompoundDrawablePadding(ui.dp(8));
        LinearLayout button = ui.row();
        button.setGravity(Gravity.CENTER);
        GradientDrawable accent = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff006ef5, 0xff178aff});
        accent.setCornerRadius(ui.dp(28));
        button.setBackground(accent);
        button.addView(start);
        button.setOnClickListener(v -> launch());
        foot.addView(button, MATCH, WRAP);
        page.addView(foot, MATCH, WRAP);
        LinearLayout navigation = ui.row();
        navigation.setBackgroundColor(ui.card);
        int[] icons = {R.drawable.book, R.drawable.reader, R.drawable.gear};
        String[] labels = {"台本", "提词", "设置"};
        for (int i = 0; i < tabs.length; i++) {
            int tab = i;
            TextView item = tabs[i] = ui.label(labels[i], 12, ui.muted, true);
            item.setGravity(Gravity.CENTER);
            item.setCompoundDrawablesWithIntrinsicBounds(0, icons[i], 0, 0);
            item.setCompoundDrawablePadding(ui.dp(3));
            ui.pad(item, 0, 9);
            item.setOnClickListener(v -> showTab(tab));
            flex(navigation, item);
        }
        page.addView(navigation, MATCH, WRAP);
        setContentView(page);
        watch(editor, this::changed);
        watch(draftTitle, this::changed);
        showTab(state == null ? 1 : state.getInt("screen", 1));
    }

    private void changed() {
        update();
        editor.removeCallbacks(save);
        editor.postDelayed(save, 400);
    }

    private void setupLibrary() {
        LinearLayout actions = ui.row();
        TextView create = action("新建台本", R.drawable.plus);
        create.setOnClickListener(v -> newDraft(""));
        flex(actions, create);
        actions.addView(new View(this), ui.dp(12), 1);
        TextView clipboard = action("粘贴台本", R.drawable.paste);
        clipboard.setOnClickListener(v -> {
            String text = clipboardText();
            if (text != null) newDraft(text);
        });
        flex(actions, clipboard);
        ui.line(library, actions, 10);
        search = new EditText(this);
        search.setTextColor(ui.ink);
        search.setTextSize(15);
        search.setHint("搜索标题或正文");
        search.setHintTextColor(ui.muted);
        search.setSingleLine();
        search.setBackground(ui.box(ui.card, 15));
        search.setCompoundDrawablesWithIntrinsicBounds(R.drawable.find, 0, 0, 0);
        search.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ui.muted));
        search.setCompoundDrawablePadding(ui.dp(9));
        ui.pad(search, 13, 12);
        ui.line(library, search, 18);
        list = ui.column();
        ui.line(library, list, 12);
        watch(search, this::renderList);
    }

    private void watch(EditText field, Runnable task) {
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { task.run(); }
        });
    }

    private TextView action(String label, int icon) {
        TextView button = ui.label(label, 15, ui.tint, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(ui.box(ui.card, 16));
        button.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0);
        button.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ui.tint));
        ui.pad(button, 14, 13);
        return button;
    }

    private void newDraft(String text) {
        persist();
        drafts.create(text);
        openCurrent();
    }

    private void persist() {
        editor.removeCallbacks(save);
        save.run();
    }

    private void openCurrent() {
        editor.removeCallbacks(save);
        draftTitle.setText(drafts.title(drafts.current));
        editor.setText(drafts.body(drafts.current));
        search.setText("");
        showTab(1);
    }

    private void renderList() {
        list.removeAllViews();
        String filter = search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        for (String id : drafts.ids) {
            String body = drafts.body(id);
            String title = drafts.label(id);
            if (!filter.isEmpty() && !(title + "\n" + body).toLowerCase(java.util.Locale.ROOT).contains(filter)) continue;
            LinearLayout card = ui.column();
            card.setBackground(ui.box(ui.card, 21));
            ui.pad(card, 18, 14);
            LinearLayout heading = ui.row();
            TextView name = ui.label(title, 18, ui.ink, true);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            flex(heading, name);
            TextView menu = ui.label("•••", 16, ui.muted, true);
            menu.setContentDescription("台本操作");
            ui.pad(menu, 8, 7);
            menu.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(title)
                .setItems(new String[]{"复制为新台本", "删除台本"}, (d, which) -> {
                    if (which == 0) {
                        newDraft(body);
                        draftTitle.setText(title + " 副本");
                        persist();
                    }
                    else new AlertDialog.Builder(this).setTitle("删除这个台本？")
                        .setNegativeButton("取消", null).setPositiveButton("删除", (dialog, b) -> {
                            drafts.delete(id);
                            draftTitle.setText(drafts.title(drafts.current));
                            editor.setText(drafts.body(drafts.current));
                            renderList();
                        }).show();
                }).show());
            heading.addView(menu);
            card.addView(heading);
            TextView excerpt = ui.label(body.trim().isEmpty() ? "点击开始写作" : body.trim(), 15, ui.muted, false);
            excerpt.setMaxLines(2);
            excerpt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            excerpt.setLineSpacing(ui.dp(3), 1);
            ui.line(card, excerpt, 4);
            String meta = (id.equals(drafts.current) ? "当前台本  ·  " : "") + stats(body);
            ui.line(card, ui.label(meta, 13, id.equals(drafts.current) ? ui.tint : ui.muted, false), 15);
            card.setOnClickListener(v -> {
                persist();
                drafts.select(id);
                openCurrent();
            });
            ui.line(list, card, 10);
        }
        if (list.getChildCount() == 0)
            ui.line(list, ui.label("没有找到匹配的台本", 15, ui.muted, false), 22);
    }

    private String stats(CharSequence text) {
        int length = Script.normalize(text).length();
        int seconds = Math.round(length * 60f / prefs.getInt("speed", 240));
        return length + " 字  ·  约 " + seconds / 60 + " 分 " + seconds % 60 + " 秒";
    }

    private void showTab(int tab) {
        if (tab == 0) {
            persist();
            renderList();
        }
        screen = tab;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(editor.getWindowToken(), 0);
        editor.clearFocus();
        draftTitle.clearFocus();
        search.clearFocus();
        scroll.scrollTo(0, 0);
        library.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        editorPage.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        preferences.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);
        launchBar.setVisibility(tab == 2 ? View.GONE : View.VISIBLE);
        heading.setText(new String[]{"我的台本", "随声提词", "设置"}[tab]);
        for (int i = 0; i < tabs.length; i++) {
            int color = tab == i ? ui.tint : ui.muted;
            tabs[i].setTextColor(color);
            tabs[i].setSelected(tab == i);
            tabs[i].setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(color));
        }
        if (tab == 2) refreshModels();
        update();
    }

    private void setupSettings() {
        TextView theme = action("外观  ·  " + new String[]{"跟随系统", "浅色", "深色"}[prefs.getInt("theme", 0)], R.drawable.eye);
        theme.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("外观")
                .setSingleChoiceItems(new String[]{"跟随系统", "浅色", "深色"}, prefs.getInt("theme", 0),
                        (d, value) -> {
                            persist();
                            prefs.edit().putInt("theme", value).apply();
                            d.dismiss();
                            recreate();
                        }).show());
        ui.line(preferences, theme, 8);
        ui.line(preferences, ui.label("离线模型", 19, ui.ink, true), 22);
        modelList = ui.column();
        ui.line(preferences, modelList, 10);
        transfer = ui.label("", 13, ui.muted, false);
        ui.line(preferences, transfer, 8);
        LinearLayout tweaks = ui.column();
        tweaks.setBackground(ui.box(ui.card, 20));
        ui.pad(tweaks, 16, 6);
        toggle(tweaks, "稿件热词增强", "hotwords", true);
        toggle(tweaks, "显示识别字幕", "captions", false);
        toggle(tweaks, "朗读时自动隐藏工具栏", "immersive", true);
        ui.line(preferences, tweaks, 14);
        TextView info = ui.label("随声提词 3.0  ·  语音在本机处理", 13, ui.muted, false);
        info.setGravity(Gravity.CENTER);
        ui.line(preferences, info, 20);
    }

    private void toggle(LinearLayout group, String text, String key, boolean defaultValue) {
        android.widget.Switch item = new android.widget.Switch(this);
        item.setText(text);
        item.setTextSize(15);
        item.setTextColor(ui.ink);
        item.setMinHeight(ui.dp(48));
        item.setChecked(prefs.getBoolean(key, defaultValue));
        item.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean(key, checked).apply());
        group.addView(item, MATCH, WRAP);
    }

    private void refreshModels() {
        modelList.removeAllViews();
        modelList.setBackground(ui.box(ui.card, 20));
        ui.pad(modelList, 16, 8);
        for (int i = 0; i < Models.IDS.length; i++) {
            String id = Models.IDS[i];
            boolean available = Models.available(this, id);
            boolean active = Models.selected(prefs).equals(id);
            LinearLayout row = ui.row();
            LinearLayout desc = ui.column();
            desc.addView(ui.label(Models.NAMES[i], 16, ui.ink, true));
            ui.line(desc, ui.label(Models.DESCRIPTIONS[i], 12, ui.muted, false), 3);
            flex(row, desc);
            TextView select = ui.label(available ? active ? "已选用" : "使用" : "下载 133 MB", 13, ui.tint, true);
            select.setBackground(ui.box(ui.fill, 22));
            ui.pad(select, 10, 9);
            row.addView(select);
            row.setMinimumHeight(ui.dp(66));
            row.setOnClickListener(v -> {
                if (available) {
                    prefs.edit().putString("model", id).apply();
                } else Models.install(this, null);
            });
            modelList.addView(row, MATCH, WRAP);
            if (!available) {
                TextView local = ui.label("从本地导入 Zipformer Large  ·  .tar.bz2", 14, ui.tint, false);
                ui.pad(local, 0, 12);
                local.setOnClickListener(v -> {
                    if (!Models.busy) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 9);
                });
                modelList.addView(local);
            }
        }
        transfer.setText(modelStatus());
    }

    private String modelStatus() {
        String message = prefs.getString(Models.STATE, "");
        if (!Models.busy && (message.endsWith("%") || message.endsWith("…"))) return "上次安装中断，可重新下载或导入";
        return message;
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 9 && result == RESULT_OK && data != null && data.getData() != null)
            Models.install(this, data.getData());
    }

    private String clipboardText() {
        android.content.ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0 || clip.getItemAt(0).getText() == null) {
            toast("剪贴板里没有文字");
            return null;
        }
        return clip.getItemAt(0).getText().toString();
    }

    @Override public void onBackPressed() {
        if (screen != 1) showTab(1);
        else super.onBackPressed();
    }

    private void update() {
        Editable draft = editor.getText();
        count.setText(stats(draft));
        String chunk = draft.subSequence(0, Math.min(180, draft.length())).toString().trim();
        if (chunk.isEmpty()) chunk = "大家好，欢迎来到直播间。\n今天想跟你聊聊最近的生活。";
        SpannableString spans = new SpannableString(chunk);
        int split = Math.min(6, chunk.length() / 2);
        if (split > 0) spans.setSpan(new ForegroundColorSpan(READ), 0, split, 33);
        preview.setTextSize(prefs.getInt("font", 25));
        preview.setLineSpacing(ui.dp(prefs.getInt("spacing", 8)), 1);
        preview.setTextColor(prefs.getInt("color", Color.WHITE));
        preview.setShadowLayer(ui.dp(2), 0, 1, 0x99000000);
        if (!waiting) start.setText(prefs.getBoolean("timed", false) ? "开启匀速提词" : "开启悬浮跟读");
        preview.setText(spans);
        int opacity = prefs.getInt("opacity", 68);
        sample.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(opacity), shade(Math.min(100, opacity + 19))}));
    }

    private void paste() {
        String text = clipboardText();
        if (text == null) return;
        if (editor.length() == 0) editor.setText(text);
        else new AlertDialog.Builder(this).setTitle("粘贴稿件")
            .setItems(new String[]{"替换全文", "追加到末尾"}, (d, which) -> {
                if (which == 0) editor.setText(text);
                else editor.append("\n" + text);
            }).show();
    }

    private void launch() {
        if (waiting) return;
        if (screen == 0) showTab(1);
        if (Script.normalize(editor.getText()).isEmpty()) {
            toast("请先输入或粘贴稿件");
            editor.requestFocus();
            return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(editor.getWindowToken(), 0);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (FloatingService.current == null && !FloatingService.enabled(this)) {
            new AlertDialog.Builder(this).setTitle("开启随声提词无障碍服务")
                .setMessage(getString(R.string.service_description)
                    + "\n\nAI 跟读在手机本地识别普通话。请在无障碍设置的「已下载的应用」或「已安装的服务」中开启「随声提词」，然后返回。")
                .setPositiveButton("去设置", (d, w) -> openSettings())
                .setNegativeButton("取消", null).show();
            return;
        }
        awaitConnection();
    }

    private void openSettings() {
        try {
            waiting = true;
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (RuntimeException ex) {
            waiting = false;
            toast("请在系统设置中搜索「无障碍」");
        }
    }

    private void awaitConnection() {
        waiting = true;
        connectionStarted = SystemClock.uptimeMillis();
        start.setText("正在连接无障碍服务…");
        editor.removeCallbacks(checkConnection);
        checkConnection();
    }

    private void checkConnection() {
        if (!waiting || isFinishing() || isDestroyed()) return;
        long elapsed = SystemClock.uptimeMillis() - connectionStarted;
        if (FloatingService.current == null && elapsed < 8000) {
            editor.postDelayed(checkConnection, 250);
            return;
        }
        waiting = false;
        update();
        if (FloatingService.current == null) {
            if (FloatingService.enabled(this)) {
                new AlertDialog.Builder(this).setTitle("无障碍已开启，服务尚未连接")
                    .setMessage("请点「重试」。如果仍无法连接，请在系统无障碍设置中关闭再开启「随声提词」，然后返回。")
                    .setPositiveButton("重试", (d, w) -> launch())
                    .setNeutralButton("去设置", (d, w) -> openSettings())
                    .setNegativeButton("取消", null).show();
            } else toast("未连接到随声提词服务，请在无障碍设置中确认开关状态");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                || Script.normalize(editor.getText()).isEmpty()) {
            launch();
            return;
        }
        save.run();
        try {
            startForegroundService(new Intent(this, ReadingService.class));
        } catch (RuntimeException ex) {
            toast("无法启动跟读，请检查麦克风和后台运行权限");
        }
    }

    private void help() {
        new AlertDialog.Builder(this).setTitle("使用随声提词")
            .setMessage("粘贴稿件，调整字号和背景，点「开启悬浮跟读」。首次使用需允许麦克风并开启同名无障碍服务。\n\n拖动顶部横条靠近镜头，再切换到直播应用。说普通话时已读文字变灰。滑动稿件查找位置，轻点一句重新定位。暂停会释放麦克风，点 × 结束。\n\nAI 跟读使用内置普通话模型，语音在本机处理。在设置里可打开识别字幕。轻点窗口上沿唤回工具栏，双指缩放文字，拖动右下角调节窗口。遇到麦克风占用，可点齿轮切换匀速模式，速度单位为字/分钟。")
            .setPositiveButton("知道了", null).show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("screen", screen);
        out.putBoolean("waiting", waiting);
        super.onSaveInstanceState(out);
    }

    @Override protected void onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(settingsChanged);
        editor.removeCallbacks(checkConnection);
        editor.removeCallbacks(save);
        save.run();
        super.onPause();
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        controls.populate();
        prefs.registerOnSharedPreferenceChangeListener(settingsChanged);
        refreshModels();
        if (waiting) awaitConnection();
        else update();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) launch();
        else toast("跟读需要麦克风权限，可在应用权限设置中开启");
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
}

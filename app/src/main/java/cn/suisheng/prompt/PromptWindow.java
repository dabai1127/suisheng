package cn.suisheng.prompt;

import android.animation.ObjectAnimator;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.widget.FrameLayout;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.text.Layout;
import android.text.Spannable;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Collections;
import static cn.suisheng.prompt.Ui.*;

final class PromptWindow {
    private final Ui ui;
    private final WindowManager wm;
    private final WindowManager.LayoutParams params;
    private final SharedPreferences prefs;
    private final Script script;
    private final LinearLayout panel;
    private final TextView status, copy;
    private final ImageView pause, meter, expand, eye, lock;
    private final View marker;
    private boolean locked, pinching;
    private int originalWidth, originalHeight;
    private float font;
    private final Runnable hideTools = () -> hide();
    private final LinearLayout footer, bar, actions;
    private final FrameLayout stage;
    private final ScrollView settings;
    private final Controls controls;
    private final ReadingService service;
    private boolean compact, large, editing, wasPlaying, stopped;
    private final ScrollView scroll;
    private final ForegroundColorSpan gray = new ForegroundColorSpan(READ);
    private ObjectAnimator anim;
    private int maxX, maxY;
    private boolean attached;
    private float downX, downY;
    private int originX, originY;
    private boolean swiping;

    PromptWindow(FloatingService host, ReadingService service, Script script, SharedPreferences prefs) {
        this.service = service;
        this.script = script;
        this.prefs = prefs;
        ui = new Ui(host);
        wm = host.getSystemService(WindowManager.class);
        params = new WindowManager.LayoutParams(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        panel = ui.column();
        panel.setClipToOutline(true);
        bar = ui.row();
        eye = ui.icon(R.drawable.eye, "收起或展开提词窗", 10);
        eye.setOnClickListener(v -> toggleCompact());
        bar.addView(eye, ui.dp(42), ui.dp(42));
        ImageView snap = ui.icon(R.drawable.snap, "对齐顶部镜头", 11);
        snap.setOnClickListener(v -> {
            prefs.edit().putFloat("x", 0.5f).putFloat("y", 0f).apply();
            resize();
        });
        bar.addView(snap, ui.dp(42), ui.dp(42));
        ImageView grab = ui.icon(R.drawable.handle, "拖动提词窗", 8);
        grab.setOnTouchListener(this::drag);
        bar.addView(grab, new LinearLayout.LayoutParams(0, MATCH, 1));
        lock = ui.icon(R.drawable.unlock, "锁定窗口", 11);
        lock.setOnClickListener(v -> toggleLock());
        bar.addView(lock, ui.dp(42), ui.dp(42));
        pause = ui.icon(R.drawable.pause, "暂停", 10);
        pause.setOnClickListener(v -> service.toggle());
        bar.addView(pause, ui.dp(42), ui.dp(42));
        ImageView close = ui.icon(R.drawable.close, "关闭提词窗", 10);
        close.setOnClickListener(v -> service.finish());
        bar.addView(close, ui.dp(42), ui.dp(42));
        panel.addView(bar, MATCH, ui.dp(42));

        stage = new FrameLayout(host);
        panel.addView(stage, new LinearLayout.LayoutParams(MATCH, 0, 1));
        scroll = new ScrollView(host);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        copy = ui.label("", 22, Color.WHITE, true);
        copy.setGravity(Gravity.TOP | Gravity.START);
        copy.setLineSpacing(ui.dp(5), 1.04f);
        copy.setShadowLayer(ui.dp(2), 0, 1, 0x99000000);
        copy.setText(script.text, TextView.BufferType.SPANNABLE);
        ScaleGestureDetector scale = new ScaleGestureDetector(host, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                pinching = true;
                font = prefs.getInt("font", 25);
                return true;
            }
            @Override public boolean onScale(ScaleGestureDetector detector) {
                font = Math.max(16, Math.min(36, font * detector.getScaleFactor()));
                copy.setTextSize(font);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector detector) {
                prefs.edit().putInt("font", Math.round(font)).apply();
                resize();
            }
        });
        scale.setQuickScaleEnabled(false);
        int slop = ViewConfiguration.get(host).getScaledTouchSlop();
        copy.setOnTouchListener((v, e) -> {
            if (locked) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) showTools();
                scroll.requestDisallowInterceptTouchEvent(true);
                return true;
            }
            if (e.getPointerCount() > 1) {
                pinching = true;
                scroll.requestDisallowInterceptTouchEvent(true);
            }
            scale.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pinching = false;
                    cancelMotion();
                    swiping = false;
                    downX = e.getRawX();
                    downY = e.getRawY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.hypot(e.getRawX() - downX, e.getRawY() - downY) > slop) swiping = true;
                    break;
                case MotionEvent.ACTION_UP:
                    if (!swiping && !pinching && !showTools()) {
                        int offset = copy.getOffsetForPosition(e.getX(), e.getY());
                        int index = Collections.binarySearch(script.starts, offset);
                        if (index < 0) index = Math.max(0, -index - 2);
                        if (!script.starts.isEmpty()) service.jump(script.starts.get(index));
                    }
                    pinching = false;
                    swiping = false;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    pinching = false;
                    swiping = false;
                    break;
            }
            return true;
        });
        scroll.addView(copy, MATCH, WRAP);
        stage.addView(scroll, MATCH, MATCH);
        marker = new View(host);
        marker.setBackground(ui.box(0xff56e1b3, 3));
        FrameLayout.LayoutParams tick = new FrameLayout.LayoutParams(ui.dp(3), ui.dp(22));
        tick.leftMargin = ui.dp(6);
        stage.addView(marker, tick);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> mark());
        actions = ui.row();
        actions.setGravity(Gravity.CENTER);
        actions.setBackgroundColor(0x85000000);
        actions.setClickable(true);
        actions.setVisibility(View.GONE);
        addAction(R.drawable.edit, "编辑台本", Color.WHITE, v -> {
            host.startActivity(new Intent(host, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            service.finish();
        });
        addAction(R.drawable.play, "开始提词", BLUE, v -> service.toggle());
        stage.addView(actions, MATCH, MATCH);

        footer = ui.row();
        ImageView gear = ui.icon(R.drawable.gear, "提词设置", 10);
        gear.setOnClickListener(v -> openSettings());
        footer.addView(gear, ui.dp(42), ui.dp(42));
        LinearLayout chip = ui.row();
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(ui.box(0x35ffffff, 22));
        ui.pad(chip, 8, 4);
        meter = ui.icon(R.drawable.wave, null, 0);
        meter.setColorFilter(0xff56e1b3);
        chip.addView(meter, ui.dp(16), ui.dp(16));
        status = ui.label("准备中", 12, INK, false);
        status.setSingleLine();
        status.setEllipsize(TextUtils.TruncateAt.END);
        ui.pad(status, 5, 0);
        chip.addView(status, WRAP, WRAP);
        FrameLayout center = new FrameLayout(host);
        center.addView(chip, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        center.setOnTouchListener(this::drag);
        flex(footer, center);
        expand = ui.icon(R.drawable.corner, "拖动调节窗口，轻点放大", 10);
        expand.setOnTouchListener(this::resizeHandle);
        expand.setOnClickListener(v -> {
            large = !large;
            resize();
        });
        footer.addView(expand, ui.dp(42), ui.dp(42));
        panel.addView(footer, MATCH, ui.dp(44));
        settings = new ScrollView(host);
        LinearLayout sheet = ui.column();
        sheet.setBackgroundColor(CARD);
        controls = new Controls(ui, prefs, () -> style(prefs));
        sheet.addView(controls.view());
        TextView done = ui.label("完成", 16, Color.WHITE, true);
        done.setGravity(Gravity.CENTER);
        done.setBackground(ui.box(BLUE, 22));
        done.setOnClickListener(v -> closeSettings());
        LinearLayout.LayoutParams doneSize = new LinearLayout.LayoutParams(MATCH, ui.dp(44));
        doneSize.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(14));
        sheet.addView(done, doneSize);
        settings.addView(sheet);
        settings.setVisibility(View.GONE);
        panel.addView(settings, MATCH, MATCH);
        style(prefs);
    }

    private void toggleLock() {
        locked = !locked;
        lock.setImageResource(locked ? R.drawable.lock : R.drawable.unlock);
        lock.setContentDescription(locked ? "解锁窗口" : "锁定窗口");
        lock.setColorFilter(locked ? 0xff62efc0 : Color.WHITE);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View item = bar.getChildAt(i);
            if (item != lock) item.setEnabled(!locked);
        }
        footer.setVisibility(locked ? View.INVISIBLE : View.VISIBLE);
        actions.setVisibility(stopped && !locked ? View.VISIBLE : View.GONE);
        showTools();
    }

    void reading() {
        if (panel.isAttachedToWindow() && !stopped && !editing && !compact && bar.getAlpha() > 0 && prefs.getBoolean("immersive", true)
                && !panel.getHandler().hasCallbacks(hideTools)) panel.postDelayed(hideTools, 2600);
    }

    private void hide() {
        if (editing || stopped || compact || !attached) return;
        bar.setAlpha(0);
        footer.setAlpha(prefs.getBoolean("captions", false) ? 1 : 0);
        bar.setVisibility(View.INVISIBLE);
        if (footer.getAlpha() == 0) footer.setVisibility(View.INVISIBLE);
    }

    private boolean showTools() {
        panel.removeCallbacks(hideTools);
        boolean hidden = bar.getAlpha() == 0;
        bar.setVisibility(View.VISIBLE);
        bar.setAlpha(1);
        footer.setAlpha(1);
        if (!editing && !compact && !locked) footer.setVisibility(View.VISIBLE);
        return hidden;
    }

    private void mark() {
        Layout layout = copy.getLayout();
        if (layout == null) return;
        int line = layout.getLineForOffset(script.position());
        marker.setTranslationY((layout.getLineTop(line) + layout.getLineBottom(line)) / 2f
                + copy.getPaddingTop() - scroll.getScrollY() - ui.dp(11));
        marker.setVisibility(script.finished() ? View.INVISIBLE : View.VISIBLE);
    }

    private boolean resizeHandle(View view, MotionEvent event) {
        if (locked) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            panel.removeCallbacks(hideTools);
            originalWidth = params.width;
            originalHeight = params.height;
            originX = params.x;
            originY = params.y;
            downX = event.getRawX();
            downY = event.getRawY();
            swiping = false;
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            int dx = Math.round(event.getRawX() - downX);
            int dy = Math.round(event.getRawY() - downY);
            if (!swiping && Math.hypot(dx, dy) < ui.dp(6)) return true;
            swiping = true;
            large = false;
            int w = maxX + params.width, h = maxY + params.height;
            params.width = Math.min(w - originX, Math.max(ui.dp(275), originalWidth + dx));
            params.height = Math.min(h - originY, Math.max(ui.dp(200), originalHeight + dy));
            maxX = w - params.width;
            maxY = h - params.height;
            wm.updateViewLayout(panel, params);
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            if (!swiping) view.performClick();
            else {
                prefs.edit().putInt("windowW", params.width).putInt("windowH", params.height)
                        .putFloat("x", params.x / (float)Math.max(maxX, 1))
                        .putFloat("y", params.y / (float)Math.max(maxY, 1)).apply();
                swiping = false;
                resize();
            }
        }
        return true;
    }

    private void addAction(int icon, String title, int color, View.OnClickListener click) {
        LinearLayout column = ui.column();
        column.setGravity(Gravity.CENTER);
        ImageView button = ui.icon(icon, null, 14);
        button.setBackground(ui.box(color, 28));
        if (color == Color.WHITE) button.setColorFilter(Color.BLACK);
        column.addView(button, ui.dp(54), ui.dp(54));
        TextView label = ui.label(title, 14, Color.WHITE, true);
        label.setGravity(Gravity.CENTER);
        ui.line(column, label, 8);
        column.setOnClickListener(click);
        actions.addView(column, ui.dp(98), WRAP);
    }

    private void toggleCompact() {
        compact = !compact;
        stage.setVisibility(compact ? View.GONE : View.VISIBLE);
        footer.setVisibility(compact ? View.GONE : View.VISIBLE);
        resize();
    }

    private void openSettings() {
        wasPlaying = !stopped;
        service.pause();
        editing = true;
        actions.setVisibility(View.GONE);
        stage.setVisibility(View.GONE);
        footer.setVisibility(View.GONE);
        bar.setVisibility(View.GONE);
        controls.populate();
        settings.setVisibility(View.VISIBLE);
        settings.scrollTo(0, 0);
        resize();
    }

    private void closeSettings() {
        editing = false;
        settings.setVisibility(View.GONE);
        bar.setVisibility(View.VISIBLE);
        stage.setVisibility(View.VISIBLE);
        footer.setVisibility(View.VISIBLE);
        resize();
        if (wasPlaying) service.toggle();
        else paused(true);
    }

    void style(SharedPreferences prefs) {
        int percent = prefs.getInt("opacity", 68);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shade(percent), shade(Math.min(100, percent + 22))});
        background.setCornerRadius(ui.dp(16));
        panel.setBackground(background);
        copy.setTextSize(prefs.getInt("font", 25));
        copy.setLineSpacing(ui.dp(prefs.getInt("spacing", 8)), 1);
        copy.setTextColor(prefs.getInt("color", Color.WHITE));
        resize();
    }

    void show() {
        wm.addView(panel, params);
        attached = true;
        panel.setOnTouchListener((v,e) -> {
            if (!editing && e.getActionMasked() == MotionEvent.ACTION_DOWN) showTools();
            return true;
        });
        copy.post(this::mark);
    }

    void resize() {
        int w, h;
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowMetrics metrics = wm.getCurrentWindowMetrics();
            Rect bounds = metrics.getBounds();
            android.graphics.Insets bars = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            w = bounds.width() - bars.left - bars.right;
            h = bounds.height() - bars.top - bars.bottom;
        } else {
            DisplayMetrics metrics = new DisplayMetrics();
            wm.getDefaultDisplay().getMetrics(metrics);
            w = metrics.widthPixels;
            h = metrics.heightPixels;
        }
        params.width = Math.min(w - ui.dp(20), ui.dp(460));
        params.height = Math.min(h, Math.min(ui.dp(360),
                Math.max(ui.dp(180), copy.getLineHeight() * 5 + ui.dp(86))));
        if (!editing && !large) {
            params.width = Math.min(w, prefs.getInt("windowW", params.width));
            params.height = Math.min(h, prefs.getInt("windowH", params.height));
        }
        if (large) params.height = Math.round(h * 0.78f);
        if (editing) params.height = Math.min(h, ui.dp(510));
        if (compact) params.height = ui.dp(42);
        copy.setPadding(ui.dp(15), ui.dp(2), ui.dp(15), params.height / 2);
        maxX = Math.max(0, w - params.width);
        maxY = Math.max(0, h - params.height);
        params.x = Math.round(maxX * prefs.getFloat("x", 0.5f));
        params.y = Math.round(maxY * prefs.getFloat("y", 0.04f));
        if (attached) {
            wm.updateViewLayout(panel, params);
            copy.post(this::reveal);
        }
    }

    private boolean drag(View v, MotionEvent e) {
        if (locked) return true;
        panel.removeCallbacks(hideTools);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                originX = params.x;
                originY = params.y;
                break;
            case MotionEvent.ACTION_MOVE:
                params.x = Math.max(0, Math.min(maxX, originX + Math.round(e.getRawX() - downX)));
                params.y = Math.max(0, Math.min(maxY, originY + Math.round(e.getRawY() - downY)));
                wm.updateViewLayout(panel, params);
                break;
            case MotionEvent.ACTION_UP:
                prefs.edit().putFloat("x", params.x / (float) Math.max(1, maxX))
                        .putFloat("y", params.y / (float) Math.max(1, maxY)).apply();
                break;
        }
        return true;
    }

    void paused(boolean paused) {
        if (!editing) showTools();
        stopped = paused;
        actions.setVisibility(paused && !editing && !locked ? View.VISIBLE : View.GONE);
        level(0);
        pause.setImageResource(paused ? R.drawable.play : R.drawable.pause);
        pause.setContentDescription(paused ? "继续" : "暂停");
    }

    void level(float volume) {
        meter.setAlpha(0.55f + volume * 0.45f);
        meter.setScaleY(0.45f + volume * 0.8f);
    }

    void status(String value) { status.setText(value); }
    void reveal() { if (!editing && !compact) progress(true); }

    void progress(boolean manual) {
        mark();
        int pos = script.position();
        Spannable text = (Spannable) copy.getText();
        text.removeSpan(gray);
        if (pos > 0) text.setSpan(gray, 0, pos, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        Layout layout = copy.getLayout();
        int height = scroll.getHeight();
        if (layout == null || height == 0 || swiping || pinching) return;
        int line = layout.getLineForOffset(pos);
        int y = layout.getLineTop(line) + copy.getPaddingTop();
        int bottom = layout.getLineBottom(line) + copy.getPaddingTop();
        if (!manual && bottom <= scroll.getScrollY() + height * 0.85f && y >= scroll.getScrollY()) return;
        int target = Math.max(0, Math.min(copy.getHeight() - height, y - height / 3));
        cancelMotion();
        anim = ObjectAnimator.ofInt(scroll, "scrollY", target);
        anim.setDuration(manual ? 180 : 320);
        anim.start();
    }

    private void cancelMotion() {
        if (anim != null) anim.cancel();
    }

    void close() {
        panel.removeCallbacks(hideTools);
        cancelMotion();
        if (attached) {
            attached = false;
            try { wm.removeViewImmediate(panel); } catch (IllegalArgumentException alreadyDetached) {}
        }
    }
}

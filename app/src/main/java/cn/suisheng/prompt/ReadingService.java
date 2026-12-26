package cn.suisheng.prompt;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

public final class ReadingService extends Service {
    private FloatingService host;
    private PromptWindow window;
    private Speech speech;
    private Script script;
    private boolean paused;
    private SharedPreferences prefs;
    private boolean timed;
    private String model;
    private boolean boost;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Runnable advance = this::tick;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) {
            finish();
            return START_NOT_STICKY;
        }
        try {
            foreground();
            prefs = getSharedPreferences("prompt", MODE_PRIVATE);
            String text = prefs.getString("script", "").trim();
            if (host == FloatingService.current && window != null && script.text.equals(text)) {
                window.style(prefs);
                window.reveal();
                if (script.finished()) jump(0);
                else if (paused || timed != prefs.getBoolean("timed", false)
                        || !Models.selected(prefs).equals(model) || boost != prefs.getBoolean("hotwords", true)) resume();
                return START_NOT_STICKY;
            }
            release();
            host = FloatingService.current;
            if (host == null || text.isEmpty()) {
                toast(text.isEmpty() ? "请先输入稿件" : "无障碍服务连接中断，请重新点击开启悬浮跟读");
                finish();
                return START_NOT_STICKY;
            }
            host.session = this;
            script = new Script(text);
            window = new PromptWindow(host, this, script, prefs);
            speech = new Speech(host, this, text);
            window.show();
            resume();
        } catch (RuntimeException e) {
            toast("启动失败，请检查麦克风和无障碍权限");
            finish();
        }
        return START_NOT_STICKY;
    }

    private void foreground() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("reading", "悬浮跟读",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, ReadingService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "reading")
                .setSmallIcon(R.drawable.mic).setContentTitle("随声提词")
                .setContentText("悬浮窗已开启").setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "结束跟读", stop).build()).build());
    }

    void beginUtterance() { script.beginUtterance(); }
    void level(float value) { if (window != null) window.level(value); }

    void result(String text, boolean complete) {
        if (paused || timed) return;
        String clean = text.trim();
        String tail = clean.substring(Math.max(0, clean.length() - 10));
        boolean moved = script.accept(text, complete);
        if (prefs.getBoolean("captions", false)) status((moved ? "跟读 · " : "听到 · ") + tail);
        else status(moved ? "跟读中" : "等待匹配");
        if (moved) refresh();
    }

    private void tick() {
        if (paused || !timed || window == null) return;
        script.next();
        refresh();
        if (!paused && !script.finished()) schedule();
    }

    private void schedule() {
        int speed = prefs.getInt("speed", 240);
        status("匀速 · " + speed + " 字/分");
        timer.postDelayed(advance, 60000 / speed);
    }

    private void refresh() {
        window.reading();
        window.progress(false);
        if (script.finished()) {
            pause();
            if (prefs.getBoolean("loop", false)) {
                status("即将循环");
                timer.postDelayed(() -> jump(0), 900);
            } else status("已读完 · 点击重读");
        }
    }

    void status(String text) {
        if (window != null) window.status(text);
    }

    void pause() {
        timer.removeCallbacksAndMessages(null);
        paused = true;
        if (speech != null) speech.stop();
        if (window != null) window.paused(true);
        status("已暂停");
    }

    void resume() {
        timer.removeCallbacksAndMessages(null);
        speech.stop();
        paused = false;
        window.paused(false);
        timed = prefs.getBoolean("timed", false);
        model = Models.selected(prefs);
        boost = prefs.getBoolean("hotwords", true);
        if (timed) {
            speech.release();
            schedule();
        } else speech.start(model, boost);
    }

    void toggle() {
        if (!paused) pause();
        else if (script.finished()) jump(0);
        else resume();
    }

    void jump(int position) {
        script.seek(position);
        window.progress(true);
        resume();
    }

    void resize() {
        if (window != null) window.resize();
    }

    private void release() {
        timer.removeCallbacksAndMessages(null);
        if (speech != null) speech.release();
        speech = null;
        if (window != null) window.close();
        window = null;
        if (host != null && host.session == this) host.session = null;
        host = null;
    }

    void finish() {
        release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override public void onDestroy() {
        release();
        super.onDestroy();
    }
}

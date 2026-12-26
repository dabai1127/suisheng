package cn.suisheng.prompt;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class Models {
    static final String[] IDS = {"xasr", "large", "wenetspeech", "mandarin"};
    static final String[] NAMES = {"X-ASR", "Zipformer Large", "WenetSpeech", "轻量版"};
    static final String[] DESCRIPTIONS = {"中英混读 · 480 ms 分块", "普通话 · 多数据集训练",
            "普通话 · 86 MB", "低功耗 · 26 MB"};
    static final String STATE = "modelStatus";
    private static final ExecutorService transfer = Executors.newSingleThreadExecutor();
    static volatile boolean busy;

    static File largeDir(Context context) {
        return new File(context.getNoBackupFilesDir(), "large-20250630");
    }

    static boolean available(Context context, String id) {
        return !id.equals("large") || ModelPack.ready(largeDir(context));
    }

    static String selected(SharedPreferences prefs) {
        return prefs.getString("model", "xasr");
    }

    static String name(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return NAMES[0];
    }

    static void install(Context context, Uri uri) {
        if (busy) return;
        busy = true;
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences("prompt", Context.MODE_PRIVATE);
        prefs.edit().putString(STATE, "正在准备…").apply();
        transfer.execute(() -> {
            HttpURLConnection connection = null;
            String result;
            try {
                if (largeDir(app).getParentFile().getUsableSpace() < 335000000L)
                    throw new IOException("至少需要 335 MB 可用空间");
                if (uri == null) {
                    connection = (HttpURLConnection) new URL(ModelPack.URL).openConnection();
                    connection.setConnectTimeout(20000);
                    connection.setReadTimeout(45000);
                    connection.setInstanceFollowRedirects(true);
                    if (connection.getResponseCode() != 200) throw new IOException("下载失败，请重试或导入本地包");
                }
                try (InputStream in = connection == null ? app.getContentResolver().openInputStream(uri)
                        : connection.getInputStream()) {
                    if (in == null) throw new IOException("无法打开文件");
                    ModelPack.install(in, largeDir(app), text -> prefs.edit().putString(STATE, text).apply());
                }
                result = "已安装，点选即可使用";
            } catch (Exception e) {
                String reason = e.getMessage();
                result = reason != null && reason.matches(".*[一-龥].*") ? reason : "安装失败，请重试或导入官方模型包";
            } finally {
                if (connection != null) connection.disconnect();
            }
            String status = result;
            new Handler(Looper.getMainLooper()).post(() -> {
                busy = false;
                prefs.edit().putString(STATE, status).apply();
            });
        });
    }
}

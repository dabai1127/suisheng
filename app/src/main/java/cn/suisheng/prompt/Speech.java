package cn.suisheng.prompt;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Speech {
    private static final int RATE = 16000;
    // Repeated taps, pauses and service restarts share a single owner for the microphone.
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final FloatingService host;
    private final ReadingService service;
    private volatile int generation;
    private long engine;
    private String loadedModel;
    private String words;
    private final String draft;

    private static native long create(String model, String tokens, String decoder, String joiner);
    private static native long openStream(long engine, String words);
    private static native String decode(long engine, long stream, float[] input, int count);
    private static native boolean endpoint(long engine, long stream);
    private static native void closeStream(long stream);
    private static native void destroy(long engine);

    Speech(FloatingService host, ReadingService service, String draft) {
        this.host = host;
        this.service = service;
        this.draft = draft;
    }

    void start(String model, boolean boost) {
        int id = ++generation;
        service.status("加载 " + Models.name(model) + "…");
        service.beginUtterance();
        worker.execute(() -> listen(id, model, boost));
    }

    void stop() {
        generation++;
        main.removeCallbacksAndMessages(null);
    }

    void release() {
        stop();
        worker.execute(() -> {
            if (engine != 0) destroy(engine);
            engine = 0;
        });
    }

    private void post(int id, Runnable task) {
        main.post(() -> {
            if (id == generation) task.run();
        });
    }

    private String unpack(String folder, String name, long size) throws IOException {
        String version = folder.equals("mandarin") ? "zipformer-zh-20250401" : "wenetspeech-20230615-v1";
        if (folder.equals("xasr")) version = "xasr-480-20260605-v1";
        File dir = new File(host.getNoBackupFilesDir(), version);
        Files.createDirectories(dir.toPath());
        File file = new File(dir, name);
        if (file.length() != size) {
            File part = new File(dir, name + ".part");
            try (InputStream in = host.getAssets().open(folder + "/" + name)) {
                Files.copy(in, part.toPath(), StandardCopyOption.REPLACE_EXISTING);
                if (part.length() != size) throw new IOException("Incomplete asset " + name);
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(part.toPath());
            }
        }
        return file.getAbsolutePath();
    }

    private long loadEngine(String model) throws IOException {
        Script.loadSounds(host.getAssets().open("syllables.bin"));
        words = "";
        if (model.equals("mandarin")) {
            return create(unpack("mandarin", "model.int8.onnx", 26342340),
                    unpack("mandarin", "tokens.txt", 13366), null, null);
        }
        String[] files = new String[4];
        if (model.equals("large")) {
            File root = Models.largeDir(host);
            if (!ModelPack.ready(root)) throw new IOException("Missing model");
            for (int i = 0; i < files.length; i++) files[i] = new File(root, ModelPack.FILES[i]).getAbsolutePath();
        } else {
            long[] sizes = model.equals("xasr") ? new long[]{155278641, 47240, 11309084, 2581422}
                    : new long[]{71083163, 48697, 12408401, 2858432};
            for (int i = 0; i < files.length; i++) files[i] = unpack(model, ModelPack.FILES[i], sizes[i]);
        }
        words = new Hotwords(files[1]).extract(draft);
        return create(files[0], files[1], files[2], files[3]);
    }

    private void listen(int id, String model, boolean boost) {
        if (id != generation) return;
        long stream = 0;
        AudioRecord mic = null;
        try {
            if (engine != 0 && !model.equals(loadedModel)) {
                destroy(engine);
                engine = 0;
            }
            if (engine == 0) {
                System.loadLibrary("onnxruntime");
                System.loadLibrary("sherpa-onnx-c-api");
                System.loadLibrary("prompt");
                engine = loadEngine(model);
                if (engine == 0) throw new IOException("Recognizer initialization failed");
                loadedModel = model;
            }
            if (id != generation) return;
            stream = openStream(engine, boost ? words : "");
            if (stream == 0) throw new IOException("Stream initialization failed");
            mic = openMic();
            mic.startRecording();
            if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException("Unable to record");
            capture(id, mic, stream);
        } catch (IOException | RuntimeException | LinkageError e) {
            Log.e("Prompt", "Offline speech error", e);
            String message = stream == 0 ? "加载失败 · 点设置切换模型" : "录音失败 · 检查麦克风权限";
            post(id, () -> {
                service.pause();
                service.status(message);
            });
        } finally {
            if (mic != null) mic.release();
            if (stream != 0) closeStream(stream);
        }
    }

    private AudioRecord openMic() {
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord.Builder builder = new AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setBufferSizeInBytes(Math.max(RATE * 2, min * 2));
        if (android.os.Build.VERSION.SDK_INT >= 31) builder.setContext(host);
        return builder.build();
    }

    private void capture(int id, AudioRecord mic, long stream) {
        short[] pcm = new short[1280];
        float[] audio = new float[pcm.length];
        boolean muted = false;
        int frames = 0;
        int silence = 0;
        String previous = "";
        String ready = Models.name(loadedModel) + " · 等待朗读";
        post(id, () -> service.status(ready));
        while (id == generation) {
            int n = mic.read(pcm, 0, pcm.length);
            if (id != generation) return;
            if (n <= 0) throw new IllegalStateException("AudioRecord.read: " + n);
            if (frames++ % 5 == 0) {
                AudioRecordingConfiguration config = mic.getActiveRecordingConfiguration();
                boolean blocked = config != null && config.isClientSilenced();
                if (blocked != muted) {
                    muted = blocked;
                    silence = 0;
                    post(id, () -> service.status(blocked ? "系统已静音 · 麦克风占用" : ready));
                }
            }
            int peak = 0;
            for (int i = 0; i < n; i++) {
                audio[i] = pcm[i] / 32768f;
                peak = Math.max(peak, Math.abs((int) pcm[i]));
            }
            if (!muted && silence >= RATE * 3 && peak != 0)
                post(id, () -> service.status(ready));
            silence = peak == 0 ? Math.min(RATE * 4, silence + n) : 0;
            if (!muted && silence >= RATE * 3 && silence - n < RATE * 3)
                post(id, () -> service.status("未收到声音 · 检查麦克风"));
            if (!muted && frames % 2 == 0) {
                float level = Math.min(1f, (float) Math.sqrt(peak / 8000f));
                post(id, () -> service.level(level));
            }
            String text = decode(engine, stream, audio, n);
            if (text == null) continue;
            boolean end = endpoint(engine, stream);
            if (!muted && !text.isEmpty() && (end || !text.equals(previous))) {
                post(id, () -> service.result(text, end));
            }
            if (end) {
                previous = "";
                post(id, service::beginUtterance);
            } else {
                previous = text;
            }
        }
    }
}

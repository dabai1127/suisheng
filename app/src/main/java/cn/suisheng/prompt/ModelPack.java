package cn.suisheng.prompt;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.function.Consumer;

final class ModelPack {
    static final String URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-zh-int8-2025-06-30.tar.bz2";
    private static final String SHA = "5a2832047ea1f97dd0dc595b816c230c4bafad65cfc0341fa57517cadc50afd0";
    private static final long BYTES = 132634597;
    static final String[] FILES = {"encoder.int8.onnx", "tokens.txt", "decoder.onnx", "joiner.int8.onnx"};
    private static final long[] SIZES = {161141793, 20628, 5165083, 1033416};

    static boolean ready(File folder) {
        for (int i = 0; i < FILES.length; i++) {
            if (new File(folder, FILES[i]).length() != SIZES[i]) return false;
        }
        return true;
    }

    static void install(InputStream source, File target, Consumer<String> progress) throws IOException {
        File root = target.getParentFile();
        File download = new File(root, "zipformer.download");
        File staging = new File(root, "zipformer.staging");
        if (ready(target)) return;
        try {
            MessageDigest digest;
            try {
                digest = MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException e) {
                throw new IOException(e);
            }
            byte[] buffer = new byte[65536];
            long total = 0;
            int previous = -1;
            try (OutputStream out = new FileOutputStream(download)) {
                int n;
                while ((n = source.read(buffer)) != -1) {
                    total += n;
                    if (total > BYTES) throw new IOException("请选择原版 Zipformer Large 压缩包");
                    digest.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                    int percent = (int)(total * 100 / BYTES);
                    if (percent != previous) progress.accept("读取模型 " + percent + "%");
                    previous = percent;
                }
            }
            StringBuilder hash = new StringBuilder();
            for (byte b : digest.digest()) hash.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (!SHA.contentEquals(hash)) throw new IOException("校验失败，请使用完整的官方模型包");
            Files.createDirectories(staging.toPath());
            progress.accept("正在解压…");
            // Only read the four known entries in the verified upstream archive.
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                    new BZip2CompressorInputStream(new BufferedInputStream(new FileInputStream(download)))))) {
                byte[] header = new byte[512];
                while (true) {
                    in.readFully(header);
                    if (header[0] == 0) break;
                    String path = new String(header, 0, 100, StandardCharsets.US_ASCII).trim();
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    long size = Long.parseLong(new String(header, 124, 12, StandardCharsets.US_ASCII).trim(), 8);
                    long remaining = size;
                    boolean selected = Arrays.asList(FILES).contains(name);
                    try (OutputStream file = selected ? new FileOutputStream(new File(staging, name)) : null) {
                        while (remaining > 0) {
                            int n = (int)Math.min(remaining, buffer.length);
                            in.readFully(buffer, 0, n);
                            if (file != null) file.write(buffer, 0, n);
                            remaining -= n;
                        }
                    }
                    in.readFully(buffer, 0, (int)((512 - size % 512) % 512));
                }
            }
            if (!ready(staging)) throw new IOException("解压失败，文件不完整");
            if (target.exists()) clear(target);
            Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            download.delete();
            if (staging.exists()) clear(staging);
        }
    }

    private static void clear(File folder) throws IOException {
        for (String name : FILES) Files.deleteIfExists(new File(folder, name).toPath());
        Files.deleteIfExists(folder.toPath());
    }
}

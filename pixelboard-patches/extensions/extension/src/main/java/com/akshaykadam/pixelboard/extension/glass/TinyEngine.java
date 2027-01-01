package com.akshaykadam.pixelboard.extension.glass;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Owns exactly one model and streaming session. No JNI calls are made from the UI thread. */
final class TinyEngine implements AutoCloseable {
    static { System.loadLibrary("pixelboard_asr"); }
    private static native long open(String model, String vad, String language);
    private static native byte[] step(long engine, short[] pcm, int count);
    private static native void release(long engine);
    private long engine;
    private boolean finished;

    TinyEngine(String model, String vad, String language) {
        engine = open(Objects.requireNonNull(model), Objects.requireNonNull(vad),
                Objects.requireNonNull(language));
        if (engine == 0) throw new IllegalStateException("TinyASR unavailable");
    }

    synchronized String push(short[] frame, int count) {
        Objects.requireNonNull(frame);
        if (count < 1 || count > frame.length || count > 1600)
            throw new IllegalArgumentException("Expected 1–1600 samples");
        return read(frame, count);
    }

    synchronized String finish() {
        return read(null, 0);
    }

    private String read(short[] frame, int n) {
        if (finished || engine == 0) throw new IllegalStateException("Session ended");
        finished = frame == null;
        byte[] bytes = step(engine, frame, n);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    @Override public synchronized void close() {
        if (engine != 0) release(engine);
        engine = 0;
    }
}

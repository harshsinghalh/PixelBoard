package com.akshaykadam.pixelboard.extension.glass;

import java.nio.*;
import java.nio.file.*;
import java.util.Locale;

public class NativeStress {
    public static void main(String[] args) throws Exception {
        // args: directory with uncompressed en.tzf hi.tzf vad.onnx, 16 kHz s16le speech, cycles
        String dir = args[0] + "/";
        byte[] audio = Files.readAllBytes(Path.of(args[1]));
        int cycles = Integer.parseInt(args[2]);
        long start = System.nanoTime();
        int success = 0;
        for (int i = 0; i < cycles; i++) {
            try (TinyEngine engine = new TinyEngine(dir+"en.tzf", dir+"vad.onnx", "en")) {
                Transcript stream = new Transcript(false);
                StringBuilder result = new StringBuilder();
                ShortBuffer input = ByteBuffer.wrap(audio).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                short[] pcm = new short[320 + (i % 5) * 320];
                int partials = 0;
                while (input.hasRemaining()) {
                    int n = Math.min(pcm.length, input.remaining());
                    input.get(pcm, 0, n);
                    String events = engine.push(pcm,n);
                    if (events != null) {
                        result.append(stream.accept(events));
                        if (!stream.preview().isEmpty()) partials++;
                    }
                }
                for (int k = 0; k < 4; k++) {
                    String events = engine.push(new short[1600],1600);
                    if (events != null) result.append(stream.accept(events));
                }
                String last = engine.finish();
                if (last != null) result.append(stream.accept(last));
                if (i == 0) System.out.println("First result: "+result+" / partials "+partials);
                if (partials == 0 || !result.toString().toLowerCase(Locale.ROOT).contains("keyboard"))
                    throw new AssertionError("Unexpected recognition at "+i+": "+result);
                try { engine.finish(); throw new AssertionError("Duplicate finish"); }
                catch (IllegalStateException expected) {}
                success++;
                if (success % 25 == 0) System.out.println("Passed "+success+" cycles");
            }
        }
        for (String code : "en es it pt hi mr ur".split(" ")) {
            String file = "hi mr ur".contains(code) ? "hi.tzf" : "en.tzf";
            try (TinyEngine engine = new TinyEngine(dir+file,dir+"vad.onnx",code)) {
                Transcript silence = new Transcript(false);
                for (int s=0; s<12; s++) {
                    String event = engine.push(new short[1600],1600);
                    if (event != null && !silence.accept(event).isEmpty()) throw new AssertionError("Silence");
                }
                String event = engine.finish();
                if (event != null && !silence.accept(event).isEmpty()) throw new AssertionError("Silence");
                System.out.println(code+" initialized, silence passed");
            }
        }
        try (TinyEngine invalid = new TinyEngine(dir+"en.tzf",dir+"vad.onnx","zz")) {
            throw new AssertionError("Unsupported language accepted");
        } catch (IllegalStateException expected) {}
        System.out.printf(Locale.ROOT, "%d passed, %.1f s speech in %.1f s elapsed%n",
                success, audio.length / 32000.0 * cycles, (System.nanoTime()-start)*1e-9);
    }
}

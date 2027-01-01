package com.akshaykadam.pixelboard.extension.glass;

import java.nio.*;
import java.nio.file.*;
import java.util.Locale;

public class NativeStress {
    private static final String[] EXPECTED =
            "the quick brown fox jumps over the lazy dog i am testing the new keyboard on my phone".split(" ");

    // Score the entire phrase. Different Flite builds and CPU paths can change individual words.
    static int wordErrors(String result) {
        String normalized=result.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+"," ").trim();
        String[] received=normalized.isEmpty()?new String[0]:normalized.split(" ");
        int[] prev=new int[received.length+1], next=new int[received.length+1];
        for(int j=0;j<=received.length;j++) prev[j]=j;
        for(int i=1;i<=EXPECTED.length;i++) {
            next[0]=i;
            for(int j=1;j<=received.length;j++) {
                int sub=EXPECTED[i-1].equals(received[j-1])?0:1;
                next[j]=Math.min(prev[j-1]+sub,1+Math.min(prev[j],next[j-1]));
            }
            int[] tmp=prev; prev=next; next=tmp;
        }
        return prev[received.length];
    }

    public static void main(String[] args) throws Exception {
        // args: directory with uncompressed en.tzf hi.tzf vad.onnx, 16 kHz s16le speech, cycles
        String dir = args[0] + "/";
        byte[] audio = Files.readAllBytes(Path.of(args[1]));
        int cycles = Integer.parseInt(args[2]);
        long start = System.nanoTime();
        int success = 0;
        int totalErrors = 0;
        if(wordErrors(String.join(" ",EXPECTED))!=0 || wordErrors("keyboard")!=EXPECTED.length-1 ||
                wordErrors("")!=EXPECTED.length || wordErrors("hello "+String.join(" ",EXPECTED))!=1)
            throw new AssertionError("Phrase scoring failed");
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
                int errors=wordErrors(result.toString());
                totalErrors+=errors;
                if (partials == 0 || errors > 2)
                    throw new AssertionError("Unexpected recognition at "+i+": "+result);
                try { engine.finish(); throw new AssertionError("Duplicate finish"); }
                catch (IllegalStateException expected) {}
                success++;
                if (success % 25 == 0) System.out.println("Passed "+success+" cycles");
            }
        }
        System.out.println("Word edits across repeated synthetic phrase: "+totalErrors+" of "+(cycles*EXPECTED.length));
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

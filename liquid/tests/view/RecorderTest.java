package com.akshaykadam.pixelboard.extension.glass;

import android.content.Context;
import android.os.Looper;
import java.nio.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAudioRecord;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Android recording API simulation. Runs production worker threads and the desktop JNI recognizer. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, manifest=Config.NONE)
public class RecorderTest {
    static final class Callback implements Dictation.Listener {
        int starts,ends,words,partials;
        String failure;
        StringBuilder result=new StringBuilder();
        @Override public void listening() { starts++; }
        @Override public void words(String commit,String interim) {
            words++;
            result.append(commit);
            if(!interim.isEmpty()) partials++;
        }
        @Override public void ended(String problem) { failure=problem; ends++; }
    }

    private void waitFor(BooleanSupplier condition) throws Exception {
        long deadline=System.nanoTime()+25_000_000_000L;
        while(!condition.getAsBoolean()) {
            shadowOf(Looper.getMainLooper()).idle();
            if(System.nanoTime()>=deadline) fail("Timeout while waiting for recording callbacks");
            Thread.sleep(10);
        }
    }
    @Test public void rejectCorruptCachedModel() throws Exception {
        Path copy=Files.createTempFile("tinyasr-test",".tmp");
        try {
            byte[] valid="model".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            String expected=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valid));
            assertFalse(ModelFiles.valid(copy.toFile(),expected));
            Files.write(copy,valid);
            assertTrue(ModelFiles.valid(copy.toFile(),expected));
            Files.writeString(copy,"modelX");
            assertFalse(ModelFiles.valid(copy.toFile(),expected));
        } finally { Files.deleteIfExists(copy); }
    }

    @Test public void simulateAudioRecord() throws Exception {
        Context app=RuntimeEnvironment.getApplication();
        Path dir=Paths.get(System.getProperty("glass.assets","liquid/build/test"));
        Path local=app.getNoBackupFilesDir().toPath().resolve("pixelboard-models");
        Files.createDirectories(local);
        for (String asset:new String[]{"en.tzf","vad.onnx"}) {
            Path f=dir.resolve(asset);
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f)));
            Files.copy(f,local.resolve(asset.split("[.]")[0]+"-"+hash),StandardCopyOption.REPLACE_EXISTING);
        }
        byte[] bytes=Files.readAllBytes(dir.resolve("speech.pcm"));
        short[] samples=new short[bytes.length/2];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
        AtomicInteger cursor=new AtomicInteger();
        ShadowAudioRecord.setSource(new ShadowAudioRecord.AudioRecordSource(){
            @Override public int readInShortArray(short[] dst,int from,int n,boolean blocking) {
                java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
                int start=cursor.get();
                if(start>=samples.length)return 0;
                n=Math.min(n,samples.length-start);
                System.arraycopy(samples,start,dst,from,n);
                cursor.addAndGet(n);
                return n;
            }
        });
        try {
            Callback events=new Callback(), overlap=new Callback();
            Dictation session=new Dictation(app,"en",false,events);
            session.start();
            new Dictation(app,"en",false,overlap).start();
            assertEquals(1,overlap.ends);
            assertNotNull(overlap.failure);
            waitFor(()->cursor.get()==samples.length || events.ends>0);
            assertNull(events.failure);
            assertEquals(1,events.starts);
            session.finish();
            waitFor(()->events.ends>0);
            assertNull(events.failure);
            assertTrue(events.partials>0);
            assertTrue(events.result.toString().contains("quick brown fox"));
            assertEquals(1,events.ends);
            System.out.println("Android audio simulation passed with "+events.partials+" previews: "+events.result);
            for(int i=0;i<20;i++) {
                cursor.set(0);
                Callback cancel=new Callback();
                Dictation recording=new Dictation(app,"en",false,cancel);
                recording.start();
                waitFor(()->cancel.starts>0 || cancel.ends>0);
                assertNull(cancel.failure);
                recording.cancel();
                waitFor(()->Thread.getAllStackTraces().keySet().stream()
                        .noneMatch(t->t.getName().equals("PixelBoard-ASR")||t.getName().equals("PixelBoard-Mic")));
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals(0,cancel.ends);
                assertEquals(0,cancel.words);
            }
        } finally { ShadowAudioRecord.clearSource(); }
    }
}

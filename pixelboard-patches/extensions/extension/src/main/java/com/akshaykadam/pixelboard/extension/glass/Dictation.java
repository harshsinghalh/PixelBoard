package com.akshaykadam.pixelboard.extension.glass;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Each invocation owns its only recorder. Inference can stall without blocking capture or drawing. */
final class Dictation {
    interface Listener {
        void listening();
        void words(String commit, String interim);
        void ended(String problem);
    }
    private static final AtomicBoolean busy = new AtomicBoolean();
    private final ArrayBlockingQueue<short[]> frames = new ArrayBlockingQueue<>(150);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final Context context;
    private final String language;
    private final Transcript transcript;
    private volatile boolean done, cancelled, stopped;
    private volatile String error;
    volatile int meter;

    Dictation(Context context, String language, boolean space, Listener listener) {
        this.context=context.getApplicationContext();
        this.language=language;
        this.listener=listener;
        transcript=new Transcript(space);
    }

    void start() {
        if (!busy.compareAndSet(false,true)) {
            listener.ended("Previous recording is closing. Try again.");
            return;
        }
        new Thread(null,this::recognize,"PixelBoard-ASR",4*1024*1024).start();
    }

    void finish() { done=true; }
    void cancel() { cancelled=true; done=true; }

    private void recognize() {
        Thread capture=null;
        try (TinyEngine model=ModelFiles.load(context,language)) {
            if (done) return;
            capture=new Thread(this::record,"PixelBoard-Mic");
            capture.start();
            while (!cancelled && (!stopped || !frames.isEmpty())) {
                short[] frame=frames.poll(60,TimeUnit.MILLISECONDS);
                if (frame!=null) events(model.push(frame,frame.length));
            }
            if (!cancelled && error==null) {
                short[] tail=new short[1600];
                for (int i=0;i<4 && !cancelled;i++) events(model.push(tail,tail.length));
                if (!cancelled) events(model.finish());
            }
        } catch (Exception | LinkageError | OutOfMemoryError problem) {
            error="Local speech model unavailable. Check storage and try again.";
        } finally {
            done=true;
            if (capture!=null) {
                try { capture.join(1000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            frames.clear();
            busy.set(false);
            if (!cancelled) main.post(() -> { if (!cancelled) listener.ended(error); });
        }
    }

    private void events(String events) throws org.json.JSONException {
        if (events==null || cancelled) return;
        String commit=transcript.accept(events), preview=transcript.preview();
        main.post(() -> { if (!cancelled) listener.words(commit,preview); });
    }

    private void record() {
        AudioRecord audio=null;
        try {
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (min<=0) throw new IllegalStateException();
            audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(12800,min*2));
            if (done) return;
            audio.startRecording();
            if (audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
            main.post(() -> { if (!done) listener.listening(); });
            VoiceMeter analyzer=new VoiceMeter();
            short[] frame=new short[320];
            int used=0,empty=0;
            while (!done) {
                int n=audio.read(frame,used,frame.length-used,AudioRecord.READ_NON_BLOCKING);
                if (n<0) throw new IllegalStateException();
                if (n==0) {
                    if (++empty>400) throw new IllegalStateException();
                    Thread.sleep(5);
                    continue;
                }
                empty=0;
                used+=n;
                if (used!=frame.length) continue;
                meter=analyzer.sample(frame,used);
                if (!frames.offer(Arrays.copyOf(frame,used))) {
                    error="Speech processing fell behind. Try a shorter phrase.";
                    done=true;
                }
                used=0;
            }
            if (!cancelled && used>0) frames.offer(Arrays.copyOf(frame,used));
        } catch (Exception e) {
            error="Microphone unavailable. Check permission or close other recording apps.";
        } finally {
            if (audio!=null) {
                try { audio.stop(); } catch (RuntimeException ignored) {}
                audio.release();
            }
            meter=0;
            stopped=true;
        }
    }
}

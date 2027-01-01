package com.akshaykadam.pixelboard.extension.glass;

import java.nio.*;
import java.nio.file.*;

/** Feed paced samples as fast as the CPU accepts them. This measures an engine session, not AudioRecord. */
public final class LongStream {
    public static void main(String[] args) throws Exception {
        ShortBuffer sample=ByteBuffer.wrap(Files.readAllBytes(Path.of(args[1])))
                .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        short[] speech=new short[sample.remaining()];
        sample.get(speech);
        final int minutes=Integer.parseInt(args[2]);
        int commits=0;
        Transcript t=new Transcript(false);
        long started=System.nanoTime();
        try(TinyEngine engine=new TinyEngine(args[0]+"/en.tzf",args[0]+"/vad.onnx","en")) {
            short[] frame=new short[1600];
            for(int m=1;m<=minutes;m++) {
                int previous=commits;
                for(int j=0;j<600;j++) {
                    int offset=j*frame.length;
                    java.util.Arrays.fill(frame,(short)0);
                    if(offset<speech.length) System.arraycopy(speech,offset,frame,0,
                            Math.min(frame.length,speech.length-offset));
                    String events=engine.push(frame,frame.length);
                    if(events!=null && !t.accept(events).isEmpty()) commits++;
                }
                if (commits==previous) throw new AssertionError("No commit during minute "+m);
                if(m==1 || m%5==0) System.out.printf("%d min audio, %d commits, %.1f s elapsed%n",
                        m,commits,(System.nanoTime()-started)*1e-9);
            }
            String end=engine.finish();
            if (end!=null) t.accept(end);
        }
        System.out.println("Long stream finished");
    }
}

package com.akshaykadam.pixelboard.extension.glass;

import android.text.InputType;
import java.util.Arrays;

public final class LogicTest {
    public static void main(String[] args) throws Exception {
        assert VoiceDock.allowed(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        for (int v:new int[]{InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD})
            assert !VoiceDock.allowed(InputType.TYPE_CLASS_TEXT|v);
        assert !VoiceDock.allowed(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        assert !VoiceDock.allowed(InputType.TYPE_CLASS_PHONE);
        for(int i=0;i<1000;i++) {
            Transcript t = new Transcript(i%2==1);
            assert t.accept("[{'type':'partial','open':[{'text':'Hello'}],'tail':[{'text':'world'}]}]".replace('\'','"')).isEmpty();
            assert t.preview().equals("Hello world");
            String words = t.accept("[{'type':'commit','words':[{'text':'नमस्ते'},{'text':'!','join':true}]}]".replace('\'','"'));
            assert words.equals((i%2==1?" ":"")+"नमस्ते!");
            assert t.preview().isEmpty();
            assert t.accept("[{'type':'eou'},{'type':'commit','words':[{'text':'Hello'}]}]".replace('\'','"')).equals(" Hello");
            assert t.accept("[]").isEmpty();
        }
        VoiceMeter m=new VoiceMeter();
        short[] frame=new short[320];
        assert m.sample(frame,frame.length)==0;
        Arrays.fill(frame,(short)7000);
        assert m.sample(frame,frame.length)==0;
        int a=0;
        for (int n=0;n<10000;n++) {
            int freq=n<5000?250:3500;
            for (int j=0;j<frame.length;j++)
                frame[j]=(short)(11000*Math.sin(Math.PI*2*freq*j/16000));
            a=m.sample(frame,frame.length);
            assert (a>>>16)<=1000 && (a&65535)<=1000;
            if (n==4999) assert (a&65535)<100;
        }
        assert (a&65535)>900 && (a>>>16)>700;
        Arrays.fill(frame,(short)0);
        for(int i=0;i<120;i++) a=m.sample(frame,frame.length);
        assert a==0;
        System.out.println("Field safety, 1000 transcript sessions, 10000 spectral frames and silence decay passed.");
    }
}

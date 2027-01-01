package com.akshaykadam.pixelboard.extension.glass;

/** DC rejection, adaptive floor, attack/release and spectral energy from one 20 ms PCM frame. */
final class VoiceMeter {
    private static final int N = 256;
    private final double[] re=new double[N], im=new double[N], window=new double[N];
    private final double[] cos=new double[N/2], sin=new double[N/2];
    private double baseline=.0015, level, brightness;

    VoiceMeter() {
        for (int i=0; i<N; i++) {
            window[i]=.5-.5*Math.cos(2*Math.PI*i/(N-1));
            if (i<N/2) { cos[i]=Math.cos(-2*Math.PI*i/N); sin[i]=Math.sin(-2*Math.PI*i/N); }
        }
    }

    int sample(short[] pcm,int count) {
        if (count<1) return 0;
        double mean=0,energy=0;
        for (int i=0;i<count;i++) mean+=pcm[i];
        mean/=count;
        for (int i=0;i<count;i++) { double v=pcm[i]-mean; energy+=v*v; }
        double rms=Math.sqrt(energy/count)/32768;
        if (rms<baseline*2) baseline=Math.max(.0006,baseline+.04*(rms-baseline));
        double target=Math.min(1, Math.sqrt(Math.max(0,rms-2*baseline)*7));
        level+=(target-level)*(target>level?.62:.12);
        if (target>.015) {
            for (int i=0;i<N;i++) {
                int j=Integer.reverse(i)>>>24;
                re[j]=i<count?(pcm[i]-mean)*window[i]:0;
                im[j]=0;
            }
            for (int size=2;size<=N;size*=2) {
                for (int i=0;i<N;i+=size) for (int j=0;j<size/2;j++) {
                    int a=i+j,b=a+size/2,k=j*N/size;
                    double x=cos[k]*re[b]-sin[k]*im[b],y=sin[k]*re[b]+cos[k]*im[b];
                    re[b]=re[a]-x; im[b]=im[a]-y; re[a]+=x; im[a]+=y;
                }
            }
            double high=0,total=1;
            for (int i=2;i<105;i++) {
                double power=re[i]*re[i]+im[i]*im[i];
                total+=power;
                if (i>=24) high+=power;
            }
            brightness+=(Math.sqrt(high/total)-brightness)*.35;
        } else brightness*=.85;
        return ((int)Math.round(level*1000)<<16) | (int)Math.round(brightness*1000);
    }
}

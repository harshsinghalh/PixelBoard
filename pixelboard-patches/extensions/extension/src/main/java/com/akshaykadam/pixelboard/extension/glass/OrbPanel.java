package com.akshaykadam.pixelboard.extension.glass;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native controls are always available, even without WebView, GPU or a working WebGL context. */
final class OrbPanel extends LinearLayout {
    private static final String URL="https://orb.pixelboard.invalid/";
    private final String language;
    private final TextView status, preview, done;
    private final FrameLayout viewport;
    private final Pulse pulse;
    private WebView web;
    private boolean active, finishing, disposed;
    private final AtomicBoolean pending=new AtomicBoolean();
    private final Runnable cancel;

    OrbPanel(Context c,String language,boolean useOrb,Runnable cancel,Runnable finish) {
        super(c);
        this.cancel=cancel;
        this.language=language.toUpperCase(Locale.ROOT);
        setOrientation(VERTICAL);
        setBackgroundColor(0xff010207);
        setClickable(true);
        setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        LinearLayout actions=new LinearLayout(c);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(dp(10),dp(4),dp(10),dp(4));
        TextView back=chip("Cancel",false);
        back.setOnClickListener(v -> cancel.run());
        actions.addView(back,new LayoutParams(dp(82),dp(48)));
        status=label("Preparing • "+this.language,14);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        actions.addView(status,new LayoutParams(0,dp(48),1));
        done=chip("Done",true);
        done.setEnabled(false); done.setAlpha(.5f);
        done.setOnClickListener(v -> finish.run());
        actions.addView(done,new LayoutParams(dp(82),dp(48)));
        addView(actions,new LayoutParams(-1,dp(56)));
        viewport=new FrameLayout(c);
        addView(viewport,new LayoutParams(-1,0,1));
        pulse=new Pulse(c);
        viewport.addView(pulse,new FrameLayout.LayoutParams(-1,-1));
        preview=label("On-device speech recognition",15);
        preview.setMaxLines(2);
        preview.setPadding(dp(12),0,dp(12),0);
        addView(preview,new LayoutParams(-1,dp(48)));
        if (useOrb && ValueAnimator.areAnimatorsEnabled() && !c.getSystemService(ActivityManager.class)
                .isLowRamDevice()) post(this::startOrb);
    }

    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView label(String title,int size) {
        TextView t=new TextView(getContext());
        t.setText(title); t.setTextSize(size); t.setTextColor(0xffeef1ff);
        t.setGravity(Gravity.CENTER); t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    private TextView chip(String title,boolean primary) {
        TextView t=label(title,15);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,primary?
                new int[]{0xffeef1ff,0xffb3c5e8}:new int[]{0xff2a2b52,0xff12132b});
        bg.setCornerRadius(dp(24)); bg.setStroke(dp(1),0x55ffffff);
        t.setBackground(bg); t.setTextColor(primary?0xff111322:Color.WHITE);
        t.setFocusable(true);
        return t;
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void startOrb() {
        if (disposed || !isAttachedToWindow() || !isHardwareAccelerated()) return;
        try {
            web=new WebView(getContext());
            web.setBackgroundColor(Color.TRANSPARENT);
            web.setFocusable(false);
            web.setContentDescription("Cosmos Orb. Swipe left or right to change scene.");
            WebSettings settings=web.getSettings();
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setBlockNetworkLoads(true);
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(false);
            settings.setMediaPlaybackRequiresUserGesture(true);
            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest req) {
                    return true;
                }
                @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest req) {
                    String url=req.getUrl().toString();
                    for (String path:new String[]{"index.html","three.module.js","voice.js"}) {
                        if (url.equals(URL+path)) {
                            try {
                                return new WebResourceResponse(path.endsWith("html")?"text/html":"text/javascript",
                                        "UTF-8",getContext().getAssets().open("pixelboard/orb/"+path));
                            } catch (IOException ignored) { break; }
                        }
                    }
                    return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                }
                @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail) {
                    if (v==web) dropWeb();
                    return true;
                }
            });
            web.setVisibility(INVISIBLE);
            viewport.addView(web,new FrameLayout.LayoutParams(-1,-1));
            web.loadUrl(URL+"index.html");
            postDelayed(() -> { if (!active) dropWeb(); },12000);
        } catch (RuntimeException | LinkageError error) { dropWeb(); }
    }

    private void dropWeb() {
        active=false;
        WebView old=web;
        web=null;
        pulse.setVisibility(VISIBLE);
        if (old!=null) {
            viewport.removeView(old);
            old.destroy();
        }
    }

    void listening() {
        if (finishing) return;
        status.setText("Listening • "+language);
        done.setEnabled(true); done.setAlpha(1);
        preview("");
    }
    void finishing() {
        finishing=true;
        status.setText("Finishing…");
        done.setEnabled(false); done.setAlpha(.5f);
    }
    void preview(String text) {
        preview.setText(text.isEmpty()?"On-device speech recognition":text);
    }

    void level(int bits) {
        int volume=bits>>>16, high=bits & 65535;
        if (!active) pulse.show(volume);
        if (web==null || !pending.compareAndSet(false,true)) return;
        // Only bounded integers cross into the offline page. No PCM, recognized text or JS interface.
        try {
            web.evaluateJavascript("!!(window.orb && window.orb.voice && (window.orb.voice("
                    +volume+"/1000,"+high+"/1000),true))", value -> {
                pending.set(false);
                if ("true".equals(value) && !active && web!=null && !disposed) {
                    active=true;
                    pulse.setVisibility(INVISIBLE);
                    web.setVisibility(VISIBLE);
                }
            });
        } catch (RuntimeException e) { pending.set(false); dropWeb(); }
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility!=VISIBLE && cancel!=null && !disposed) post(cancel);
    }
    void dispose() { disposed=true; dropWeb(); }

    private static final class Pulse extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int level;
        Pulse(Context context) { super(context); }
        void show(int n) { if (level!=n) { level=n; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float r=Math.min(getWidth(),getHeight())*.39f;
            if (r<1) return;
            c.translate(getWidth()*.5f,getHeight()*.5f);
            paint.setColor(0xff1c1d3e);
            c.drawCircle(0,0,r,paint);
            paint.setColor(0xffeef1ff);
            paint.setStrokeWidth(r*.07f); paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i=-4;i<=4;i++) {
                float h=r*(.06f+(.12f+level*.0005f)*(1-Math.abs(i)/5f));
                c.drawLine(i*r*.15f,-h,i*r*.15f,h,paint);
            }
        }
    }
}

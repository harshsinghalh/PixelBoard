package com.akshaykadam.pixelboard.extension.glass;

import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

import java.util.Arrays;

/** Static light field shared by all the keys of one SoftKeyboardView. No editor pixels are sampled. */
final class GlassSurface {
    final int ink, top, base, rim, floor, pressed, special;
    final boolean sky, black, solid, graphite;
    final int profile;
    final float density;
    final int width, height;
    final Bitmap backdrop;

    GlassSurface(View view, SharedPreferences prefs) {
        density = view.getResources().getDisplayMetrics().density;
        width = view.getWidth();
        height = view.getHeight();
        black = prefs.getBoolean(GlassOptions.BLACK, false);
        String palette=prefs.getString(GlassOptions.MODE,"graphite");
        sky = !black && "sky".equals(palette);
        graphite = !black && "graphite".equals(palette);
        solid = prefs.getBoolean(GlassOptions.SOLID, false);
        profile = Math.max(0, Arrays.asList(GlassOptions.MOTIONS)
                .indexOf(prefs.getString(GlassOptions.MOTION, "Normal")));
        ink = graphite ? 0xfff4f8f7 : black ? Color.WHITE : sky ? 0xff111322 : 0xffeef1ff;
        top = graphite ? 0xff3b3d40 : black ? 0xff121212 : sky ? 0xfff5f7fb : 0xff2a2b52;
        base = graphite ? 0xff111214 : black ? 0xff070707 : sky ? 0xffe9edf4 : 0xff1c1d3e;
        rim = solid ? 0x99ffffff : black ? 0x2effffff : sky ? 0xa6ffffff : 0x66ffffff;
        floor = black ? 0x19ffffff : sky ? 0x40ffffff : 0x1cffffff;
        pressed = graphite ? 0xff008478 : black ? 0xff343434 : sky ? 0xffb3d5ff : 0xff57539a;
        special = graphite ? 0xff12675f : black ? 0xff292929 : sky ? 0xffa8ccff : 0xff494685;
        backdrop = Bitmap.createBitmap(Math.max(1,(width+2)/3), Math.max(1,(height+2)/3),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(backdrop);
        if (black) { canvas.drawColor(Color.BLACK); return; }
        int w = canvas.getWidth(), h = canvas.getHeight();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (graphite) {
            canvas.drawColor(0xff070809);
            paint.setShader(new LinearGradient(0,0,0,h,0xff232527,0xff070809,Shader.TileMode.CLAMP));
            canvas.drawPaint(paint);
            if (!solid) bloom(canvas,paint,.87f,.92f,.36f,0xff075d57);
            return;
        }
        paint.setShader(new LinearGradient(0, 0, w, h, sky
                ? new int[]{0xff9ab4dc,0xffb3c5e8,0xffa8bee3}
                : new int[]{0xff0a0b1e,0xff14123a,0xff0b1030}, null, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        if (!solid) {
            bloom(canvas,paint,.04f,.84f,.53f,sky?0xff8bf2ff:0xff1b65d6);
            bloom(canvas,paint,.54f,.09f,.45f,sky?0xffd8baff:0xff7345d7);
            bloom(canvas,paint,.94f,.78f,.48f,sky?0xffffc4e7:0xff932d88);
            // A soft sweep across the shared atlas makes the displacement at each edge visible.
            paint.setShader(new LinearGradient(0,h*.14f,h*.22f,h, new int[]{
                    0x00ffffff,0x00ffffff,sky?0x80ffffff:0x4872bfff,0x00ffffff,0x00ffffff},
                    new float[]{0,.43f,.59f,.72f,1}, Shader.TileMode.CLAMP));
            canvas.drawPaint(paint);
        }
    }

    private static void bloom(Canvas c, Paint p, float x, float y, float r, int color) {
        p.setShader(new RadialGradient(c.getWidth()*x,c.getHeight()*y,c.getWidth()*r,
                color,color & 0xffffff,Shader.TileMode.CLAMP));
        c.drawPaint(p);
    }

    static final class Deck extends Drawable {
        final GlassSurface surface;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        Deck(GlassSurface surface) { this.surface = surface; }
        @Override public void draw(Canvas canvas) {
            canvas.drawBitmap(surface.backdrop,null,getBounds(),paint);
        }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    }

    static final class Key extends Drawable {
        private final GlassSurface s;
        private final boolean action;
        private final int x,y;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF body = new RectF();
        private Shader fill, edge, lens;
        private float radius, light;
        private int opacity = 255;
        private boolean down;
        private ValueAnimator animator;
        Key(GlassSurface surface, int x, int y, boolean action) {
            this.s = surface; this.x = x; this.y = y; this.action = action;
        }
        boolean matches(GlassSurface surface,int left,int top,boolean accent) {
            return s==surface && left==x && top==y && accent==action;
        }

        @Override protected void onBoundsChange(Rect bounds) {
            float inset = Math.min(2*s.density, Math.min(bounds.width(),bounds.height())*.12f);
            body.set(bounds);
            body.inset(inset, inset);
            if (body.isEmpty()) return;
            radius = Math.min(14*s.density, Math.min(body.width(),body.height())*.48f);
            edge = new LinearGradient(0,body.top,0,body.bottom,s.graphite ? new int[]{0x9bffffff,0x19ffffff,0x18000000,0x45ffffff}:new int[]{s.rim,s.floor,0x0affffff,s.floor},
                    new float[]{0,.4f,.78f,1}, Shader.TileMode.CLAMP);
            boolean opaque = s.solid || s.black;
            int highlight = action ? s.special : s.top;
            int bottom = action ? s.special : s.base;
            fill = new LinearGradient(0,body.top,0,body.bottom,
                    opaque ? highlight : (highlight & 0xffffff) | (s.sky ? 0x99_000000 : 0x77_000000),
                    opaque ? bottom : (bottom & 0xffffff) | (s.sky ? 0x68_000000 : 0x96_000000),
                    Shader.TileMode.CLAMP);
            lens = null;
            if (!opaque && Build.VERSION.SDK_INT >= 33) {
                try { lens = Lens.create(s,body,radius,x,y); }
                catch (RuntimeException | LinkageError ignored) { /* use the shared atlas directly */ }
            }
        }

        @Override public void draw(Canvas canvas) {
            if (body.isEmpty() || fill == null) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha(opacity);
            if (lens != null && canvas.isHardwareAccelerated()) {
                paint.setShader(lens);
                canvas.drawRoundRect(body,radius,radius,paint);
            }
            paint.setShader(fill);
            canvas.drawRoundRect(body,radius,radius,paint);
            if (light > .001f) {
                paint.setShader(null);
                paint.setColor(s.pressed);
                paint.setAlpha(Math.round(opacity*.86f*Math.min(1,light)));
                canvas.drawRoundRect(body,radius,radius,paint);
            }
            paint.setAlpha(opacity);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s.density*(1+light*.48f));
            paint.setShader(edge);
            canvas.drawRoundRect(body,radius,radius,paint);
        }

        @Override public boolean isStateful() { return true; }
        @Override protected boolean onStateChange(int[] state) {
            boolean press = false;
            for (int a : state) if (a == android.R.attr.state_pressed) press = true;
            if (down == press) return false;
            down = press;
            if (animator != null) animator.cancel();
            if (down || !ValueAnimator.areAnimatorsEnabled()) {
                light = down ? 1 : 0;
                invalidateSelf();
            } else {
                final float response = new float[]{1.15f,1,.94f,.88f}[s.profile];
                final float damping = new float[]{.92f,.78f,.68f,.60f}[s.profile];
                animator = ValueAnimator.ofFloat(0,1);
                animator.setDuration((long)(280*response));
                animator.setInterpolator(null);
                animator.addUpdateListener(a -> {
                    float t = (float)a.getAnimatedValue();
                    light = t==1 ? 0 : (float)Math.abs(Math.exp(-damping*t*6.283)
                            * Math.cos(6.283*t*Math.sqrt(1-damping*damping)));
                    invalidateSelf();
                });
                animator.start();
            }
            return true;
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public void setAlpha(int alpha) { opacity=alpha; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    }

    // Isolated to keep RuntimeShader off the verifier path on Android 10–12.
    private static class Lens {
        private static final String CODE =
                "uniform shader atlas; uniform float2 origin, center, halfSize, ratio; uniform float radius;" +
                "half4 main(float2 p) { float2 d=p-center; float2 q=abs(d)-halfSize+radius;" +
                "float sd=length(max(q,0.))+min(max(q.x,q.y),0.)-radius;" +
                "float edge=1.-smoothstep(0.,radius,-sd);" +
                "float2 normal=normalize(max(q,float2(0.01))*sign(d)+float2(0.0001));" +
                "float2 bend=normal*radius*edge*edge; float2 uv=(origin+p-bend)*ratio;" +
                "half3 rgb=atlas.eval(uv).rgb;" +
                "rgb.r=atlas.eval(uv-bend*ratio*.085).r; rgb.b=atlas.eval(uv+bend*ratio*.085).b;" +
                "return half4(rgb+half3(edge*.10*max(0.,-normal.y)),1.); }";
        static Shader create(GlassSurface s, RectF r, float radius, int x,int y) {
            RuntimeShader shader = new RuntimeShader(CODE);
            BitmapShader image = new BitmapShader(s.backdrop,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
            image.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            shader.setInputShader("atlas",image);
            shader.setFloatUniform("origin",x,y);
            shader.setFloatUniform("center",r.centerX(),r.centerY());
            shader.setFloatUniform("halfSize",r.width()/2,r.height()/2);
            shader.setFloatUniform("ratio",s.backdrop.getWidth()/(float)s.width,s.backdrop.getHeight()/(float)s.height);
            shader.setFloatUniform("radius",radius);
            return shader;
        }
    }
}

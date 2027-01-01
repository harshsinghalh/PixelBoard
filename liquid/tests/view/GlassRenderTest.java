package com.akshaykadam.pixelboard.extension.glass;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;
import org.junit.Test;
import org.junit.After;
import org.robolectric.android.controller.ActivityController;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import com.akshaykadam.pixelboard.extension.glass.fixture.SoftKeyView;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GlassRenderTest {
    private ActivityController<Activity> controller;

    @After public void tearDown() {
        if (controller!=null) controller.close();
    }

    @Test public void defaultKeyboardAndHostVoiceControlArePreserved() {
        controller=Robolectric.buildActivity(Activity.class).setup();
        Activity a=controller.get();
        FrameLayout frame=new FrameLayout(a);
        FrameLayout input=new FrameLayout(a);
        SoftKeyView microphone=new SoftKeyView(a);
        int[] presses={0,0};
        microphone.setBackgroundColor(Color.CYAN);
        Drawable original=microphone.getBackground();
        microphone.setOnClickListener(v->presses[0]++);
        input.addView(microphone,new FrameLayout.LayoutParams(80,80));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,300);
        lp.topMargin=6;
        frame.addView(input,lp);
        a.setContentView(frame,new FrameLayout.LayoutParams(-1,-2));
        SharedPreferences p=GboardPatchesSettings.preferences(a);
        p.edit().clear().commit();
        GlassKeyboard.layout(input);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertSame(original,microphone.getBackground());
        assertNull(input.getBackground());
        assertEquals(1,frame.getChildCount());
        assertEquals(6,lp.topMargin);
        VoiceBar bar=new VoiceBar(a,()->presses[1]++);
        bar.language("en");
        for (int i=0;i<1000;i++) {
            assertTrue(bar.attach(frame));
            assertTrue(bar.attach(frame));
            assertEquals(2,frame.getChildCount());
            if(i==0) {
                frame.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.AT_MOST));
                frame.layout(0,0,800,frame.getMeasuredHeight());
                assertEquals(300,input.getHeight());
                assertEquals(bar.getBottom()+6,input.getTop());
                assertEquals(input.getBottom(),frame.getMeasuredHeight());
                assertTrue(microphone.performClick());
                assertTrue(bar.performClick());
                assertEquals(1,presses[0]);
                assertEquals(1,presses[1]);
            }
            bar.detach();
            assertEquals(1,frame.getChildCount());
            assertEquals(6,lp.topMargin);
        }
        assertTrue(p.getAll().isEmpty());
        assertSame(original,microphone.getBackground());
        assertTrue(microphone.performClick());
        assertEquals(2,presses[0]);
    }

    @Test public void fullWindowKeepsTheBarAboveTheToolbarAndAwayFromTheEditor() {
        controller=Robolectric.buildActivity(Activity.class).setup();
        Activity a=controller.get();
        FrameLayout frame=new FrameLayout(a);
        View input=new View(a);
        frame.addView(input,new FrameLayout.LayoutParams(-1,-1));
        a.setContentView(frame);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        int[] xy=new int[2];
        frame.getLocationInWindow(xy);
        VoiceBar bar=new VoiceBar(a,()->{});
        assertTrue(bar.attach(frame,xy[1]+205,null));
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(205,bar.getBottom());
        assertEquals(0,input.getTop());
        assertEquals(frame.getHeight(),input.getHeight());
        View panel=new View(a);
        frame.addView(panel,bar.panelLayout());
        assertTrue(bar.attach(frame,xy[1]+180,panel));
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(180,bar.getBottom());
        assertEquals(bar.getTop(),panel.getTop());
        assertEquals(frame.getBottom()-frame.getTop(),panel.getBottom());
        frame.removeView(panel);
        bar.detach();
        assertEquals(1,frame.getChildCount());
        assertEquals(0,((FrameLayout.LayoutParams)input.getLayoutParams()).topMargin);
    }

    @Test public void offsetKeyKeepsItsInsetAndRestoresTheInnerFace() {
        controller=Robolectric.buildActivity(Activity.class).setup();
        Activity a=controller.get();
        FrameLayout board=new FrameLayout(a);
        SoftKeyView touch=new SoftKeyView(a);
        TextView letter=new TextView(a);
        letter.setText("A");
        letter.setBackgroundColor(Color.WHITE);
        Drawable before=letter.getBackground();
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(60,80);
        lp.leftMargin=30;
        touch.addView(letter,lp);
        board.addView(touch,new FrameLayout.LayoutParams(90,80));
        a.setContentView(board);
        SharedPreferences p=GboardPatchesSettings.preferences(a);
        p.edit().clear().putBoolean(GlassOptions.GLASS,true).commit();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        GlassKeyboard.layout(board);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(letter.getBackground() instanceof GlassSurface.Key);
        assertEquals(30,letter.getLeft());
        assertEquals(90,touch.getWidth());
        p.edit().putBoolean(GlassOptions.GLASS,false).commit();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertSame(before,letter.getBackground());
    }

    @Test public void keyGeometryAndListenerSurviveRefreshAndRestore() {
        controller=Robolectric.buildActivity(Activity.class).setup();
        Activity a=controller.get();
        FrameLayout board=new FrameLayout(a);
        SoftKeyView key=new SoftKeyView(a);
        TextView label=new TextView(a);
        label.setText("A");
        label.setTextColor(Color.RED);
        key.addView(label);
        key.setPadding(4,8,5,10);
        key.setBackgroundColor(Color.CYAN);
        Drawable original=key.getBackground();
        int[] clicks={0};
        key.setOnClickListener(v->clicks[0]++);
        board.addView(key,new FrameLayout.LayoutParams(64,92));
        a.setContentView(board);
        SharedPreferences p=GboardPatchesSettings.preferences(a);
        p.edit().clear().putBoolean(GlassSettings.GLASS,true).putString(GlassSettings.MODE,"aurora").commit();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        GlassKeyboard.layout(board);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(board.getBackground() instanceof GlassSurface.Deck);
        assertTrue(key.getBackground() instanceof GlassSurface.Key);
        Drawable first=key.getBackground();
        for (int i=0;i<1000;i++) GlassKeyboard.layout(board);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertSame(first,key.getBackground());
        assertEquals(0xffeef1ff,label.getCurrentTextColor());
        p.edit().putBoolean(GlassSettings.BLACK,true).commit();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(Color.WHITE,label.getCurrentTextColor());
        p.edit().putBoolean(GlassSettings.GLASS,false).commit();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertSame(original,key.getBackground());
        assertEquals(64,key.getWidth());
        assertEquals(92,key.getHeight());
        assertEquals(4,key.getPaddingLeft());
        assertEquals(10,key.getPaddingBottom());
        assertEquals(Color.RED,label.getCurrentTextColor());
        key.performClick();
        assertEquals(1,clicks[0]);
    }

    @Test public void lensCompilesOnAndroidAndRenders() throws Exception {
        controller=Robolectric.buildActivity(Activity.class).setup();
        Activity a=controller.get();
        View v=new View(a);
        v.layout(0,0,720,395);
        SharedPreferences p=GboardPatchesSettings.preferences(a);
        p.edit().clear().commit();
        for (String mode:new String[]{"graphite","aurora","sky","black","solid"}) {
            p.edit().putString(GlassSettings.MODE,mode).putBoolean(GlassSettings.BLACK,"black".equals(mode))
                    .putBoolean(GlassSettings.SOLID,"solid".equals(mode)).commit();
            GlassSurface surface=new GlassSurface(v,p);
            GlassSurface.Key cap=new GlassSurface.Key(surface,20,20,false);
            cap.setBounds(0,0,70,96);
            java.lang.reflect.Field field=cap.getClass().getDeclaredField("lens");
            field.setAccessible(true);
            if (!surface.solid && !surface.black) assertNotNull("AGSL compile failed",field.get(cap));
            else assertNull(field.get(cap));
            Bitmap map=Bitmap.createBitmap(720,395,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(map);
            GlassSurface.Deck background=new GlassSurface.Deck(surface);
            background.setBounds(0,0,map.getWidth(),map.getHeight());
            background.draw(canvas);
            int before=map.getPixel(55,68);
            canvas.translate(20,20);
            cap.draw(canvas);
            assertNotEquals(before,map.getPixel(55,68));
            assertEquals(255,Color.alpha(map.getPixel(55,68)));
            if (surface.black) assertEquals(Color.BLACK,map.getPixel(0,0));
            for (int i=0;i<1000;i++) {
                cap.setState(new int[]{android.R.attr.state_pressed});
                cap.draw(canvas);
                cap.setState(new int[0]);
            }
        }
    }
}

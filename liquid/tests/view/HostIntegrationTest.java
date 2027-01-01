package com.akshaykadam.pixelboard.extension.glass;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.inputmethodservice.InputMethodService;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.*;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.akshaykadam.pixelboard.extension.rambler.GboardRamblerSettings;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAudioRecord;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Android framework simulation with the signed APK's assets and the real CPU inference code. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, manifest=Config.NONE)
public class HostIntegrationTest {
    private static final class Ime extends InputMethodService {
        EditorInfo field=new EditorInfo();
        InputConnection editor;
        Ime(Context c) {
            attachBaseContext(c);
            field.inputType=InputType.TYPE_CLASS_TEXT;
        }
        @Override public EditorInfo getCurrentInputEditorInfo() {return field;}
        @Override public InputConnection getCurrentInputConnection() {return editor;}
        @Override public boolean isFullscreenMode() {return false;}
        @Override public boolean isInputViewShown() {return true;}
    }
    private static void waitFor(BooleanSupplier f) throws Exception {
        long end=System.nanoTime()+30_000_000_000L;
        while(!f.getAsBoolean()) {
            shadowOf(Looper.getMainLooper()).idle();
            if(System.nanoTime()>end) fail("Timeout during voice integration");
            Thread.sleep(12);
        }
    }

    @Test public void settingsToEditorAndBack() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()) {
            Activity a=controller.get();
            String apk=System.getProperty("glass.apk");
            var addPath=AssetManager.class.getDeclaredMethod("addAssetPath",String.class);
            assertTrue((int)addPath.invoke(a.getApplicationContext().getAssets(),apk)>0);
            if(a.getAssets()!=a.getApplicationContext().getAssets())
                assertTrue((int)addPath.invoke(a.getAssets(),apk)>0);
            assertTrue(GlassOptions.packaged(a));
            SharedPreferences p=GboardPatchesSettings.preferences(a);
            p.edit().clear().commit();
            SharedPreferences stock=android.preference.PreferenceManager
                    .getDefaultSharedPreferences(a.createDeviceProtectedStorageContext());
            stock.edit().putBoolean(GboardRamblerSettings.STOCK_PREF_ENABLE_JETSON,true).commit();
            assertTrue(GboardRamblerSettings.isRamblerEnabled(a));
            shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
            List<Row> ui=new ArrayList<>(), voice=new ArrayList<>();
            FeatureHost host=new FeatureHost(){
                public Context getContext() {return a;}
                public void submit(GboardPatchesSettingsContract.Intent i) {}
            };
            GlassSettings.add(host,p,ui,voice);
            ToggleRow local=(ToggleRow)voice.get(0);
            assertFalse(local.isChecked());
            assertFalse(((ToggleRow)ui.get(0)).isChecked());
            local.getToggleAction().accept(true);
            assertTrue(p.getBoolean(GlassOptions.LOCAL,false));
            assertFalse(p.getBoolean(GlassOptions.GLASS,false));
            assertFalse(p.getBoolean(GlassOptions.ORB,false));
            assertTrue(GboardRamblerSettings.isRamblerEnabled(a));
            StringBuilder typed=new StringBuilder();
            // This fixture has an activity decor. Model the separate, visible IME window.
            FrameLayout frame=new FrameLayout(a){
                @Override public int getWindowVisibility(){return View.VISIBLE;}
            };
            frame.setId(android.R.id.inputArea);
            View keyboard=new View(a);
            frame.addView(keyboard,new FrameLayout.LayoutParams(-1,300));
            a.setContentView(frame,new FrameLayout.LayoutParams(-1,-2));
            controller.visible().windowFocusChanged(true);
            Ime ime=new Ime(a);
            ime.editor=new BaseInputConnection(frame,true){
                @Override public boolean commitText(CharSequence s,int pos) {typed.append(s);return true;}
            };
            shadowOf(Looper.getMainLooper()).idle();
            VoiceDock dock=new VoiceDock(ime,frame,p);
            assertTrue("Detached",frame.isShown());
            assertEquals("Window hidden",View.VISIBLE,frame.getWindowVisibility());
            assertTrue("No RECORD_AUDIO",GlassOptions.permitted(ime));
            assertTrue("User locked",ime.getSystemService(android.os.UserManager.class).isUserUnlocked());
            assertFalse("Device locked",ime.getSystemService(android.app.KeyguardManager.class).isDeviceLocked());
            assertTrue("Wrong input area",frame.findViewById(android.R.id.inputArea)==frame);
            assertTrue("Frame params",keyboard.getLayoutParams() instanceof FrameLayout.LayoutParams);
            dock.run();
            assertEquals(2,frame.getChildCount());
            assertTrue(frame.getChildAt(1) instanceof VoiceBar);
            byte[] pcm=Files.readAllBytes(Path.of(System.getProperty("glass.assets"),"speech.pcm"));
            short[] speech=new short[pcm.length/2];
            ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(speech);
            AtomicInteger cursor=new AtomicInteger();
            ShadowAudioRecord.setSource(new ShadowAudioRecord.AudioRecordSource(){
                @Override public int readInShortArray(short[] dst,int from,int n,boolean blocking) {
                    java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
                    int s=cursor.get();
                    n=Math.min(n,speech.length-s);
                    if(n<=0) return 0;
                    System.arraycopy(speech,s,dst,from,n);
                    cursor.addAndGet(n);
                    return n;
                }
            });
            try {
                assertTrue(frame.getChildAt(1).performClick());
                assertEquals(3,frame.getChildCount());
                OrbPanel panel=(OrbPanel)frame.getChildAt(2);
                TextView done=(TextView)((ViewGroup)panel.getChildAt(0)).getChildAt(2);
                waitFor(()->cursor.get()==speech.length || panel.getParent()==null);
                assertTrue(done.isEnabled());
                done.performClick();
                waitFor(()->panel.getParent()==null);
                assertTrue(typed.toString(),typed.toString().contains("quick brown fox"));
                System.out.println("Text committed via simulated InputConnection: "+typed);
                // A stale non-empty cache entry must be restored from the signed APK before JNI loads it.
                Path cache=a.getApplicationContext().getNoBackupFilesDir().toPath().resolve("pixelboard-models");
                Path model;
                try(var files=Files.list(cache)) {
                    model=files.filter(f->f.getFileName().toString().startsWith("en-")).findFirst().orElseThrow();
                }
                long size=Files.size(model);
                Files.writeString(model,"broken cache entry");
                cursor.set(0);
                assertTrue(frame.getChildAt(1).performClick());
                waitFor(()->cursor.get()>0);
                assertEquals(size,Files.size(model));
                String before=typed.toString();
                ime.field=new EditorInfo();
                ime.field.inputType=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD;
                dock.run();
                assertEquals(1,frame.getChildCount());
                assertSame(keyboard,frame.getChildAt(0));
                assertEquals(0,((FrameLayout.LayoutParams)keyboard.getLayoutParams()).topMargin);
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals(before,typed.toString());
                assertTrue(GboardRamblerSettings.isRamblerEnabled(a));
                stock.edit().putBoolean(GboardRamblerSettings.STOCK_PREF_ENABLE_JETSON,false).commit();
                local.getToggleAction().accept(false);
                assertFalse(GboardRamblerSettings.isRamblerEnabled(a));
                assertFalse(p.getBoolean(GlassOptions.LOCAL,true));
            } finally {
                dock.dispose();
                ShadowAudioRecord.clearSource();
            }
        }
    }
}

package org.pixelboard.probe;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;

import static android.os.SystemClock.*;

/** Sends touchscreen events to a separate, unmodified APK on a disposable emulator. */
public final class Stress extends Instrumentation {
    private static final String MIC="Dictate offline with TinyASR";
    private static final String LISTENING="Listening • EN";
    private final Map<String,Rect> controls=new HashMap<>();
    private UiAutomation ui;
    private EditText normal, secret;
    private int touches;
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    private static void require(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void await(BooleanSupplier check,String error) {
        long end=uptimeMillis()+20000;
        do { if(check.getAsBoolean())return; sleep(180); } while(uptimeMillis()<end);
        throw new AssertionError(error);
    }
    private void read(AccessibilityNodeInfo n) {
        if(n==null)return;
        // Shift updates the text of an existing key. Refresh the node on Android 13.
        if(n.getText()!=null && n.getText().length()==1)n.refresh();
        if(n.isVisibleToUser()) {
            Rect r=new Rect();
            n.getBoundsInScreen(r);
            if(!r.isEmpty()) {
                if(n.getText()!=null) controls.put(n.getText().toString(),r);
                if(n.getContentDescription()!=null) controls.put(n.getContentDescription().toString(),r);
            }
        }
        for(int i=0;i<n.getChildCount();i++)read(n.getChild(i));
    }
    private void scan() {
        controls.clear();
        for(AccessibilityWindowInfo w:ui.getWindows()) {
            if(w.getType()!=AccessibilityWindowInfo.TYPE_INPUT_METHOD)continue;
            AccessibilityNodeInfo node=w.getRoot();
            if(node!=null && "com.harshsinghalh.pixelboard.liquid".contentEquals(node.getPackageName()))read(node);
        }
    }
    private void waitFor(String name) {
        try {
            await(()->{scan();return controls.containsKey(name);},"Missing "+name);
        } catch(AssertionError e) { throw new AssertionError(e+" IME controls "+controls.keySet()); }
    }
    private void event(long start,int action,float x,float y,boolean synchronous) {
        MotionEvent e=MotionEvent.obtain(start,uptimeMillis(),action,x,y,0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        // Wait for each discrete touch. Keep motion samples within one swipe asynchronous.
        try { require(ui.injectInputEvent(e,synchronous),"Touch event refused"); }
        finally { e.recycle(); }
    }
    private void tap(String name) {
        Rect r=controls.get(name);
        if(r==null)r=controls.get(name.toUpperCase(Locale.ROOT));
        require(r!=null,"No control for "+name);
        long t=uptimeMillis();
        event(t,MotionEvent.ACTION_DOWN,r.centerX(),r.centerY(),true);
        sleep(12);
        event(t,MotionEvent.ACTION_UP,r.centerX(),r.centerY(),true);
        touches++;
    }
    private void swipe() {
        Rect start=controls.get(LISTENING),end=controls.get("On-device speech recognition");
        require(start!=null&&end!=null,"Missing Orb panel");
        float y=(start.bottom+end.top)*.5f, x=start.centerX();
        long t=uptimeMillis();
        event(t,MotionEvent.ACTION_DOWN,1.4f*x,y,false);
        for(int i=1;i<=3;i++) {
            sleep(28);
            event(t,MotionEvent.ACTION_MOVE,x*(1.4f-.25f*i),y,false);
        }
        event(t,MotionEvent.ACTION_UP,x*.6f,y,false);
        report("Swipe duration "+(uptimeMillis()-t)+" ms");
    }
    private void capture(String name) throws IOException {
        Bitmap screen=ui.takeScreenshot();
        require(screen!=null,"No screen capture");
        try(OutputStream out=getTargetContext().openFileOutput(name+".png",Context.MODE_PRIVATE)) {
            require(screen.compress(Bitmap.CompressFormat.PNG,100,out),"Screen capture failed");
        } finally { screen.recycle(); }
    }
    private void checkText(EditText field,String expected) {
        String[] observed={""};
        long end=uptimeMillis()+5000;
        do {
            runOnMainSync(()->observed[0]=field.getText().toString());
            if(observed[0].equals(expected))return;
            sleep(15);
        } while(uptimeMillis()<end);
        throw new AssertionError("After tap "+touches+" expected "+expected.length()+
                " characters, got "+observed[0].length());
    }
    private void backspace(EditText field,String before,int count) {
        for(int j=0;j<count;j++) {
            // Confirm each individual deletion in the editor across the IME process boundary.
            // Do not send retries if a tap is lost. Check the entire remaining string.
            tap("Delete");
            checkText(field,before.substring(0,before.length()-j-1));
            if(field==secret)report("Password fixture delete "+(j+1)+" confirmed");
            sleep(85);
        }
    }
    private void type(String text,int delay) {
        for(char c:text.toCharArray()) {
            tap(c==' '?"Space":String.valueOf(c));
            sleep(delay);
        }
    }
    private void focus(EditText field) {
        runOnMainSync(()->field.requestFocus());
        sleep(500);
    }
    private void report(String s) {
        Bundle b=new Bundle();
        b.putString(REPORT_KEY_STREAMRESULT,"\n"+s+"\n");
        sendStatus(1,b);
        Log.i("LiquidStress",s);
    }
    private void test() throws Exception {
        require(Build.MODEL.contains("sdk") || Build.HARDWARE.startsWith("ranchu"),"Disposable emulator only");
        ui=getUiAutomation();
        AccessibilityServiceInfo info=ui.getServiceInfo();
        info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        ui.setServiceInfo(info);
        Activity a=startActivitySync(new Intent(getTargetContext(),Editor.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->{
            LinearLayout form=(LinearLayout)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
            normal=(EditText)form.getChildAt(1);secret=(EditText)form.getChildAt(2);
        });
        sleep(1700);
        waitFor(MIC);
        report("Keyboard ready");
        sleep(1200);
        String message="Pixelboard liquid";
        type("pixelboard liquid",135);
        checkText(normal,message);
        sleep(400);
        capture("keyboard");
        tap(MIC);
        waitFor(LISTENING);
        sleep(3300);
        capture("listening");
        for(int i=1;i<=3;i++) {
            swipe();sleep(1150);
            capture("swipe"+i);
        }
        tap("Cancel");
        waitFor(MIC);
        checkText(normal,message);
        report("Displayed listening UI, swiped three times and cancelled");
        tap(MIC);
        waitFor(LISTENING);
        focus(secret);
        waitFor("Delete");
        require(!controls.containsKey(MIC)&&!controls.containsKey("Cancel"),"Dictation in password field");
        capture("password");
        type("test",65);
        checkText(secret,"test");
        backspace(secret,"test",4);
        checkText(secret,"");
        focus(normal);
        waitFor(MIC);
        checkText(normal,message);
        tap(MIC);
        waitFor(LISTENING);
        tap("Done");
        waitFor(MIC);
        checkText(normal,message);
        report("Password transition, return to ordinary input and silent Done passed");
        // Key centres are the same in upper and lower case. Assert case on committed text.
        tap("Space");
        checkText(normal,message+" ");
        waitFor("Space");
        String sample="the quick brown fox jumps over the lazy dog";
        int initial=touches;
        for(int i=0;i<12;i++) {
            type(sample,55);
            checkText(normal,message+" "+sample);
            backspace(normal,message+" "+sample,sample.length());
            checkText(normal,message+" ");
            report("Round "+(i+1)+" passed, "+(touches-initial)+" stress taps verified");
        }
        tap("?123"); waitFor("1");
        type("12345",60);checkText(normal,message+" 12345");
        tap("ABC");waitFor("?123");
        backspace(normal,message+" 12345",5);
        checkText(normal,message+" ");
        report("STRESS PASSED including symbol layout. Total taps "+touches);
    }

    @Override public void onStart() {
        Bundle results=new Bundle();
        try {
            test();
            finish(Activity.RESULT_OK,results);
        } catch(Throwable e) {
            try {capture("failure");}catch(Throwable ignored){}
            results.putString(REPORT_KEY_STREAMRESULT,Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED,results);
        }
    }
}

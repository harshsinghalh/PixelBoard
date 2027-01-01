package com.akshaykadam.pixelboard.extension.glass;

import android.app.KeyguardManager;
import android.content.SharedPreferences;
import android.graphics.*;
import android.inputmethodservice.InputMethodService;
import android.os.PowerManager;
import android.os.UserManager;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.Toast;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;

/** IME-window scoped. The normal microphone stays intact underneath the opt-in local button. */
final class VoiceDock implements Runnable, View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, SharedPreferences.OnSharedPreferenceChangeListener {
    private final InputMethodService ime;
    private final View root;
    private final SharedPreferences prefs;
    private final int micId;
    private final int[] at=new int[2], origin=new int[2];
    private boolean pending, disposed;
    private FrameLayout host;
    private View button;
    private OrbPanel panel;
    private Dictation session;
    private InputConnection editor;
    private EditorInfo field;
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (session == null) return;
            if (!current() || panel == null || !panel.isShown()) { close(); return; }
            panel.level(session.meter);
            root.postDelayed(this,50);
        }
    };

    VoiceDock(InputMethodService ime, View root) {
        this.ime=ime; this.root=root;
        prefs=GboardPatchesSettings.preferences(ime);
        micId=ime.getResources().getIdentifier("key_pos_header_power_key","id",ime.getPackageName());
        root.addOnAttachStateChangeListener(this);
        root.getViewTreeObserver().addOnGlobalLayoutListener(this);
        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    boolean owns(InputMethodService service, View view) { return ime==service && root==view && !disposed; }
    void schedule() {
        if (!disposed && !pending && (button!=null || prefs.getBoolean(GlassSettings.LOCAL,false)))
            pending=root.post(this);
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String name) {
        if (name==null || name.startsWith("liquid.")) schedule();
    }
    @Override public void onViewAttachedToWindow(View v) { schedule(); }
    @Override public void onViewDetachedFromWindow(View v) { dispose(); }
    @Override public void onGlobalLayout() { schedule(); }
    void dispose() {
        disposed=true;
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        root.removeCallbacks(this);
        root.removeOnAttachStateChangeListener(this);
        ViewTreeObserver tree=root.getViewTreeObserver();
        if (tree.isAlive()) tree.removeOnGlobalLayoutListener(this);
        removeButton();
    }
    private void removeButton() {
        close();
        if (button!=null && button.getParent()==host) host.removeView(button);
        button=null;
    }

    static boolean allowed(int type) {
        int kind=type & InputType.TYPE_MASK_CLASS, variant=type & InputType.TYPE_MASK_VARIATION;
        return kind==InputType.TYPE_CLASS_TEXT && variant!=InputType.TYPE_TEXT_VARIATION_PASSWORD
                && variant!=InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                && variant!=InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    }
    private boolean ready() {
        EditorInfo info=ime.getCurrentInputEditorInfo();
        return !disposed && ime.isInputViewShown() && root.isShown()
                && root.getWindowVisibility()==View.VISIBLE && info!=null && allowed(info.inputType)
                && prefs.getBoolean(GlassSettings.LOCAL,false)
                && ime.getSystemService(UserManager.class).isUserUnlocked()
                && !ime.getSystemService(KeyguardManager.class).isDeviceLocked();
    }
    private boolean current() {
        return session!=null && editor!=null && field==ime.getCurrentInputEditorInfo()
                && editor==ime.getCurrentInputConnection() && ready() && GlassSettings.permitted(ime)
                && ime.getSystemService(PowerManager.class).isInteractive();
    }

    @Override public void run() {
        pending=false;
        if (disposed) return;
        try {
            if (!ready()) { removeButton(); return; }
            if (session!=null && !current()) close();
            View content=root.findViewById(android.R.id.content);
            if (host==null) host=content instanceof FrameLayout ? (FrameLayout)content :
                    root instanceof FrameLayout ? (FrameLayout)root : null;
            if (host==null) return;
            View mic=micId==0?null:visible(root,micId);
            if (session!=null) {
                if (mic!=null) align(panel,base(mic));
                return;
            }
            if (mic==null) { removeButton(); return; }
            if (button==null) {
                button=new View(ime) {
                    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override protected void onDraw(Canvas c) {
                        float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.85f;
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(isPressed()?0xff767e96:0xff17172c);
                        c.drawCircle(x,y,r,p);
                        p.setStrokeCap(Paint.Cap.ROUND);
                        p.setStrokeWidth(r*.105f);
                        p.setColor(Color.WHITE);
                        for (int i=-2;i<=2;i++) {
                            float h=r*(i==0?.5f:Math.abs(i)==1?.32f:.14f);
                            c.drawLine(x+i*r*.22f,y-h,x+i*r*.22f,y+h,p);
                        }
                    }
                };
                button.setContentDescription("Dictate offline with TinyASR");
                button.setOnClickListener(v->begin());
                host.addView(button,new FrameLayout.LayoutParams(1,1,Gravity.LEFT|Gravity.TOP));
            }
            align(button,mic);
        } catch (RuntimeException | LinkageError e) {
            removeButton();
            android.util.Log.w("PixelBoard","Local microphone unavailable",e);
        }
    }

    private View visible(View v, int id) {
        if (v==panel || v==button || v.getVisibility()!=View.VISIBLE) return null;
        if (v.getId()==id && v.getWidth()>0 && v.getHeight()>0 && v.isShown()) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for (int i=g.getChildCount()-1;i>=0;i--) {
                View result=visible(g.getChildAt(i),id);
                if (result!=null) return result;
            }
        }
        return null;
    }
    private View base(View v) {
        for (View p=v;p!=null;p=p.getParent() instanceof View?(View)p.getParent():null) {
            if (p.getTag() instanceof String && ((String)p.getTag()).startsWith(".keyboard-base-area")
                    && p.getHeight()>v.getHeight()*2) return p;
        }
        View input=root.findViewById(ime.getResources().getIdentifier("input","id","android"));
        return input!=null && input.getHeight()>v.getHeight()*2 ? input : host;
    }
    private void align(View overlay, View anchor) {
        anchor.getLocationInWindow(at);
        host.getLocationInWindow(origin);
        int x=at[0]-origin[0]-host.getPaddingLeft(),y=at[1]-origin[1]-host.getPaddingTop();
        int w=anchor.getWidth(),h=anchor.getHeight();
        if (overlay==panel && anchor==host) {
            button.getLocationInWindow(at);
            y=Math.max(0,at[1]-origin[1]-host.getPaddingTop());
            h=host.getHeight()-y;
        }
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)overlay.getLayoutParams();
        if (lp.width!=w || lp.height!=h || lp.leftMargin!=x || lp.topMargin!=y) {
            lp.width=w; lp.height=h; lp.leftMargin=x; lp.topMargin=y;
            overlay.setLayoutParams(lp);
        }
    }

    private void begin() {
        if (session!=null || !ready()) return;
        if (!GlassSettings.permitted(ime)) {
            message("Enable microphone access in PixelBoard settings.");
            return;
        }
        editor=ime.getCurrentInputConnection();
        field=ime.getCurrentInputEditorInfo();
        if (editor==null) return;
        View mic=visible(root,micId);
        if (mic==null) { close(); return; }
        String lang=GlassSettings.language(prefs);
        try {
            panel=new OrbPanel(ime,lang,prefs.getBoolean(GlassSettings.ORB,true),
                    this::close, () -> {
                        if (session!=null) { panel.finishing(); session.finish(); }
                    });
            host.addView(panel,new FrameLayout.LayoutParams(1,1,Gravity.LEFT|Gravity.TOP));
            align(panel,base(mic));
            button.setVisibility(View.INVISIBLE);
            // Inspect one preceding character only for spacing, never send editor text to the model.
            CharSequence before=editor.getTextBeforeCursor(1,0);
            boolean space=before!=null && before.length()>0 && !Character.isWhitespace(before.charAt(0));
            session=new Dictation(ime,lang,space,new Dictation.Listener() {
                boolean wrote;
                @Override public void listening() { if (current()) panel.listening(); else close(); }
                @Override public void words(String commit,String interim) {
                    if (!current()) { close(); return; }
                    if (!commit.isEmpty()) {
                        if (!editor.commitText(commit,1)) { close(); message("Text field unavailable."); return; }
                        wrote=true;
                    }
                    panel.preview(interim);
                }
                @Override public void ended(String error) {
                    boolean show=current();
                    close();
                    if (show && (error!=null || !wrote)) message(error!=null?error:"No speech detected.");
                }
            });
            session.start();
            root.post(watchdog);
        } catch (RuntimeException | LinkageError e) {
            close();
            message("Offline dictation could not start.");
        }
    }

    private void message(String text) { Toast.makeText(ime,text,Toast.LENGTH_SHORT).show(); }
    private void close() {
        root.removeCallbacks(watchdog);
        if (session!=null) session.cancel();
        session=null;
        editor=null; field=null;
        if (panel!=null) {
            OrbPanel old=panel; panel=null;
            if (old.getParent()==host) host.removeView(old);
            old.dispose();
        }
        if (button!=null) button.setVisibility(View.VISIBLE);
    }
}

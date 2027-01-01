package com.akshaykadam.pixelboard.extension.glass;

import android.app.KeyguardManager;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.PowerManager;
import android.os.UserManager;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.Toast;

/** One opt-in offline route per IME window. Never intercept the host microphone. */
final class VoiceDock implements Runnable, View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, SharedPreferences.OnSharedPreferenceChangeListener {
    private final InputMethodService ime;
    private final View root;
    private final SharedPreferences prefs;
    private boolean pending, disposed;
    private FrameLayout host;
    private int nativeTop;
    private VoiceBar button;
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

    VoiceDock(InputMethodService ime, View root, SharedPreferences preferences) {
        this.ime=ime; this.root=root;
        prefs=preferences;
        root.addOnAttachStateChangeListener(this);
        root.getViewTreeObserver().addOnGlobalLayoutListener(this);
        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    boolean owns(InputMethodService service, View view) { return ime==service && root==view && !disposed; }
    void schedule() {
        if (!disposed && !pending)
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
        if (button!=null) button.detach();
        button=null;
        host=null;
    }

    static boolean allowed(int type) {
        int kind=type & InputType.TYPE_MASK_CLASS, variant=type & InputType.TYPE_MASK_VARIATION;
        return kind==InputType.TYPE_CLASS_TEXT && variant!=InputType.TYPE_TEXT_VARIATION_PASSWORD
                && variant!=InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                && variant!=InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    }
    private boolean ready() {
        EditorInfo info=ime.getCurrentInputEditorInfo();
        return android.os.Build.VERSION.SDK_INT>=29 && !disposed && ime.isInputViewShown() && !ime.isFullscreenMode() && root.isShown()
                && root.getWindowVisibility()==View.VISIBLE && info!=null && allowed(info.inputType)
                && prefs.getBoolean(GlassOptions.LOCAL,false)
                && ime.getSystemService(UserManager.class).isUserUnlocked()
                && !ime.getSystemService(KeyguardManager.class).isDeviceLocked();
    }
    private boolean current() {
        return session!=null && button!=null && button.attachedTo(host) && editor!=null && field==ime.getCurrentInputEditorInfo()
                && editor==ime.getCurrentInputConnection() && ready() && GlassOptions.permitted(ime)
                && ime.getSystemService(PowerManager.class).isInteractive();
    }

    void includeTouchArea(InputMethodService.Insets insets) {
        if (insets==null) return;
        int visible=insets.visibleTopInsets, content=insets.contentTopInsets;
        nativeTop=visible>0 && content>0 ? Math.min(visible,content) : Math.max(visible,content);
        if (button!=null && button.attachedTo(host)) button.includeTouchArea(insets,panel);
    }

    @Override public void run() {
        pending=false;
        if (disposed) return;
        try {
            if (!prefs.getBoolean(GlassOptions.LOCAL,false)) { dispose(); return; }
            if (!ready() || !GlassOptions.permitted(ime)) { removeButton(); return; }
            if (session!=null && !current()) close();
            View frame=root.findViewById(android.R.id.inputArea);
            if (!(frame instanceof FrameLayout) || !frame.isShown()) { removeButton();return; }
            if (host!=frame || (button!=null && !button.attachedTo(host))) removeButton();
            host=(FrameLayout)frame;
            if (button==null) button=new VoiceBar(ime,this::begin);
            button.language(GlassOptions.language(prefs));
            if (!button.attach(host,nativeTop,panel)) removeButton();
        } catch (RuntimeException | LinkageError e) {
            removeButton();
            android.util.Log.w("PixelBoard","Local microphone unavailable",e);
        }
    }

    private void begin() {
        if (session!=null || !ready() || button==null || !button.attachedTo(host)) return;
        if (!GlassOptions.permitted(ime)) {
            message("Enable microphone access in PixelBoard settings.");
            return;
        }
        editor=ime.getCurrentInputConnection();
        field=ime.getCurrentInputEditorInfo();
        if (editor==null) return;
        String lang=GlassOptions.language(prefs);
        try {
            panel=new OrbPanel(ime,lang,prefs.getBoolean(GlassOptions.ORB,false),
                    this::close, () -> {
                        if (session!=null) { panel.finishing(); session.finish(); }
                    });
            host.addView(panel,button.panelLayout());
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
                        try {
                            if (!editor.commitText(commit,1)) { close(); message("Text field unavailable."); return; }
                        } catch (RuntimeException disconnected) { close(); return; }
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

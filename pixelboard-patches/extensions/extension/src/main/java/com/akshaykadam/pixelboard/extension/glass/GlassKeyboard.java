package com.akshaykadam.pixelboard.extension.glass;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.inputmethodservice.InputMethodService;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/** Hooks use existing PixelBoard callbacks only. The host keeps gesture handling and key geometry. */
public final class GlassKeyboard {
    private GlassKeyboard() {}
    private static final Map<View, Board> boards = new WeakHashMap<>();
    private static WeakReference<VoiceDock> dock = new WeakReference<>(null);

    private static WeakReference<android.content.Context> owner = new WeakReference<>(null);
    private static SharedPreferences options;
    private static SharedPreferences prefs(View v) {
        android.content.Context app=v.getContext().getApplicationContext();
        if (options==null || owner.get()!=app) {
            options=GboardPatchesSettings.preferences(v.getContext());
            owner=new WeakReference<>(app);
        }
        return options;
    }

    public static void bind(InputMethodService ime, InputMethodService.Insets insets) {
        try {
            if (ime == null || ime.getWindow() == null || ime.getWindow().getWindow() == null) return;
            View root = ime.getWindow().getWindow().peekDecorView();
            if (root == null || !root.isAttachedToWindow()) return;
            VoiceDock current = dock.get();
            SharedPreferences p=prefs(root);
            if (!p.getBoolean(GlassOptions.LOCAL,false)) {
                if (current!=null) { current.schedule(); }
                return;
            }
            if (current == null || !current.owns(ime,root)) {
                if (current != null) current.dispose();
                current = new VoiceDock(ime,root,p);
                dock = new WeakReference<>(current);
            }
            current.includeTouchArea(insets);
            current.schedule();
        } catch (RuntimeException | LinkageError e) { Log.w("PixelBoard","Voice dock unavailable",e); }
    }

    public static void layout(View keyboard) {
        try {
            if (!(keyboard instanceof ViewGroup)) return;
            Board b = boards.get(keyboard);
            if (b == null && !prefs(keyboard).getBoolean(GlassOptions.GLASS,false)) return;
            if (b == null) {
                b = new Board((ViewGroup) keyboard);
                boards.put(keyboard,b);
            }
            b.schedule();
            VoiceDock current = dock.get();
            if (current != null) current.schedule();
        } catch (RuntimeException | LinkageError e) { Log.w("PixelBoard","Glass unavailable", e); }
    }

    private static final class Original {
        Drawable background;
        ColorStateList colors;
        ColorStateList applied;
    }

    private static final class Board implements Runnable, View.OnAttachStateChangeListener,
            SharedPreferences.OnSharedPreferenceChangeListener {
        final WeakReference<ViewGroup> view;
        final SharedPreferences prefs;
        final WeakHashMap<View, Original> originals = new WeakHashMap<>();
        boolean pending;
        GlassSurface surface;
        Board(ViewGroup v) {
            view = new WeakReference<>(v);
            prefs = GlassKeyboard.prefs(v);
            v.addOnAttachStateChangeListener(this);
            if (v.isAttachedToWindow()) onViewAttachedToWindow(v);
        }
        @Override public void onViewAttachedToWindow(View v) {
            prefs.registerOnSharedPreferenceChangeListener(this);
            schedule();
        }
        @Override public void onViewDetachedFromWindow(View v) {
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            v.removeCallbacks(this);
            pending = false;
            restore();
        }
        @Override public void onSharedPreferenceChanged(SharedPreferences p, String k) {
            if (k == null || k.startsWith("liquid.")) { surface=null; schedule(); }
        }
        void schedule() {
            View v=view.get();
            if (v != null && v.isAttachedToWindow() && !pending) pending=v.post(this);
        }
        @Override public void run() {
            pending=false;
            ViewGroup v=view.get();
            if (v==null || !v.isAttachedToWindow() || v.getWidth()<=0 || v.getHeight()<=0) return;
            try {
                if (!prefs.getBoolean(GlassSettings.GLASS,false)) { restore(); return; }
                if (surface==null || surface.width!=v.getWidth() || surface.height!=v.getHeight()) {
                    surface=new GlassSurface(v,prefs);
                }
                // Toolbar, emoji and custom action panels retain their own backgrounds.
                if (isHeader(v) || !hasKeys(v)) { restore(); return; }
                Drawable previous = v.getBackground();
                if (!(previous instanceof GlassSurface.Deck)
                        || ((GlassSurface.Deck)previous).surface!=surface)
                    replace(v,new GlassSurface.Deck(surface));
                keycaps(v,0,0);
            } catch (RuntimeException | LinkageError e) {
                restore();
                Log.w("PixelBoard","Using original keycaps",e);
            }
        }
        private static boolean isHeader(View v) {
            while (v!=null) {
                if ("keyboard_header_view_holder".equals(name(v))) return true;
                if (!(v.getParent() instanceof View)) break;
                v=(View)v.getParent();
            }
            return false;
        }
        private static boolean hasKeys(View v) {
            if (v.getClass().getName().endsWith(".SoftKeyView")) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g=(ViewGroup)v;
                for (int i=0;i<g.getChildCount();i++) if (hasKeys(g.getChildAt(i))) return true;
            }
            return false;
        }
        private static String name(View v) {
            if (v.getId()==View.NO_ID) return "";
            try { return v.getResources().getResourceEntryName(v.getId()); }
            catch (android.content.res.Resources.NotFoundException ignored) { return ""; }
        }
        private static final class Clear extends android.graphics.drawable.ColorDrawable {
            Clear() {super(android.graphics.Color.TRANSPARENT);}
        }
        // Offset letters (A and L) and the action key have a wider touch target
        // than their visible background. Put glass on the face inside that target.
        private static View face(View v,int minWidth,int minHeight) {
            if(v instanceof ViewGroup) {
                ViewGroup group=(ViewGroup)v;
                for(int i=0;i<group.getChildCount();i++) {
                    View child=group.getChildAt(i);
                    if(child.getVisibility()!=View.VISIBLE || child.getWidth()<minWidth
                            || child.getHeight()<minHeight)continue;
                    View nested=face(child,minWidth,minHeight);
                    if(nested!=null)return nested;
                }
            }
            return v.getBackground()==null || v.getBackground() instanceof Clear ? null : v;
        }
        private void keycaps(View v,int x,int y) {
            if (v.getVisibility()==View.GONE || v.getWidth()==0 || v.getHeight()==0) return;
            if (v.getClass().getName().endsWith(".SoftKeyView")) {
                String id=name(v);
                boolean action="key_pos_ime_action".equals(id) || id.endsWith("_enter");
                View key=face(v,v.getWidth()/2,v.getHeight()/2);
                if(key==null)key=v;
                for(View child=key;child!=v;child=(View)child.getParent()) {
                    x+=child.getLeft(); y+=child.getTop();
                    View parent=(View)child.getParent();
                    if(parent.getBackground()!=null && !(parent.getBackground() instanceof Clear))
                        replace(parent,new Clear());
                }
                Drawable bg=key.getBackground();
                if (!(bg instanceof GlassSurface.Key)
                        || !((GlassSurface.Key)bg).matches(surface,x,y,action))
                    replace(key,new GlassSurface.Key(surface,x,y,action));
                styleContent(v);
                return;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g=(ViewGroup)v;
                for (int i=0;i<g.getChildCount();i++) {
                    View child=g.getChildAt(i);
                    keycaps(child,x+child.getLeft(),y+child.getTop());
                }
            }
        }
        private void styleContent(View v) {
            if (v instanceof TextView || v instanceof ImageView) {
                boolean text=v instanceof TextView;
                ColorStateList now=text ? ((TextView)v).getTextColors() : ((ImageView)v).getImageTintList();
                Original o=originals.computeIfAbsent(v,k->new Original());
                if (now!=o.applied) o.colors=now;
                if (now==null || now.getDefaultColor()!=surface.ink) {
                    o.applied=ColorStateList.valueOf(surface.ink);
                    if (text) ((TextView)v).setTextColor(o.applied);
                    else ((ImageView)v).setImageTintList(o.applied);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g=(ViewGroup)v;
                for (int i=0;i<g.getChildCount();i++) styleContent(g.getChildAt(i));
            }
        }
        private void replace(View v, Drawable next) {
            Drawable before=v.getBackground();
            Original o=originals.computeIfAbsent(v,k->new Original());
            if (!(before instanceof GlassSurface.Key || before instanceof GlassSurface.Deck || before instanceof Clear))
                o.background=before;
            setPreservingPadding(v,next);
        }
        private static void setPreservingPadding(View v, Drawable bg) {
            int l=v.getPaddingLeft(), t=v.getPaddingTop(), r=v.getPaddingRight(), b=v.getPaddingBottom();
            v.setBackground(bg);
            if (l!=v.getPaddingLeft() || t!=v.getPaddingTop() || r!=v.getPaddingRight()
                    || b!=v.getPaddingBottom()) v.setPadding(l,t,r,b);
        }
        void restore() {
            for (Map.Entry<View,Original> entry:originals.entrySet()) {
                View v=entry.getKey(); Original o=entry.getValue();
                if (v==null) continue;
                if (v.getBackground() instanceof GlassSurface.Key || v.getBackground() instanceof GlassSurface.Deck || v.getBackground() instanceof Clear)
                    setPreservingPadding(v,o.background);
                if (o.applied==null) continue;
                if (v instanceof TextView && ((TextView)v).getTextColors()==o.applied && o.colors!=null)
                    ((TextView)v).setTextColor(o.colors);
                if (v instanceof ImageView && ((ImageView)v).getImageTintList()==o.applied)
                    ((ImageView)v).setImageTintList(o.colors);
            }
            originals.clear();
            surface=null;
        }
    }
}

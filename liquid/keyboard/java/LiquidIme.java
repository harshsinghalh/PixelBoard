package com.akshaykadam.pixelboard.extension.glass;

import android.content.*;
import android.graphics.*;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;

/** Independently installable IME for exercising the same keycap, voice and Orb implementations. */
public final class LiquidIme extends InputMethodService {
    private SharedPreferences prefs;
    private Board board;
    private VoiceDock dock;
    private boolean shift, caps, numeric, symbols, more;
    private long lastShift;
    private int type;

    @Override public boolean onEvaluateFullscreenMode() { return false; }
    @Override public View onCreateInputView() {
        prefs=getSharedPreferences("liquid",MODE_PRIVATE);
        board=new Board();
        return board;
    }
    @Override public void onStartInputView(EditorInfo info,boolean restart) {
        super.onStartInputView(info,restart);
        if(board==null) return;
        type=info.inputType;
        int cls=type & InputType.TYPE_MASK_CLASS;
        numeric=cls==InputType.TYPE_CLASS_NUMBER || cls==InputType.TYPE_CLASS_DATETIME
                || cls==InputType.TYPE_CLASS_PHONE;
        shift=!numeric && (type&(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_CAP_WORDS
                |InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS))!=0;
        caps=!numeric && (type&InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)!=0;
        symbols=numeric; more=false; lastShift=0;
        board.build();
        if(dock!=null) dock.dispose();
        View root=getWindow().getWindow().getDecorView();
        dock=new VoiceDock(this,root,prefs);
        board.post(()->{if(dock!=null)dock.schedule();});
    }
    @Override public void onFinishInputView(boolean finishingInput) {
        if(dock!=null) { dock.dispose(); dock=null; }
        if(board!=null) board.stopRepeat();
        super.onFinishInputView(finishingInput);
    }
    @Override public void onDestroy() {
        if(dock!=null) dock.dispose();
        if(board!=null) board.stopRepeat();
        super.onDestroy();
    }
    private void setup() {
        startActivity(new Intent(this,LiquidSetup.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    private void picker() { getSystemService(InputMethodManager.class).showInputMethodPicker(); }
    private void erase() {
        InputConnection ic=getCurrentInputConnection();
        if(ic==null)return;
        CharSequence selected=ic.getSelectedText(0);
        if(selected!=null&&selected.length()>0) ic.commitText("",1);
        else if(!ic.deleteSurroundingTextInCodePoints(1,0)) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
    }
    private void key(String value) {
        InputConnection ic=getCurrentInputConnection();
        if(ic==null)return;
        switch(value) {
            case "⌫": erase();return;
            case "⇧":
                long now=android.os.SystemClock.uptimeMillis();
                if(caps) {caps=false;shift=false;lastShift=0;}
                else if(now-lastShift<380 && lastShift>0) {caps=shift=true;lastShift=0;}
                else {shift=!shift;lastShift=now;}
                board.casing();return;
            case "↵":
                if(!sendDefaultEditorAction(true)) sendKeyChar('\n');
                return;
            case "?123": case "ABC":
                symbols=!symbols;more=false;board.build();return;
            case "#+=": case "123":
                more=!more;board.build();return;
            case "English": value=" ";break;
            default:
                if(!symbols && (caps||shift))value=value.toUpperCase(Locale.ROOT);
        }
        ic.commitText(value,1);
        lastShift=0;
        if(!caps && shift) {shift=false;board.casing();}
    }
    private final class Board extends LinearLayout {
        final ArrayList<Cap> keys=new ArrayList<>();
        final int[] offset=new int[2];
        final int[] anchor=new int[2];
        GlassSurface surface;
        LinearLayout row;
        int keyHeight;
        int textColor;
        private boolean repeating;
        private final Runnable deleteAgain=new Runnable(){
            public void run() { if(repeating) {erase();postDelayed(this,80);} }
        };
        Board() {
            super(LiquidIme.this);
            setOrientation(VERTICAL);
            setLayoutDirection(LAYOUT_DIRECTION_LTR);
            setTag(".keyboard-base-area");
            setPadding(dp(4),dp(2),dp(4),dp(5));
        }
        int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
        void stopRepeat(){repeating=false;removeCallbacks(deleteAgain);}
        void build() {
            stopRepeat();
            removeAllViews();keys.clear();
            surface=null;
            boolean dark=prefs.getBoolean(GlassOptions.BLACK,false);
            boolean sky=!dark&&"sky".equals(prefs.getString(GlassOptions.MODE,"aurora"));
            textColor=dark?Color.WHITE:sky?0xff111322:0xffeef1ff;
            int screen=getResources().getConfiguration().screenHeightDp;
            keyHeight=Math.max(36,Math.min(54,(screen-130)/5));
            row=new LinearLayout(getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            addView(row,new LayoutParams(-1,dp(46)));
            tool("⌨", "Choose keyboard",50,0,LiquidIme.this::picker);
            boolean speech=VoiceDock.allowed(type);
            boolean on=prefs.getBoolean(GlassOptions.LOCAL,false);
            String name=speech&&on?"TinyASR  ·  "+GlassOptions.language(prefs).toUpperCase(Locale.ROOT):
                    "PixelBoard Liquid";
            tool(name,"Open keyboard settings",0,1,LiquidIme.this::setup);
            tool("⚙", "Settings",48,0,LiquidIme.this::setup);
            if(speech) {
                TextView mic=tool("◉","Voice typing settings",46,0,LiquidIme.this::setup);
                mic.setId(getResources().getIdentifier("key_pos_header_power_key","id",getContext().getPackageName()));
            }
            if(numeric) {
                for(String line:new String[]{"123","456","789"}) {line();letters(line);}
                line();add(".",1);add("0",1);add("⌫",1);add("↵",1);
            } else if(symbols) {
                line();letters(more?"~`|•√π÷×¶∆":"1234567890");
                line();letters(more?"£¢€¥^°={}\\":"@#$%&-+()");
                line();add(more?"123":"#+=",1.5f);letters(more?"[]<>_©®":"*!?/:;\"");add("⌫",1.5f);
                bottom("ABC");
            } else {
                line();letters("qwertyuiop");
                line();gap(.5f);letters("asdfghjkl");gap(.5f);
                line();add("⇧",1.5f);letters("zxcvbnm");add("⌫",1.5f);
                bottom("?123");
            }
            casing();
            requestLayout();
        }
        private void bottom(String mode){line();add(mode,1.5f);add(",",1);add("English",5);add(".",1);add("↵",1.5f);}
        private void gap(float units){row.addView(new View(getContext()),new LayoutParams(0,-1,units));}
        private void line(){row=new LinearLayout(getContext());addView(row,new LayoutParams(-1,dp(keyHeight)));}
        private void letters(String line){for(int i=0;i<line.length();i++)add(line.substring(i,i+1),1);}
        private TextView tool(String title,String description,int width,int weight,Runnable tap) {
            TextView v=new TextView(getContext());
            v.setText(title);v.setGravity(Gravity.CENTER);v.setTextColor(textColor);
            v.setTextSize(weight>0?14:23);v.setSingleLine(true);
            v.setTypeface(Typeface.create("sans-serif-medium",0));
            v.setContentDescription(description);
            v.setOnClickListener(x->tap.run());
            row.addView(v,new LayoutParams(dp(width),-1,weight));
            return v;
        }
        private void add(String value,float units) {
            Cap cap=new Cap(value);
            keys.add(cap);
            row.addView(cap,new LayoutParams(0,-1,units));
        }
        void casing(){
            for(Cap c:keys) {
                String s=c.code;
                if("⇧".equals(s)) c.setText(caps?"⇪":shift?"⬆":"⇧");
                else c.setText(!symbols&&s.length()==1&&shift?s.toUpperCase(Locale.ROOT):s);
            }
        }
        @Override protected void onLayout(boolean changed,int a,int b,int d,int e) {
            super.onLayout(changed,a,b,d,e);
            if(getWidth()<1||getHeight()<1)return;
            if(!changed && surface!=null)return;
            surface=new GlassSurface(this,prefs);
            setBackground(new GlassSurface.Deck(surface));
            getLocationInWindow(anchor);
            for(Cap c:keys) {
                c.getLocationInWindow(offset);
                c.setBackground(new GlassSurface.Key(surface,offset[0]-anchor[0],offset[1]-anchor[1],"↵".equals(c.code)));
            }
            if(dock!=null)dock.schedule();
        }
        final class Cap extends TextView {
            final String code;
            Cap(String s) {
                super(LiquidIme.this);
                code=s;setTextColor(textColor);setGravity(Gravity.CENTER);
                setTextSize(s.length()>1?14:21);setSingleLine(true);setIncludeFontPadding(false);
                setOnClickListener(v->{performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);key(s);});
                if("English".equals(s)) {
                    setContentDescription("Space");
                    setOnLongClickListener(v->{picker();return true;});
                }
                if("⌫".equals(s)) {
                    setContentDescription("Delete");
                    setOnLongClickListener(v->{repeating=true;deleteAgain.run();return true;});
                }
                if("↵".equals(s))setContentDescription("Enter");
                if("⇧".equals(s))setContentDescription("Shift");
                if(",".equals(s))setOnLongClickListener(v->{key("'");return true;});
            }
            @Override public boolean onTouchEvent(MotionEvent event) {
                if(event.getActionMasked()==MotionEvent.ACTION_UP || event.getActionMasked()==MotionEvent.ACTION_CANCEL)
                    stopRepeat();
                return super.onTouchEvent(event);
            }
        }
    }
}

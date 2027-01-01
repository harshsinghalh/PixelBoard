package com.akshaykadam.pixelboard.extension.glass;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.Arrays;
import static com.akshaykadam.pixelboard.extension.glass.GlassOptions.*;

public final class LiquidSetup extends Activity {
    private SharedPreferences prefs;
    private LinearLayout content;
    private ScrollView scroll;
    private int d(int dp) { return Math.round(dp*getResources().getDisplayMetrics().density); }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs=getSharedPreferences("liquid",MODE_PRIVATE);
        scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff0a0b15);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((view,insets)->{
            view.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());
            return insets;
        });
        content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(d(20),d(22),d(20),d(24));
        scroll.addView(content);
        setContentView(scroll);
    }
    @Override protected void onResume() {
        super.onResume();
        if(!permitted(this))prefs.edit().putBoolean(LOCAL,false).apply();
        build();
    }
    private void build() {
        int saved=scroll.getScrollY();
        content.removeAllViews();
        text("PixelBoard Liquid",30,0xfff6f6ff);
        text("Keyboard preview  ·  English QWERTY",15,0xffbfc1da);
        InputMethodManager imm=getSystemService(InputMethodManager.class);
        boolean enabled=false;
        for(InputMethodInfo ime:imm.getEnabledInputMethodList())
            if(getPackageName().equals(ime.getPackageName())) enabled=true;
        if(!enabled) action("1   Enable PixelBoard Liquid",true,v->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        action(enabled?"Choose keyboard":"2   Choose keyboard",enabled,v->imm.showInputMethodPicker());
        EditText sample=new EditText(this);
        sample.setTextSize(17);
        sample.setTextColor(0xffeef1ff);
        sample.setHintTextColor(0xffb9bcd3);
        sample.setHint("Try typing here");
        sample.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        sample.setSaveEnabled(false);sample.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        block(sample,false);
        heading("Key appearance");
        choice("Glass palette",MODE,new String[]{"aurora","sky"},
                new String[]{"Midnight Aurora","Light Sky"},"aurora");
        toggle("Pitch Black AMOLED",BLACK,false);
        toggle("Reduce transparency",SOLID,false);
        choice("Key motion",MOTION,MOTIONS,MOTIONS,"Normal");
        heading("On-device voice typing");
        toggle("TinyASR offline dictation",LOCAL,false);
        choice("Language",LANG,LANGUAGES,NAMES,"en");
        toggle("Cosmos Orb",ORB,true);
        text("Tap the waveform above the keys to start. Swipe the Orb to change scenes. Done inserts the last phrase. Cancel drops unfinished speech.",15,0xffbfc1da);
        text("This independent preview uses the PixelBoard Liquid extension. It can be installed alongside PixelBoard 1.4.3. No network access or recording history.",14,0xffa0a4be);
        scroll.post(()->scroll.scrollTo(0,saved));
    }
    private void heading(String s) {
        TextView t=text(s,18,0xffced3ff);
        t.setPadding(0,d(22),0,d(4));
    }
    private TextView text(String s,int size,int color) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(size>=18)t.setTypeface(Typeface.create("sans-serif-medium",0));
        t.setPadding(0,d(6),0,d(8));content.addView(t);
        return t;
    }
    private void block(TextView view,boolean primary) {
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                primary?new int[]{0xffdbdeff,0xffacbaff}:new int[]{0xff20233c,0xff15162b});
        bg.setStroke(d(1),primary?0x80ffffff:0x33b3b9f5);
        bg.setCornerRadius(d(20)); view.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=d(7);
        view.setMinHeight(d(52));
        view.setPadding(d(16),d(12),d(16),d(12));
        view.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        content.addView(view,lp);
    }
    private void action(String s,boolean primary,View.OnClickListener tap) {
        Button t=new Button(this);
        t.setText(s); t.setAllCaps(false);t.setTextSize(16);
        t.setTextColor(primary?0xff131430:0xffeef1ff);
        t.setOnClickListener(tap);
        block(t,primary);
    }
    private void choice(String label,String key,String[] values,String[] labels,String def) {
        int index=Math.max(0,Arrays.asList(values).indexOf(prefs.getString(key,def)));
        action(label+"   ·   "+labels[index],false,v->new AlertDialog.Builder(this).setTitle(label)
                .setSingleChoiceItems(labels,index,(dialog,which)->{
                    prefs.edit().putString(key,values[which]).apply();dialog.dismiss();build();
                }).setNegativeButton("Cancel",null).show());
    }
    private void toggle(String s,String key,boolean def) {
        Switch t=new Switch(this);t.setText(s);t.setTextSize(16);t.setTextColor(0xffeef1ff);
        t.setSwitchPadding(d(6));
        t.setChecked(prefs.getBoolean(key,def));
        t.setOnCheckedChangeListener((button,on)->{
            if(on&&LOCAL.equals(key)&&!permitted(this)) {
                button.setChecked(false);
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},22);
            } else prefs.edit().putBoolean(key,on).apply();
        });
        block(t,false);
    }
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(req,permissions,result);
        if(req==22) {
            boolean ok=permitted(this);
            prefs.edit().putBoolean(LOCAL,ok).apply();
            if(!ok)Toast.makeText(this,"Allow microphone access for offline voice typing.",Toast.LENGTH_SHORT).show();
            build();
        }
    }
}

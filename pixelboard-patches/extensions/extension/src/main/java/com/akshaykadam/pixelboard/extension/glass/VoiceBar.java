package com.akshaykadam.pixelboard.extension.glass;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.inputmethodservice.InputMethodService;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** A separate row inside Android's IME frame. The native toolbar keeps its own hit targets. */
final class VoiceBar extends TextView {
    private View keyboard;
    private int top;
    private boolean reserved;
    private View base;
    private final int height;
    private final int[] xy=new int[2];
    private final Paint wave=new Paint(Paint.ANTI_ALIAS_FLAG);
    private String language;

    VoiceBar(Context context,Runnable start) {
        super(context);
        height=dp(44);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setGravity(Gravity.CENTER);
        setSingleLine(true);
        setTextSize(14);
        setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        setTextColor(0xffe8f7f5);
        setPadding(dp(28),0,0,0);
        wave.setStrokeWidth(dp(2));
        wave.setColor(0xff43e4cc);
        wave.setStrokeCap(Paint.Cap.ROUND);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff111416,0xff1d2728,0xff111416});
        setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x553addbf),bg,null));
        setOnClickListener(v->start.run());
    }

    private int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    void language(String lang) {
        if(lang.equals(language))return;
        language=lang;
        setText("TinyASR  ·  "+lang.toUpperCase(Locale.ROOT)+"  ·  Offline");
        setContentDescription("Dictate offline with TinyASR, "+lang);
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getLayout()==null || getLayout().getLineCount()==0) return;
        float x=getPaddingLeft()+getLayout().getLineLeft(0)-dp(17),y=getHeight()*.5f;
        for(int i=-2;i<=2;i++) {
            int h=dp(10-3*Math.abs(i));
            canvas.drawLine(x+i*dp(4),y-h,x+i*dp(4),y+h,wave);
        }
    }
    boolean attachedTo(FrameLayout frame) {
        return frame!=null && getParent()==frame && keyboard!=null && keyboard.getParent()==frame;
    }
    private View findBase(View v) {
        Object tag=v.getTag();
        if(tag instanceof String && (tag.equals(".keyboard-base-area")
                || ((String)tag).startsWith(".keyboard-base-area."))) return v;
        if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) {
                View found=findBase(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }

    boolean attach(FrameLayout frame) {return attach(frame,0,null);}
    boolean attach(FrameLayout frame,int nativeTop,View panel) {
        if(!attachedTo(frame)) {
            detach();
            if(frame==null || frame.getChildCount()!=1)return false;
            View input=frame.getChildAt(0);
            if(!(input.getLayoutParams() instanceof FrameLayout.LayoutParams))return false;
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)input.getLayoutParams();
            if(lp.topMargin<0 || input.getVisibility()!=VISIBLE)return false;
            keyboard=input;
            top=lp.topMargin;
            base=findBase(input);
        }
        // PixelBoard uses a full-height transparent IME window. The upper part belongs
        // to the editor. Anchor to the native insets and never shrink the keyboard.
        frame.getLocationInWindow(xy);
        int origin=xy[1]+frame.getPaddingTop();
        int available=nativeTop-origin;
        if(base!=null && base.isShown() && base.getHeight()>height) {
            base.getLocationInWindow(xy);
            int baseTop=xy[1]-origin;
            if(baseTop>=height)available=available>=height?Math.min(available,baseTop):baseTop;
        }
        int offset=0;
        if(!reserved && available>=height && available<frame.getHeight()) {
            offset=available-height;
        } else if(!reserved) {
            // Compact WRAP_CONTENT input frames have no free space above their child.
            if(frame.getHeight()>0 && frame.getRootView().getHeight()>0
                    && frame.getHeight()>=frame.getRootView().getHeight()*.78f)return false;
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)keyboard.getLayoutParams();
            lp.topMargin=top+height;
            keyboard.setLayoutParams(lp);
            reserved=true;
        }
        if(getParent()==null) {
            FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-1,height,Gravity.TOP);
            params.topMargin=offset;
            frame.addView(this,params);
        } else position(this,offset);
        if(panel!=null)position(panel,offset);
        return true;
    }
    private static void position(View view,int offset) {
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)view.getLayoutParams();
        if(lp!=null && lp.topMargin!=offset) {
            lp.topMargin=offset;
            view.setLayoutParams(lp);
        }
    }
    FrameLayout.LayoutParams panelLayout() {
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-1,Gravity.TOP);
        lp.topMargin=((FrameLayout.LayoutParams)getLayoutParams()).topMargin;
        return lp;
    }
    void detach() {
        if(getParent() instanceof ViewGroup)((ViewGroup)getParent()).removeView(this);
        if(reserved && keyboard!=null && keyboard.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)keyboard.getLayoutParams();
            if(lp.topMargin==top+height) {
                lp.topMargin=top;
                keyboard.setLayoutParams(lp);
            }
        }
        keyboard=null; base=null; reserved=false;
    }
    void includeTouchArea(InputMethodService.Insets insets,View panel) {
        View view=panel!=null?panel:this;
        if(insets==null || !view.isShown() || view.getHeight()==0 || view.getWidth()==0)return;
        view.getLocationInWindow(xy);
        if(insets.touchableInsets==InputMethodService.Insets.TOUCHABLE_INSETS_REGION)
            insets.touchableRegion.op(xy[0],xy[1],xy[0]+view.getWidth(),xy[1]+view.getHeight(),Region.Op.UNION);
        insets.contentTopInsets=Math.min(insets.contentTopInsets,xy[1]);
        insets.visibleTopInsets=Math.min(insets.visibleTopInsets,xy[1]);
    }
}

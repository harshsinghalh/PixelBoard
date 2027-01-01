package com.akshaykadam.pixelboard.extension.glass;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;
import java.io.*;
import org.junit.Test;
import org.junit.After;
import org.robolectric.android.controller.ActivityController;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Render the real deck and cap drawables into an illustrative, fixed QWERTY fixture. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, manifest=Config.NONE, qualifiers="xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class PaletteTest {
    private ActivityController<Activity> controller;

    @After public void tearDown() {
        if (controller!=null) controller.close();
    }

    static final int WIDTH=1000, HEIGHT=514;
    private void key(Canvas c, GlassSurface skin, int x,int y,int w,String text,boolean action) {
        GlassSurface.Key cap=new GlassSurface.Key(skin,x,y,action);
        cap.setBounds(0,0,w,122);
        c.save();
        c.translate(x,y);
        cap.draw(c);
        Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
        ink.setColor(skin.ink);
        ink.setTextSize(text.length()>1?32:52);
        Paint.FontMetrics metrics=ink.getFontMetrics();
        c.drawText(text,w/2f,61-(metrics.ascent+metrics.descent)/2,ink);
        c.restore();
    }
    @Test public void renderPaletteExamples() throws IOException {
        controller=Robolectric.buildActivity(Activity.class).setup();
        Activity a=controller.get();
        SharedPreferences prefs=GboardPatchesSettings.preferences(a);
        String[] modes={"aurora","sky","black","solid"};
        String[] names={"Midnight Aurora","Light Sky","Pitch Black AMOLED","Reduce transparency"};
        Bitmap page=Bitmap.createBitmap(2*WIDTH+3*40,2*HEIGHT+2*124+44,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(page);
        c.drawColor(0xff11121a);
        Paint title=new Paint(Paint.ANTI_ALIAS_FLAG);
        title.setColor(0xfff0f3ff);
        title.setTextSize(43);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        for(int i=0;i<4;i++) {
            View v=new View(a);
            v.layout(0,0,WIDTH,HEIGHT);
            prefs.edit().clear().putString(GlassSettings.MODE,modes[i]).putBoolean(GlassSettings.BLACK,i==2)
                    .putBoolean(GlassSettings.SOLID,i==3).commit();
            GlassSurface skin=new GlassSurface(v,prefs);
            c.save();
            int left=40+(i%2)*(WIDTH+40), top=124+(i/2)*(HEIGHT+124);
            c.translate(left,top);
            c.drawText(names[i],0,-34,title);
            Path border=new Path();
            border.addRoundRect(0,0,WIDTH,HEIGHT,32,32,Path.Direction.CW);
            c.clipPath(border);
            GlassSurface.Deck deck=new GlassSurface.Deck(skin);
            deck.setBounds(0,0,WIDTH,HEIGHT);
            deck.draw(c);
            String[] lines={"qwertyuiop","asdfghjkl","zxcvbnm"};
            for(int row=0;row<3;row++) {
                String line=lines[row];
                int offset=(WIDTH-96*line.length())/2;
                for(int j=0;j<line.length();j++)
                    key(c,skin,offset+j*96,13+122*row,96,line.substring(j,j+1),false);
            }
            key(c,skin,20,257,144,"⇧",false);
            key(c,skin,836,257,144,"⌫",false);
            key(c,skin,20,379,144,"?123",false);
            key(c,skin,164,379,96,",",false);
            key(c,skin,260,379,480,"English",false);
            key(c,skin,740,379,96,".",false);
            key(c,skin,836,379,144,"↵",true);
            c.restore();
            assertNotEquals(page.getPixel(left+20,top+62),page.getPixel(left+47,top+62));
        }
        String file=System.getProperty("glass.preview");
        if(file!=null) try(OutputStream out=new FileOutputStream(file)) {
            assertTrue(page.compress(Bitmap.CompressFormat.PNG,100,out));
        }
    }
}

package org.pixelboard.probe;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** No permissions. This test app exposes ordinary Android editors and supplies no keyboard UI. */
public final class Editor extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        int margin=Math.round(24*getResources().getDisplayMetrics().density);
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(margin,margin,margin,margin);
        form.setBackgroundColor(0xff0a0b13);
        getWindow().setStatusBarColor(0xff0a0b13);
        TextView title=new TextView(this);
        title.setText("Keyboard test");
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setTextSize(26);
        title.setPadding(0,0,0,margin);
        form.addView(title);
        EditText first=new EditText(this);
        first.setHint("Type or dictate a message");
        first.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        first.setMinLines(2);
        form.addView(first);
        EditText secret=new EditText(this);
        secret.setHint("Password");
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(secret);
        setContentView(form);
        first.requestFocus();
        first.postDelayed(()->((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE))
                .showSoftInput(first,InputMethodManager.SHOW_IMPLICIT),450);
    }
}

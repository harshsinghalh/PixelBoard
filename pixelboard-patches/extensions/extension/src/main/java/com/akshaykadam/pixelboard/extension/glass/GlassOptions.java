package com.akshaykadam.pixelboard.extension.glass;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import java.util.Arrays;

/** Preferences for optional additions to the existing PixelBoard keyboard. */
class GlassOptions {
    static final String GLASS = "liquid.enabled";
    static final String MODE = "liquid.mode";
    static final String BLACK = "liquid.pitch_black";
    static final String SOLID = "liquid.solid";
    static final String MOTION = "liquid.motion";
    static final String LOCAL = "liquid.tinyasr";
    static final String LANG = "liquid.language";
    static final String ORB = "liquid.orb";
    static final String[] LANGUAGES = {"en", "hi", "mr", "ur", "es", "it", "pt"};
    static final String[] NAMES = {"English", "हिन्दी", "मराठी", "اردو", "Español", "Italiano", "Português"};
    static final String[] MOTIONS = {"Calm", "Normal", "Bouncy", "Jelly"};

    static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    static String language(SharedPreferences p) {
        String value = p.getString(LANG, "en");
        return Arrays.asList(LANGUAGES).contains(value) ? value : "en";
    }

    static boolean packaged(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        try (java.io.InputStream in = c.getAssets().open("pixelboard/vad.gz")) {
            return in.read() >= 0;
        } catch (java.io.IOException e) { return false; }
    }

}

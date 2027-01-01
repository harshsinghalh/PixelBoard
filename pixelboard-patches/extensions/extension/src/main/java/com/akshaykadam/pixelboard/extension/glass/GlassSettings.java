package com.akshaykadam.pixelboard.extension.glass;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract.*;
import java.util.Arrays;
import java.util.List;

/** The existing PixelBoard settings host owns permissions and screen navigation. */
public final class GlassSettings {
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

    private GlassSettings() {}

    static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    static String language(SharedPreferences p) {
        String value = p.getString(LANG, "en");
        return Arrays.asList(LANGUAGES).contains(value) ? value : "en";
    }

    static boolean packaged(Context c) {
        try (java.io.InputStream in = c.getAssets().open("pixelboard/vad.gz")) {
            return in.read() >= 0;
        } catch (java.io.IOException e) { return false; }
    }

    private static void change(FeatureHost host, SharedPreferences.Editor edit) {
        edit.apply();
        GboardPatchesSettingsContract.refresh(host);
    }

    private static SelectorRow select(FeatureHost host, SharedPreferences p, String key,
            String title, String help, String[] names, String[] values, String initial, boolean active) {
        int at = Arrays.asList(values).indexOf(p.getString(key, initial));
        final int current = at < 0 ? Arrays.asList(values).indexOf(initial) : at;
        return new SelectorRow(title, help, names[current], active,
                () -> GboardPatchesSettingsContract.showChoiceDialog(host, title, names, values,
                        values[current], null, null,
                        choice -> change(host, p.edit().putString(key, choice))));
    }

    public static void add(FeatureHost host, SharedPreferences p, List<Row> ui, List<Row> voice) {
        if (p == null) return;
        boolean glass = p.getBoolean(GLASS, true);
        boolean oled = p.getBoolean(BLACK, false);
        ui.add(new ToggleRow("Liquid Glass", "Refract the keyboard backdrop through each key.",
                true, glass, on -> change(host, p.edit().putBoolean(GLASS, on))));
        ui.add(new ToggleRow("Pitch Black AMOLED", "Use a black canvas and silver key edges.",
                glass, oled, on -> change(host, p.edit().putBoolean(BLACK, on))));
        ui.add(select(host, p, MODE, "Glass palette", "Choose the colors behind the keys.",
                new String[]{"Light Sky", "Midnight Aurora"}, new String[]{"sky", "aurora"},
                "aurora", glass && !oled));
        ui.add(new ToggleRow("Reduce transparency", "Use opaque keys with higher contrast.",
                glass, p.getBoolean(SOLID, false), on -> change(host, p.edit().putBoolean(SOLID, on))));
        ui.add(select(host, p, MOTION, "Glass motion", "Key highlights follow the system motion setting.",
                MOTIONS, MOTIONS, "Normal", glass));
        Context ctx = host.getContext();
        if (!packaged(ctx)) return;
        boolean local = p.getBoolean(LOCAL, false);
        voice.add(new ToggleRow("TinyASR offline dictation",
                "Use the waveform on the keyboard to dictate locally. Turn off to restore the usual microphone.",
                true, local, on -> {
                    if (!on || permitted(ctx)) change(host, p.edit().putBoolean(LOCAL, on));
                    else GboardPatchesSettingsContract.requestRuntimePermission(host,
                            Manifest.permission.RECORD_AUDIO, granted -> {
                                change(host, p.edit().putBoolean(LOCAL, granted));
                                if (!granted) GboardPatchesSettingsContract.showMessage(host,
                                        "Allow microphone access to use TinyASR.");
                            });
                }));
        voice.add(select(host, p, LANG, "Dictation language", "Choose one language per recording.",
                NAMES, LANGUAGES, "en", true));
        voice.add(new ToggleRow("Cosmos Orb", "Swipe to change scenes or let them cycle every 30 seconds.",
                local, p.getBoolean(ORB, true), on -> change(host, p.edit().putBoolean(ORB, on))));
    }
}

package com.akshaykadam.pixelboard.extension.glass;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract.*;
import java.util.Arrays;
import java.util.List;

/** The existing PixelBoard settings host owns permissions and screen navigation. */
public final class GlassSettings extends GlassOptions {
    private GlassSettings() {}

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
        boolean glass = p.getBoolean(GLASS, false);
        boolean oled = p.getBoolean(BLACK, false);
        ui.add(new ToggleRow("Liquid Glass", "Optional key styling. Turn off to use your PixelBoard theme.",
                true, glass, on -> change(host, p.edit().putBoolean(GLASS, on))));
        if (glass) {
            ui.add(new ToggleRow("Pitch Black AMOLED", "Use a black canvas and silver key edges.",
                    glass, oled, on -> change(host, p.edit().putBoolean(BLACK, on))));
            ui.add(select(host, p, MODE, "Glass palette", "Choose the colors behind the keys.",
                    new String[]{"Graphite", "Light Sky", "Midnight Aurora"}, new String[]{"graphite", "sky", "aurora"},
                    "graphite", !oled));
            ui.add(new ToggleRow("Reduce transparency", "Use opaque keys with higher contrast.",
                    glass, p.getBoolean(SOLID, false), on -> change(host, p.edit().putBoolean(SOLID, on))));
            ui.add(select(host, p, MOTION, "Glass motion", "Key highlights follow the system motion setting.",
                    MOTIONS, MOTIONS, "Normal", glass));
        }
        Context ctx = host.getContext();
        if (!packaged(ctx)) return;
        boolean local = p.getBoolean(LOCAL, false);
        voice.add(new ToggleRow("TinyASR offline dictation",
                "Add a separate on-device voice shortcut. Your usual mic and Rambler stay available.",
                true, local, on -> {
                    if (!on || permitted(ctx)) change(host, p.edit().putBoolean(LOCAL, on));
                    else GboardPatchesSettingsContract.requestRuntimePermission(host,
                            Manifest.permission.RECORD_AUDIO, granted -> {
                                change(host, p.edit().putBoolean(LOCAL, granted));
                                if (!granted) GboardPatchesSettingsContract.showMessage(host,
                                        "Allow microphone access to use TinyASR.");
                            });
                }));
        if (!local) return;
        voice.add(select(host, p, LANG, "TinyASR language", "Choose one language per recording.",
                NAMES, LANGUAGES, "en", true));
        voice.add(new ToggleRow("Cosmos Orb", "Swipe to change scenes or let them cycle every 30 seconds.",
                true, p.getBoolean(ORB, false), on -> change(host, p.edit().putBoolean(ORB, on))));
    }
}

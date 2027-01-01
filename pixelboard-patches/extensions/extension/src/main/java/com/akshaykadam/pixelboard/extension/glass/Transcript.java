package com.akshaykadam.pixelboard.extension.glass;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Streaming v10. Only committed words go to the editor. Interim words live in the Orb. */
final class Transcript {
    private String preview = "";
    private boolean needsSpace;

    Transcript(boolean needsSpace) { this.needsSpace = needsSpace; }

    String accept(String events) throws JSONException {
        StringBuilder committed = new StringBuilder();
        JSONArray array = new JSONArray(events);
        for (int i = 0; i < array.length(); i++) {
            JSONObject event = array.getJSONObject(i);
            switch (event.getString("type")) {
                case "commit":
                    needsSpace = append(committed, event.getJSONArray("words"), needsSpace);
                    preview = "";
                    break;
                case "partial":
                    StringBuilder text = new StringBuilder();
                    boolean space = append(text, event.getJSONArray("open"), false);
                    append(text, event.getJSONArray("tail"), space);
                    preview = text.toString();
                    break;
                case "replace":
                    // Paragraph rewriting requires replacement of *all* prior words. Never enable
                    // tinypar in a streaming IME where those words may already have been edited.
                    throw new JSONException("Unexpected paragraph rewrite");
                default: break; // End-of-utterance timing.
            }
        }
        return committed.toString();
    }

    String preview() { return preview; }

    private static boolean append(StringBuilder dst, JSONArray words, boolean space) throws JSONException {
        for (int i = 0; i < words.length(); i++) {
            JSONObject word = words.getJSONObject(i);
            String value = word.getString("text");
            if (value.isEmpty()) continue;
            if (space && !word.optBoolean("join", false) && !Character.isWhitespace(value.charAt(0)))
                dst.append(' ');
            dst.append(value);
            space = !Character.isWhitespace(value.charAt(value.length() - 1));
        }
        return space;
    }
}

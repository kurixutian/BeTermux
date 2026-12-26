package com.betermux.features;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class TextExpansionStore {

    public static class TextExpansion {
        public String trigger;
        public String expansion;
    }

    private static final Object CACHE_LOCK = new Object();
    private static List<TextExpansion> sCache = null;

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("betermux_settings", Context.MODE_PRIVATE);
    }

    /**
     * Returns whether text expansion is permitted for the current terminal state.
     * Never fires inside alternate-screen TUIs (vim, opencode, codex, agy, less, htop, etc.).
     */
    public static boolean shouldAllowExpansion(boolean altBufferActive,
                                               boolean settingEnabled,
                                               boolean ctrlDown,
                                               boolean virtualCtrlDown,
                                               boolean virtualFnDown) {
        return !altBufferActive && settingEnabled && !ctrlDown && !virtualCtrlDown && !virtualFnDown;
    }

    /**
     * Returns whether the given Unicode code point is a trigger boundary for text expansion.
     */
    public static boolean isTriggerBoundary(int codePoint) {
        return codePoint == ' ' || codePoint == '\t';
    }

    /**
     * Appends a printable Unicode code point (including supplementary plane characters) safely.
     */
    public static void appendCodePoint(StringBuilder buffer, int codePoint) {
        if (buffer == null || codePoint < 32 || !Character.isValidCodePoint(codePoint)) return;
        buffer.append(Character.toChars(codePoint));
    }

    /**
     * Removes the last Unicode code point (handling surrogate pairs cleanly).
     */
    public static void deleteLastCodePoint(StringBuilder buffer) {
        if (buffer == null || buffer.length() == 0) return;
        int lastCodePoint = buffer.codePointBefore(buffer.length());
        buffer.delete(buffer.length() - Character.charCount(lastCodePoint), buffer.length());
    }

    /**
     * Counts Unicode code points (exact DEL count needed for UTF-8 terminal line editing).
     */
    public static int countCodePoints(String text) {
        if (text == null || text.isEmpty()) return 0;
        return text.codePointCount(0, text.length());
    }

    /**
     * Builds the raw terminal byte sequence to replace {@code trigger} with {@code expansion}.
     * Sends one DEL ({@code \177}) per Unicode code point of the trigger.
     * Preserves a trailing space boundary, but suppresses a trailing tab to avoid triggering
     * unwanted shell tab-completion immediately after expansion.
     */
    public static String buildExpansionSequence(String trigger, String expansion, int boundaryCodePoint) {
        if (expansion == null) return "";
        StringBuilder out = new StringBuilder();
        int delCount = countCodePoints(trigger);
        for (int i = 0; i < delCount; i++) {
            out.append('\177');
        }
        out.append(expansion);
        if (boundaryCodePoint == ' ') {
            out.append(' ');
        }
        return out.toString();
    }

    public static List<TextExpansion> load(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        synchronized (CACHE_LOCK) {
            if (sCache != null) return new ArrayList<>(sCache);
        }
        List<TextExpansion> list = new ArrayList<>();
        try {
            String json = prefs(ctx).getString("text_expansions_json", "[]");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                TextExpansion te = new TextExpansion();
                te.trigger = obj.optString("trigger", "");
                te.expansion = obj.optString("expansion", "");
                if (!te.trigger.isEmpty()) list.add(te);
            }
            synchronized (CACHE_LOCK) {
                sCache = new ArrayList<>(list);
            }
        } catch (Exception e) {
            Log.e("TextExpansionStore", "Failed to load text expansions", e);
        }
        return new ArrayList<>(list);
    }

    public static void save(Context ctx, List<TextExpansion> list) {
        if (ctx == null) return;
        try {
            JSONArray arr = new JSONArray();
            if (list != null) {
                for (TextExpansion te : list) {
                    if (te == null || te.trigger == null || te.trigger.isEmpty()) continue;
                    JSONObject obj = new JSONObject();
                    obj.put("trigger", te.trigger);
                    obj.put("expansion", te.expansion != null ? te.expansion : "");
                    arr.put(obj);
                }
            }
            prefs(ctx).edit().putString("text_expansions_json", arr.toString()).apply();
            synchronized (CACHE_LOCK) {
                sCache = null; // invalidate cache so next load picks up the new data
            }
        } catch (Exception e) {
            Log.e("TextExpansionStore", "Failed to save text expansions", e);
        }
    }

    public static String findExpansion(Context ctx, String trigger) {
        if (ctx == null || trigger == null || trigger.isEmpty()) return null;
        for (TextExpansion te : load(ctx)) {
            if (trigger.equals(te.trigger)) return te.expansion;
        }
        return null;
    }
}

package com.betermux.features;

import android.content.Context;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Handles shell command typo corrections and pending suggestion safety state for BeTermux.
 */
public class AutoCorrectHandler {

    private boolean mEnabled = true;

    // Pending suggestion tracking so callers (e.g. TermuxActivity.applyAutocorrect) never delete
    // newly typed text after the user keeps typing past the suggested token.
    private String mPendingOriginal;
    private String mPendingCorrection;
    private long mPendingGeneration = 0L;
    private int mCharsAfterSuggestion = 0;
    private boolean mPendingValid = false;

    // Common shell command corrections (dangerous/ambiguous mappings removed: rn, sl, got).
    private static final Map<String, String> COMMAND_CORRECTIONS;
    static {
        Map<String, String> map = new HashMap<>();
        map.put("lsa", "ls -a");
        map.put("lsl", "ls -l");
        map.put("grpe", "grep");
        map.put("gerp", "grep");
        map.put("mdkir", "mkdir");
        map.put("mkidr", "mkdir");
        map.put("cta", "cat");
        map.put("ehco", "echo");
        map.put("ecoh", "echo");
        map.put("pyhton", "python");
        map.put("pytohn", "python");
        map.put("pythno", "python");
        map.put("pyhton3", "python3");
        map.put("gti", "git");
        map.put("suod", "sudo");
        map.put("sduo", "sudo");
        map.put("apt-ge", "apt-get");
        map.put("apt-gt", "apt-get");
        map.put("apg-get", "apt-get");
        map.put("pck", "pkg");
        map.put("pkc", "pkg");
        map.put("namo", "nano");
        map.put("naon", "nano");
        map.put("fim", "vim");
        map.put("sssh", "ssh");
        map.put("wgte", "wget");
        map.put("wgeet", "wget");
        map.put("curll", "curl");
        map.put("curlk", "curl");
        map.put("pythin", "python");
        map.put("exti", "exit");
        map.put("exitt", "exit");
        map.put("clrea", "clear");
        map.put("celar", "clear");
        map.put("clar", "clear");
        map.put("histyory", "history");
        map.put("histroy", "history");
        map.put("chnmod", "chmod");
        map.put("chmo", "chmod");
        map.put("chonw", "chown");
        map.put("cdown", "chown");
        map.put("fild", "find");
        map.put("finf", "find");
        map.put("pwn", "pwd");
        map.put("pd", "pwd");
        map.put("pdw", "pwd");
        map.put("mkae", "make");
        map.put("amke", "make");
        map.put("isntall", "install");
        map.put("insatl", "install");
        map.put("unzip-", "unzip");
        map.put("unzpi", "unzip");
        map.put("souce", "source");
        map.put("soruce", "source");
        map.put("export-", "export");
        map.put("expor", "export");
        map.put("alais", "alias");
        map.put("ailas", "alias");
        map.put("whcih", "which");
        map.put("wihch", "which");
        map.put("touhc", "touch");
        map.put("tuoch", "touch");
        map.put("clea", "clear");
        map.put("claer", "clear");
        map.put("sud0", "sudo");
        map.put("aptget", "apt-get");
        map.put("apt-p", "apt-cache");
        map.put("pkg-", "pkg");
        map.put("pk-", "pkg");
        map.put("chmox", "chmod +x");
        map.put("chomd", "chmod");
        COMMAND_CORRECTIONS = Collections.unmodifiableMap(map);
    }

    public AutoCorrectHandler(Context context) {
        // Context retained only in signature for backwards compatibility; no spell checker session.
    }

    /**
     * Returns true when the given code point separates shell commands so the next token starts
     * in command position ({@code ;}, {@code |}, {@code &}, {@code \n}, {@code \r}).
     */
    public static boolean isCommandPositionSeparator(int codePoint) {
        return codePoint == ';' || codePoint == '|' || codePoint == '&'
            || codePoint == '\n' || codePoint == '\r';
    }

    public void setEnabled(boolean enabled) {
        mEnabled = enabled;
        if (!enabled) {
            invalidatePending();
        }
    }

    public boolean isEnabled() {
        return mEnabled;
    }

    /**
     * Check if a command has a known correction and return it.
     * @return corrected command or null if no correction available.
     */
    public String getCommandCorrection(String input) {
        return getCommandCorrection(input, true);
    }

    /**
     * Check if a token in command position has a known correction and return it.
     * Returns {@code null} when {@code inCommandPosition} is {@code false} (e.g. arguments).
     */
    public String getCommandCorrection(String input, boolean inCommandPosition) {
        if (!mEnabled || !inCommandPosition || input == null || input.trim().isEmpty()) return null;
        String trimmed = input.trim().toLowerCase(Locale.ROOT);
        // Check the first word (the command itself)
        String[] parts = trimmed.split("\\s+", 2);
        String cmd = parts[0];
        String correction = COMMAND_CORRECTIONS.get(cmd);
        if (correction != null) {
            return parts.length > 1 ? correction + " " + parts[1] : correction;
        }
        return null;
    }

    /**
     * Records a newly offered suggestion and bumps the generation counter.
     */
    public synchronized void setPendingSuggestion(String original, String correction) {
        mPendingOriginal = original;
        mPendingCorrection = correction;
        mCharsAfterSuggestion = 0;
        mPendingValid = mEnabled
            && original != null && !original.isEmpty()
            && correction != null && !correction.equals(original);
        mPendingGeneration++;
    }

    /**
     * Marks that the user typed or deleted input after the pending suggestion was shown,
     * invalidating it so applying the suggestion cannot erase subsequent input.
     */
    public synchronized void onCharacterAfterSuggestion() {
        if (mPendingValid || mPendingOriginal != null) {
            mCharsAfterSuggestion++;
            mPendingValid = false;
        }
    }

    /**
     * Clears and invalidates any pending suggestion.
     */
    public synchronized void invalidatePending() {
        mPendingOriginal = null;
        mPendingCorrection = null;
        mCharsAfterSuggestion = 0;
        mPendingValid = false;
        mPendingGeneration++;
    }

    public synchronized boolean isPendingValid() {
        return mEnabled
            && mPendingValid
            && mCharsAfterSuggestion == 0
            && mPendingOriginal != null
            && mPendingCorrection != null;
    }

    public synchronized String getPendingOriginal() {
        return mPendingOriginal;
    }

    public synchronized String getPendingCorrection() {
        return mPendingCorrection;
    }

    public synchronized int getCharsAfterSuggestion() {
        return mCharsAfterSuggestion;
    }

    public synchronized long getPendingGeneration() {
        return mPendingGeneration;
    }

    /**
     * Exact number of DEL characters required to remove the pending original token plus its
     * trailing space, or {@code 0} if the pending suggestion is no longer valid.
     */
    public synchronized int getPendingDeleteCount() {
        if (!isPendingValid()) return 0;
        return mPendingOriginal.codePointCount(0, mPendingOriginal.length()) + 1;
    }

    public void destroy() {
        invalidatePending();
    }
}

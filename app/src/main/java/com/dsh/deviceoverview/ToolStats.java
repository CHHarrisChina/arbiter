package com.dsh.deviceoverview;

import android.content.Context;
import android.content.SharedPreferences;

/* JADX INFO: loaded from: classes.dex */
public final class ToolStats {
    private static final String LAST = "last_";
    private static final String PREFIX = "fail_";
    private static final String PREFS = "tool_stats";
    public static final int WARN_AFTER = 3;
    private final SharedPreferences prefs;

    public ToolStats(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, 0);
    }

    public int fails(String str) {
        return this.prefs.getInt(PREFIX + str, 0);
    }

    public void markFailed(String str) {
        this.prefs.edit().putInt(PREFIX + str, fails(str) + 1).putLong(LAST + str, System.currentTimeMillis()).apply();
    }

    public void reset(String str) {
        this.prefs.edit().remove(PREFIX + str).remove(LAST + str).apply();
    }

    public boolean shouldFallback(String str) {
        return fails(str) >= 3;
    }

    public boolean demoted(String str) {
        return fails(str) >= 3;
    }
}

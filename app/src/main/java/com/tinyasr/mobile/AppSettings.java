package com.tinyasr.mobile;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * App settings stored in SharedPreferences ("settings"). Shared by the UI and the download layer so a
 * change takes effect for in-flight and future downloads without a restart.
 */
final class AppSettings {
    private static final String FILE = "settings";

    static final String KEY_BG_POLICY = "bg_policy";
    static final String KEY_WIFI_ONLY = "wifi_only";
    static final String KEY_CACHE_QUOTA_MB = "cache_quota_mb";
    static final String KEY_ONBOARDED = "onboarded";
    static final String KEY_AUTO_SAVE_REC = "auto_save_recording";
    static final String KEY_REC_KEEP = "recording_keep";

    static final String BG_STOP = "stop";
    static final String BG_CONTINUE = "continue";

    static final int DEFAULT_QUOTA_MB = 300;

    private AppSettings() { }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static String backgroundPolicy(Context c) {
        String v = prefs(c).getString(KEY_BG_POLICY, BG_STOP);
        return BG_CONTINUE.equals(v) ? BG_CONTINUE : BG_STOP;
    }

    static boolean wifiOnly(Context c) {
        return prefs(c).getBoolean(KEY_WIFI_ONLY, false);
    }

    static void setWifiOnly(Context c, boolean value) {
        prefs(c).edit().putBoolean(KEY_WIFI_ONLY, value).apply();
    }

    /** Cache quota in MiB; 0 means unlimited. */
    static int cacheQuotaMb(Context c) {
        return prefs(c).getInt(KEY_CACHE_QUOTA_MB, DEFAULT_QUOTA_MB);
    }

    static void setCacheQuotaMb(Context c, int mb) {
        prefs(c).edit().putInt(KEY_CACHE_QUOTA_MB, Math.max(0, mb)).apply();
    }

    /** Whether a finished recording is saved automatically (default off: recordings stay in memory only). */
    static boolean autoSaveRecording(Context c) {
        return prefs(c).getBoolean(KEY_AUTO_SAVE_REC, false);
    }

    static void setAutoSaveRecording(Context c, boolean value) {
        prefs(c).edit().putBoolean(KEY_AUTO_SAVE_REC, value).apply();
    }

    /** How many recordings to keep (0 = unlimited; default 100). */
    static int recordingKeepCount(Context c) {
        return prefs(c).getInt(KEY_REC_KEEP, 100);
    }

    static void setRecordingKeepCount(Context c, int count) {
        prefs(c).edit().putInt(KEY_REC_KEEP, Math.max(0, count)).apply();
    }

    static boolean onboardingDone(Context c) {
        return prefs(c).getBoolean(KEY_ONBOARDED, false);
    }

    static void setOnboardingDone(Context c) {
        prefs(c).edit().putBoolean(KEY_ONBOARDED, true).apply();
    }
}

package com.offlineadskip.app.core;

import android.content.Context;
import android.content.SharedPreferences;

/** 全部设置只保存在应用私有 SharedPreferences。 */
public class AppPreferences {

    private static final String NAME = "adskip_settings";
    private static final String K_MASTER = "master_enabled";
    private static final String K_GENERIC = "generic_enabled";
    private static final String K_STRICT = "strict_mode";
    private static final String K_DEBUG = "debug_log";
    private static final String K_INSTANT = "instant_mode";
    private static final String K_COUNTDOWN = "countdown_threshold";
    private static final String K_DWELL = "min_dwell_ms";
    private static final String K_INTERVAL = "click_interval_ms";

    private final SharedPreferences preferences;

    public AppPreferences(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public EngineOptions options() {
        EngineOptions options = new EngineOptions();
        options.masterEnabled = preferences.getBoolean(K_MASTER, true);
        options.genericEnabled = preferences.getBoolean(K_GENERIC, true);
        options.strictMode = preferences.getBoolean(K_STRICT, true);
        options.debugLogEnabled = preferences.getBoolean(K_DEBUG, false);
        options.instantMode = preferences.getBoolean(K_INSTANT, true);
        options.countdownThresholdSec = clamp(preferences.getInt(K_COUNTDOWN, 1), 0, 60);
        options.minDwellMs = clamp(preferences.getInt(K_DWELL, 0), 0, 20000);
        options.globalMinIntervalMs = clamp(preferences.getInt(K_INTERVAL, 180), 0, 10000);
        return options;
    }

    public void save(EngineOptions options) {
        preferences.edit()
                .putBoolean(K_MASTER, options.masterEnabled)
                .putBoolean(K_GENERIC, options.genericEnabled)
                .putBoolean(K_STRICT, options.strictMode)
                .putBoolean(K_DEBUG, options.debugLogEnabled)
                .putBoolean(K_INSTANT, options.instantMode)
                .putInt(K_COUNTDOWN, clamp(options.countdownThresholdSec, 0, 60))
                .putInt(K_DWELL, clamp(options.minDwellMs, 0, 20000))
                .putInt(K_INTERVAL, clamp(options.globalMinIntervalMs, 0, 10000))
                .apply();
    }

    public boolean isDebugLogEnabled() {
        return preferences.getBoolean(K_DEBUG, false);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

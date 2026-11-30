package com.clockmods.pro.alarm;

import android.content.Context;
import android.content.SharedPreferences;

/** Opt-in controls shared by alarm and timer occurrences. */
public final class AlarmPreferences {
    public static final String RANDOM = "random_buttons", VOLUME = "volume_snooze", POWER = "screen_off_snooze";
    public static final String SWIPE = "swipe_controls";
    public static final String VOLUME_RAMP = "volume_ramp";
    private static final String VOLUME_RAMP_MIN = "volume_ramp_min", VOLUME_RAMP_MAX = "volume_ramp_max";
    private AlarmPreferences() {}
    public static SharedPreferences settings(Context context) { return context.getSharedPreferences("alarm_settings", 0); }
    public static boolean enabled(Context context, String key) { return settings(context).getBoolean(key, false); }
    public static boolean swapped(Context context, long id) { return context.getSharedPreferences("pro_alarm", 0).getBoolean("ring_swap_" + id, false); }

    /** Both endpoints are percentages of the alarm stream volume. */
    public static int volumeRampMin(Context context) {
        return Math.max(0, Math.min(100, settings(context).getInt(VOLUME_RAMP_MIN, 20)));
    }

    public static int volumeRampMax(Context context) {
        return Math.max(volumeRampMin(context),
                Math.min(100, settings(context).getInt(VOLUME_RAMP_MAX, 100)));
    }

    public static void setVolumeRampRange(Context context, int min, int max) {
        int low = Math.max(0, Math.min(100, min));
        int high = Math.max(low, Math.min(100, max));
        settings(context).edit().putInt(VOLUME_RAMP_MIN, low)
                .putInt(VOLUME_RAMP_MAX, high).apply();
    }
}

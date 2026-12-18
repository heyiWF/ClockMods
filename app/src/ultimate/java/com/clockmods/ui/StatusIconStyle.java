package com.clockmods.ui;

import com.clockmods.background.ClockPreferences;
import android.content.Context;
import android.content.SharedPreferences;

/** Material Symbols axes used only by the clock's network and battery status icons. */
public final class StatusIconStyle {
    public static final String OUTLINED = "outlined";
    public static final String ROUNDED = "rounded";
    public static final String SHARP = "sharp";
    public static final String FILL_AUTO = "auto";
    public static final String FILL_OUTLINE = "outline";
    public static final String FILL_SOLID = "solid";

    private static final String PREFERENCES = "clock_prefs";
    private static final String KEY_FAMILY = "status_symbol_family";
    private static final String KEY_FILL = "status_symbol_fill";
    private static final String KEY_WEIGHT = "status_symbol_weight";
    private static final String KEY_GRADE = "status_symbol_grade";
    private static final String KEY_OPTICAL_SIZE = "status_symbol_optical_size";

    public final String family;
    public final String fill;
    public final int weight;
    public final int grade;
    public final int opticalSize;

    public StatusIconStyle(String family, String fill, int weight, int grade, int opticalSize) {
        this.family = ROUNDED.equals(family) || SHARP.equals(family) ? family : OUTLINED;
        this.fill = FILL_OUTLINE.equals(fill) || FILL_SOLID.equals(fill) ? fill : FILL_AUTO;
        this.weight = Math.max(100, Math.min(700, weight));
        this.grade = Math.max(-50, Math.min(200, grade));
        this.opticalSize = Math.max(20, Math.min(48, opticalSize));
    }

    public static StatusIconStyle defaults() {
        return new StatusIconStyle(OUTLINED, FILL_AUTO, 400, 0, 24);
    }

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    // Global preferences from earlier releases seed untouched themes only.
    public static StatusIconStyle read(Context context, String scope) {
        return read(store(context), scope);
    }

    public static StatusIconStyle read(SharedPreferences p, String scope) {
        String suffix = "__" + scope;
        return new StatusIconStyle(
                p.getString(KEY_FAMILY + suffix, p.getString(KEY_FAMILY, OUTLINED)),
                p.getString(KEY_FILL + suffix, p.getString(KEY_FILL, FILL_AUTO)),
                p.getInt(KEY_WEIGHT + suffix, p.getInt(KEY_WEIGHT, 400)),
                p.getInt(KEY_GRADE + suffix, p.getInt(KEY_GRADE, 0)),
                p.getInt(KEY_OPTICAL_SIZE + suffix, p.getInt(KEY_OPTICAL_SIZE, 24)));
    }

    public void save(Context context, String scope) {
        write(store(context).edit(), scope).apply();
    }

    public SharedPreferences.Editor write(SharedPreferences.Editor editor, String scope) {
        String suffix = "__" + scope;
        return editor
                .putString(KEY_FAMILY + suffix, family)
                .putString(KEY_FILL + suffix, fill)
                .putInt(KEY_WEIGHT + suffix, weight)
                .putInt(KEY_GRADE + suffix, grade)
                .putInt(KEY_OPTICAL_SIZE + suffix, opticalSize);
    }

    public static boolean visible(Context context, String scope) {
        SharedPreferences p = store(context);
        return p.getBoolean("show_status_icons__" + scope,
                p.getBoolean("show_status_icons", ClockPreferences.DEFAULT_SHOW_STATUS_ICONS));
    }

    public static void visible(Context context, String scope, boolean value) {
        store(context).edit().putBoolean("show_status_icons__" + scope, value).apply();
    }

    public static float scale(Context context, String scope) {
        SharedPreferences p = store(context);
        return ClockPreferences.normalizeStatusIconScale(p.getFloat("status_icon_scale__" + scope,
                p.getFloat("status_icon_scale", ClockPreferences.DEFAULT_STATUS_ICON_SCALE)));
    }

    public static void scale(Context context, String scope, float value) {
        store(context).edit().putFloat("status_icon_scale__" + scope,
                ClockPreferences.normalizeStatusIconScale(value)).apply();
    }

    public static boolean belongsTo(String key, String scope) {
        return isStatusKey(key) && key.substring(key.indexOf("__") + 2).equals(scope);
    }

    private static boolean isStatusKey(String key) {
        return key.startsWith("status_symbol_") && key.contains("__")
                || key.startsWith("show_status_icons__") || key.startsWith("status_icon_scale__");
    }

    public static void reset(SharedPreferences p, SharedPreferences.Editor editor) {
        for (String key : p.getAll().keySet()) if (isStatusKey(key)) editor.remove(key);
        editor.remove(KEY_FAMILY).remove(KEY_FILL).remove(KEY_WEIGHT)
                .remove(KEY_GRADE).remove(KEY_OPTICAL_SIZE);
    }

    public StatusIconStyle withFamily(String value) {
        return new StatusIconStyle(value, fill, weight, grade, opticalSize);
    }

    public StatusIconStyle withFill(String value) {
        return new StatusIconStyle(family, value, weight, grade, opticalSize);
    }

    public StatusIconStyle withWeight(int value) {
        return new StatusIconStyle(family, fill, value, grade, opticalSize);
    }

    public StatusIconStyle withGrade(int value) {
        return new StatusIconStyle(family, fill, weight, value, opticalSize);
    }

    public StatusIconStyle withOpticalSize(int value) {
        return new StatusIconStyle(family, fill, weight, grade, value);
    }

    public int fillFor(int codePoint) {
        if (FILL_SOLID.equals(fill)) return 1;
        if (FILL_OUTLINE.equals(fill)) return 0;
        return codePoint == StatusSymbolRenderer.BATTERY_BOLT ? 1 : 0;
    }

    /** Keep existing vector paths for users who have not selected a custom style. */
    public boolean isDefault() {
        return OUTLINED.equals(family) && FILL_AUTO.equals(fill)
                && weight == 400 && grade == 0 && opticalSize == 24;
    }
}

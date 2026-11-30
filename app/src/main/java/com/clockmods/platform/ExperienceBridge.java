package com.clockmods.platform;

import android.app.Activity;
import android.content.Context;
import android.view.Window;
import android.view.WindowInsetsController;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;

public final class ExperienceBridge {
    private ExperienceBridge() {
    }

    public static void applyThemeFeatures(Activity activity) {
        DynamicColors.applyToActivityIfAvailable(activity);
    }

    public static void enableThemedEdgeToEdge(ComponentActivity activity) {
        EdgeToEdge.enable(activity);
        Window window = activity.getWindow();
        window.setNavigationBarContrastEnforced(false);
        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface,
                "Activity surface");
        setSystemBarAppearance(window, surface, surface);
    }

    public static void setSystemBarAppearance(Window window, int statusBackground, int navigationBackground) {
        setSystemBarAppearance(window.getInsetsController(), statusBackground, navigationBackground);
    }

    public static void setSystemBarAppearance(WindowInsetsController controller,
            int statusBackground, int navigationBackground) {
        if (controller == null) return;
        int status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
        int navigation = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        // The point where black and white text have equal contrast is a luminance of ~0.179.
        int appearance = (ColorUtils.calculateLuminance(statusBackground) >= .179 ? status : 0)
                | (ColorUtils.calculateLuminance(navigationBackground) >= .179 ? navigation : 0);
        controller.setSystemBarsAppearance(appearance, status | navigation);
    }

    /**
     * Resolves the Material 3 accent (primary) colour of the current theme, which reflects the
     * device's dynamic colour palette on Android 12+ once {@link #applyThemeFeatures} has run.
     */
    public static int resolveAccentColor(Context context, int fallback) {
        return MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, fallback);
    }

}

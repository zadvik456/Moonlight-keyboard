package com.limelight.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.TypedValue;

/**
 * Resolves the Material 3 color roles that the current theme (including the
 * wallpaper-derived system palette on Android 12+) exposes through framework
 * theme attributes.
 */
public final class ThemeHelper {
    private ThemeHelper() {}

    private static int resolve(Context context, int attr, int fallback) {
        TypedArray ta = context.getTheme().obtainStyledAttributes(new int[]{attr});
        try {
            return ta.getColor(0, fallback);
        } finally {
            ta.recycle();
        }
    }

    public static int accent(Context context) {
        return resolve(context, android.R.attr.colorAccent, 0xFF6750A4);
    }

    public static int surface(Context context) {
        return resolve(context, android.R.attr.colorBackground, 0xFF141218);
    }

    public static int onSurface(Context context) {
        return resolve(context, android.R.attr.colorForeground, 0xFFE6E0E9);
    }

    public static int onSurfaceVariant(Context context) {
        return resolve(context, android.R.attr.colorControlNormal, 0xFF938F99);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static float dpFloat(Context context, float value) {
        return value * context.getResources().getDisplayMetrics().density;
    }

    /** Reads a dimension/float theme attribute, used for the OSC opacity value. */
    public static TypedValue attr(Context context, int attr) {
        TypedValue tv = new TypedValue();
        context.getTheme().resolveAttribute(attr, tv, true);
        return tv;
    }
}

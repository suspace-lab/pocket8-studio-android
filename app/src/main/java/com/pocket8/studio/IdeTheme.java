package com.pocket8.studio;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

final class IdeTheme {
    static final int BACKGROUND_APP = Color.rgb(8, 10, 15);
    static final int BACKGROUND_EDITOR = Color.rgb(11, 14, 20);
    static final int SURFACE_PRIMARY = Color.rgb(16, 20, 28);
    static final int SURFACE_RAISED = Color.rgb(21, 26, 36);
    static final int SURFACE_CONTROL = Color.rgb(26, 32, 43);
    static final int SURFACE_CONTROL_PRESSED = Color.rgb(34, 42, 56);
    static final int BORDER_SUBTLE = Color.rgb(36, 43, 54);
    static final int BORDER_STRONG = Color.rgb(52, 61, 76);
    static final int TEXT_PRIMARY = Color.rgb(241, 243, 245);
    static final int TEXT_SECONDARY = Color.rgb(167, 175, 189);
    static final int TEXT_MUTED = Color.rgb(112, 120, 135);
    static final int TEXT_DISABLED = Color.rgb(79, 86, 98);
    static final int ACCENT_PRIMARY = Color.rgb(89, 106, 165);
    static final int ACCENT_PRIMARY_PRESSED = Color.rgb(104, 121, 182);
    static final int ACCENT_SOFT = Color.rgb(37, 45, 75);
    static final int ACCENT_LAVENDER = Color.rgb(117, 101, 143);
    static final int SUCCESS = Color.rgb(101, 213, 138);
    static final int WARNING = Color.rgb(235, 170, 67);
    static final int ERROR = Color.rgb(237, 97, 112);

    static final int SPACE_1 = 4;
    static final int SPACE_2 = 8;
    static final int SPACE_3 = 12;
    static final int SPACE_4 = 16;
    static final int SPACE_6 = 24;
    static final int RADIUS_SMALL = 8;
    static final int RADIUS_CONTROL = 12;
    static final int RADIUS_PANEL = 18;
    static final int RADIUS_SHEET = 24;
    static final int TOUCH_TARGET = 44;

    private IdeTheme() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable bordered(Context context, int color, float radiusDp, int strokeColor) {
        GradientDrawable drawable = shape(context, color, radiusDp);
        drawable.setStroke(dp(context, 1), strokeColor);
        return drawable;
    }

    static GradientDrawable topRounded(Context context, int color, float radiusDp) {
        float radius = dp(context, radiusDp);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        return drawable;
    }

    static RippleDrawable ripple(Context context, int color, float radiusDp) {
        GradientDrawable content = shape(context, color, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)), content, null);
    }

    static void text(TextView view, float sp, int color, boolean medium) {
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", medium ? Typeface.BOLD : Typeface.NORMAL));
        view.setIncludeFontPadding(false);
    }

    static void minimumTouchTarget(View view) {
        view.setMinimumWidth(dp(view.getContext(), TOUCH_TARGET));
        view.setMinimumHeight(dp(view.getContext(), TOUCH_TARGET));
    }

    static long motionDuration(Context context, long durationMs) {
        float scale = Settings.Global.getFloat(context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        return scale <= 0f ? 0L : Math.max(1L, Math.round(durationMs * scale));
    }
}

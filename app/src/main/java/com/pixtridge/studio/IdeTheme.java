package com.pixtridge.studio;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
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

    static RippleDrawable topRoundedRipple(Context context, int color, float radiusDp) {
        GradientDrawable content = topRounded(context, color, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)),
                content, null);
    }

    static RippleDrawable connectedTabRipple(Context context, int color,
                                             float topRadiusDp, float shoulderDp) {
        int topRadius = dp(context, topRadiusDp);
        int shoulder = dp(context, shoulderDp);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)),
                new ConnectedTabDrawable(color, topRadius, shoulder),
                new ConnectedTabDrawable(Color.WHITE, topRadius, shoulder));
    }

    static RippleDrawable ripple(Context context, int color, float radiusDp) {
        GradientDrawable content = shape(context, color, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)), content, null);
    }

    static RippleDrawable topRoundedTabRipple(Context context, int color, int strokeColor,
                                              float radiusDp, boolean connectToContent) {
        GradientDrawable border = topRounded(context, strokeColor, radiusDp);
        GradientDrawable content = topRounded(context, color, Math.max(0, radiusDp - 1));
        LayerDrawable layers = new LayerDrawable(new Drawable[]{border, content});
        int stroke = dp(context, 1);
        layers.setLayerInset(1, stroke, stroke, stroke, connectToContent ? 0 : stroke);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(52, 255, 255, 255)),
                layers, null);
    }

    static LayerDrawable bottomBorder(Context context, int color, int strokeColor) {
        GradientDrawable border = shape(context, strokeColor, 0);
        GradientDrawable content = shape(context, color, 0);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{border, content});
        layers.setLayerInset(1, 0, 0, 0, dp(context, 1));
        return layers;
    }

    static void text(TextView view, float sp, int color, boolean medium) {
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", medium ? Typeface.BOLD : Typeface.NORMAL));
        view.setIncludeFontPadding(false);
    }

    static void singleLine(TextView view) {
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
    }

    static Drawable icon(Context context, int resource, float sizeDp, int color) {
        if (resource == 0) return null;
        Drawable drawable = context.getDrawable(resource);
        if (drawable == null) return null;
        drawable = drawable.mutate();
        drawable.setTint(color);
        int size = dp(context, sizeDp);
        drawable.setBounds(0, 0, size, size);
        return drawable;
    }

    static void startIcon(TextView view, int resource, float sizeDp, int color, float gapDp) {
        view.setCompoundDrawablesRelative(icon(view.getContext(), resource, sizeDp, color), null, null, null);
        view.setCompoundDrawablePadding(dp(view.getContext(), gapDp));
    }

    static FrameLayout centeredIconView(Context context, int resource, float sizeDp,
                                        int color) {
        FrameLayout container = new FrameLayout(context);
        ImageView image = new ImageView(context);
        image.setImageDrawable(icon(context, resource, sizeDp, color));
        image.setScaleType(ImageView.ScaleType.CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int size = dp(context, sizeDp);
        FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(size, size);
        imageParams.gravity = Gravity.CENTER;
        container.addView(image, imageParams);
        return container;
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

    private static final class ConnectedTabDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float topRadius;
        private final float shoulder;

        ConnectedTabDrawable(int color, float topRadius, float shoulder) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
            this.topRadius = topRadius;
            this.shoulder = shoulder;
        }

        @Override public void draw(Canvas canvas) {
            float left = getBounds().left;
            float top = getBounds().top;
            float right = getBounds().right;
            float bottom = getBounds().bottom;
            float width = right - left;
            float height = bottom - top;
            float foot = Math.min(shoulder, Math.min(height * .34f, width * .2f));
            float radius = Math.min(topRadius, Math.min((width - foot * 2f) * .5f, height - foot));

            path.reset();
            path.moveTo(left, bottom);
            path.cubicTo(left + foot * .56f, bottom,
                    left + foot, bottom - foot * .44f,
                    left + foot, bottom - foot);
            path.lineTo(left + foot, top + radius);
            path.quadTo(left + foot, top, left + foot + radius, top);
            path.lineTo(right - foot - radius, top);
            path.quadTo(right - foot, top, right - foot, top + radius);
            path.lineTo(right - foot, bottom - foot);
            path.cubicTo(right - foot, bottom - foot * .44f,
                    right - foot * .56f, bottom,
                    right, bottom);
            path.close();
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}

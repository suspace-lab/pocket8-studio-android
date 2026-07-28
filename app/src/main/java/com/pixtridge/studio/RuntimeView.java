package com.pixtridge.studio;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@android.annotation.SuppressLint("ViewConstructor") final class RuntimeView extends View implements Runnable {
    interface Listener {
        void onRuntimeError(String message);
        void onExit();
        void onMenu();
        boolean onSaveState();
        boolean onLoadState();
        void onScreenshot(Bitmap bitmap);
        void onRestart();
        void onControls();
    }

    private static final int SAMPLE_RATE = 22050;
    private static final String[] UTILITY_LABELS = {"Pause", "Save", "Load", "More"};
    private static final String[] EDIT_UTILITY_LABELS = {"-5%", "+5%", "Reset", "Reset all"};
    private static final String CONTROL_PREFERENCES = "com.pixtridge.studio.PLAYER_CONTROLS";
    private static final String PORTRAIT_PREFIX = "portrait.";
    private static final String LANDSCAPE_PREFIX = "landscape.";
    private static final int INVALID_POINTER_ID = -1;
    private static final int A11Y_BACK = 1;
    private static final int A11Y_HEADER_MENU = 2;
    private static final int A11Y_PAUSE = 3;
    private static final int A11Y_SAVE = 4;
    private static final int A11Y_LOAD = 5;
    private static final int A11Y_MORE = 6;
    private static final int A11Y_SPEED = 7;
    private static final int A11Y_LEFT = 8;
    private static final int A11Y_UP = 9;
    private static final int A11Y_RIGHT = 10;
    private static final int A11Y_DOWN = 11;
    private static final int A11Y_B = 12;
    private static final int A11Y_A = 13;
    private static final int A11Y_GAME_MENU = 14;
    private static final int A11Y_SPEED_SEGMENT_START = 15;
    private final NativeRuntime runtime;
    private final Listener listener;
    private final Bitmap frame = Bitmap.createBitmap(240, 136, Bitmap.Config.RGB_565);
    private final Object frameLock = new Object();
    private final short[] audio = new short[1470];
    private final Paint pixels = new Paint();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final PlayerLayout layout = new PlayerLayout();
    private final PlayerControlProfile portraitControls;
    private final PlayerControlProfile landscapeControls;
    private final SharedPreferences controlPreferences;
    private final RuntimeAccessibilityHelper accessibilityHelper;
    private final ScaleGestureDetector editScaleDetector;
    private final float density;
    private final float scaledDensity;
    private final Typeface sans = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface sansMedium = Typeface.create("sans-serif", Typeface.BOLD);

    private volatile boolean active;
    private volatile boolean paused;
    private volatile int speedIndex = PlayerSpeed.DEFAULT_INDEX;
    private volatile int buttons;
    private boolean pictureInPicturePresentation;
    private final AtomicInteger pendingButtonPulses = new AtomicInteger();
    private Thread renderThread;
    private AudioTrack audioTrack;
    private String lastError = "";
    private String cartTitle = "PICO-8 Cart";
    private String badge = "SAVED";
    private PlayerLayout.Action tapCandidate = PlayerLayout.Action.NONE;
    private int bottomSafeInset;
    private boolean editingControls;
    private boolean editWasPaused;
    private boolean editLandscape;
    private String editPreviousBadge = "RUNNING";
    private PlayerControlProfile editingProfile;
    private PlayerControlProfile editOriginalProfile;
    private PlayerControlProfile.Control selectedControl = PlayerControlProfile.Control.NONE;
    private int editToolCandidate = -1;
    private int editActivePointerId = INVALID_POINTER_ID;
    private boolean editDragging;
    private boolean editScaleSliderDragging;
    private int speedSegmentCandidate = -1;
    private float editLastTouchX;
    private float editLastTouchY;

    RuntimeView(Context context, NativeRuntime runtime, Listener listener) {
        super(context);
        this.runtime = runtime;
        this.listener = listener;
        density = context.getResources().getDisplayMetrics().density;
        scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        controlPreferences = context.getSharedPreferences(CONTROL_PREFERENCES, Context.MODE_PRIVATE);
        portraitControls = loadControlProfile(PORTRAIT_PREFIX);
        landscapeControls = loadControlProfile(LANDSCAPE_PREFIX);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setHapticFeedbackEnabled(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        accessibilityHelper = new RuntimeAccessibilityHelper();
        ViewCompat.setAccessibilityDelegate(this, accessibilityHelper);
        editScaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                        return editingControls && selectedControl != PlayerControlProfile.Control.NONE;
                    }

                    @Override public boolean onScale(ScaleGestureDetector detector) {
                        if (!editingControls || editingProfile == null
                                || selectedControl == PlayerControlProfile.Control.NONE) return false;
                        ensureEditableProfile();
                        editingProfile.scale(selectedControl, detector.getScaleFactor());
                        calculateLayout();
                        accessibilityHelper.invalidateRoot();
                        invalidate();
                        return true;
                    }
                });
        pixels.setFilterBitmap(false);
        stroke.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        setBackgroundColor(PlayerTheme.BACKGROUND);
    }

    void setCartTitle(String title) {
        cartTitle = title == null || title.trim().isEmpty() ? "PICO-8 Cart" : title.trim();
        paused = false;
        speedIndex = PlayerSpeed.DEFAULT_INDEX;
        buttons = 0;
        pendingButtonPulses.set(0);
        badge = "RUNNING";
        updateAudioPlayback();
        invalidate();
    }

    void setActive(boolean active) {
        this.active = active;
        if (active) {
            lastError = "";
            requestFocus();
            ensureThread();
        }
        updateAudioPlayback();
        invalidate();
    }

    void setPictureInPicturePresentation(boolean enabled) {
        pictureInPicturePresentation = enabled;
        setFocusable(!enabled);
        setFocusableInTouchMode(!enabled);
        invalidate();
    }

    void setBottomSafeInset(int inset) {
        int safeInset = Math.max(0, inset);
        if (bottomSafeInset == safeInset) return;
        bottomSafeInset = safeInset;
        calculateLayout();
        accessibilityHelper.invalidateRoot();
        invalidate();
    }

    private void ensureThread() {
        if (renderThread != null && renderThread.isAlive()) return;
        renderThread = new Thread(this, "pixtridge-render");
        renderThread.start();
    }

    @Override public void run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
        ensureAudio();
        while (!Thread.currentThread().isInterrupted()) {
            long started = System.nanoTime();
            if (active && !paused) {
                int currentSpeed = speedIndex;
                int runs = PlayerSpeed.framesPerTick(currentSpeed);
                int heldButtons = buttons;
                int pulseButtons = pendingButtonPulses.getAndSet(0);
                int samples = 0;
                for (int i = 0; i < runs; i++) {
                    int frameButtons = heldButtons | (i == 0 ? pulseButtons : 0);
                    synchronized (frameLock) { samples = runtime.runFrame(frame, audio, frameButtons); }
                }
                postInvalidateOnAnimation();
                if (PlayerSpeed.playsAudio(currentSpeed) && samples > 0 && audioTrack != null) {
                    audioTrack.write(audio, 0, samples, AudioTrack.WRITE_NON_BLOCKING);
                }
                String error = runtime.getLastError();
                if (error != null && !error.isEmpty() && !error.equals(lastError)) {
                    lastError = error;
                    post(() -> listener.onRuntimeError(error));
                }
            }
            long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
            try {
                Thread.sleep(Math.max(1, PlayerSpeed.tickMillis(speedIndex) - elapsedMs));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void ensureAudio() {
        int minimum = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        audioTrack = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(minimum, audio.length * 4))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        post(this::updateAudioPlayback);
    }

    private void updateAudioPlayback() {
        if (audioTrack == null) return;
        try {
            if (active && !paused && PlayerSpeed.playsAudio(speedIndex)) {
                if (audioTrack.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) audioTrack.play();
            } else if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                audioTrack.pause();
                audioTrack.flush();
            }
        } catch (IllegalStateException ignored) {}
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (editingControls && editLandscape != isLandscape(width, height)) {
            finishControlLayoutEditing(false);
        }
        calculateLayout();
        accessibilityHelper.invalidateRoot();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (pictureInPicturePresentation) {
            drawPictureInPictureFrame(canvas);
            return;
        }
        calculateLayout();
        canvas.drawColor(PlayerTheme.BACKGROUND);
        drawHeader(canvas);
        drawScreen(canvas);
        if (editingControls) drawEditUtilities(canvas);
        else drawUtilities(canvas);
        drawDeck(canvas);
    }

    private void drawPictureInPictureFrame(Canvas canvas) {
        canvas.drawColor(Color.BLACK);
        int frameWidth = runtime.frameWidth();
        int frameHeight = runtime.frameHeight();
        float scale = Math.min(getWidth() / (float)Math.max(1, frameWidth),
                getHeight() / (float)Math.max(1, frameHeight));
        float width = frameWidth * scale;
        float height = frameHeight * scale;
        Rect source = new Rect(0, 0, frameWidth, frameHeight);
        RectF destination = new RectF((getWidth() - width) * .5f,
                (getHeight() - height) * .5f,
                (getWidth() + width) * .5f,
                (getHeight() + height) * .5f);
        synchronized (frameLock) {
            canvas.drawBitmap(frame, source, destination, pixels);
        }
    }

    private void drawHeader(Canvas canvas) {
        if (editingControls) {
            drawEditHeader(canvas);
            return;
        }
        if (tapCandidate == PlayerLayout.Action.BACK) drawHeaderFeedback(canvas, layout.back);
        if (tapCandidate == PlayerLayout.Action.MENU) drawHeaderFeedback(canvas, layout.menu);

        stroke.setStrokeWidth(dp(2.1f));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(PlayerTheme.TEXT_SECONDARY);
        path.reset();
        path.moveTo(layout.back.centerX() + dp(4), layout.back.centerY() - dp(8));
        path.lineTo(layout.back.centerX() - dp(4), layout.back.centerY());
        path.lineTo(layout.back.centerX() + dp(4), layout.back.centerY() + dp(8));
        canvas.drawPath(path, stroke);

        fill.setColor(PlayerTheme.TEXT_SECONDARY);
        for (int i = -1; i <= 1; i++) {
            canvas.drawCircle(layout.menu.centerX(), layout.menu.centerY() + dp(i * 6), dp(1.5f), fill);
        }

        text.setTypeface(sansMedium);
        text.setTextSize(sp(layout.landscape ? 14 : 16));
        text.setColor(PlayerTheme.TEXT);
        text.setTextAlign(Paint.Align.LEFT);
        String visibleTitle = ellipsize(cartTitle, layout.title.width());
        Paint.FontMetrics titleMetrics = text.getFontMetrics();
        float titleY = layout.title.top + dp(17) - (titleMetrics.ascent + titleMetrics.descent) * .5f;
        canvas.drawText(visibleTitle, layout.title.left, titleY, text);

        float statusY = layout.title.bottom - dp(8);
        fill.setColor("PAUSED".equals(badge) ? PlayerTheme.TEXT_MUTED
                : ("SAVED".equals(badge) || "LOADED".equals(badge)
                || "CONTROLS_SAVED".equals(badge)) ? PlayerTheme.SUCCESS
                : PlayerTheme.ACCENT_PRESSED);
        canvas.drawCircle(layout.title.left + dp(3), statusY, dp(2.2f), fill);
        text.setTypeface(sans);
        text.setTextSize(sp(9));
        text.setColor(PlayerTheme.TEXT_MUTED);
        canvas.drawText(statusLabel(), layout.title.left + dp(10),
                statusY - (text.ascent() + text.descent()) * .5f, text);
    }

    private void drawEditHeader(Canvas canvas) {
        if (tapCandidate == PlayerLayout.Action.BACK) drawHeaderFeedback(canvas, layout.back);
        if (tapCandidate == PlayerLayout.Action.MENU) drawHeaderFeedback(canvas, layout.menu);
        drawVectorIcon(canvas, R.drawable.ic_lucide_x, layout.back.centerX(), layout.back.centerY(),
                22, PlayerTheme.TEXT_SECONDARY);
        drawVectorIcon(canvas, R.drawable.ic_lucide_save, layout.menu.centerX(), layout.menu.centerY(),
                22, PlayerTheme.TEXT);

        text.setTypeface(sansMedium);
        text.setTextSize(sp(layout.landscape ? 14 : 16));
        text.setColor(PlayerTheme.TEXT);
        text.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics titleMetrics = text.getFontMetrics();
        float titleY = layout.title.top + dp(17) - (titleMetrics.ascent + titleMetrics.descent) * .5f;
        canvas.drawText("Customize controls", layout.title.left, titleY, text);

        float statusY = layout.title.bottom - dp(8);
        fill.setColor(PlayerTheme.ACCENT_PRESSED);
        canvas.drawCircle(layout.title.left + dp(3), statusY, dp(2.2f), fill);
        text.setTypeface(sans);
        text.setTextSize(sp(9));
        text.setColor(PlayerTheme.TEXT_MUTED);
        String hint = selectedControl == PlayerControlProfile.Control.NONE
                ? "Tap a control to select it"
                : controlLabel(selectedControl) + " selected · drag or use size slider";
        canvas.drawText(hint, layout.title.left + dp(10),
                statusY - (text.ascent() + text.descent()) * .5f, text);
    }

    private void drawHeaderFeedback(Canvas canvas, PlayerLayout.Region region) {
        fill.setColor(PlayerTheme.ACCENT_SOFT);
        rect.set(region.left + dp(3), region.top + dp(3), region.right - dp(3), region.bottom - dp(3));
        canvas.drawRoundRect(rect, dp(10), dp(10), fill);
    }

    private String statusLabel() {
        switch (badge) {
            case "PAUSED": return "Paused";
            case "SPEED": return PlayerSpeed.label(speedIndex) + "× speed";
            case "SAVED": return "State saved";
            case "LOADED": return "State loaded";
            case "RESTARTED": return "Restarted";
            case "CONTROLS_SAVED": return "Control layout saved";
            default: return "Playing";
        }
    }

    private void drawScreen(Canvas canvas) {
        PlayerLayout.Region screen = layout.screen;
        rect.set(screen.left, screen.top, screen.right, screen.bottom);
        fill.setColor(PlayerTheme.SCREEN_BORDER);
        canvas.drawRoundRect(rect, dp(12), dp(12), fill);

        float inset = dp(1);
        float availableWidth = Math.max(1f, screen.width() - inset * 2);
        float availableHeight = Math.max(1f, screen.height() - inset * 2);
        float aspect = runtime.frameWidth() / (float)runtime.frameHeight();
        float frameWidth = Math.min(availableWidth, availableHeight * aspect);
        float frameHeight = frameWidth / aspect;
        RectF destination = new RectF(screen.centerX() - frameWidth * .5f,
                screen.centerY() - frameHeight * .5f,
                screen.centerX() + frameWidth * .5f,
                screen.centerY() + frameHeight * .5f);
        Rect source = new Rect(0, 0, runtime.frameWidth(), runtime.frameHeight());
        canvas.save();
        path.reset();
        path.addRoundRect(new RectF(screen.left + inset, screen.top + inset,
                screen.right - inset, screen.bottom - inset), dp(11), dp(11), Path.Direction.CW);
        canvas.clipPath(path);
        synchronized (frameLock) { canvas.drawBitmap(frame, source, destination, pixels); }
        canvas.restore();
    }

    private void drawUtilities(Canvas canvas) {
        for (int i = 0; i < layout.utilities.length; i++) {
            boolean selected = i == 0 && paused;
            boolean pressed = tapCandidate == PlayerLayout.UTILITY_ACTIONS[i];
            int color = selected ? PlayerTheme.ACCENT_SOFT
                    : pressed ? PlayerTheme.SURFACE_PRESSED : PlayerTheme.SURFACE;
            drawCompactUtilitySurface(canvas, layout.utilities[i], color);
            String label = i == 0 && paused ? "Resume" : UTILITY_LABELS[i];
            float centerX = layout.utilities[i].centerX();
            float centerY = layout.utilities[i].centerY();
            int foreground = selected ? PlayerTheme.TEXT : PlayerTheme.TEXT_SECONDARY;
            drawUtilityIcon(canvas, PlayerLayout.UTILITY_ACTIONS[i], centerX - dp(17),
                    centerY, foreground);
            drawText(canvas, label, centerX + dp(7), centerY,
                    layout.landscape ? 7.2f : 8.2f, foreground,
                    selected ? sansMedium : sans);
        }
    }

    private void drawEditUtilities(Canvas canvas) {
        for (int i = 0; i < layout.utilities.length; i++) {
            boolean enabled = selectedControl != PlayerControlProfile.Control.NONE || i == 3;
            boolean pressed = editToolCandidate == i;
            int surface = pressed ? PlayerTheme.SURFACE_PRESSED : PlayerTheme.SURFACE;
            drawCompactUtilitySurface(canvas, layout.utilities[i], surface);
            float centerX = layout.utilities[i].centerX();
            float centerY = layout.utilities[i].centerY();
            int color = enabled ? PlayerTheme.TEXT_SECONDARY : PlayerTheme.TEXT_MUTED;
            drawText(canvas, EDIT_UTILITY_LABELS[i], centerX, centerY,
                    layout.landscape ? 7.2f : 8.2f, color, i < 2 ? sansMedium : sans);
        }
    }

    private void drawCompactUtilitySurface(Canvas canvas, PlayerLayout.Region region, int color) {
        fill.setColor(color);
        rect.set(region.left, region.top, region.right, region.bottom);
        canvas.drawRoundRect(rect, dp(9), dp(9), fill);
    }

    private void drawUtilityIcon(Canvas canvas, PlayerLayout.Action action, float x, float y, int color) {
        int resource = action == PlayerLayout.Action.PAUSE
                ? paused ? R.drawable.ic_lucide_play : R.drawable.ic_lucide_pause
                : action == PlayerLayout.Action.SAVE ? R.drawable.ic_lucide_save
                : action == PlayerLayout.Action.LOAD ? R.drawable.ic_lucide_rotate_ccw
                : R.drawable.ic_lucide_ellipsis;
        drawVectorIcon(canvas, resource, x, y, 15, color);
    }

    private void drawVectorIcon(Canvas canvas, int resource, float x, float y, int sizeDp, int color) {
        Drawable icon = IdeTheme.icon(getContext(), resource, sizeDp, color);
        if (icon == null) return;
        int half = Math.round(dp(sizeDp * .5f));
        icon.setBounds(Math.round(x) - half, Math.round(y) - half,
                Math.round(x) + half, Math.round(y) + half);
        icon.draw(canvas);
    }

    private void drawDeck(Canvas canvas) {
        fill.setColor(PlayerTheme.BACKGROUND);
        canvas.drawRect(layout.deck.left, layout.deck.top, layout.deck.right, layout.deck.bottom, fill);
        drawSpeed(canvas);
        drawDpad(canvas);
        drawActionButton(canvas, layout.actionA, "A", PlayerTheme.ACTION_A, (buttons & (1 << 5)) != 0);
        drawActionButton(canvas, layout.actionB, "B", PlayerTheme.ACTION_B, (buttons & (1 << 4)) != 0);
        drawSmallPill(canvas, layout.gameMenu, "MENU", (buttons & (1 << 6)) != 0);
        if (editingControls) drawControlSelection(canvas);
    }

    private void drawSpeed(Canvas canvas) {
        PlayerLayout.Region speed = layout.speed;
        drawText(canvas, editingControls ? "Size" : "Speed",
                layout.speedLabel.centerX(), layout.speedLabel.centerY(),
                7.6f, PlayerTheme.TEXT_SECONDARY, sansMedium);
        drawFlatRegion(canvas, speed, PlayerTheme.SURFACE, 16);
        if (editingControls) {
            drawScaleSlider(canvas);
        } else {
            drawPlaybackSpeedSegments(canvas);
        }
    }

    private void drawPlaybackSpeedSegments(Canvas canvas) {
        PlayerLayout.Region speed = layout.speed;
        float segmentWidth = speed.width() / PlayerSpeed.PRESETS.length;
        int visualIndex = speedSegmentCandidate >= 0 ? speedSegmentCandidate : speedIndex;
        float selectedLeft = speed.left + visualIndex * segmentWidth;

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.SQUARE);
        stroke.setStrokeWidth(dp(.75f));
        stroke.setColor(PlayerTheme.CONTROL);
        for (int index = 1; index < PlayerSpeed.PRESETS.length; index++) {
            float x = speed.left + index * segmentWidth;
            canvas.drawLine(x, speed.top + dp(8), x, speed.bottom - dp(8), stroke);
        }
        stroke.setStyle(Paint.Style.FILL);

        rect.set(selectedLeft + dp(2), speed.top + dp(2),
                selectedLeft + segmentWidth - dp(2), speed.bottom - dp(2));
        fill.setColor(speedSegmentCandidate >= 0 ? PlayerTheme.ACCENT_PRESSED : PlayerTheme.ACCENT);
        canvas.drawRoundRect(rect, dp(14), dp(14), fill);

        for (int index = 0; index < PlayerSpeed.PRESETS.length; index++) {
            drawText(canvas, PlayerSpeed.label(index) + "×",
                    speed.left + (index + .5f) * segmentWidth, speed.centerY(),
                    7.6f, index == visualIndex ? PlayerTheme.TEXT : PlayerTheme.TEXT_SECONDARY,
                    sansMedium);
        }
    }

    private void drawScaleSlider(Canvas canvas) {
        float left = layout.speedTrack.left;
        float right = layout.speedTrack.right;
        float y = layout.speed.centerY();
        float progress = (selectedScale() - PlayerControlProfile.MIN_SCALE)
                / (PlayerControlProfile.MAX_SCALE - PlayerControlProfile.MIN_SCALE);
        float thumbX = left + Math.max(0f, Math.min(1f, progress)) * (right - left);
        boolean enabled = selectedControl != PlayerControlProfile.Control.NONE;
        String percentage = enabled ? Math.round(selectedScale() * 100f) + "%" : "—";
        drawText(canvas, percentage, layout.speed.left + dp(24), y,
                8.2f, enabled ? PlayerTheme.TEXT_SECONDARY : PlayerTheme.TEXT_MUTED, sansMedium);
        drawSliderRail(canvas, left, right, y, thumbX, enabled);
    }

    private void drawSliderRail(Canvas canvas, float left, float right, float y,
                                float thumbX, boolean enabled) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(dp(3.5f));
        stroke.setColor(PlayerTheme.CONTROL_DARK);
        canvas.drawLine(left, y, right, y, stroke);
        if (enabled) {
            stroke.setColor(PlayerTheme.ACCENT_PRESSED);
            canvas.drawLine(left, y, thumbX, y, stroke);
        }
        fill.setColor(enabled ? PlayerTheme.ACCENT_PRESSED : PlayerTheme.TEXT_MUTED);
        canvas.drawCircle(thumbX, y, dp(6), fill);
        fill.setColor(PlayerTheme.TEXT);
        canvas.drawCircle(thumbX, y, dp(2), fill);
    }

    private void drawControlSelection(Canvas canvas) {
        if (selectedControl == PlayerControlProfile.Control.NONE) return;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(PlayerTheme.ACCENT_PRESSED);
        if (selectedControl == PlayerControlProfile.Control.DPAD) {
            canvas.drawCircle(layout.dpadX, layout.dpadY, layout.dpadRadius + dp(5), stroke);
        } else if (selectedControl == PlayerControlProfile.Control.A
                || selectedControl == PlayerControlProfile.Control.B) {
            PlayerLayout.Circle circle = selectedControl == PlayerControlProfile.Control.A
                    ? layout.actionA : layout.actionB;
            canvas.drawCircle(circle.x, circle.y, circle.radius + dp(5), stroke);
        } else {
            rect.set(layout.gameMenu.left - dp(5), layout.gameMenu.top - dp(5),
                    layout.gameMenu.right + dp(5), layout.gameMenu.bottom + dp(5));
            canvas.drawRoundRect(rect, dp(11), dp(11), stroke);
        }
    }

    private void drawDpad(Canvas canvas) {
        float x = layout.dpadX;
        float y = layout.dpadY;
        float radius = layout.dpadRadius;
        float arm = radius * .37f;
        buildDpadPath(x, y, radius, arm, 0);
        fill.setColor(PlayerTheme.CONTROL);
        canvas.drawPath(path, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(PlayerTheme.SCREEN_BORDER);
        canvas.drawPath(path, stroke);
        fill.setColor(PlayerTheme.CONTROL_DARK);
        canvas.drawCircle(x, y, arm * .30f, fill);
        drawArrow(canvas, x - radius * .62f, y, PlayerLayout.Action.LEFT,
                (buttons & 1) != 0, radius * .13f);
        drawArrow(canvas, x + radius * .62f, y, PlayerLayout.Action.RIGHT,
                (buttons & 2) != 0, radius * .13f);
        drawArrow(canvas, x, y - radius * .62f, PlayerLayout.Action.UP,
                (buttons & 4) != 0, radius * .13f);
        drawArrow(canvas, x, y + radius * .62f, PlayerLayout.Action.DOWN,
                (buttons & 8) != 0, radius * .13f);
    }

    private void buildDpadPath(float x, float y, float radius, float arm, float offsetY) {
        path.reset();
        path.moveTo(x - arm, y - radius + offsetY);
        path.lineTo(x + arm, y - radius + offsetY);
        path.lineTo(x + arm, y - arm + offsetY);
        path.lineTo(x + radius, y - arm + offsetY);
        path.lineTo(x + radius, y + arm + offsetY);
        path.lineTo(x + arm, y + arm + offsetY);
        path.lineTo(x + arm, y + radius + offsetY);
        path.lineTo(x - arm, y + radius + offsetY);
        path.lineTo(x - arm, y + arm + offsetY);
        path.lineTo(x - radius, y + arm + offsetY);
        path.lineTo(x - radius, y - arm + offsetY);
        path.lineTo(x - arm, y - arm + offsetY);
        path.close();
    }

    private void drawArrow(Canvas canvas, float x, float y, PlayerLayout.Action direction,
                           boolean pressed, float size) {
        path.reset();
        if (direction == PlayerLayout.Action.LEFT) {
            path.moveTo(x - size, y); path.lineTo(x + size * .65f, y - size); path.lineTo(x + size * .65f, y + size);
        } else if (direction == PlayerLayout.Action.RIGHT) {
            path.moveTo(x + size, y); path.lineTo(x - size * .65f, y - size); path.lineTo(x - size * .65f, y + size);
        } else if (direction == PlayerLayout.Action.UP) {
            path.moveTo(x, y - size); path.lineTo(x - size, y + size * .65f); path.lineTo(x + size, y + size * .65f);
        } else {
            path.moveTo(x, y + size); path.lineTo(x - size, y - size * .65f); path.lineTo(x + size, y - size * .65f);
        }
        path.close();
        fill.setColor(pressed ? PlayerTheme.ACCENT_PRESSED : PlayerTheme.TEXT_MUTED);
        canvas.drawPath(path, fill);
    }

    private void drawActionButton(Canvas canvas, PlayerLayout.Circle circle, String label,
                                  int color, boolean pressed) {
        fill.setColor(pressed ? lighten(color, 18) : color);
        canvas.drawCircle(circle.x, circle.y, circle.radius, fill);
        drawText(canvas, label, circle.x, circle.y + sp(1), Math.max(12, circle.radius / scaledDensity * .60f),
                PlayerTheme.TEXT, sansMedium);
    }

    private void drawSmallPill(Canvas canvas, PlayerLayout.Region region, String label, boolean pressed) {
        drawFlatRegion(canvas, region, pressed ? PlayerTheme.CONTROL_PRESSED : PlayerTheme.CONTROL, 8);
        drawText(canvas, label, region.centerX(), region.centerY(), 7.4f, PlayerTheme.TEXT, sansMedium);
    }

    private void drawFlatRegion(Canvas canvas, PlayerLayout.Region region, int color, float radiusDp) {
        fill.setColor(color);
        rect.set(region.left, region.top, region.right, region.bottom);
        canvas.drawRoundRect(rect, dp(radiusDp), dp(radiusDp), fill);
    }

    private void drawText(Canvas canvas, String value, float x, float centerY, float sp,
                          int color, Typeface typeface) {
        text.setTypeface(typeface);
        text.setTextSize(sp(sp));
        text.setColor(color);
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics metrics = text.getFontMetrics();
        canvas.drawText(value, x, centerY - (metrics.ascent + metrics.descent) * .5f, text);
    }

    private String ellipsize(String value, float maximumWidth) {
        if (text.measureText(value) <= maximumWidth) return value;
        String suffix = "…";
        int end = value.length();
        while (end > 1 && text.measureText(value.substring(0, end) + suffix) > maximumWidth) end--;
        return value.substring(0, Math.max(1, end)) + suffix;
    }

    private void calculateLayout() {
        PlayerControlProfile profile = editingControls && editingProfile != null
                ? editingProfile : activeControlProfile();
        layout.calculate(getWidth(), getHeight(), density, bottomSafeInset, profile);
    }

    private PlayerControlProfile activeControlProfile() {
        return isLandscape(getWidth(), getHeight()) ? landscapeControls : portraitControls;
    }

    private static boolean isLandscape(float width, float height) {
        return width > height * 1.25f;
    }

    void beginControlLayoutEditing() {
        if (editingControls) return;
        calculateLayout();
        editLandscape = isLandscape(getWidth(), getHeight());
        editingProfile = editLandscape ? landscapeControls : portraitControls;
        editOriginalProfile = editingProfile.copy();
        editWasPaused = paused;
        editPreviousBadge = badge;
        editingControls = true;
        paused = true;
        buttons = 0;
        selectedControl = PlayerControlProfile.Control.DPAD;
        ensureEditableProfile();
        tapCandidate = PlayerLayout.Action.NONE;
        editToolCandidate = -1;
        editScaleSliderDragging = false;
        speedSegmentCandidate = -1;
        updateAudioPlayback();
        calculateLayout();
        accessibilityHelper.invalidateRoot();
        invalidate();
    }

    boolean cancelControlLayoutEditing() {
        if (!editingControls) return false;
        finishControlLayoutEditing(false);
        return true;
    }

    boolean isEditingControlLayout() { return editingControls; }

    private void finishControlLayoutEditing(boolean save) {
        if (!editingControls) return;
        if (save) {
            saveControlProfile(editLandscape ? LANDSCAPE_PREFIX : PORTRAIT_PREFIX, editingProfile);
        } else if (editOriginalProfile != null && editingProfile != null) {
            editingProfile.copyFrom(editOriginalProfile);
        }
        editingControls = false;
        paused = editWasPaused;
        buttons = 0;
        badge = save ? "CONTROLS_SAVED" : editPreviousBadge;
        editingProfile = null;
        editOriginalProfile = null;
        selectedControl = PlayerControlProfile.Control.NONE;
        editToolCandidate = -1;
        editActivePointerId = INVALID_POINTER_ID;
        editScaleSliderDragging = false;
        speedSegmentCandidate = -1;
        tapCandidate = PlayerLayout.Action.NONE;
        updateAudioPlayback();
        calculateLayout();
        accessibilityHelper.invalidateRoot();
        invalidate();
    }

    private void ensureEditableProfile() {
        if (editingProfile == null || editingProfile.customized) return;
        layout.captureProfile(editingProfile);
    }

    private float selectedScale() {
        if (editingProfile == null || selectedControl == PlayerControlProfile.Control.NONE
                || !editingProfile.customized) return 1f;
        PlayerControlProfile.Placement placement = editingProfile.placement(selectedControl);
        return placement == null ? 1f : placement.scale;
    }

    private String controlLabel(PlayerControlProfile.Control control) {
        switch (control) {
            case DPAD: return "D-pad";
            case A: return "A button";
            case B: return "B button";
            case MENU: return "Menu button";
            default: return "Control";
        }
    }

    private PlayerControlProfile loadControlProfile(String prefix) {
        PlayerControlProfile profile = new PlayerControlProfile();
        if (!controlPreferences.getBoolean(prefix + "customized", false)) return profile;
        profile.customized = true;
        loadPlacement(prefix + "dpad.", profile.dpad);
        loadPlacement(prefix + "a.", profile.actionA);
        loadPlacement(prefix + "b.", profile.actionB);
        loadPlacement(prefix + "menu.", profile.menu);
        return profile;
    }

    private void loadPlacement(String prefix, PlayerControlProfile.Placement placement) {
        placement.set(controlPreferences.getFloat(prefix + "x", .5f),
                controlPreferences.getFloat(prefix + "y", .5f),
                controlPreferences.getFloat(prefix + "scale", 1f));
    }

    private void saveControlProfile(String prefix, PlayerControlProfile profile) {
        SharedPreferences.Editor editor = controlPreferences.edit()
                .putBoolean(prefix + "customized", profile != null && profile.customized);
        if (profile != null && profile.customized) {
            savePlacement(editor, prefix + "dpad.", profile.dpad);
            savePlacement(editor, prefix + "a.", profile.actionA);
            savePlacement(editor, prefix + "b.", profile.actionB);
            savePlacement(editor, prefix + "menu.", profile.menu);
        }
        editor.apply();
    }

    private void savePlacement(SharedPreferences.Editor editor, String prefix,
                               PlayerControlProfile.Placement placement) {
        editor.putFloat(prefix + "x", placement.x)
                .putFloat(prefix + "y", placement.y)
                .putFloat(prefix + "scale", placement.scale);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (pictureInPicturePresentation) return false;
        if (editingControls) return onControlEditTouchEvent(event);
        int actionMasked = event.getActionMasked();
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            PlayerLayout.Action action = layout.hit(event.getX(), event.getY());
            boolean speedSegment = action == PlayerLayout.Action.SPEED;
            speedSegmentCandidate = speedSegment
                    ? PlayerSpeed.segmentIndex(event.getX(), layout.speed.left, layout.speed.right)
                    : -1;
            tapCandidate = PlayerLayout.isGameplay(action) || speedSegment
                    ? PlayerLayout.Action.NONE : action;
        }
        updateGameButtons(event);
        if (actionMasked == MotionEvent.ACTION_UP) {
            if (speedSegmentCandidate >= 0) {
                if (layout.speedTouch.contains(event.getX(), event.getY())
                        && PlayerSpeed.segmentIndex(event.getX(), layout.speed.left,
                        layout.speed.right) == speedSegmentCandidate) {
                    setSpeedIndex(speedSegmentCandidate);
                }
            } else {
                PlayerLayout.Action released = layout.hit(event.getX(), event.getY());
                if (released == tapCandidate && released != PlayerLayout.Action.NONE) handleCommand(released);
            }
            speedSegmentCandidate = -1;
            tapCandidate = PlayerLayout.Action.NONE;
            performClick();
        } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
            speedSegmentCandidate = -1;
            tapCandidate = PlayerLayout.Action.NONE;
        }
        invalidate();
        return true;
    }

    private boolean onControlEditTouchEvent(MotionEvent event) {
        editScaleDetector.onTouchEvent(event);
        int masked = event.getActionMasked();
        if (masked == MotionEvent.ACTION_DOWN) {
            calculateLayout();
            editActivePointerId = event.getPointerId(0);
            editLastTouchX = event.getX(0);
            editLastTouchY = event.getY(0);
            editDragging = false;
            editScaleSliderDragging = false;
            tapCandidate = PlayerLayout.Action.NONE;
            editToolCandidate = -1;
            if (layout.back.contains(editLastTouchX, editLastTouchY)) {
                tapCandidate = PlayerLayout.Action.BACK;
            } else if (layout.menu.contains(editLastTouchX, editLastTouchY)) {
                tapCandidate = PlayerLayout.Action.MENU;
            } else if (layout.speedTouch.contains(editLastTouchX, editLastTouchY)
                    && selectedControl != PlayerControlProfile.Control.NONE) {
                ensureEditableProfile();
                editScaleSliderDragging = true;
                updateSelectedScaleFromTouch(editLastTouchX);
            } else {
                for (int i = 0; i < layout.utilities.length; i++) {
                    if (layout.utilities[i].contains(editLastTouchX, editLastTouchY)) {
                        editToolCandidate = i;
                        break;
                    }
                }
                if (editToolCandidate < 0) {
                    selectedControl = layout.controlAt(editLastTouchX, editLastTouchY);
                    editDragging = selectedControl != PlayerControlProfile.Control.NONE;
                    if (editDragging) {
                        ensureEditableProfile();
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                }
            }
            accessibilityHelper.invalidateRoot();
        } else if (masked == MotionEvent.ACTION_MOVE && editScaleSliderDragging) {
            int pointerIndex = event.findPointerIndex(editActivePointerId);
            if (pointerIndex >= 0) updateSelectedScaleFromTouch(event.getX(pointerIndex));
        } else if (masked == MotionEvent.ACTION_MOVE && editDragging
                && !editScaleDetector.isInProgress() && editingProfile != null) {
            int pointerIndex = event.findPointerIndex(editActivePointerId);
            if (pointerIndex >= 0) {
                float x = event.getX(pointerIndex);
                float y = event.getY(pointerIndex);
                editingProfile.offset(selectedControl,
                        (x - editLastTouchX) / Math.max(1f, layout.controlArea.width()),
                        (y - editLastTouchY) / Math.max(1f, layout.controlArea.height()));
                editLastTouchX = x;
                editLastTouchY = y;
                calculateLayout();
                accessibilityHelper.invalidateRoot();
            }
        } else if (masked == MotionEvent.ACTION_POINTER_UP) {
            int pointerIndex = event.getActionIndex();
            if (event.getPointerId(pointerIndex) == editActivePointerId && event.getPointerCount() > 1) {
                int replacement = pointerIndex == 0 ? 1 : 0;
                editActivePointerId = event.getPointerId(replacement);
                editLastTouchX = event.getX(replacement);
                editLastTouchY = event.getY(replacement);
            }
        } else if (masked == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();
            if (tapCandidate == PlayerLayout.Action.BACK && layout.back.contains(x, y)) {
                finishControlLayoutEditing(false);
            } else if (tapCandidate == PlayerLayout.Action.MENU && layout.menu.contains(x, y)) {
                finishControlLayoutEditing(true);
            } else if (editToolCandidate >= 0
                    && layout.utilities[editToolCandidate].contains(x, y)) {
                handleEditUtility(editToolCandidate);
            }
            editActivePointerId = INVALID_POINTER_ID;
            editDragging = false;
            editScaleSliderDragging = false;
            tapCandidate = PlayerLayout.Action.NONE;
            editToolCandidate = -1;
            performClick();
        } else if (masked == MotionEvent.ACTION_CANCEL) {
            editActivePointerId = INVALID_POINTER_ID;
            editDragging = false;
            editScaleSliderDragging = false;
            tapCandidate = PlayerLayout.Action.NONE;
            editToolCandidate = -1;
        }
        invalidate();
        return true;
    }

    private void handleEditUtility(int index) {
        if (editingProfile == null) return;
        if (index == 3) {
            editingProfile.reset();
        } else if (selectedControl == PlayerControlProfile.Control.NONE) {
            return;
        } else {
            ensureEditableProfile();
            if (index == 0) editingProfile.adjustScale(
                    selectedControl, -PlayerControlProfile.SCALE_STEP);
            else if (index == 1) editingProfile.adjustScale(
                    selectedControl, PlayerControlProfile.SCALE_STEP);
            else if (index == 2) layout.resetProfileControl(editingProfile, selectedControl);
        }
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        calculateLayout();
        accessibilityHelper.invalidateRoot();
        invalidate();
    }

    @Override public boolean dispatchHoverEvent(MotionEvent event) {
        return accessibilityHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    private void updateGameButtons(MotionEvent event) {
        int masked = event.getActionMasked();
        if (masked == MotionEvent.ACTION_CANCEL || masked == MotionEvent.ACTION_UP) {
            buttons = 0;
            return;
        }
        int next = 0;
        int lifted = masked == MotionEvent.ACTION_POINTER_UP ? event.getActionIndex() : -1;
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (i == lifted) continue;
            next |= layout.gameBitsAt(event.getX(i), event.getY(i));
        }
        int newlyPressed = next & ~buttons;
        if (newlyPressed != 0) {
            pendingButtonPulses.getAndUpdate(value -> value | newlyPressed);
        }
        if (PlayerHaptics.newlyPressedDpadAndActions(buttons, next) != 0) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        buttons = next;
    }

    private void updateSelectedScaleFromTouch(float x) {
        if (editingProfile == null || selectedControl == PlayerControlProfile.Control.NONE) return;
        float width = Math.max(1f, layout.speedTrack.width());
        float progress = Math.max(0f, Math.min(1f, (x - layout.speedTrack.left) / width));
        float next = PlayerControlProfile.MIN_SCALE + progress
                * (PlayerControlProfile.MAX_SCALE - PlayerControlProfile.MIN_SCALE);
        float previous = selectedScale();
        editingProfile.setScale(selectedControl, next);
        if (Math.abs(previous - selectedScale()) >= PlayerControlProfile.SCALE_STEP * .5f) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        calculateLayout();
        accessibilityHelper.invalidateVirtualView(A11Y_SPEED);
        invalidate();
    }

    private int gameBit(PlayerLayout.Action action) {
        switch (action) {
            case LEFT: return 1;
            case RIGHT: return 2;
            case UP: return 4;
            case DOWN: return 8;
            case B: return 1 << 4;
            case A: return 1 << 5;
            case GAME_MENU: return 1 << 6;
            default: return 0;
        }
    }

    private void handleCommand(PlayerLayout.Action action) {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        switch (action) {
            case BACK: listener.onExit(); break;
            case MENU: listener.onMenu(); break;
            case SPEED: setSpeedIndex((speedIndex + 1) % PlayerSpeed.PRESETS.length); break;
            case PAUSE:
                paused = !paused;
                badge = paused ? "PAUSED" : "RUNNING";
                updateAudioPlayback();
                break;
            case SAVE:
                if (listener.onSaveState()) badge = "SAVED";
                break;
            case LOAD:
                if (loadStateAtomically()) badge = "LOADED";
                break;
            case SCREENSHOT: listener.onScreenshot(snapshotFrame()); break;
            case RESTART:
                paused = false;
                speedIndex = PlayerSpeed.DEFAULT_INDEX;
                pendingButtonPulses.set(0);
                badge = "RESTARTED";
                updateAudioPlayback();
                listener.onRestart();
                break;
            default: break;
        }
        accessibilityHelper.invalidateRoot();
        invalidate();
    }

    private boolean loadStateAtomically() {
        boolean wasPaused = paused;
        paused = true;
        buttons = 0;
        updateAudioPlayback();
        boolean loaded;
        synchronized (frameLock) {
            loaded = listener.onLoadState();
            if (loaded) runtime.runFrame(frame, audio, 0);
        }
        paused = wasPaused;
        updateAudioPlayback();
        return loaded;
    }

    int speedIndex() { return speedIndex; }

    void setSpeedIndex(int index) {
        int previous = speedIndex;
        speedIndex = PlayerSpeed.clampIndex(index);
        badge = "SPEED";
        updateAudioPlayback();
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        accessibilityHelper.invalidateVirtualView(A11Y_SPEED);
        accessibilityHelper.invalidateVirtualView(A11Y_SPEED_SEGMENT_START + previous);
        accessibilityHelper.invalidateVirtualView(A11Y_SPEED_SEGMENT_START + speedIndex);
        invalidate();
    }

    void restartCart() { handleCommand(PlayerLayout.Action.RESTART); }

    Bitmap snapshotFrame() {
        synchronized (frameLock) {
            Bitmap cropped = Bitmap.createBitmap(frame, 0, 0,
                    runtime.frameWidth(), runtime.frameHeight());
            int width = 512;
            int height = Math.round(width * runtime.frameHeight()
                    / (float)runtime.frameWidth());
            return Bitmap.createScaledBitmap(cropped, width, height, false);
        }
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        int bit = keyBit(keyCode);
        if (bit == 0) return super.onKeyDown(keyCode, event);
        buttons |= bit;
        invalidate();
        return true;
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        int bit = keyBit(keyCode);
        if (bit == 0) return super.onKeyUp(keyCode, event);
        buttons &= ~bit;
        invalidate();
        return true;
    }

    private int keyBit(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return 1;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 2;
            case KeyEvent.KEYCODE_DPAD_UP: return 4;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 8;
            case KeyEvent.KEYCODE_Z: case KeyEvent.KEYCODE_BUTTON_B: return 1 << 4;
            case KeyEvent.KEYCODE_X: case KeyEvent.KEYCODE_BUTTON_A: return 1 << 5;
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BUTTON_START: return 1 << 6;
            default: return 0;
        }
    }

    private final class RuntimeAccessibilityHelper extends ExploreByTouchHelper {
        RuntimeAccessibilityHelper() { super(RuntimeView.this); }

        @Override protected int getVirtualViewAt(float x, float y) {
            if (layout.back.contains(x, y)) return A11Y_BACK;
            if (layout.menu.contains(x, y)) return A11Y_HEADER_MENU;
            for (int index = 0; index < layout.utilities.length; index++) {
                if (layout.utilities[index].contains(x, y)) return A11Y_PAUSE + index;
            }
            if (layout.speedTouch.contains(x, y)) {
                return editingControls ? A11Y_SPEED : A11Y_SPEED_SEGMENT_START
                        + PlayerSpeed.segmentIndex(x, layout.speed.left, layout.speed.right);
            }
            if (editingControls) {
                PlayerControlProfile.Control control = layout.controlAt(x, y);
                if (control == PlayerControlProfile.Control.DPAD) return A11Y_LEFT;
                if (control == PlayerControlProfile.Control.A) return A11Y_A;
                if (control == PlayerControlProfile.Control.B) return A11Y_B;
                if (control == PlayerControlProfile.Control.MENU) return A11Y_GAME_MENU;
            }
            return virtualIdForAction(layout.hit(x, y));
        }

        @Override protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int id = A11Y_BACK; id <= A11Y_GAME_MENU; id++) {
                if (editingControls || id != A11Y_SPEED) ids.add(id);
            }
            if (!editingControls) {
                for (int index = 0; index < PlayerSpeed.PRESETS.length; index++) {
                    ids.add(A11Y_SPEED_SEGMENT_START + index);
                }
            }
        }

        @Override protected void onPopulateNodeForVirtualView(
                int virtualViewId, @NonNull AccessibilityNodeInfoCompat node) {
            node.setContentDescription(accessibilityLabel(virtualViewId));
            boolean slider = editingControls && virtualViewId == A11Y_SPEED;
            boolean speedSegment = !editingControls && isSpeedSegmentId(virtualViewId);
            node.setClassName(slider ? android.widget.SeekBar.class.getName()
                    : speedSegment ? android.widget.RadioButton.class.getName()
                    : android.widget.Button.class.getName());
            node.setPackageName(getContext().getPackageName());
            node.setBoundsInParent(accessibilityBounds(virtualViewId));
            node.setVisibleToUser(getVisibility() == VISIBLE);
            boolean enabled = active && (!editingControls || isEditNodeEnabled(virtualViewId));
            node.setEnabled(enabled);
            node.setFocusable(true);
            boolean clickable = !editingControls || enabled;
            node.setClickable(clickable);
            if (clickable) node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            if (slider && enabled) {
                node.setScrollable(true);
                node.addAction(AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD);
                node.addAction(AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD);
                float minimum = editingControls ? PlayerControlProfile.MIN_SCALE : 0f;
                float maximum = editingControls ? PlayerControlProfile.MAX_SCALE
                        : PlayerSpeed.PRESETS.length - 1f;
                float current = editingControls ? selectedScale() : speedIndex;
                node.setRangeInfo(AccessibilityNodeInfoCompat.RangeInfoCompat.obtain(
                        AccessibilityNodeInfoCompat.RangeInfoCompat.RANGE_TYPE_FLOAT,
                        minimum, maximum, current));
            }
            if (!editingControls && virtualViewId == A11Y_PAUSE) {
                node.setCheckable(true);
                node.setChecked(paused);
            }
            if (speedSegment) {
                node.setCheckable(true);
                node.setChecked(speedSegmentIndex(virtualViewId) == speedIndex);
            }
            if (editingControls) {
                PlayerControlProfile.Control control = editControlForVirtualId(virtualViewId);
                if (control != PlayerControlProfile.Control.NONE) {
                    node.setSelected(control == selectedControl);
                }
            }
        }

        @Override protected boolean onPerformActionForVirtualView(
                int virtualViewId, int action, @Nullable Bundle arguments) {
            if (!active) return false;
            if (!editingControls && isSpeedSegmentId(virtualViewId)
                    && action == AccessibilityNodeInfoCompat.ACTION_CLICK) {
                setSpeedIndex(speedSegmentIndex(virtualViewId));
                sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_SELECTED);
                invalidateVirtualView(virtualViewId);
                return true;
            }
            if (editingControls && virtualViewId == A11Y_SPEED
                    && (action == AccessibilityNodeInfoCompat.ACTION_CLICK
                    || action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD
                    || action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD)) {
                boolean forward = action != AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD;
                if (editingControls) {
                    if (!isEditNodeEnabled(virtualViewId) || editingProfile == null) return false;
                    ensureEditableProfile();
                    editingProfile.adjustScale(selectedControl, forward
                            ? PlayerControlProfile.SCALE_STEP : -PlayerControlProfile.SCALE_STEP);
                    calculateLayout();
                }
                sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_SELECTED);
                invalidateVirtualView(virtualViewId);
                invalidate();
                return true;
            }
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false;
            if (editingControls) return performEditAccessibilityAction(virtualViewId);
            PlayerLayout.Action control = actionForVirtualId(virtualViewId);
            if (control == PlayerLayout.Action.NONE) return false;
            if (PlayerLayout.isGameplay(control)) {
                int bit = gameBit(control);
                buttons |= bit;
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                invalidate();
                postDelayed(() -> {
                    buttons &= ~bit;
                    invalidate();
                }, 120);
            } else {
                handleCommand(control);
            }
            sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED);
            invalidateVirtualView(virtualViewId);
            return true;
        }

        private boolean performEditAccessibilityAction(int virtualViewId) {
            if (!isEditNodeEnabled(virtualViewId)) return false;
            if (virtualViewId == A11Y_BACK) finishControlLayoutEditing(false);
            else if (virtualViewId == A11Y_HEADER_MENU) finishControlLayoutEditing(true);
            else if (virtualViewId >= A11Y_PAUSE && virtualViewId <= A11Y_MORE) {
                handleEditUtility(virtualViewId - A11Y_PAUSE);
            } else {
                PlayerControlProfile.Control control = editControlForVirtualId(virtualViewId);
                if (control == PlayerControlProfile.Control.NONE) return false;
                selectedControl = control;
                ensureEditableProfile();
                calculateLayout();
                invalidateRoot();
                invalidate();
            }
            sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED);
            invalidateVirtualView(virtualViewId);
            return true;
        }
    }

    private boolean isSpeedSegmentId(int id) {
        return id >= A11Y_SPEED_SEGMENT_START
                && id < A11Y_SPEED_SEGMENT_START + PlayerSpeed.PRESETS.length;
    }

    private int speedSegmentIndex(int id) {
        return PlayerSpeed.clampIndex(id - A11Y_SPEED_SEGMENT_START);
    }

    private boolean isEditNodeEnabled(int id) {
        if (id == A11Y_BACK || id == A11Y_HEADER_MENU || id == A11Y_MORE) return true;
        if (id >= A11Y_PAUSE && id <= A11Y_LOAD) {
            return selectedControl != PlayerControlProfile.Control.NONE;
        }
        if (id == A11Y_SPEED) return selectedControl != PlayerControlProfile.Control.NONE;
        return editControlForVirtualId(id) != PlayerControlProfile.Control.NONE;
    }

    private PlayerControlProfile.Control editControlForVirtualId(int id) {
        switch (id) {
            case A11Y_LEFT: case A11Y_UP: case A11Y_RIGHT: case A11Y_DOWN:
                return PlayerControlProfile.Control.DPAD;
            case A11Y_A: return PlayerControlProfile.Control.A;
            case A11Y_B: return PlayerControlProfile.Control.B;
            case A11Y_GAME_MENU: return PlayerControlProfile.Control.MENU;
            default: return PlayerControlProfile.Control.NONE;
        }
    }

    private int virtualIdForAction(PlayerLayout.Action action) {
        switch (action) {
            case LEFT: return A11Y_LEFT;
            case UP: return A11Y_UP;
            case RIGHT: return A11Y_RIGHT;
            case DOWN: return A11Y_DOWN;
            case B: return A11Y_B;
            case A: return A11Y_A;
            case GAME_MENU: return A11Y_GAME_MENU;
            default: return ExploreByTouchHelper.INVALID_ID;
        }
    }

    private PlayerLayout.Action actionForVirtualId(int id) {
        switch (id) {
            case A11Y_BACK: return PlayerLayout.Action.BACK;
            case A11Y_HEADER_MENU: case A11Y_MORE: return PlayerLayout.Action.MENU;
            case A11Y_PAUSE: return PlayerLayout.Action.PAUSE;
            case A11Y_SAVE: return PlayerLayout.Action.SAVE;
            case A11Y_LOAD: return PlayerLayout.Action.LOAD;
            case A11Y_SPEED: return PlayerLayout.Action.SPEED;
            case A11Y_LEFT: return PlayerLayout.Action.LEFT;
            case A11Y_UP: return PlayerLayout.Action.UP;
            case A11Y_RIGHT: return PlayerLayout.Action.RIGHT;
            case A11Y_DOWN: return PlayerLayout.Action.DOWN;
            case A11Y_B: return PlayerLayout.Action.B;
            case A11Y_A: return PlayerLayout.Action.A;
            case A11Y_GAME_MENU: return PlayerLayout.Action.GAME_MENU;
            default: return PlayerLayout.Action.NONE;
        }
    }

    private String accessibilityLabel(int id) {
        if (!editingControls && isSpeedSegmentId(id)) {
            return PlayerSpeed.label(speedSegmentIndex(id)) + " times playback speed";
        }
        if (editingControls) {
            switch (id) {
                case A11Y_BACK: return "Cancel control layout changes";
                case A11Y_HEADER_MENU: return "Save control layout";
                case A11Y_PAUSE: return "Decrease selected control size by 5 percent";
                case A11Y_SAVE: return "Increase selected control size by 5 percent";
                case A11Y_LOAD: return "Reset selected control";
                case A11Y_MORE: return "Reset all controls";
                case A11Y_SPEED: return selectedControl == PlayerControlProfile.Control.NONE
                        ? "No control selected" : controlLabel(selectedControl) + ", "
                        + Math.round(selectedScale() * 100f) + " percent";
                case A11Y_LEFT: case A11Y_UP: case A11Y_RIGHT: case A11Y_DOWN:
                    return "Select D-pad";
                case A11Y_B: return "Select B button";
                case A11Y_A: return "Select A button";
                case A11Y_GAME_MENU: return "Select Menu button";
                default: return "Control layout editor";
            }
        }
        switch (id) {
            case A11Y_BACK: return "Back to editor";
            case A11Y_HEADER_MENU: return "Player options";
            case A11Y_PAUSE: return paused ? "Resume game" : "Pause game";
            case A11Y_SAVE: return "Save state";
            case A11Y_LOAD: return "Load state";
            case A11Y_MORE: return "More player actions";
            case A11Y_SPEED: return "Playback speed, " + PlayerSpeed.label(speedIndex) + " times";
            case A11Y_LEFT: return "Left";
            case A11Y_UP: return "Up";
            case A11Y_RIGHT: return "Right";
            case A11Y_DOWN: return "Down";
            case A11Y_B: return "B button";
            case A11Y_A: return "A button";
            case A11Y_GAME_MENU: return "Game menu button";
            default: return "Player control";
        }
    }

    private Rect accessibilityBounds(int id) {
        if (!editingControls && isSpeedSegmentId(id)) {
            int index = speedSegmentIndex(id);
            float segmentWidth = layout.speed.width() / PlayerSpeed.PRESETS.length;
            float left = layout.speed.left + index * segmentWidth;
            return rect(left, layout.speedTouch.top, left + segmentWidth, layout.speedTouch.bottom);
        }
        switch (id) {
            case A11Y_BACK: return rect(layout.back);
            case A11Y_HEADER_MENU: return rect(layout.menu);
            case A11Y_PAUSE: case A11Y_SAVE: case A11Y_LOAD: case A11Y_MORE:
                return rect(layout.utilities[id - A11Y_PAUSE]);
            case A11Y_SPEED: return rect(layout.speedTouch);
            case A11Y_LEFT: return rect(layout.dpadX - layout.dpadRadius,
                    layout.dpadY - layout.dpadRadius * .37f,
                    layout.dpadX - layout.dpadRadius * .18f,
                    layout.dpadY + layout.dpadRadius * .37f);
            case A11Y_RIGHT: return rect(layout.dpadX + layout.dpadRadius * .18f,
                    layout.dpadY - layout.dpadRadius * .37f,
                    layout.dpadX + layout.dpadRadius,
                    layout.dpadY + layout.dpadRadius * .37f);
            case A11Y_UP: return rect(layout.dpadX - layout.dpadRadius * .37f,
                    layout.dpadY - layout.dpadRadius,
                    layout.dpadX + layout.dpadRadius * .37f,
                    layout.dpadY - layout.dpadRadius * .18f);
            case A11Y_DOWN: return rect(layout.dpadX - layout.dpadRadius * .37f,
                    layout.dpadY + layout.dpadRadius * .18f,
                    layout.dpadX + layout.dpadRadius * .37f,
                    layout.dpadY + layout.dpadRadius);
            case A11Y_B: return rect(layout.actionB.x - layout.actionB.radius,
                    layout.actionB.y - layout.actionB.radius,
                    layout.actionB.x + layout.actionB.radius,
                    layout.actionB.y + layout.actionB.radius);
            case A11Y_A: return rect(layout.actionA.x - layout.actionA.radius,
                    layout.actionA.y - layout.actionA.radius,
                    layout.actionA.x + layout.actionA.radius,
                    layout.actionA.y + layout.actionA.radius);
            case A11Y_GAME_MENU: return rect(layout.gameMenu);
            default: return new Rect();
        }
    }

    private Rect rect(PlayerLayout.Region region) {
        return rect(region.left, region.top, region.right, region.bottom);
    }

    private Rect rect(float left, float top, float right, float bottom) {
        return new Rect(Math.round(left), Math.round(top), Math.round(right), Math.round(bottom));
    }

    private int lighten(int color, int amount) {
        return Color.rgb(Math.min(255, Color.red(color) + amount),
                Math.min(255, Color.green(color) + amount), Math.min(255, Color.blue(color) + amount));
    }

    private float dp(float value) { return value * density; }
    private float sp(float value) { return value * scaledDensity; }

    void destroy() {
        active = false;
        if (renderThread != null) renderThread.interrupt();
        if (audioTrack != null) {
            try { audioTrack.stop(); } catch (IllegalStateException ignored) {}
            audioTrack.release();
            audioTrack = null;
        }
    }
}

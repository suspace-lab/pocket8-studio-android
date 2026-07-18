package com.pocket8.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import java.util.List;

@android.annotation.SuppressLint("ViewConstructor") final class RuntimeView extends View implements Runnable {
    interface Listener {
        void onRuntimeError(String message);
        void onExit();
        void onMenu();
        void onSpeedMenu(int currentIndex);
        boolean onSaveState();
        boolean onLoadState();
        void onScreenshot(Bitmap bitmap);
        void onRestart();
        void onControls();
    }

    private static final int SAMPLE_RATE = 22050;
    private static final String[] UTILITY_LABELS = {"Pause", "Save State", "Load State", "More"};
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
    private final NativeRuntime runtime;
    private final Listener listener;
    private final Bitmap frame = Bitmap.createBitmap(128, 128, Bitmap.Config.RGB_565);
    private final Object frameLock = new Object();
    private final short[] audio = new short[1470];
    private final Paint pixels = new Paint();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final PlayerLayout layout = new PlayerLayout();
    private final RuntimeAccessibilityHelper accessibilityHelper;
    private final float density;
    private final float scaledDensity;
    private final Typeface sans = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface sansMedium = Typeface.create("sans-serif", Typeface.BOLD);

    private volatile boolean active;
    private volatile boolean paused;
    private volatile int speedIndex = PlayerSpeed.DEFAULT_INDEX;
    private volatile int buttons;
    private Thread renderThread;
    private AudioTrack audioTrack;
    private String lastError = "";
    private String cartTitle = "PICO-8 Cart";
    private String badge = "SAVED";
    private PlayerLayout.Action tapCandidate = PlayerLayout.Action.NONE;
    private int bottomSafeInset;

    RuntimeView(Context context, NativeRuntime runtime, Listener listener) {
        super(context);
        this.runtime = runtime;
        this.listener = listener;
        density = context.getResources().getDisplayMetrics().density;
        scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        setFocusable(true);
        setFocusableInTouchMode(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        accessibilityHelper = new RuntimeAccessibilityHelper();
        ViewCompat.setAccessibilityDelegate(this, accessibilityHelper);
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

    void setBottomSafeInset(int inset) {
        int safeInset = Math.max(0, inset);
        if (bottomSafeInset == safeInset) return;
        bottomSafeInset = safeInset;
        layout.calculate(getWidth(), getHeight(), density, bottomSafeInset);
        accessibilityHelper.invalidateRoot();
        invalidate();
    }

    private void ensureThread() {
        if (renderThread != null && renderThread.isAlive()) return;
        renderThread = new Thread(this, "pocket8-render");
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
                int samples = 0;
                for (int i = 0; i < runs; i++) {
                    synchronized (frameLock) { samples = runtime.runFrame(frame, audio, buttons); }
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
        layout.calculate(width, height, density, bottomSafeInset);
        accessibilityHelper.invalidateRoot();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        layout.calculate(getWidth(), getHeight(), density, bottomSafeInset);
        canvas.drawColor(PlayerTheme.BACKGROUND);
        drawHeader(canvas);
        drawScreen(canvas);
        drawUtilities(canvas);
        drawDeck(canvas);
    }

    private void drawHeader(Canvas canvas) {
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
                : ("SAVED".equals(badge) || "LOADED".equals(badge)) ? PlayerTheme.SUCCESS
                : PlayerTheme.ACCENT_PRESSED);
        canvas.drawCircle(layout.title.left + dp(3), statusY, dp(2.2f), fill);
        text.setTypeface(sans);
        text.setTextSize(sp(9));
        text.setColor(PlayerTheme.TEXT_MUTED);
        canvas.drawText(statusLabel(), layout.title.left + dp(10),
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
            default: return "Playing";
        }
    }

    private void drawScreen(Canvas canvas) {
        PlayerLayout.Region screen = layout.screen;
        rect.set(screen.left, screen.top, screen.right, screen.bottom);
        fill.setColor(PlayerTheme.SCREEN_BORDER);
        canvas.drawRoundRect(rect, dp(12), dp(12), fill);

        float inset = dp(1);
        float frameSize = Math.max(1f, Math.min(screen.width() - inset * 2, screen.height() - inset * 2));
        float frameLeft = screen.centerX() - frameSize * .5f;
        RectF destination = new RectF(frameLeft, screen.centerY() - frameSize * .5f,
                frameLeft + frameSize, screen.centerY() + frameSize * .5f);
        canvas.save();
        path.reset();
        path.addRoundRect(new RectF(screen.left + inset, screen.top + inset,
                screen.right - inset, screen.bottom - inset), dp(11), dp(11), Path.Direction.CW);
        canvas.clipPath(path);
        synchronized (frameLock) { canvas.drawBitmap(frame, null, destination, pixels); }
        canvas.restore();
    }

    private void drawUtilities(Canvas canvas) {
        for (int i = 0; i < layout.utilities.length; i++) {
            boolean selected = i == 0 && paused;
            boolean pressed = tapCandidate == PlayerLayout.UTILITY_ACTIONS[i];
            int color = selected ? PlayerTheme.ACCENT_SOFT
                    : pressed ? PlayerTheme.SURFACE_PRESSED : PlayerTheme.SURFACE;
            drawFlatRegion(canvas, layout.utilities[i], color, 10);
            String label = i == 0 && paused ? "Resume" : UTILITY_LABELS[i];
            float centerX = layout.utilities[i].centerX();
            float centerY = layout.utilities[i].centerY();
            drawUtilityIcon(canvas, PlayerLayout.UTILITY_ACTIONS[i], centerX,
                    centerY - dp(9), selected ? PlayerTheme.TEXT : PlayerTheme.TEXT_SECONDARY);
            drawText(canvas, label, centerX, centerY + dp(15),
                    layout.landscape ? 6.5f : 7.5f, selected ? PlayerTheme.TEXT : PlayerTheme.TEXT_SECONDARY,
                    selected ? sansMedium : sans);
        }
    }

    private void drawUtilityIcon(Canvas canvas, PlayerLayout.Action action, float x, float y, int color) {
        fill.setColor(color);
        stroke.setColor(color);
        stroke.setStrokeWidth(dp(1.7f));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        if (action == PlayerLayout.Action.PAUSE) {
            if (paused) {
                path.reset();
                path.moveTo(x - dp(4), y - dp(6));
                path.lineTo(x + dp(6), y);
                path.lineTo(x - dp(4), y + dp(6));
                path.close();
                canvas.drawPath(path, fill);
            } else {
                canvas.drawRoundRect(x - dp(5), y - dp(6), x - dp(1.5f), y + dp(6), dp(1), dp(1), fill);
                canvas.drawRoundRect(x + dp(1.5f), y - dp(6), x + dp(5), y + dp(6), dp(1), dp(1), fill);
            }
        } else if (action == PlayerLayout.Action.SAVE) {
            rect.set(x - dp(7), y - dp(7), x + dp(7), y + dp(7));
            canvas.drawRoundRect(rect, dp(1.5f), dp(1.5f), stroke);
            canvas.drawLine(x - dp(3.5f), y - dp(7), x - dp(3.5f), y - dp(2), stroke);
            canvas.drawLine(x + dp(3.5f), y - dp(7), x + dp(3.5f), y - dp(2), stroke);
            canvas.drawCircle(x, y + dp(3.5f), dp(2.1f), fill);
        } else if (action == PlayerLayout.Action.LOAD) {
            path.reset();
            path.addArc(x - dp(7), y - dp(7), x + dp(7), y + dp(7), -55, 285);
            canvas.drawPath(path, stroke);
            canvas.drawLine(x - dp(7), y - dp(1), x - dp(7), y - dp(7), stroke);
            canvas.drawLine(x - dp(7), y - dp(7), x - dp(1), y - dp(7), stroke);
        } else {
            for (int i = -1; i <= 1; i++) canvas.drawCircle(x + dp(i * 5), y, dp(1.7f), fill);
        }
    }

    private void drawDeck(Canvas canvas) {
        fill.setColor(PlayerTheme.BACKGROUND);
        canvas.drawRect(layout.deck.left, layout.deck.top, layout.deck.right, layout.deck.bottom, fill);
        drawSpeed(canvas);
        drawDpad(canvas);
        drawActionButton(canvas, layout.actionA, "A", PlayerTheme.ACTION_A, (buttons & (1 << 5)) != 0);
        drawActionButton(canvas, layout.actionB, "B", PlayerTheme.ACTION_B, (buttons & (1 << 4)) != 0);
        drawSmallPill(canvas, layout.gameMenu, "MENU", (buttons & (1 << 6)) != 0);
    }

    private void drawSpeed(Canvas canvas) {
        PlayerLayout.Region speed = layout.speed;
        drawFlatRegion(canvas, speed, speedIndex == PlayerSpeed.DEFAULT_INDEX
                ? PlayerTheme.SURFACE : PlayerTheme.ACCENT_SOFT, 18);
        drawText(canvas, PlayerSpeed.label(speedIndex) + "×", speed.centerX(), speed.centerY(),
                9f, PlayerTheme.TEXT, sansMedium);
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

    @Override public boolean onTouchEvent(MotionEvent event) {
        int actionMasked = event.getActionMasked();
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            PlayerLayout.Action action = layout.hit(event.getX(), event.getY());
            tapCandidate = PlayerLayout.isGameplay(action)
                    ? PlayerLayout.Action.NONE : action;
            if (PlayerLayout.isGameplay(action)) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        updateGameButtons(event);
        if (actionMasked == MotionEvent.ACTION_UP) {
            PlayerLayout.Action released = layout.hit(event.getX(), event.getY());
            if (released == tapCandidate && released != PlayerLayout.Action.NONE) handleCommand(released);
            tapCandidate = PlayerLayout.Action.NONE;
            performClick();
        } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
            tapCandidate = PlayerLayout.Action.NONE;
        }
        invalidate();
        return true;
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
            next |= gameBit(layout.hit(event.getX(i), event.getY(i)));
        }
        buttons = next;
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
            case SPEED: listener.onSpeedMenu(speedIndex); break;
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
        speedIndex = PlayerSpeed.clampIndex(index);
        badge = "SPEED";
        updateAudioPlayback();
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        accessibilityHelper.invalidateVirtualView(A11Y_SPEED);
        invalidate();
    }

    void restartCart() { handleCommand(PlayerLayout.Action.RESTART); }

    Bitmap snapshotFrame() {
        synchronized (frameLock) {
            return Bitmap.createScaledBitmap(frame, 512, 512, false);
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
            if (layout.speed.contains(x, y)) return A11Y_SPEED;
            return virtualIdForAction(layout.hit(x, y));
        }

        @Override protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int id = A11Y_BACK; id <= A11Y_GAME_MENU; id++) ids.add(id);
        }

        @Override protected void onPopulateNodeForVirtualView(
                int virtualViewId, @NonNull AccessibilityNodeInfoCompat node) {
            node.setContentDescription(accessibilityLabel(virtualViewId));
            node.setClassName(android.widget.Button.class.getName());
            node.setPackageName(getContext().getPackageName());
            node.setBoundsInParent(accessibilityBounds(virtualViewId));
            node.setVisibleToUser(getVisibility() == VISIBLE);
            node.setEnabled(active);
            node.setFocusable(true);
            node.setClickable(true);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            if (virtualViewId == A11Y_PAUSE) {
                node.setCheckable(true);
                node.setChecked(paused);
            }
        }

        @Override protected boolean onPerformActionForVirtualView(
                int virtualViewId, int action, @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || !active) return false;
            PlayerLayout.Action control = actionForVirtualId(virtualViewId);
            if (control == PlayerLayout.Action.NONE) return false;
            if (PlayerLayout.isGameplay(control)) {
                int bit = gameBit(control);
                buttons |= bit;
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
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
        switch (id) {
            case A11Y_BACK: return rect(layout.back);
            case A11Y_HEADER_MENU: return rect(layout.menu);
            case A11Y_PAUSE: case A11Y_SAVE: case A11Y_LOAD: case A11Y_MORE:
                return rect(layout.utilities[id - A11Y_PAUSE]);
            case A11Y_SPEED: return rect(layout.speed);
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

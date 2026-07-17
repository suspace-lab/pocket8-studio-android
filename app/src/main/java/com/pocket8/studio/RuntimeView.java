package com.pocket8.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.concurrent.atomic.AtomicBoolean;

@android.annotation.SuppressLint("ViewConstructor") final class RuntimeView extends View implements Runnable {
    interface ErrorListener { void onRuntimeError(String message); }
    private static final int SAMPLE_RATE = 22050;
    private final NativeRuntime runtime;
    private final ErrorListener errorListener;
    private final Bitmap frame = Bitmap.createBitmap(128, 128, Bitmap.Config.RGB_565);
    private final short[] audio = new short[1470];
    private final Paint paint = new Paint();
    private final Paint controls = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect gameRect = new Rect();
    private volatile boolean active;
    private volatile int buttons;
    private Thread renderThread;
    private AudioTrack audioTrack;
    private String lastError = "";

    RuntimeView(Context context, NativeRuntime runtime, ErrorListener errorListener) {
        super(context);
        this.runtime = runtime;
        this.errorListener = errorListener;
        setFocusable(true);
        setFocusableInTouchMode(true);
        setContentDescription("PICO-8 runtime. Touch controls include a directional pad, O, X, and pause.");
        paint.setFilterBitmap(false);
        controls.setTextAlign(Paint.Align.CENTER);
        controls.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        setBackgroundColor(Color.rgb(12, 10, 18));
    }

    void setActive(boolean active) {
        this.active = active;
        if (active) {
            lastError = "";
            requestFocus();
            ensureThread();
            if (audioTrack != null) audioTrack.play();
        } else if (audioTrack != null) {
            audioTrack.pause();
            audioTrack.flush();
        }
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
            if (active) {
                int samples = runtime.runFrame(frame, audio, buttons);
                postInvalidateOnAnimation();
                if (samples > 0 && audioTrack != null) audioTrack.write(audio, 0, samples, AudioTrack.WRITE_NON_BLOCKING);
                String error = runtime.getLastError();
                if (error != null && !error.isEmpty() && !error.equals(lastError)) {
                    lastError = error;
                    post(() -> errorListener.onRuntimeError(error));
                }
            }
            long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
            try {
                Thread.sleep(Math.max(1, 16 - elapsedMs));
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
        if (active) audioTrack.play();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.rgb(12, 10, 18));
        int width = getWidth();
        int height = getHeight();
        int gameSize = Math.min(width, Math.max(1, (int) (height * 0.62f)));
        int left = (width - gameSize) / 2;
        gameRect.set(left, 0, left + gameSize, gameSize);
        canvas.drawBitmap(frame, null, gameRect, paint);
        drawControls(canvas, gameSize);
    }

    private void drawControls(Canvas canvas, int top) {
        float width = getWidth();
        float area = Math.max(1, getHeight() - top);
        float cy = top + area * .50f;
        float dx = width * .22f;
        float dpadRadius = Math.min(width * .16f, area * .23f);
        float actionRadius = Math.min(width * .09f, area * .14f);
        float oX = width * .70f, oY = cy + actionRadius * .45f;
        float xX = width * .88f, xY = cy - actionRadius * .55f;
        float pauseX = width * .50f, pauseY = top + area * .80f;
        float pauseRadius = Math.min(width * .055f, area * .08f);

        controls.setStyle(Paint.Style.FILL);
        controls.setColor(Color.argb(205, 64, 58, 82));
        canvas.drawCircle(dx, cy, dpadRadius, controls);
        controls.setStyle(Paint.Style.STROKE);
        controls.setStrokeWidth(Math.max(2f, width * .003f));
        controls.setColor(Color.argb(150, 170, 160, 190));
        canvas.drawCircle(dx, cy, dpadRadius, controls);
        controls.setStyle(Paint.Style.FILL);
        controls.setColor(Color.argb(230, 238, 232, 246));
        controls.setTextSize(dpadRadius * .48f);
        canvas.drawText("←", dx - dpadRadius * .58f, cy + dpadRadius * .17f, controls);
        canvas.drawText("→", dx + dpadRadius * .58f, cy + dpadRadius * .17f, controls);
        canvas.drawText("↑", dx, cy - dpadRadius * .43f, controls);
        canvas.drawText("↓", dx, cy + dpadRadius * .73f, controls);
        button(canvas, oX, oY, actionRadius, "O", Color.rgb(255, 119, 168), 1 << 4);
        button(canvas, xX, xY, actionRadius, "X", Color.rgb(41, 173, 255), 1 << 5);
        button(canvas, pauseX, pauseY, pauseRadius, "Ⅱ", Color.rgb(194, 195, 199), 1 << 6);
    }

    private void button(Canvas canvas, float x, float y, float radius, String text, int color, int bit) {
        controls.setStyle(Paint.Style.FILL);
        controls.setColor((buttons & bit) != 0 ? lighten(color) : color);
        canvas.drawCircle(x, y, radius, controls);
        controls.setStyle(Paint.Style.STROKE);
        controls.setStrokeWidth(Math.max(2f, radius * .045f));
        controls.setColor(Color.argb(115, 255, 255, 255));
        canvas.drawCircle(x, y, radius, controls);
        controls.setStyle(Paint.Style.FILL);
        controls.setColor(Color.WHITE);
        controls.setTextSize(radius * .82f);
        canvas.drawText(text, x, y + radius * .35f, controls);
    }

    private int lighten(int color) {
        return Color.rgb(Math.min(255, Color.red(color) + 35),
                Math.min(255, Color.green(color) + 35), Math.min(255, Color.blue(color) + 35));
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int next = 0;
        if (event.getActionMasked() != MotionEvent.ACTION_UP && event.getActionMasked() != MotionEvent.ACTION_CANCEL) {
            for (int i = 0; i < event.getPointerCount(); i++) next |= hit(event.getX(i), event.getY(i));
        }
        buttons = next;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private int hit(float x, float y) {
        float width = getWidth();
        float top = Math.min(width, Math.max(1, getHeight() * .62f));
        if (y < top) return 0;
        float area = Math.max(1, getHeight() - top);
        float cy = top + area * .50f;
        float dx = width * .22f;
        float dpadRadius = Math.min(width * .16f, area * .23f);
        float actionRadius = Math.min(width * .09f, area * .14f);
        float oX = width * .70f, oY = cy + actionRadius * .45f;
        float xX = width * .88f, xY = cy - actionRadius * .55f;
        float pauseX = width * .50f, pauseY = top + area * .80f;
        float pauseRadius = Math.min(width * .055f, area * .08f);
        float rx = x - dx;
        float ry = y - cy;
        if (rx * rx + ry * ry < dpadRadius * dpadRadius) {
            if (Math.abs(rx) > Math.abs(ry)) return rx < 0 ? 1 : 2;
            return ry < 0 ? 4 : 8;
        }
        if (distance(x, y, oX, oY) < actionRadius) return 1 << 4;
        if (distance(x, y, xX, xY) < actionRadius) return 1 << 5;
        if (distance(x, y, pauseX, pauseY) < pauseRadius * 1.25f) return 1 << 6;
        return 0;
    }

    private float distance(float x, float y, float cx, float cy) {
        return (float) Math.hypot(x - cx, y - cy);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        int bit = keyBit(keyCode);
        if (bit == 0) return super.onKeyDown(keyCode, event);
        buttons |= bit;
        return true;
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        int bit = keyBit(keyCode);
        if (bit == 0) return super.onKeyUp(keyCode, event);
        buttons &= ~bit;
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

    void destroy() {
        active = false;
        if (renderThread != null) renderThread.interrupt();
        if (audioTrack != null) {
            audioTrack.stop();
            audioTrack.release();
            audioTrack = null;
        }
    }
}

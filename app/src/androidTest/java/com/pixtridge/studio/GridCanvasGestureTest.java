package com.pixtridge.studio;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.hamcrest.Matcher;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class GridCanvasGestureTest {
    @Rule public final ActivityScenarioRule<MainActivity> activity =
            new ActivityScenarioRule<>(MainActivity.class);

    @Test public void mapBoundaryRemainsVisibleAfterPinchingBeyondCanvas() throws Exception {
        waitForEditorReady();
        onView(withContentDescription("Map editor")).perform(click());
        SystemClock.sleep(300);

        onView(allOf(isAssignableFrom(EditorWebView.class), isDisplayed()))
                .perform(new PinchToMinimumZoom());
        SystemClock.sleep(900);

        AtomicReference<String> label = new AtomicReference<>();
        CountDownLatch labelReady = new CountDownLatch(1);
        activity.getScenario().onActivity(screen -> {
            EditorWebView editor = findEditor(screen.getWindow().getDecorView());
            assertNotNull(editor);
            editor.evaluateJavascript(
                    "document.getElementById('map-canvas').getAttribute('aria-label')",
                    value -> { label.set(value); labelReady.countDown(); });
        });
        assertTrue("Map canvas label was not returned", labelReady.await(3, TimeUnit.SECONDS));
        assertTrue("Map did not reach minimum zoom: " + label.get(),
                label.get() != null && label.get().contains("0.1 times zoom"));

        captureScreenshot("map-boundary-overflow-android.png");
    }

    @Test public void spriteBoundaryRemainsVisibleAfterPinchingBeyondCanvas() throws Exception {
        waitForEditorReady();
        onView(withContentDescription("Sprite editor")).perform(click());
        SystemClock.sleep(300);

        onView(allOf(isAssignableFrom(EditorWebView.class), isDisplayed()))
                .perform(new PinchToMinimumZoom());
        SystemClock.sleep(900);

        AtomicReference<String> status = new AtomicReference<>();
        CountDownLatch statusReady = new CountDownLatch(1);
        activity.getScenario().onActivity(screen -> {
            EditorWebView editor = findEditor(screen.getWindow().getDecorView());
            assertNotNull(editor);
            editor.evaluateJavascript(
                    "document.getElementById('sprite-canvas-status').textContent",
                    value -> { status.set(value); statusReady.countDown(); });
        });
        assertTrue("Sprite canvas status was not returned", statusReady.await(3, TimeUnit.SECONDS));
        assertTrue("Sprite did not reach minimum zoom: " + status.get(),
                status.get() != null && status.get().contains("0.5×"));

        captureScreenshot("sprite-boundary-overflow-android.png");
    }

    private static void captureScreenshot(String name) throws Exception {
        Bitmap screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        File output = new File(InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getExternalFilesDir(null), name);
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally { screenshot.recycle(); }
    }

    private void waitForEditorReady() {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        AtomicBoolean ready = new AtomicBoolean();
        while (SystemClock.uptimeMillis() < deadline) {
            activity.getScenario().onActivity(screen -> ready.set(screen.isEditorReady()));
            if (ready.get()) return;
            SystemClock.sleep(50);
        }
        throw new AssertionError("Editor WebView did not become ready within 5 seconds");
    }

    private static EditorWebView findEditor(View view) {
        if (view instanceof EditorWebView) return (EditorWebView) view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            EditorWebView editor = findEditor(group.getChildAt(index));
            if (editor != null) return editor;
        }
        return null;
    }

    private static final class PinchToMinimumZoom implements ViewAction {
        @Override public Matcher<View> getConstraints() { return isDisplayed(); }
        @Override public String getDescription() { return "pinch the shared grid canvas to minimum zoom"; }

        @Override public void perform(UiController controller, View view) {
            long downTime = SystemClock.uptimeMillis();
            float y = view.getHeight() * .58f;
            float leftStart = view.getWidth() * .22f;
            float rightStart = view.getWidth() * .78f;
            float leftEnd = view.getWidth() * .49f;
            float rightEnd = view.getWidth() * .51f;

            dispatch(view, downTime, downTime, MotionEvent.ACTION_DOWN,
                    new float[]{leftStart}, new float[]{y});
            dispatch(view, downTime, downTime + 10,
                    MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    new float[]{leftStart, rightStart}, new float[]{y, y});
            for (int step = 1; step <= 10; step++) {
                float progress = step / 10f;
                dispatch(view, downTime, downTime + 10 + step * 18L, MotionEvent.ACTION_MOVE,
                        new float[]{lerp(leftStart, leftEnd, progress), lerp(rightStart, rightEnd, progress)},
                        new float[]{y, y});
            }
            long end = downTime + 210;
            dispatch(view, downTime, end,
                    MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    new float[]{leftEnd, rightEnd}, new float[]{y, y});
            dispatch(view, downTime, end + 10, MotionEvent.ACTION_UP,
                    new float[]{leftEnd}, new float[]{y});
            controller.loopMainThreadForAtLeast(300);
        }

        private static float lerp(float start, float end, float progress) {
            return start + (end - start) * progress;
        }

        private static void dispatch(View view, long downTime, long eventTime, int action,
                                     float[] xs, float[] ys) {
            int count = xs.length;
            MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
            MotionEvent.PointerCoords[] coordinates = new MotionEvent.PointerCoords[count];
            for (int index = 0; index < count; index++) {
                MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties();
                pointer.id = index;
                pointer.toolType = MotionEvent.TOOL_TYPE_FINGER;
                properties[index] = pointer;
                MotionEvent.PointerCoords point = new MotionEvent.PointerCoords();
                point.x = xs[index];
                point.y = ys[index];
                point.pressure = 1;
                point.size = 1;
                coordinates[index] = point;
            }
            MotionEvent event = MotionEvent.obtain(downTime, eventTime, action, count,
                    properties, coordinates, 0, 0, 1, 1, 0, 0,
                    InputDevice.SOURCE_TOUCHSCREEN, 0);
            try { view.dispatchTouchEvent(event); }
            finally { event.recycle(); }
        }
    }
}

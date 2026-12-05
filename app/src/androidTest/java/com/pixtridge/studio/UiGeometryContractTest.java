package com.pixtridge.studio;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class UiGeometryContractTest {
    @Rule public final ActivityScenarioRule<MainActivity> activity =
            new ActivityScenarioRule<>(MainActivity.class);

    @Test public void editorAndProjectActionsMeetTouchTargetContract() {
        waitForEditorReady();
        activity.getScenario().onActivity(screen -> screen.setRunModeForTesting("play"));
        assertMinimumTouchTarget("Run cart", 44);
        assertCenteredIcon("Choose run mode. Current mode: play");
        assertCenteredIcon("Back");
        assertCenteredIcon("More IDE actions");
        assertMinimumTouchTarget("Code editor, selected", 44);
        assertMinimumTouchTarget("Sprite editor", 44);
        assertMinimumTouchTarget("Map editor", 44);
        assertMinimumTouchTarget("Sound effect editor", 44);
        assertMinimumTouchTarget("Music editor", 44);

        pressBack();
        AtomicReference<int[]> sizes = new AtomicReference<>();
        onView(withContentDescription("New Project")).check((view, error) -> {
            if (error != null) throw error;
            sizes.set(new int[] { view.getWidth(), view.getHeight() });
            assertAtLeastDp(view, 44);
        });
        onView(withContentDescription("Import")).check((view, error) -> {
            if (error != null) throw error;
            assertAtLeastDp(view, 44);
            assertTrue(sizes.get() != null);
            assertTrue("Project action widths differ by more than one physical pixel",
                    Math.abs(sizes.get()[0] - view.getWidth()) <= 1);
            assertEquals("Project actions must have equal height", sizes.get()[1], view.getHeight());
        });
    }

    private void assertMinimumTouchTarget(String description, int minimumDp) {
        onView(withContentDescription(description)).check((view, error) -> {
            if (error != null) throw error;
            assertAtLeastDp(view, minimumDp);
        });
    }

    private void assertAtLeastDp(View view, int minimumDp) {
        int minimumPx = Math.round(minimumDp * view.getResources().getDisplayMetrics().density);
        // Android may round the two edges of a dp-sized view in opposite directions.
        // A single physical pixel is not a meaningful touch-target regression.
        assertTrue(view.getContentDescription() + " width is below " + minimumDp + "dp",
                view.getWidth() >= minimumPx - 1);
        assertTrue(view.getContentDescription() + " height is below " + minimumDp + "dp",
                view.getHeight() >= minimumPx - 1);
    }

    private void assertCenteredIcon(String description) {
        onView(withContentDescription(description)).check((view, error) -> {
            if (error != null) throw error;
            assertTrue(description + " must use an icon container",
                    view instanceof ViewGroup);
            ViewGroup container = (ViewGroup) view;
            assertEquals(description + " must contain exactly one icon",
                    1, container.getChildCount());
            View icon = container.getChildAt(0);
            assertTrue(description + " child must be an ImageView",
                    icon instanceof ImageView);
            assertTrue(description + " icon is not horizontally centered",
                    Math.abs(icon.getLeft() + icon.getRight() - container.getWidth()) <= 1);
            assertTrue(description + " icon is not vertically centered",
                    Math.abs(icon.getTop() + icon.getBottom() - container.getHeight()) <= 1);
        });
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
}

package com.pocket8.studio;

import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isSelected;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class MainActivitySmokeTest {
    @Rule public final ActivityScenarioRule<MainActivity> activity =
            new ActivityScenarioRule<>(MainActivity.class);

    @Test public void launchesAndSwitchesBetweenNativeEditorModes() {
        onView(withContentDescription("Run cart")).check(matches(isDisplayed()));
        onView(withContentDescription("Code editor, selected"))
                .check(matches(allOf(isDisplayed(), isSelected())));
        waitForEditorReady();

        onView(withContentDescription("Sprite editor")).perform(click());
        SystemClock.sleep(250);
        onView(withContentDescription("Sprite editor, selected"))
                .check(matches(allOf(isDisplayed(), isSelected())));

        onView(withContentDescription("Code editor")).perform(click());
        SystemClock.sleep(250);
        onView(withContentDescription("Code editor, selected"))
                .check(matches(allOf(isDisplayed(), isSelected())));
        onView(withContentDescription("Open Problems panel")).check(matches(isDisplayed()));
    }

    @Test public void backFromEditorOpensProjectManagerBeforeExiting() {
        waitForEditorReady();
        pressBack();

        onView(withText("Carts")).check(matches(isDisplayed()));
        onView(withText("New Cart")).check(matches(isDisplayed()));
        onView(withText("Add to My first cart.p8")).check(matches(isDisplayed()));
        onView(withText("Import P8 / PNG")).check(matches(isDisplayed()));
        onView(withText("Import GitHub")).check(matches(isDisplayed()));
    }

    @Test public void runtimeExposesEveryCanvasControlAsAVirtualAccessibilityNode() {
        AtomicReference<RuntimeView> player = new AtomicReference<>();
        activity.getScenario().onActivity(screen -> player.set(findRuntimeView(
                screen.findViewById(android.R.id.content))));
        assertNotNull(player.get());
        AccessibilityNodeProvider provider = player.get().getAccessibilityNodeProvider();
        assertNotNull(provider);
        for (int id = 1; id <= 14; id++) {
            AccessibilityNodeInfo node = provider.createAccessibilityNodeInfo(id);
            assertNotNull("Missing virtual player control " + id, node);
            assertTrue("Missing label for virtual player control " + id,
                    node.getContentDescription() != null && node.getContentDescription().length() > 0);
            assertTrue("Virtual player control is not clickable: " + id, node.isClickable());
        }
        assertEquals("Pause game", provider.createAccessibilityNodeInfo(3)
                .getContentDescription().toString());
    }

    private RuntimeView findRuntimeView(View view) {
        if (view instanceof RuntimeView) return (RuntimeView) view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            RuntimeView result = findRuntimeView(group.getChildAt(index));
            if (result != null) return result;
        }
        return null;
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

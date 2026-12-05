package com.pixtridge.studio;

import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.lifecycle.Lifecycle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.TextView;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import androidx.test.espresso.action.GeneralLocation;
import androidx.test.espresso.action.GeneralSwipeAction;
import androidx.test.espresso.action.Press;
import androidx.test.espresso.action.Swipe;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isSelected;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.is;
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

        onView(withText("Projects")).check(matches(isDisplayed()));
        onView(withText("New Project")).check(matches(isDisplayed()));
        onView(withText("Import")).check(matches(isDisplayed()));
        onView(withHint("Search projects")).check(matches(isDisplayed()));
        onView(withContentDescription("P8 PNG for project leaptower")).check(matches(isDisplayed()));
        onView(withContentDescription("Play project leaptower")).check(matches(isDisplayed()));
        onView(withText("Add Code File")).check(doesNotExist());
        onView(withText("Open")).check(doesNotExist());
        onView(withText("Code File")).check(doesNotExist());
    }

    @Test public void cartCanPlayDirectlyFromProjectManager() {
        waitForEditorReady();
        pressBack();

        onView(withContentDescription("Play project leaptower")).perform(click());
        SystemClock.sleep(350);
        onView(isAssignableFrom(RuntimeView.class)).check(matches(isDisplayed()));
    }

    @Test public void iconLabelsRemainSingleLine() {
        waitForEditorReady();
        onView(withContentDescription("Music editor")).check(matches(isDisplayed()));
        pressBack();

        assertSingleLine("New Project");
        assertSingleLine("Import");
        assertSingleLine("leaptower");
    }

    @Test public void projectCanCreateNonLuaTextFile() {
        waitForEditorReady();

        onView(withContentDescription("Add project file")).perform(click());
        onView(isAssignableFrom(android.widget.EditText.class)).perform(replaceText("notes.md"));
        onView(withText("Create")).perform(click());
        waitForVisibleText("notes.md");
    }

    @Test public void pictureInPictureRunKeepsEditorAvailableAndReloads() throws Exception {
        waitForEditorReady();
        try {
            activity.getScenario().onActivity(
                    screen -> screen.setRunModeForTesting("play"));
            onView(withContentDescription("Choose run mode. Current mode: play"))
                    .perform(click());
            onView(withText("Picture in picture")).inRoot(isPlatformPopup()).perform(click());
            onView(withContentDescription("Run in picture in picture")).perform(click());

            long deadline = SystemClock.uptimeMillis() + 5_000;
            while ((!PipRuntimeActivity.isRunning()
                    || !PipRuntimeActivity.isInPictureInPictureModeForTests()
                    || PipRuntimeActivity.loadedRevisionForTests() < 1)
                    && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50);
            }
            assertTrue("PiP runtime did not start", PipRuntimeActivity.isRunning());
            assertTrue("Playback activity did not enter PiP",
                    PipRuntimeActivity.isInPictureInPictureModeForTests());
            long firstRevision = PipRuntimeActivity.loadedRevisionForTests();

            onView(allOf(isAssignableFrom(EditorWebView.class), isDisplayed()))
                    .check(matches(isDisplayed()));
            evaluateEditor(
                    "window.pixtridgeIde.receive({type:'insertText',text:'\\n-- pip reload'});true");
            onView(withContentDescription("Reload picture in picture")).perform(click());

            deadline = SystemClock.uptimeMillis() + 5_000;
            while (PipRuntimeActivity.loadedRevisionForTests() <= firstRevision
                    && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50);
            }
            assertTrue("PiP runtime did not reload edited project",
                    PipRuntimeActivity.loadedRevisionForTests() > firstRevision);

            long firstInstance = PipRuntimeActivity.instanceIdForTests();
            PipRuntimeActivity.closeForTests();
            deadline = SystemClock.uptimeMillis() + 5_000;
            while (PipRuntimeActivity.isRunning()
                    && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50);
            }
            assertTrue("Closed PiP runtime remained reloadable",
                    !PipRuntimeActivity.isRunning());
            deadline = SystemClock.uptimeMillis() + 5_000;
            while (activity.getScenario().getState() != Lifecycle.State.RESUMED
                    && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50);
            }
            assertEquals("Editor did not resume after PiP was closed",
                    Lifecycle.State.RESUMED, activity.getScenario().getState());
            AtomicBoolean editorWindowFocused = new AtomicBoolean();
            deadline = SystemClock.uptimeMillis() + 5_000;
            while (!editorWindowFocused.get()
                    && SystemClock.uptimeMillis() < deadline) {
                activity.getScenario().onActivity(screen ->
                        editorWindowFocused.set(screen.hasWindowFocus()));
                if (!editorWindowFocused.get()) SystemClock.sleep(50);
            }
            assertTrue("Editor window did not regain focus after PiP was closed",
                    editorWindowFocused.get());
            onView(withContentDescription("Run in picture in picture")).perform(click());
            deadline = SystemClock.uptimeMillis() + 5_000;
            while ((!PipRuntimeActivity.isRunning()
                    || !PipRuntimeActivity.isInPictureInPictureModeForTests()
                    || PipRuntimeActivity.instanceIdForTests() == firstInstance)
                    && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50);
            }
            assertTrue("Run did not rebuild PiP after it was closed",
                    PipRuntimeActivity.isRunning()
                            && PipRuntimeActivity.isInPictureInPictureModeForTests()
                            && PipRuntimeActivity.instanceIdForTests() != firstInstance);

            activity.getScenario().onActivity(
                    screen -> screen.setRunModeForTesting("play"));
            onView(withContentDescription("Run cart")).perform(click());
            deadline = SystemClock.uptimeMillis() + 5_000;
            while (PipRuntimeActivity.isRunning()
                    && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50);
            }
            assertTrue("Normal play did not release PiP runtime",
                    !PipRuntimeActivity.isRunning());
            AtomicBoolean normalRuntimeVisible = new AtomicBoolean();
            deadline = SystemClock.uptimeMillis() + 5_000;
            while (!normalRuntimeVisible.get()
                    && SystemClock.uptimeMillis() < deadline) {
                activity.getScenario().onActivity(screen -> {
                    RuntimeView view = findRuntimeView(
                            screen.getWindow().getDecorView());
                    normalRuntimeVisible.set(view != null
                            && view.getVisibility() == View.VISIBLE);
                });
                if (!normalRuntimeVisible.get()) SystemClock.sleep(50);
            }
            assertTrue("Normal play did not become visible",
                    normalRuntimeVisible.get());
            pressBack();
            onView(allOf(isAssignableFrom(EditorWebView.class), isDisplayed()))
                    .check(matches(isDisplayed()));
        } finally {
            PipRuntimeActivity.stopIfRunning();
            activity.getScenario().onActivity(
                    screen -> screen.setRunModeForTesting("play"));
        }
    }

    @Test public void tic80ProjectUsesSharedSfxAndMusicEditorsWithTargetLimits()
            throws Exception {
        waitForEditorReady();
        onView(withContentDescription("Sound effect editor")).perform(click());
        assertEditorJavascript(
                "window.pixtridgeIde.request({type:'getDocument'}).resources.audio.sfx.profile.id!=='tic80'"
                        + "&&document.getElementById('sfx-loop-start').max==='31'"
                        + "&&[...document.querySelectorAll('#sfx-effects button')].every(button=>!button.disabled)");
        onView(withContentDescription("Music editor")).perform(click());
        assertEditorJavascript(
                "(()=>{document.getElementById('music-channel-1-sfx-trigger').click();return "
                        + "[...document.querySelectorAll('#music-channel-1-sfx-grid button')]"
                        + ".filter(button=>+button.dataset.slotId>=60).every(button=>!button.disabled);})()");
        pressBack();
        final String projectName = "tic audio smoke";
        try {
            onView(withContentDescription("New Project")).perform(click());
            onView(withText("TIC-80\nLua fantasy console project")).perform(click());
            onView(isAssignableFrom(android.widget.EditText.class))
                    .perform(replaceText(projectName));
            onView(withText("Create")).perform(click());

            onView(withContentDescription("Sprite editor")).perform(click());
            assertEditorJavascript(
                    "window.pixtridgeIde.request({type:'getDocument'}).resources.visual"
                            + ".sprites.profile.id==='tic80'"
                            + "&&document.getElementById('visual-bank').options.length===8"
                            + "&&document.getElementById('visual-sheet').options.length===2"
                            + "&&document.getElementById('visual-palette').options.length===2"
                            + "&&document.getElementById('map-bank').options.length===8");

            onView(withContentDescription("Sound effect editor")).perform(click());
            assertEditorJavascript(
                    "window.pixtridgeIde.request({type:'getDocument'}).resources.audio.sfx.profile.id==='tic80'"
                            + "&&document.getElementById('tic-sfx-controls').classList.contains('hidden')"
                            + "&&!document.querySelector('.pico-sfx-loop-control').classList.contains('hidden')"
                            + "&&document.getElementById('sfx-loop-start').max==='15'"
                            + "&&[...document.querySelectorAll('#sfx-effects button')].slice(1).every(button=>button.disabled)"
                            + "&&document.getElementById('sfx-pitch-canvas').getAttribute('aria-label')"
                            + ".startsWith('30-step')");

            onView(withContentDescription("Music editor")).perform(click());
            assertEditorJavascript(
                    "(()=>{document.getElementById('music-channel-1-sfx-trigger').click();return "
                            + "document.getElementById('tic-music-editor').classList.contains('hidden')"
                            + "&&!document.getElementById('music-channels').classList.contains('hidden')"
                            + "&&document.querySelectorAll('.music-pattern-slot:not(.hidden)').length===16"
                            + "&&document.getElementById('music-sequence').options.length===8"
                            + "&&[...document.querySelectorAll('#music-channel-1-sfx-grid button')]"
                            + ".filter(button=>+button.dataset.slotId>=60).every(button=>!button.disabled);})()");
        } finally {
            ProjectStore store = new ProjectStore(
                    androidx.test.platform.app.InstrumentationRegistry
                            .getInstrumentation().getTargetContext());
            ProjectStore.Project created = null;
            ProjectStore.Project fallback = null;
            for (ProjectStore.Project project : store.list()) {
                if (projectName.equals(project.name)) created = project;
                else if (ProjectStore.DEFAULT_CART_NAME.equals(project.name)) fallback = project;
            }
            if (created != null && fallback != null) {
                CountDownLatch opened = new CountDownLatch(1);
                String fallbackId = fallback.id;
                activity.getScenario().onActivity(screen -> {
                    EditorWebView editor = findEditorView(screen.getWindow().getDecorView());
                    assertNotNull(editor);
                    editor.evaluateJavascript(
                            "window.app.openProject('" + fallbackId + "',true);true",
                            value -> opened.countDown());
                });
                assertTrue("Fallback project did not open",
                        opened.await(3, TimeUnit.SECONDS));
            }
            if (created != null) {
                store.delete(created.id);
            }
        }
    }

    @Test public void cartSwipeLeftRevealsDeleteAction() {
        waitForEditorReady();
        pressBack();

        onView(withTagValue(is("project-row:leaptower"))).perform(new GeneralSwipeAction(
                        Swipe.SLOW, GeneralLocation.CENTER, GeneralLocation.CENTER_LEFT, Press.FINGER))
                .check((view, error) -> {
                    if (error != null) throw error;
                    assertTrue(view instanceof ViewGroup);
                    ViewGroup row = (ViewGroup) view;
                    assertEquals(3, row.getChildCount());
                    assertTrue("Cart foreground did not reveal delete action",
                            row.getChildAt(2).getTranslationX() < 0);
                });
        onView(withText("Delete")).check(matches(isDisplayed()));
    }

    @Test public void cartSwipeRightRevealsFavoriteAction() {
        waitForEditorReady();
        pressBack();

        onView(withTagValue(is("project-row:leaptower"))).perform(new GeneralSwipeAction(
                        Swipe.SLOW, GeneralLocation.CENTER, GeneralLocation.CENTER_RIGHT, Press.FINGER))
                .check((view, error) -> {
                    if (error != null) throw error;
                    assertTrue(view instanceof ViewGroup);
                    ViewGroup row = (ViewGroup) view;
                    assertEquals(3, row.getChildCount());
                    assertTrue("Cart foreground did not reveal favorite action",
                            row.getChildAt(2).getTranslationX() > 0);
                });
        onView(withText("Favorite")).check(matches(isDisplayed()));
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

    private void assertEditorJavascript(String expression) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> result = new AtomicReference<>();
            CountDownLatch ready = new CountDownLatch(1);
            activity.getScenario().onActivity(screen -> {
                EditorWebView editor = findEditorView(screen.getWindow().getDecorView());
                assertNotNull(editor);
                editor.evaluateJavascript("Boolean(" + expression + ")",
                        value -> { result.set(value); ready.countDown(); });
            });
            assertTrue("Editor JavaScript did not return",
                    ready.await(3, TimeUnit.SECONDS));
            if ("true".equals(result.get())) return;
            SystemClock.sleep(50);
        }
        throw new AssertionError("Editor contract did not become true: " + expression);
    }

    private void evaluateEditor(String script) throws Exception {
        CountDownLatch complete = new CountDownLatch(1);
        activity.getScenario().onActivity(screen -> {
            EditorWebView editor = findEditorView(screen.getWindow().getDecorView());
            assertNotNull(editor);
            editor.evaluateJavascript(script, value -> complete.countDown());
        });
        assertTrue("Editor JavaScript did not complete",
                complete.await(3, TimeUnit.SECONDS));
    }

    private EditorWebView findEditorView(View view) {
        if (view instanceof EditorWebView) return (EditorWebView) view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            EditorWebView result = findEditorView(group.getChildAt(index));
            if (result != null) return result;
        }
        return null;
    }

    private void waitForVisibleText(String expected) {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        AtomicBoolean visible = new AtomicBoolean();
        while (SystemClock.uptimeMillis() < deadline) {
            activity.getScenario().onActivity(screen -> visible.set(
                    hasVisibleText(screen.getWindow().getDecorView(), expected)));
            if (visible.get()) return;
            SystemClock.sleep(50);
        }
        throw new AssertionError("Text did not become visible: " + expected);
    }

    private boolean hasVisibleText(View view, String expected) {
        if (view instanceof TextView
                && expected.contentEquals(((TextView) view).getText())
                && view.isShown()) {
            return true;
        }
        if (!(view instanceof ViewGroup)) return false;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            if (hasVisibleText(group.getChildAt(index), expected)) return true;
        }
        return false;
    }

    private void assertSingleLine(String value) {
        onView(allOf(withText(value), isDisplayed())).check((view, error) -> {
            if (error != null) throw error;
            assertTrue(value + " is not a TextView", view instanceof TextView);
            TextView label = (TextView) view;
            assertEquals(value + " can wrap", 1, label.getMaxLines());
            assertTrue(value + " rendered on more than one line", label.getLineCount() <= 1);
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

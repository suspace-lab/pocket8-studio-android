package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class EditorChromeLayoutTest {
    @Test public void followsTheOfficialCompactHeightBreakpoint() {
        assertTrue(EditorChromeLayout.isCompactHeight(479));
        assertFalse(EditorChromeLayout.isCompactHeight(480));
        assertFalse(EditorChromeLayout.isCompactHeight(900));
    }

    @Test public void keyboardAlsoUsesCompactEditorChrome() {
        assertTrue(EditorChromeLayout.useCompactChrome(900, true));
        assertFalse(EditorChromeLayout.useCompactChrome(900, false));
    }

    @Test public void shortCodeEditorUsesImeFocusMode() {
        assertTrue(EditorChromeLayout.useImeFocusMode(360, true, "code"));
        assertFalse(EditorChromeLayout.useImeFocusMode(700, true, "code"));
        assertFalse(EditorChromeLayout.useImeFocusMode(360, false, "code"));
        assertFalse(EditorChromeLayout.useImeFocusMode(360, true, "sprite"));
    }

    @Test public void compactCodeModeTradesSingleFileChromeForEditorSpace() {
        assertTrue(EditorChromeLayout.showFileTabs("code", false));
        assertFalse(EditorChromeLayout.showFileTabs("code", true));
        assertFalse(EditorChromeLayout.showFileTabs("sprite", false));
        assertEquals(56, EditorChromeLayout.topAppBarHeight(true));
        assertEquals(48, EditorChromeLayout.modeTabsHeight(true));
        assertEquals(36, EditorChromeLayout.statusBarHeight(true));
    }

    @Test public void modeTabSwipeSettlesByFlingDirectionOrHalfwayPoint() {
        assertTrue(EditorChromeLayout.settleModeTabsCollapsed(40, 54, -900f, 600f));
        assertFalse(EditorChromeLayout.settleModeTabsCollapsed(10, 54, 900f, 600f));
        assertTrue(EditorChromeLayout.settleModeTabsCollapsed(20, 54, 0f, 600f));
        assertFalse(EditorChromeLayout.settleModeTabsCollapsed(30, 54, 0f, 600f));
        assertEquals(0, EditorChromeLayout.clampModeTabsHeight(-8, 54));
        assertEquals(54, EditorChromeLayout.clampModeTabsHeight(80, 54));
    }
}

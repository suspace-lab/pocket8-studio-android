package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class EditorSessionStateTest {
    @Test public void restoresAValidModeSelectionAndScrollPosition() {
        EditorSessionState state = new EditorSessionState();
        state.restore("sprite", 12, 18, 240);
        assertEquals("sprite", state.mode);
        assertEquals(12, state.selectionFrom);
        assertEquals(18, state.selectionTo);
        assertEquals(240, state.scrollTop);
    }

    @Test public void clampsInvalidRestoredState() {
        EditorSessionState state = new EditorSessionState();
        state.restore("unknown", -2, -9, -4);
        assertEquals("code", state.mode);
        assertEquals(0, state.selectionFrom);
        assertEquals(0, state.selectionTo);
        assertEquals(0, state.scrollTop);
    }

    @Test public void exposesOnlyMaintainedModes() {
        assertTrue(EditorSessionState.isMode("music"));
        assertTrue(EditorSessionState.isMode("label"));
        assertFalse(EditorSessionState.isMode("about"));
    }
}

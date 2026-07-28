package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class QuickToolEditTest {
    @Test public void wrapsSelectionAndKeepsTheInnerTextSelected() {
        QuickToolEdit result = QuickToolEdit.wrap("print player", 6, 12, "(", ")");
        assertEquals("print (player)", result.text);
        assertEquals(7, result.selectionStart);
        assertEquals(13, result.selectionEnd);
    }

    @Test public void insertsAPairAndPlacesCursorInside() {
        QuickToolEdit result = QuickToolEdit.wrap("abc", 1, 1, "[", "]");
        assertEquals("a[]bc", result.text);
        assertEquals(2, result.selectionStart);
        assertEquals(2, result.selectionEnd);
    }
}

package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class EditorProblemTest {
    @Test public void normalizesRangesSeverityAndLocationForProblemNavigation() {
        EditorProblem problem = new EditorProblem(-2, -8, 18, 4, "error", "expected ')'", "pico8");
        assertEquals(0, problem.from);
        assertEquals(0, problem.to);
        assertEquals(18, problem.line);
        assertEquals(4, problem.column);
        assertEquals("error", problem.severity);
    }
}

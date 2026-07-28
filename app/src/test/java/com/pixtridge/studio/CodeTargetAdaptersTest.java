package com.pixtridge.studio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public final class CodeTargetAdaptersTest {
    private static java.util.List<ProjectStore.ProjectFile> files() {
        return Arrays.asList(
                new ProjectStore.ProjectFile("main.lua", "a=1\nb=2"),
                new ProjectStore.ProjectFile("notes.txt", "preserve me"),
                new ProjectStore.ProjectFile("draw.lua", "function draw()\nend"));
    }

    @Test public void picoUsesTabSeparatorsAndMapsGeneratedLines() {
        CompiledCode code = CodeTargetAdapters.require(Pico8CompatibleTarget.ID).compile(files());
        assertEquals("a=1\nb=2\n-->8 draw.lua\nfunction draw()\nend", code.source);
        assertEquals("notes.txt", code.preservedFiles.get(0));
        assertEquals("src/main.lua", code.mappingForGeneratedLine(2).file);
        assertEquals("src/draw.lua", code.mappingForGeneratedLine(4).file);
        assertEquals(1, code.mappingForGeneratedLine(4).sourceLine(4));
    }

    @Test public void ticUsesNeutralDeterministicBoundaries() {
        CompiledCode code = CodeTargetAdapters.require(Tic80Target.ID).compile(files());
        assertTrue(code.source.startsWith("a=1\nb=2\n"));
        assertTrue(code.source.contains("\n-- pixtridge:file draw.lua\n"));
        assertTrue(!code.source.contains("-->8"));
        assertEquals("src/main.lua", code.mappingForGeneratedLine(2).file);
        assertEquals("src/draw.lua", code.mappingForGeneratedLine(4).file);
    }
}

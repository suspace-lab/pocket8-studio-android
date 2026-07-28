package com.pixtridge.studio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;

public final class RuntimeDiagnosticMapperTest {
    @Test public void mapsGeneratedTicLineBackToOriginalFile() {
        ProjectStore.Project project = new ProjectStore.Project("id", "name",
                Tic80Target.serialize(Tic80Cartridge.defaultLua("")),
                1, 1, false, null,
                Arrays.asList(new ProjectStore.ProjectFile("main.lua", "a=1\nb=2"),
                        new ProjectStore.ProjectFile("draw.lua", "bad()")),
                Tic80Target.ID, "src/main.lua");
        RuntimeDiagnosticMapper.Location location =
                RuntimeDiagnosticMapper.map(project, "runtime:4: boom");
        assertEquals("src/draw.lua", location.file);
        assertEquals(1, location.line);
        assertEquals(1, location.fileIndex);
    }

    @Test public void ignoresMessagesWithoutGeneratedLine() {
        assertNull(RuntimeDiagnosticMapper.map(null, "boom"));
    }
}

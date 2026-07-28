package com.pixtridge.studio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import org.junit.After;
import org.junit.Test;

import java.util.Collections;

public final class PipPlaybackSessionTest {
    @After public void clear() { PipPlaybackSession.clearForTests(); }

    @Test public void publishCopiesCartridgeAndAdvancesRevisionForReload() {
        ProjectStore.Project project = new ProjectStore.Project(
                "project", "Preview", "", 1, 1, false, null,
                Collections.singletonList(new ProjectStore.ProjectFile("main.lua", "")),
                Pico8CompatibleTarget.ID, "src/main.lua");
        byte[] cartridge = {1, 2, 3};
        CompileResult firstBuild = new CompileResult("preview.p8", cartridge,
                Collections.emptyList());

        PipPlaybackSession.Snapshot first =
                PipPlaybackSession.publish(project, firstBuild);
        cartridge[0] = 9;
        first.cartridge[1] = 8;
        PipPlaybackSession.Snapshot stored = PipPlaybackSession.current();

        assertEquals(1, stored.revision);
        assertEquals("project", stored.projectId);
        assertEquals("Preview", stored.projectName);
        assertArrayEquals(new byte[]{1, 2, 3}, stored.cartridge);
        assertNotSame(first.cartridge, stored.cartridge);

        PipPlaybackSession.Snapshot second = PipPlaybackSession.publish(project,
                new CompileResult("preview.p8", new byte[]{4}, Collections.emptyList()));
        assertEquals(2, second.revision);
        assertArrayEquals(new byte[]{4}, PipPlaybackSession.current().cartridge);
    }
}

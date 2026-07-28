package com.pixtridge.studio;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class ProjectImportNamesTest {
    @Test public void stripsP8PngAsOneCartridgeSuffix() {
        assertEquals("game", ProjectImportNames.projectName("game.p8.png"));
        assertEquals("GAME", ProjectImportNames.projectName("GAME.P8.PNG"));
    }

    @Test public void stripsOtherSupportedImportSuffixes() {
        assertEquals("game", ProjectImportNames.projectName("game.p8"));
        assertEquals("game", ProjectImportNames.projectName("game.png"));
        assertEquals("game", ProjectImportNames.projectName("game.pocket"));
    }
}

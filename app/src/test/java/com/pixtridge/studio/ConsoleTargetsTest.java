package com.pixtridge.studio;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

public final class ConsoleTargetsTest {
    private static final String P8 = "pico-8 cartridge\nversion 42\n__lua__\n"
            + "__gfx__\n__gff__\n__map__\n__sfx__\n__music__\n";

    @Test public void bothTargetsAreRegisteredWithIndependentCapabilities() {
        ConsoleTargets targets = new ConsoleTargets(P8);
        ConsoleTarget tic80 = targets.require("tic80");
        ConsoleTarget pico8 = targets.require("pico8-compatible");

        assertEquals(2, targets.all().size());
        assertEquals(240, tic80.capabilities().screenWidth);
        assertEquals(136, tic80.capabilities().screenHeight);
        assertEquals(128, pico8.capabilities().screenWidth);
        assertEquals(".tic", tic80.capabilities().cartridgeExtension);
        assertEquals(".p8", pico8.capabilities().cartridgeExtension);
        assertNotSame(tic80.capabilities(), pico8.capabilities());
    }

    @Test public void defaultTic80ProjectIsImmediatelyCompilableAndDeterministic() {
        Tic80Target target = new Tic80Target();
        ProjectStore.Project project = new ProjectStore.Project(
                "id", "starter", target.defaultProjectSource(), 1L, 1L,
                false, null, target.defaultProjectFiles(), Tic80Target.ID, "src/main.lua");

        CompileResult first = target.compile(project);
        CompileResult second = target.compile(project);

        assertTrue(first.diagnostics.toString(), first.succeeded());
        assertEquals("starter.tic", first.filename);
        assertEquals(Tic80Target.DEFAULT_CODE,
                Tic80Cartridge.parse(first.cartridge).code());
        assertTrue(java.util.Arrays.equals(first.cartridge, second.cartridge));
    }

    @Test public void targetStateDoesNotLeakAcrossInstances() {
        ConsoleTargets targets = new ConsoleTargets(P8);
        Set<String> ticCallbacks = new HashSet<>(targets.require("tic80").capabilities().callbacks);
        Set<String> picoCallbacks = new HashSet<>(
                targets.require("pico8-compatible").capabilities().callbacks);

        assertTrue(ticCallbacks.contains("TIC"));
        assertTrue(picoCallbacks.contains("_draw"));
        assertTrue(!ticCallbacks.contains("_draw"));
        assertTrue(!picoCallbacks.contains("TIC"));
    }
}

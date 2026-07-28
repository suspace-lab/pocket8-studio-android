package com.pixtridge.studio;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public final class CodeTabModelTest {
    @Test public void readsPico8CodeTabsWithoutTreatingResourceDataAsCode() {
        String cart = "pico-8 cartridge\n__lua__\nprint('main')\n-->8 helpers\nfunction help() end\n"
                + "-->8 enemies.lua\nfunction enemy() end\n__gfx__\n0000\n";
        assertEquals(Arrays.asList("main.lua", "helpers.lua", "enemies.lua"),
                CodeTabModel.names(cart));
    }

    @Test public void fallsBackToOneMainFile() {
        assertEquals(Arrays.asList("main.lua"),
                CodeTabModel.names("pico-8 cartridge\n__lua__\nprint('hello')\n"));
    }
}

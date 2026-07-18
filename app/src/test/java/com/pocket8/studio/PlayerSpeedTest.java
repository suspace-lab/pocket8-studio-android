package com.pocket8.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PlayerSpeedTest {
    @Test public void defaultsToNormalSpeedAndAudio() {
        assertEquals("1", PlayerSpeed.label(PlayerSpeed.DEFAULT_INDEX));
        assertEquals(1, PlayerSpeed.framesPerTick(PlayerSpeed.DEFAULT_INDEX));
        assertEquals(16L, PlayerSpeed.tickMillis(PlayerSpeed.DEFAULT_INDEX));
        assertTrue(PlayerSpeed.playsAudio(PlayerSpeed.DEFAULT_INDEX));
    }

    @Test public void presetsMapToHalfNormalDoubleAndQuadrupleScheduling() {
        assertEquals(1, PlayerSpeed.framesPerTick(0));
        assertEquals(32L, PlayerSpeed.tickMillis(0));
        assertEquals(2, PlayerSpeed.framesPerTick(2));
        assertEquals(4, PlayerSpeed.framesPerTick(3));
        assertFalse(PlayerSpeed.playsAudio(0));
        assertFalse(PlayerSpeed.playsAudio(3));
    }

    @Test public void sliderChoosesTheNearestOfFourStops() {
        assertEquals(0, PlayerSpeed.nearestIndex(0f, 0f, 300f));
        assertEquals(1, PlayerSpeed.nearestIndex(100f, 0f, 300f));
        assertEquals(2, PlayerSpeed.nearestIndex(200f, 0f, 300f));
        assertEquals(3, PlayerSpeed.nearestIndex(300f, 0f, 300f));
        assertEquals(PlayerSpeed.DEFAULT_INDEX, PlayerSpeed.nearestIndex(5f, 10f, 10f));
    }
}

package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class PlayerHapticsTest {
    @Test public void dpadAndActionPressEdgesProduceHapticBits() {
        assertEquals(1, PlayerHaptics.newlyPressedDpadAndActions(0, 1));
        assertEquals(2 | 4, PlayerHaptics.newlyPressedDpadAndActions(0, 2 | 4));
        assertEquals(1 << 4, PlayerHaptics.newlyPressedDpadAndActions(0, 1 << 4));
        assertEquals(1 << 5, PlayerHaptics.newlyPressedDpadAndActions(0, 1 << 5));
    }

    @Test public void heldControlsDoNotRepeatButDirectionChangesDo() {
        assertEquals(0, PlayerHaptics.newlyPressedDpadAndActions(1, 1));
        assertEquals(2, PlayerHaptics.newlyPressedDpadAndActions(1, 2));
        assertEquals(1 << 5,
                PlayerHaptics.newlyPressedDpadAndActions(1, 1 | (1 << 5)));
    }

    @Test public void gameMenuIsOutsideTheRequestedHapticControls() {
        assertEquals(0, PlayerHaptics.newlyPressedDpadAndActions(0, 1 << 6));
    }
}

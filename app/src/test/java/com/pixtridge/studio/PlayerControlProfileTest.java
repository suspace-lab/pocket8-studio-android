package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PlayerControlProfileTest {
    @Test public void scalingIsClampedToUsableTouchSizes() {
        PlayerControlProfile profile = new PlayerControlProfile();
        profile.dpad.set(.25f, .5f, 1f);
        profile.customized = true;

        profile.scale(PlayerControlProfile.Control.DPAD, 100f);
        assertEquals(PlayerControlProfile.MAX_SCALE, profile.dpad.scale, .001f);
        profile.scale(PlayerControlProfile.Control.DPAD, .001f);
        assertEquals(PlayerControlProfile.MIN_SCALE, profile.dpad.scale, .001f);
    }

    @Test public void copyAndResetPreserveOrClearACompleteLayout() {
        PlayerControlProfile profile = new PlayerControlProfile();
        profile.dpad.set(.2f, .4f, 1.2f);
        profile.actionA.set(.8f, .3f, .9f);
        profile.actionB.set(.65f, .6f, 1.1f);
        profile.menu.set(.5f, .9f, .8f);
        profile.customized = true;

        PlayerControlProfile copy = profile.copy();
        assertTrue(copy.customized);
        assertEquals(.2f, copy.dpad.x, .001f);
        assertEquals(1.1f, copy.actionB.scale, .001f);

        profile.reset();
        assertFalse(profile.customized);
        assertTrue(copy.customized);
        assertEquals(.8f, copy.actionA.x, .001f);
    }

    @Test public void sizeControlsUseFixedFivePercentSteps() {
        PlayerControlProfile profile = new PlayerControlProfile();
        profile.actionA.set(.8f, .4f, 1f);
        profile.customized = true;

        profile.adjustScale(PlayerControlProfile.Control.A, PlayerControlProfile.SCALE_STEP);
        assertEquals(1.05f, profile.actionA.scale, .001f);
        profile.adjustScale(PlayerControlProfile.Control.A, -PlayerControlProfile.SCALE_STEP);
        assertEquals(1f, profile.actionA.scale, .001f);
        profile.setScale(PlayerControlProfile.Control.A, 1.127f);
        assertEquals(1.15f, profile.actionA.scale, .001f);
    }
}

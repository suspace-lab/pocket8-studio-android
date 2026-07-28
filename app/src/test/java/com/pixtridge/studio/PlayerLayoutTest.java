package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PlayerLayoutTest {
    @Test public void portraitMakesTheGameTheLargestSection() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(1080, 2200, 2.6f);

        assertFalse(layout.landscape);
        assertEquals(0f, layout.device.top, .01f);
        assertTrue(layout.screen.bottom < layout.utilityBar.top);
        assertTrue(layout.utilityBar.bottom < layout.deck.top);
        assertTrue(layout.deck.bottom <= layout.device.bottom);
        assertEquals(2200f, layout.device.bottom, .01f);
        assertEquals(layout.screen.width(), layout.screen.height(), .01f);
        assertTrue(layout.screen.height() <= 2200f * .42f + .01f);
        assertTrue(layout.screen.left >= 16f * 2.6f - .01f);
        assertEquals(36f * 2.6f, layout.utilityBar.height(), .01f);
        for (int index = 1; index < layout.utilities.length; index++) {
            assertEquals(layout.utilities[0].width(), layout.utilities[index].width(), .01f);
            assertEquals(6f * 2.6f, layout.utilities[index].left - layout.utilities[index - 1].right, .01f);
        }
    }

    @Test public void playerShellDrawsBehindNavigationWhileControlsRespectItsInset() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(1080, 2280, 3f, 72f);

        assertEquals(2280f, layout.device.bottom, .01f);
        assertTrue(layout.deck.bottom <= 2280f - 72f);
        assertEquals(PlayerLayout.Action.NONE,
                layout.hit(layout.device.centerX(), 2280f - 36f));
    }

    @Test public void portraitHitTargetsMatchTheReducedControlSet() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(1080, 2200, 2.6f);

        assertEquals(PlayerLayout.Action.SAVE, hitCenter(layout, layout.utilities[1]));
        assertEquals(PlayerLayout.Action.LOAD, hitCenter(layout, layout.utilities[2]));
        assertEquals(PlayerLayout.Action.MENU, hitCenter(layout, layout.utilities[3]));
        assertEquals(PlayerLayout.Action.LEFT,
                layout.hit(layout.dpadX - layout.dpadRadius * .7f, layout.dpadY));
        assertEquals(PlayerLayout.Action.RIGHT,
                layout.hit(layout.dpadX + layout.dpadRadius * .7f, layout.dpadY));
        assertEquals(PlayerLayout.Action.UP,
                layout.hit(layout.dpadX, layout.dpadY - layout.dpadRadius * .7f));
        assertEquals(PlayerLayout.Action.DOWN,
                layout.hit(layout.dpadX, layout.dpadY + layout.dpadRadius * .7f));
        assertEquals(PlayerLayout.Action.A, layout.hit(layout.actionA.x, layout.actionA.y));
        assertEquals(PlayerLayout.Action.B, layout.hit(layout.actionB.x, layout.actionB.y));
        assertEquals(PlayerLayout.Action.SPEED, hitCenter(layout, layout.speed));
        assertEquals(PlayerLayout.Action.GAME_MENU, hitCenter(layout, layout.gameMenu));
        assertEquals(1 << 6, layout.gameBitsAt(
                layout.gameMenu.centerX(), layout.gameMenu.centerY()));
    }

    @Test public void actionButtonsFollowACompactHandheldArc() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(1080, 2200, 2.6f);

        assertTrue(layout.actionA.x > layout.actionB.x);
        assertTrue(layout.actionA.y < layout.actionB.y);
        assertTrue(layout.actionA.radius < layout.dpadRadius * .65f);
        assertTrue(layout.actionB.radius < layout.dpadRadius * .65f);
        assertEquals(layout.actionA.radius, layout.actionB.radius, .01f);
        assertTrue(layout.gameMenu.top > layout.dpadY);
        assertEquals(layout.deck.centerX(), layout.gameMenu.centerX(), .01f);
        assertEquals(layout.deck.centerX(),
                (layout.speedLabel.left + layout.speed.right) * .5f, .01f);
    }

    @Test public void circularDpadTouchTargetSupportsEightWayInput() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(1080, 2200, 2.6f);
        float diagonal = layout.dpadRadius * .55f;

        assertEquals(2 | 4, layout.gameBitsAt(
                layout.dpadX + diagonal, layout.dpadY - diagonal));
        assertEquals(1 | 4, layout.gameBitsAt(
                layout.dpadX - diagonal, layout.dpadY - diagonal));
        assertEquals(2 | 8, layout.gameBitsAt(
                layout.dpadX + diagonal, layout.dpadY + diagonal));
        assertEquals(1 | 8, layout.gameBitsAt(
                layout.dpadX - diagonal, layout.dpadY + diagonal));
        assertEquals(0, layout.dpadBits(layout.dpadX, layout.dpadY));
        assertEquals(0, layout.dpadBits(
                layout.dpadX + layout.dpadRadius * .8f,
                layout.dpadY + layout.dpadRadius * .8f));
    }

    @Test public void portraitDefaultsMatchTheLargeThumbControlsInTheReference() {
        PlayerLayout layout = new PlayerLayout();
        float density = 2.6f;
        layout.calculate(1080, 2200, density);

        assertEquals(72f * density, layout.dpadRadius, .01f);
        assertEquals(32f * density, layout.actionA.radius, .01f);
        assertEquals(32f * density, layout.actionB.radius, .01f);
        assertTrue(layout.dpadX < layout.deck.centerX());
        assertTrue(layout.actionB.x > layout.deck.centerX());
        assertTrue(layout.actionA.x > layout.actionB.x);
        assertEquals(92f * density, layout.gameMenu.width(), .01f);
        assertEquals(40f * density, layout.speedLabel.width(), .01f);
        assertEquals(192f * density, layout.speed.width(), .01f);
        assertEquals(32f * density, layout.speed.height(), .01f);
        assertEquals(48f * density, layout.speedTouch.height(), .01f);
        assertTrue(layout.speedLabel.right < layout.speed.left);
        assertEquals(layout.deck.centerX(),
                (layout.speedLabel.left + layout.speed.right) * .5f, .01f);
        assertTrue(layout.speedTrack.left > layout.speed.left);
        assertTrue(layout.speedTrack.right < layout.speed.right);
    }

    @Test public void customProfileMovesAndResizesControlsInsideTheSafeDeck() {
        PlayerLayout layout = new PlayerLayout();
        PlayerControlProfile profile = new PlayerControlProfile();
        layout.calculate(1080, 2200, 2.6f);
        layout.captureProfile(profile);
        float originalRadius = layout.dpadRadius;

        profile.offset(PlayerControlProfile.Control.DPAD, .18f, -.10f);
        profile.scale(PlayerControlProfile.Control.DPAD, 1.25f);
        profile.offset(PlayerControlProfile.Control.A, -.12f, .08f);
        layout.calculate(1080, 2200, 2.6f, 0f, profile);

        assertEquals(originalRadius * 1.25f, layout.dpadRadius, .01f);
        assertTrue(layout.dpadX - layout.dpadRadius >= layout.controlArea.left);
        assertTrue(layout.dpadY - layout.dpadRadius >= layout.controlArea.top);
        assertTrue(layout.dpadX + layout.dpadRadius <= layout.controlArea.right);
        assertTrue(layout.actionA.x + layout.actionA.radius <= layout.controlArea.right);
        assertEquals(PlayerControlProfile.Control.DPAD,
                layout.controlAt(layout.dpadX, layout.dpadY));
    }

    @Test public void landscapeKeepsAFullSquareScreenBesideTheController() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(2400, 1000, 2.6f);

        assertTrue(layout.landscape);
        assertTrue(layout.screen.right < layout.deck.left);
        assertTrue(layout.screen.bottom < layout.utilityBar.top);
        assertTrue(layout.deck.bottom <= layout.device.bottom);
        assertEquals(layout.screen.width(), layout.screen.height(), .01f);
        assertEquals(PlayerLayout.Action.A, layout.hit(layout.actionA.x, layout.actionA.y));
        assertEquals(PlayerLayout.Action.MENU, hitCenter(layout, layout.utilities[3]));
    }

    @Test public void narrowPhoneKeepsEverySectionInOrder() {
        PlayerLayout layout = new PlayerLayout();
        layout.calculate(720, 1280, 2f);

        assertFalse(layout.landscape);
        assertTrue(layout.screen.bottom < layout.utilityBar.top);
        assertTrue(layout.utilityBar.bottom < layout.deck.top);
        assertTrue(layout.device.bottom <= 1280);
        assertTrue(layout.actionA.x + layout.actionA.radius <= layout.deck.right);
        assertTrue(layout.dpadX - layout.dpadRadius >= layout.deck.left);
        assertEquals(36f * 2f, layout.utilities[0].height(), .01f);
        assertEquals(32f * 2f, layout.speed.height(), .01f);
        assertEquals(48f * 2f, layout.speedTouch.height(), .01f);
        assertEquals(PlayerLayout.Action.SPEED,
                layout.hit(layout.speed.centerX(), layout.speed.top - 4f * 2f));
    }

    private static PlayerLayout.Action hitCenter(PlayerLayout layout, PlayerLayout.Region region) {
        return layout.hit(region.centerX(), region.centerY());
    }
}

package com.pocket8.studio;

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
        assertEquals(64f * 2.6f, layout.utilityBar.height(), .01f);
        for (int index = 1; index < layout.utilities.length; index++) {
            assertEquals(layout.utilities[0].width(), layout.utilities[index].width(), .01f);
            assertEquals(8f * 2.6f, layout.utilities[index].left - layout.utilities[index - 1].right, .01f);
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
        assertEquals(layout.deck.centerX(), layout.speed.centerX(), .01f);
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
        assertEquals(64f * 2f, layout.utilities[0].height(), .01f);
        assertTrue(layout.speed.height() >= 44f * 2f - .01f);
    }

    private static PlayerLayout.Action hitCenter(PlayerLayout layout, PlayerLayout.Region region) {
        return layout.hit(region.centerX(), region.centerY());
    }
}

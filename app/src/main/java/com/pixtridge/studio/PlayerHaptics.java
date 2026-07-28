package com.pixtridge.studio;

final class PlayerHaptics {
    private static final int DPAD_AND_ACTION_MASK = 0x3f;

    static int newlyPressedDpadAndActions(int current, int next) {
        return next & ~current & DPAD_AND_ACTION_MASK;
    }

    private PlayerHaptics() {}
}

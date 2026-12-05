package com.pixtridge.studio;

final class EditorChromeLayout {
    static final int COMPACT_HEIGHT_DP = 480;
    private static final int TOP_APP_BAR_DP = 64;
    private static final int COMPACT_TOP_APP_BAR_DP = 56;
    private static final int MODE_TABS_DP = 54;
    private static final int COMPACT_MODE_TABS_DP = 48;
    private static final int STATUS_BAR_DP = 44;
    private static final int COMPACT_STATUS_BAR_DP = 36;

    private EditorChromeLayout() {}

    static boolean isCompactHeight(int screenHeightDp) {
        return screenHeightDp > 0 && screenHeightDp < COMPACT_HEIGHT_DP;
    }

    static boolean useCompactChrome(int screenHeightDp, boolean keyboardVisible) {
        return keyboardVisible || isCompactHeight(screenHeightDp);
    }

    static boolean useImeFocusMode(int screenHeightDp, boolean keyboardVisible, String mode) {
        return keyboardVisible && "code".equals(mode) && isCompactHeight(screenHeightDp);
    }

    static boolean showFileTabs(String mode, boolean compactChrome) {
        return "code".equals(mode) && !compactChrome;
    }

    static int topAppBarHeight(boolean compactChrome) {
        return compactChrome ? COMPACT_TOP_APP_BAR_DP : TOP_APP_BAR_DP;
    }

    static int modeTabsHeight(boolean compactChrome) {
        return compactChrome ? COMPACT_MODE_TABS_DP : MODE_TABS_DP;
    }

    static int statusBarHeight(boolean compactChrome) {
        return compactChrome ? COMPACT_STATUS_BAR_DP : STATUS_BAR_DP;
    }

    static int clampModeTabsHeight(int height, int expandedHeight) {
        return Math.max(0, Math.min(Math.max(0, expandedHeight), height));
    }

    static boolean settleModeTabsCollapsed(int height, int expandedHeight,
            float velocityY, float minimumFlingVelocity) {
        if (velocityY <= -minimumFlingVelocity) return true;
        if (velocityY >= minimumFlingVelocity) return false;
        return clampModeTabsHeight(height, expandedHeight) < expandedHeight / 2f;
    }
}

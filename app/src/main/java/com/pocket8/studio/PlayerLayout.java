package com.pocket8.studio;

final class PlayerLayout {
    enum Action {
        NONE, BACK, MENU,
        PAUSE, SAVE, LOAD, SPEED, SCREENSHOT, RESTART,
        LEFT, RIGHT, UP, DOWN, A, B, GAME_MENU
    }

    static final Action[] UTILITY_ACTIONS = {Action.PAUSE, Action.SAVE, Action.LOAD, Action.MENU};

    static final class Region {
        float left;
        float top;
        float right;
        float bottom;

        Region set(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            return this;
        }

        float width() { return Math.max(0f, right - left); }
        float height() { return Math.max(0f, bottom - top); }
        float centerX() { return (left + right) * .5f; }
        float centerY() { return (top + bottom) * .5f; }
        boolean contains(float x, float y) { return x >= left && x <= right && y >= top && y <= bottom; }
    }

    static final class Circle {
        float x;
        float y;
        float radius;

        Circle set(float x, float y, float radius) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            return this;
        }

        boolean contains(float px, float py) {
            float dx = px - x;
            float dy = py - y;
            return dx * dx + dy * dy <= radius * radius;
        }
    }

    final Region header = new Region();
    final Region back = new Region();
    final Region title = new Region();
    final Region menu = new Region();
    final Region device = new Region();
    final Region screen = new Region();
    final Region utilityBar = new Region();
    final Region[] utilities = regions(4);
    final Region deck = new Region();
    final Region speed = new Region();
    final Region gameMenu = new Region();
    final Circle actionA = new Circle();
    final Circle actionB = new Circle();

    boolean landscape;
    float dpadX;
    float dpadY;
    float dpadRadius;

    void calculate(float width, float height, float density) {
        calculate(width, height, density, 0f);
    }

    void calculate(float width, float height, float density, float bottomSafeInset) {
        landscape = width > height * 1.25f;
        float safeBottom = Math.max(0f, Math.min(height, bottomSafeInset));
        if (landscape) calculateLandscape(width, height, density, safeBottom);
        else calculatePortrait(width, height, density, safeBottom);
    }

    private void calculatePortrait(float width, float height, float density, float bottomSafeInset) {
        float side = dp(16, density);
        float headerHeight = dp(52, density);
        float utilityHeight = dp(64, density);
        float gap = dp(8, density);
        float bottomMargin = dp(8, density);
        float contentBottom = height - bottomSafeInset;

        positionHeader(width, headerHeight, side, density);
        float screenTop = header.bottom + gap;
        float controlMinimum = dp(216, density);
        float verticalLimit = contentBottom - bottomMargin - screenTop - utilityHeight
                - controlMinimum - dp(20, density);
        float screenSize = Math.max(dp(160, density), Math.min(width - side * 2,
                Math.min(height * .42f, verticalLimit)));
        float screenLeft = (width - screenSize) * .5f;
        screen.set(screenLeft, screenTop, screenLeft + screenSize, screenTop + screenSize);

        utilityBar.set(side, screen.bottom + dp(12, density), width - side,
                screen.bottom + dp(12, density) + utilityHeight);
        splitUtilities(utilityBar, utilities, dp(8, density));

        deck.set(side, utilityBar.bottom + gap, width - side, contentBottom - bottomMargin);
        device.set(0, 0, width, height);
        positionDeckControls(deck, density);
    }

    private void calculateLandscape(float width, float height, float density, float bottomSafeInset) {
        float side = dp(16, density);
        float gap = dp(12, density);
        float headerHeight = dp(48, density);
        float utilityHeight = dp(56, density);

        positionHeader(width, headerHeight, side, density);
        float contentTop = header.bottom + dp(8, density);
        float contentBottom = height - bottomSafeInset - dp(8, density);
        float screenSize = Math.min(width * .44f - side,
                contentBottom - contentTop - utilityHeight - dp(8, density));
        screen.set(side, contentTop, side + screenSize, contentTop + screenSize);
        utilityBar.set(side, screen.bottom + dp(8, density), screen.right,
                screen.bottom + dp(8, density) + utilityHeight);
        splitUtilities(utilityBar, utilities, dp(8, density));

        float rightLeft = screen.right + gap;
        deck.set(rightLeft, contentTop, width - side, contentBottom);
        device.set(0, 0, width, height);
        positionDeckControls(deck, density);
    }

    private void positionHeader(float width, float height, float side, float density) {
        header.set(0, 0, width, height);
        back.set(side, dp(6, density), side + dp(40, density), height - dp(6, density));
        menu.set(width - side - dp(40, density), back.top, width - side, back.bottom);
        title.set(back.right + dp(4, density), dp(4, density), menu.left - dp(4, density),
                height - dp(4, density));
    }

    private void positionDeckControls(Region area, float density) {
        float speedWidth = dp(64, density);
        float speedHeight = dp(44, density);
        speed.set(area.centerX() - speedWidth * .5f, area.top + dp(8, density),
                area.centerX() + speedWidth * .5f, area.top + dp(8, density) + speedHeight);

        float controlsTop = speed.bottom + dp(8, density);
        float controlsBottom = area.bottom - dp(8, density);
        float centerY = (controlsTop + controlsBottom) * .5f;
        float columnWidth = area.width() / 3f;
        dpadX = area.left + columnWidth * .5f;
        dpadY = centerY;
        dpadRadius = Math.min(dp(50, density),
                Math.min(columnWidth * .43f, Math.max(dp(38, density), (controlsBottom - controlsTop) * .34f)));

        float rightCenter = area.right - columnWidth * .5f;
        float actionRadius = Math.min(dp(25, density), columnWidth * .23f);
        actionA.set(rightCenter + dp(18, density), centerY - dp(20, density), actionRadius);
        actionB.set(rightCenter - dp(18, density), centerY + dp(20, density), actionRadius);

        float pillWidth = dp(64, density);
        float pillHeight = dp(28, density);
        float pillY = Math.min(area.bottom - pillHeight, centerY + dp(34, density));
        gameMenu.set(area.centerX() - pillWidth * .5f, pillY,
                area.centerX() + pillWidth * .5f, pillY + pillHeight);
    }

    Action hit(float x, float y) {
        if (back.contains(x, y)) return Action.BACK;
        if (menu.contains(x, y)) return Action.MENU;
        for (int i = 0; i < utilities.length; i++) {
            if (utilities[i].contains(x, y)) return UTILITY_ACTIONS[i];
        }
        if (speed.contains(x, y)) return Action.SPEED;
        Action dpad = hitDpad(x, y);
        if (dpad != Action.NONE) return dpad;
        if (actionA.contains(x, y)) return Action.A;
        if (actionB.contains(x, y)) return Action.B;
        if (gameMenu.contains(x, y)) return Action.GAME_MENU;
        return Action.NONE;
    }

    private Action hitDpad(float x, float y) {
        float dx = x - dpadX;
        float dy = y - dpadY;
        float arm = dpadRadius * .37f;
        boolean inCross = Math.abs(dx) <= dpadRadius && Math.abs(dy) <= arm
                || Math.abs(dy) <= dpadRadius && Math.abs(dx) <= arm;
        if (!inCross || Math.abs(dx) < dpadRadius * .18f && Math.abs(dy) < dpadRadius * .18f) {
            return Action.NONE;
        }
        if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? Action.LEFT : Action.RIGHT;
        return dy < 0 ? Action.UP : Action.DOWN;
    }

    static boolean isGameplay(Action action) {
        switch (action) {
            case LEFT: case RIGHT: case UP: case DOWN:
            case A: case B: case GAME_MENU: return true;
            default: return false;
        }
    }

    private static void splitUtilities(Region outer, Region[] targets, float gap) {
        float usable = outer.width() - gap * (targets.length - 1);
        float width = usable / targets.length;
        float left = outer.left;
        for (int i = 0; i < targets.length; i++) {
            float right = i == targets.length - 1 ? outer.right : left + width;
            targets[i].set(left, outer.top, right, outer.bottom);
            left = right + gap;
        }
    }

    private static Region[] regions(int count) {
        Region[] result = new Region[count];
        for (int i = 0; i < count; i++) result[i] = new Region();
        return result;
    }

    private static float dp(float value, float density) { return value * density; }
}

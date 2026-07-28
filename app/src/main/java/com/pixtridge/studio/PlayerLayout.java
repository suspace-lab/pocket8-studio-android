package com.pixtridge.studio;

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
    final Region controlArea = new Region();
    final Region speedLabel = new Region();
    final Region speed = new Region();
    final Region speedTouch = new Region();
    final Region speedTrack = new Region();
    final Region gameMenu = new Region();
    final Circle actionA = new Circle();
    final Circle actionB = new Circle();

    boolean landscape;
    float dpadX;
    float dpadY;
    float dpadRadius;
    private float defaultDpadX;
    private float defaultDpadY;
    private float defaultDpadRadius;
    private float defaultActionAX;
    private float defaultActionAY;
    private float defaultActionARadius;
    private float defaultActionBX;
    private float defaultActionBY;
    private float defaultActionBRadius;
    private final Region defaultGameMenu = new Region();

    void calculate(float width, float height, float density) {
        calculate(width, height, density, 0f);
    }

    void calculate(float width, float height, float density, float bottomSafeInset) {
        calculate(width, height, density, bottomSafeInset, null);
    }

    void calculate(float width, float height, float density, float bottomSafeInset,
                   PlayerControlProfile profile) {
        landscape = width > height * 1.25f;
        float safeBottom = Math.max(0f, Math.min(height, bottomSafeInset));
        if (landscape) calculateLandscape(width, height, density, safeBottom);
        else calculatePortrait(width, height, density, safeBottom);
        rememberDefaultControls();
        if (profile != null && profile.customized) applyProfile(profile);
    }

    private void calculatePortrait(float width, float height, float density, float bottomSafeInset) {
        float side = dp(16, density);
        float headerHeight = dp(52, density);
        float utilityHeight = dp(36, density);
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
        splitUtilities(utilityBar, utilities, dp(6, density));

        deck.set(side, utilityBar.bottom + gap, width - side, contentBottom - bottomMargin);
        device.set(0, 0, width, height);
        positionDeckControls(deck, density);
    }

    private void calculateLandscape(float width, float height, float density, float bottomSafeInset) {
        float side = dp(16, density);
        float gap = dp(12, density);
        float headerHeight = dp(48, density);
        float utilityHeight = dp(36, density);

        positionHeader(width, headerHeight, side, density);
        float contentTop = header.bottom + dp(8, density);
        float contentBottom = height - bottomSafeInset - dp(8, density);
        float screenSize = Math.min(width * .44f - side,
                contentBottom - contentTop - utilityHeight - dp(8, density));
        screen.set(side, contentTop, side + screenSize, contentTop + screenSize);
        utilityBar.set(side, screen.bottom + dp(8, density), screen.right,
                screen.bottom + dp(8, density) + utilityHeight);
        splitUtilities(utilityBar, utilities, dp(6, density));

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
        float labelWidth = dp(40, density);
        float labelGap = dp(8, density);
        float speedWidth = Math.max(dp(128, density), Math.min(dp(192, density),
                area.width() - dp(24, density) - labelWidth - labelGap));
        float speedHeight = dp(32, density);
        float groupWidth = labelWidth + labelGap + speedWidth;
        float groupLeft = area.centerX() - groupWidth * .5f;
        float speedTop = area.top + dp(8, density);
        speedLabel.set(groupLeft, speedTop, groupLeft + labelWidth, speedTop + speedHeight);
        speed.set(speedLabel.right + labelGap, speedTop,
                speedLabel.right + labelGap + speedWidth, speedTop + speedHeight);
        float touchPadding = dp(8, density);
        speedTouch.set(speed.left - touchPadding, speed.top - touchPadding,
                speed.right + touchPadding, speed.bottom + touchPadding);
        float trackY = speed.centerY();
        speedTrack.set(speed.left + dp(48, density), trackY,
                speed.right - dp(12, density), trackY);

        float controlsTop = speedTouch.bottom + dp(4, density);
        float controlsBottom = area.bottom - dp(8, density);
        controlArea.set(area.left, controlsTop, area.right, controlsBottom);

        float pillWidth = dp(92, density);
        float pillHeight = dp(30, density);
        float pillY = controlsBottom - pillHeight;
        gameMenu.set(area.centerX() - pillWidth * .5f, pillY,
                area.centerX() + pillWidth * .5f, pillY + pillHeight);

        float playBottom = gameMenu.top - dp(8, density);
        float playHeight = Math.max(dp(72, density), playBottom - controlsTop);
        float centerY = controlsTop + playHeight * .5f;
        float dpadLimit = Math.min(area.width() * .22f, playHeight * .48f);
        dpadRadius = Math.max(dp(38, density), Math.min(dp(72, density), dpadLimit));
        dpadX = area.left + area.width() * .25f;
        dpadY = centerY;

        float actionRadius = Math.max(dp(24, density),
                Math.min(dp(32, density), Math.min(area.width() * .09f, playHeight * .24f)));
        actionA.set(area.left + area.width() * .83f, centerY - dp(22, density), actionRadius);
        actionB.set(area.left + area.width() * .65f, centerY + dp(22, density), actionRadius);
        constrainControls();
    }

    void captureProfile(PlayerControlProfile profile) {
        if (profile == null || controlArea.width() <= 0 || controlArea.height() <= 0) return;
        profile.dpad.set(normalizedX(dpadX), normalizedY(dpadY), ratio(dpadRadius, defaultDpadRadius));
        profile.actionA.set(normalizedX(actionA.x), normalizedY(actionA.y),
                ratio(actionA.radius, defaultActionARadius));
        profile.actionB.set(normalizedX(actionB.x), normalizedY(actionB.y),
                ratio(actionB.radius, defaultActionBRadius));
        profile.menu.set(normalizedX(gameMenu.centerX()), normalizedY(gameMenu.centerY()),
                ratio(gameMenu.width(), defaultGameMenu.width()));
        profile.customized = true;
    }

    void resetProfileControl(PlayerControlProfile profile, PlayerControlProfile.Control control) {
        if (profile == null || control == PlayerControlProfile.Control.NONE) return;
        PlayerControlProfile.Placement placement = profile.placement(control);
        if (placement == null) return;
        switch (control) {
            case DPAD: placement.set(normalizedX(defaultDpadX), normalizedY(defaultDpadY), 1f); break;
            case A: placement.set(normalizedX(defaultActionAX), normalizedY(defaultActionAY), 1f); break;
            case B: placement.set(normalizedX(defaultActionBX), normalizedY(defaultActionBY), 1f); break;
            case MENU:
                placement.set(normalizedX(defaultGameMenu.centerX()),
                        normalizedY(defaultGameMenu.centerY()), 1f);
                break;
            default: break;
        }
        profile.customized = true;
    }

    PlayerControlProfile.Control controlAt(float x, float y) {
        if (actionA.contains(x, y)) return PlayerControlProfile.Control.A;
        if (actionB.contains(x, y)) return PlayerControlProfile.Control.B;
        if (gameMenu.contains(x, y)) return PlayerControlProfile.Control.MENU;
        float dx = x - dpadX;
        float dy = y - dpadY;
        if (dx * dx + dy * dy <= dpadRadius * dpadRadius) return PlayerControlProfile.Control.DPAD;
        return PlayerControlProfile.Control.NONE;
    }

    private void rememberDefaultControls() {
        defaultDpadX = dpadX;
        defaultDpadY = dpadY;
        defaultDpadRadius = dpadRadius;
        defaultActionAX = actionA.x;
        defaultActionAY = actionA.y;
        defaultActionARadius = actionA.radius;
        defaultActionBX = actionB.x;
        defaultActionBY = actionB.y;
        defaultActionBRadius = actionB.radius;
        defaultGameMenu.set(gameMenu.left, gameMenu.top, gameMenu.right, gameMenu.bottom);
    }

    private void applyProfile(PlayerControlProfile profile) {
        dpadRadius = defaultDpadRadius * profile.dpad.scale;
        dpadX = denormalizedX(profile.dpad.x);
        dpadY = denormalizedY(profile.dpad.y);

        actionA.radius = defaultActionARadius * profile.actionA.scale;
        actionA.x = denormalizedX(profile.actionA.x);
        actionA.y = denormalizedY(profile.actionA.y);
        actionB.radius = defaultActionBRadius * profile.actionB.scale;
        actionB.x = denormalizedX(profile.actionB.x);
        actionB.y = denormalizedY(profile.actionB.y);

        float menuWidth = defaultGameMenu.width() * profile.menu.scale;
        float menuHeight = defaultGameMenu.height() * profile.menu.scale;
        float menuX = denormalizedX(profile.menu.x);
        float menuY = denormalizedY(profile.menu.y);
        gameMenu.set(menuX - menuWidth * .5f, menuY - menuHeight * .5f,
                menuX + menuWidth * .5f, menuY + menuHeight * .5f);
        constrainControls();
    }

    private void constrainControls() {
        float maximumRadius = Math.max(1f, Math.min(controlArea.width(), controlArea.height()) * .5f);
        dpadRadius = Math.min(dpadRadius, maximumRadius);
        dpadX = clamp(dpadX, controlArea.left + dpadRadius, controlArea.right - dpadRadius);
        dpadY = clamp(dpadY, controlArea.top + dpadRadius, controlArea.bottom - dpadRadius);

        constrainCircle(actionA);
        constrainCircle(actionB);

        float menuWidth = Math.min(gameMenu.width(), controlArea.width());
        float menuHeight = Math.min(gameMenu.height(), controlArea.height());
        float menuX = clamp(gameMenu.centerX(), controlArea.left + menuWidth * .5f,
                controlArea.right - menuWidth * .5f);
        float menuY = clamp(gameMenu.centerY(), controlArea.top + menuHeight * .5f,
                controlArea.bottom - menuHeight * .5f);
        gameMenu.set(menuX - menuWidth * .5f, menuY - menuHeight * .5f,
                menuX + menuWidth * .5f, menuY + menuHeight * .5f);
    }

    private void constrainCircle(Circle circle) {
        float maximumRadius = Math.max(1f, Math.min(controlArea.width(), controlArea.height()) * .5f);
        circle.radius = Math.min(circle.radius, maximumRadius);
        circle.x = clamp(circle.x, controlArea.left + circle.radius, controlArea.right - circle.radius);
        circle.y = clamp(circle.y, controlArea.top + circle.radius, controlArea.bottom - circle.radius);
    }

    private float normalizedX(float x) { return (x - controlArea.left) / Math.max(1f, controlArea.width()); }
    private float normalizedY(float y) { return (y - controlArea.top) / Math.max(1f, controlArea.height()); }
    private float denormalizedX(float x) { return controlArea.left + x * controlArea.width(); }
    private float denormalizedY(float y) { return controlArea.top + y * controlArea.height(); }
    private static float ratio(float value, float baseline) { return baseline <= 0 ? 1f : value / baseline; }
    private static float clamp(float value, float minimum, float maximum) {
        if (minimum > maximum) return (minimum + maximum) * .5f;
        return Math.max(minimum, Math.min(maximum, value));
    }

    Action hit(float x, float y) {
        if (back.contains(x, y)) return Action.BACK;
        if (menu.contains(x, y)) return Action.MENU;
        for (int i = 0; i < utilities.length; i++) {
            if (utilities[i].contains(x, y)) return UTILITY_ACTIONS[i];
        }
        if (speedTouch.contains(x, y)) return Action.SPEED;
        Action dpad = hitDpad(x, y);
        if (dpad != Action.NONE) return dpad;
        if (actionA.contains(x, y)) return Action.A;
        if (actionB.contains(x, y)) return Action.B;
        if (gameMenu.contains(x, y)) return Action.GAME_MENU;
        return Action.NONE;
    }

    int gameBitsAt(float x, float y) {
        int dpad = dpadBits(x, y);
        if (dpad != 0) return dpad;
        if (actionA.contains(x, y)) return 1 << 5;
        if (actionB.contains(x, y)) return 1 << 4;
        if (gameMenu.contains(x, y)) return 1 << 6;
        return 0;
    }

    int dpadBits(float x, float y) {
        float dx = x - dpadX;
        float dy = y - dpadY;
        float distanceSquared = dx * dx + dy * dy;
        float deadZone = dpadRadius * .18f;
        if (distanceSquared > dpadRadius * dpadRadius
                || distanceSquared < deadZone * deadZone) return 0;

        // Split the circular touch target into eight 45-degree sectors. Inside the
        // diagonal sectors both axes are returned, allowing one thumb to press e.g.
        // Up+Right without requiring two independent pointers.
        float horizontal = Math.abs(dx);
        float vertical = Math.abs(dy);
        int result = 0;
        if (horizontal >= vertical * .41421356f) result |= dx < 0 ? 1 : 2;
        if (vertical >= horizontal * .41421356f) result |= dy < 0 ? 4 : 8;
        return result;
    }

    private Action hitDpad(float x, float y) {
        int bits = dpadBits(x, y);
        if (bits == 0) return Action.NONE;
        float dx = x - dpadX;
        float dy = y - dpadY;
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

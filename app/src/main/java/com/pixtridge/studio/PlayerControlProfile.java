package com.pixtridge.studio;

final class PlayerControlProfile {
    static final float MIN_SCALE = .70f;
    static final float MAX_SCALE = 1.65f;
    static final float SCALE_STEP = .05f;

    enum Control { NONE, DPAD, A, B, MENU }

    static final class Placement {
        float x;
        float y;
        float scale = 1f;

        Placement set(float x, float y, float scale) {
            this.x = x;
            this.y = y;
            this.scale = clampScale(scale);
            return this;
        }

        Placement copyFrom(Placement source) {
            return set(source.x, source.y, source.scale);
        }
    }

    final Placement dpad = new Placement();
    final Placement actionA = new Placement();
    final Placement actionB = new Placement();
    final Placement menu = new Placement();
    boolean customized;

    Placement placement(Control control) {
        switch (control) {
            case DPAD: return dpad;
            case A: return actionA;
            case B: return actionB;
            case MENU: return menu;
            default: return null;
        }
    }

    void offset(Control control, float normalizedX, float normalizedY) {
        Placement placement = placement(control);
        if (placement == null) return;
        placement.x += normalizedX;
        placement.y += normalizedY;
        customized = true;
    }

    void scale(Control control, float factor) {
        Placement placement = placement(control);
        if (placement == null || !Float.isFinite(factor)) return;
        placement.scale = clampScale(placement.scale * factor);
        customized = true;
    }

    void adjustScale(Control control, float delta) {
        Placement placement = placement(control);
        if (placement == null || !Float.isFinite(delta)) return;
        placement.scale = clampScale(placement.scale + delta);
        customized = true;
    }

    void setScale(Control control, float scale) {
        Placement placement = placement(control);
        if (placement == null || !Float.isFinite(scale)) return;
        placement.scale = clampScale(scale);
        customized = true;
    }

    PlayerControlProfile copy() {
        return new PlayerControlProfile().copyFrom(this);
    }

    PlayerControlProfile copyFrom(PlayerControlProfile source) {
        customized = source.customized;
        dpad.copyFrom(source.dpad);
        actionA.copyFrom(source.actionA);
        actionB.copyFrom(source.actionB);
        menu.copyFrom(source.menu);
        return this;
    }

    void reset() {
        customized = false;
        dpad.set(0f, 0f, 1f);
        actionA.set(0f, 0f, 1f);
        actionB.set(0f, 0f, 1f);
        menu.set(0f, 0f, 1f);
    }

    private static float clampScale(float value) {
        if (!Float.isFinite(value)) return 1f;
        float clamped = Math.max(MIN_SCALE, Math.min(MAX_SCALE, value));
        float steps = Math.round((clamped - MIN_SCALE) / SCALE_STEP);
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, MIN_SCALE + steps * SCALE_STEP));
    }
}

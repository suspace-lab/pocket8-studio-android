package com.pixtridge.studio;

final class PlayerSpeed {
    static final int DEFAULT_INDEX = 1;
    static final float[] PRESETS = {.5f, 1f, 2f, 4f};

    static int clampIndex(int index) {
        return Math.max(0, Math.min(PRESETS.length - 1, index));
    }

    static int segmentIndex(float x, float left, float right) {
        if (right <= left) return DEFAULT_INDEX;
        float segmentWidth = (right - left) / PRESETS.length;
        return clampIndex((int) Math.floor((x - left) / segmentWidth));
    }

    static int framesPerTick(int index) {
        float speed = PRESETS[clampIndex(index)];
        return speed < 1f ? 1 : Math.round(speed);
    }

    static long tickMillis(int index) {
        return PRESETS[clampIndex(index)] < 1f ? 32L : 16L;
    }

    static boolean playsAudio(int index) { return clampIndex(index) == DEFAULT_INDEX; }

    static String label(int index) {
        switch (clampIndex(index)) {
            case 0: return "0.5";
            case 2: return "2";
            case 3: return "4";
            default: return "1";
        }
    }

    private PlayerSpeed() {}
}

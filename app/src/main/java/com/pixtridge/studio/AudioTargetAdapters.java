package com.pixtridge.studio;

final class AudioTargetAdapters {
    private static final AudioTargetAdapter PICO8 = new Pico8AudioAdapter();
    private static final AudioTargetAdapter TIC80 = new Tic80AudioAdapter();

    private AudioTargetAdapters() {}

    static AudioTargetAdapter require(String targetId) {
        if (Tic80Target.ID.equals(targetId)) return TIC80;
        if (Pico8CompatibleTarget.ID.equals(targetId)) return PICO8;
        throw new IllegalArgumentException("Unsupported audio target: " + targetId);
    }
}

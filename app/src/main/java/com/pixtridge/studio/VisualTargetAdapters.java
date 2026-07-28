package com.pixtridge.studio;

final class VisualTargetAdapters {
    private static final VisualTargetAdapter PICO8 = new Pico8VisualAdapter();
    private static final VisualTargetAdapter TIC80 = new Tic80VisualAdapter();

    private VisualTargetAdapters() {}

    static VisualTargetAdapter require(String targetId) {
        if (Tic80Target.ID.equals(targetId)) return TIC80;
        if (Pico8CompatibleTarget.ID.equals(targetId)) return PICO8;
        throw new IllegalArgumentException("Unsupported visual target: " + targetId);
    }
}

package com.pixtridge.studio;

final class TargetResourceAdapters {
    final CodeTargetAdapter code;
    final VisualTargetAdapter visual;
    final AudioTargetAdapter audio;

    TargetResourceAdapters(String targetId) {
        code = CodeTargetAdapters.require(targetId);
        visual = VisualTargetAdapters.require(targetId);
        audio = AudioTargetAdapters.require(targetId);
    }
}

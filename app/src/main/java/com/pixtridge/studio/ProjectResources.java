package com.pixtridge.studio;

final class ProjectResources {
    final CodeResources code;
    final VisualResources visual;
    final AudioResources audio;

    ProjectResources(CodeResources code, VisualResources visual, AudioResources audio) {
        this.code = code;
        this.visual = visual;
        this.audio = audio;
    }
}

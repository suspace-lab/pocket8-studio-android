package com.pixtridge.studio;

import org.json.JSONException;

import java.nio.charset.StandardCharsets;

final class Pico8ProjectCompiler {
    static final class Build {
        final String filename;
        final byte[] cartridge;
        final CompiledCode code;

        Build(String filename, byte[] cartridge, CompiledCode code) {
            this.filename = filename;
            this.cartridge = cartridge;
            this.code = code;
        }
    }

    Build compile(ProjectStore.Project project) {
        if (project == null) throw new IllegalArgumentException("Project is required");
        if (!"pico8-compatible".equals(project.target)) {
            throw new IllegalArgumentException("Unsupported project target: " + project.target);
        }
        try {
            AudioResources audio = project.audio;
            VisualResources visual = project.visual;
            if (audio == null) throw new JSONException("Project AudioResources are missing");
            if (visual == null) throw new JSONException("Project VisualResources are missing");
            CompiledCode code = CodeTargetAdapters.require(project.target).compile(project.files);
            String withCode = P8ProjectCodec.assemble(P8ProjectCodec.withLua(
                    P8ProjectCodec.parse(project.source), code.source));
            String withVisual = VisualTargetAdapters.require(project.target)
                    .compileIntoCarrier(withCode, visual);
            String withAudio = AudioTargetAdapters.require(project.target)
                    .compileIntoCarrier(withVisual, audio);
            return new Build(project.name + ".p8",
                    withAudio.getBytes(StandardCharsets.UTF_8), code);
        } catch (JSONException error) {
            throw new IllegalArgumentException("Invalid PICO-8 audio resources: "
                    + error.getMessage(), error);
        }
    }
}

package com.pixtridge.studio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Pico8CompatibleTarget implements ConsoleTarget {
    static final String ID = "pico8-compatible";
    private final String defaultCart;
    private final TargetCapabilities capabilities = new TargetCapabilities(
            ID, 128, 128, 16, 8, 8, 256, 1, 128, 64, 256, 64, 64, 64, 6,
            "Lua", ".p8", true, true, true, true, true,
            "_init", "_update", "_update60", "_draw");

    Pico8CompatibleTarget(String defaultCart) {
        this.defaultCart = defaultCart;
    }

    @Override public String id() { return ID; }
    @Override public String displayName() { return "PICO-8 Compatible"; }
    @Override public TargetCapabilities capabilities() { return capabilities; }
    @Override public String defaultProjectSource() { return defaultCart; }
    @Override public List<ProjectStore.ProjectFile> defaultProjectFiles() {
        return ProjectStore.filesFromSource(defaultCart);
    }

    @Override public List<Diagnostic> validate(ProjectStore.Project project) {
        List<Diagnostic> result = new ArrayList<>();
        if (project == null) {
            result.add(new Diagnostic(Diagnostic.Severity.ERROR, "project.required",
                    "Project is required."));
        } else if (!ID.equals(project.target)) {
            result.add(new Diagnostic(Diagnostic.Severity.ERROR, "target.mismatch",
                    "PICO-8 compiler cannot build target " + project.target + "."));
        } else {
            try {
                result.addAll(resourceAdapters().code.validate(project.resources().code));
                result.addAll(VisualTargetAdapters.require(ID).validate(project.visual));
                result.addAll(AudioTargetAdapters.require(ID).validate(project.audio));
            } catch (Exception error) {
                result.add(new Diagnostic(Diagnostic.Severity.ERROR, "pico8.resources.invalid",
                        "PICO-8 resources are invalid: " + error.getMessage()));
            }
        }
        return result;
    }

    @Override public CompileResult compile(ProjectStore.Project project) {
        List<Diagnostic> diagnostics = validate(project);
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic.severity == Diagnostic.Severity.ERROR) {
                return new CompileResult(null, null, diagnostics);
            }
        }
        try {
            Pico8ProjectCompiler.Build build = new Pico8ProjectCompiler().compile(project);
            return new CompileResult(build.filename, build.cartridge, diagnostics);
        } catch (RuntimeException error) {
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR,
                    "pico8.compiler.internal", "PICO-8 compiler failed: " + error.getMessage()));
            return new CompileResult(null, null, diagnostics);
        }
    }
}

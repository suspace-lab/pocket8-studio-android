package com.pixtridge.studio;

import org.json.JSONException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

final class Tic80Target implements ConsoleTarget {
    static final String ID = "tic80";
    static final String SOURCE_PREFIX = "tic80-cartridge-base64:";
    static final String DEFAULT_CODE = "local x = 96\n"
            + "local y = 60\n\n"
            + "function TIC()\n"
            + "  cls(0)\n"
            + "  if btn(2) then x = x - 1 end\n"
            + "  if btn(3) then x = x + 1 end\n"
            + "  if btn(0) then y = y - 1 end\n"
            + "  if btn(1) then y = y + 1 end\n"
            + "  rect(x, y, 8, 8, 12)\n"
            + "  print(\"TIC-80\", 96, 12, 12, false, 1, true)\n"
            + "end\n";

    private final TargetCapabilities capabilities = new TargetCapabilities(
            ID, 240, 136, 16, 8, 8, 512, 8, 240, 136, 512, 64, 8, 60, 8,
            "Lua", ".tic", true, true, true, true, true,
            "TIC", "BOOT", "SCN", "BDR", "OVR", "MENU");

    @Override public String id() { return ID; }
    @Override public String displayName() { return "TIC-80"; }
    @Override public TargetCapabilities capabilities() { return capabilities; }

    @Override public String defaultProjectSource() {
        return serialize(Tic80Cartridge.defaultLua(DEFAULT_CODE));
    }

    @Override public List<ProjectStore.ProjectFile> defaultProjectFiles() {
        return Collections.singletonList(new ProjectStore.ProjectFile("main.lua", DEFAULT_CODE));
    }

    @Override public List<Diagnostic> validate(ProjectStore.Project project) {
        List<Diagnostic> result = new ArrayList<>();
        if (project == null) {
            result.add(new Diagnostic(Diagnostic.Severity.ERROR, "project.required",
                    "Project is required."));
            return result;
        }
        if (!ID.equals(project.target)) {
            result.add(new Diagnostic(Diagnostic.Severity.ERROR, "target.mismatch",
                    "TIC-80 compiler cannot build target " + project.target + "."));
            return result;
        }
        try {
            Tic80Cartridge cartridge = deserialize(project.source);
            int language = cartridge.languageId();
            if (language != 0 && language != Tic80Cartridge.LUA_LANGUAGE_ID) {
                result.add(new Diagnostic(Diagnostic.Severity.ERROR, "tic80.language.unsupported",
                        "Only TIC-80 Lua cartridges are editable; cartridge language id is "
                                + language + "."));
            }
            String code = CodeTargetAdapters.require(ID).compile(project.files).source;
            if (!code.matches("(?s).*\\bfunction\\s+TIC\\s*\\(.*")) {
                result.add(new Diagnostic(Diagnostic.Severity.WARNING, "tic80.entry.missing",
                        "No TIC() callback was found; the cartridge will run without a frame callback.",
                        project.entry, null, null));
            }
            result.addAll(resourceAdapters().code.validate(project.resources().code));
            result.addAll(VisualTargetAdapters.require(ID).validate(project.visual));
            result.addAll(AudioTargetAdapters.require(ID).validate(project.audio));
        } catch (Tic80Cartridge.FormatException error) {
            result.add(new Diagnostic(Diagnostic.Severity.ERROR, error.code, error.getMessage()));
        } catch (IllegalArgumentException error) {
            result.add(new Diagnostic(Diagnostic.Severity.ERROR, "tic80.project.invalid",
                    error.getMessage()));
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
            AudioResources audio = project.audio;
            VisualResources visual = project.visual;
            if (audio == null) throw new JSONException("Project AudioResources are missing");
            if (visual == null) throw new JSONException("Project VisualResources are missing");
            CompiledCode code = CodeTargetAdapters.require(ID).compile(project.files);
            String withCode = serialize(deserialize(project.source).withCode(code.source));
            String withVisual = VisualTargetAdapters.require(ID)
                    .compileIntoCarrier(withCode, visual);
            String carrier = AudioTargetAdapters.require(ID)
                    .compileIntoCarrier(withVisual, audio);
            byte[] cartridge = deserialize(carrier).encode();
            return new CompileResult(project.name + ".tic", cartridge, diagnostics);
        } catch (Tic80Cartridge.FormatException error) {
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, error.code, error.getMessage()));
            return new CompileResult(null, null, diagnostics);
        } catch (JSONException error) {
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "tic80.audio.invalid",
                    "TIC-80 audio resources are invalid: " + error.getMessage()));
            return new CompileResult(null, null, diagnostics);
        } catch (RuntimeException error) {
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "tic80.compiler.internal",
                    "TIC-80 compiler failed: " + error.getMessage()));
            return new CompileResult(null, null, diagnostics);
        }
    }

    static String serialize(Tic80Cartridge cartridge) {
        return SOURCE_PREFIX + Base64.getEncoder().encodeToString(cartridge.encode());
    }

    static Tic80Cartridge deserialize(String source) {
        if (source == null || !source.startsWith(SOURCE_PREFIX)) {
            throw new IllegalArgumentException("TIC-80 project cartridge state is missing.");
        }
        try {
            return Tic80Cartridge.parse(Base64.getDecoder().decode(
                    source.substring(SOURCE_PREFIX.length())));
        } catch (IllegalArgumentException error) {
            if (error instanceof Tic80Cartridge.FormatException) throw error;
            throw new IllegalArgumentException("TIC-80 project cartridge state is not valid Base64.", error);
        }
    }

    static Imported importCartridge(byte[] bytes) {
        Tic80Cartridge cartridge = Tic80Cartridge.parse(bytes);
        int language = cartridge.languageId();
        if (language != 0 && language != Tic80Cartridge.LUA_LANGUAGE_ID) {
            throw new Tic80Cartridge.FormatException("tic80.language.unsupported",
                    "Only TIC-80 Lua cartridges can be imported for editing; language id is "
                            + language + ".");
        }
        List<Diagnostic> diagnostics = new ArrayList<>();
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (!chunk.known()) {
                diagnostics.add(new Diagnostic(Diagnostic.Severity.WARNING,
                        "tic80.chunk.preserved",
                        "Unknown TIC-80 chunk type " + chunk.type + " bank " + chunk.bank
                                + " is preserved for round-trip export."));
            }
        }
        return new Imported(serialize(cartridge),
                Collections.singletonList(new ProjectStore.ProjectFile("main.lua", cartridge.code())),
                diagnostics);
    }

    static final class Imported {
        final String source;
        final List<ProjectStore.ProjectFile> files;
        final List<Diagnostic> diagnostics;

        Imported(String source, List<ProjectStore.ProjectFile> files,
                List<Diagnostic> diagnostics) {
            this.source = source;
            this.files = files;
            this.diagnostics = diagnostics;
        }
    }
}

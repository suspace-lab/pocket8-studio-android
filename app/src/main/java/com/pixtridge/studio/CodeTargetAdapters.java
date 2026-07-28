package com.pixtridge.studio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class CodeTargetAdapters {
    private CodeTargetAdapters() {}

    static CodeTargetAdapter require(String targetId) {
        if (Pico8CompatibleTarget.ID.equals(targetId)) return new Adapter(true);
        if (Tic80Target.ID.equals(targetId)) return new Adapter(false);
        throw new IllegalArgumentException("Unsupported code target: " + targetId);
    }

    private static final class Adapter implements CodeTargetAdapter {
        private final boolean pico8;

        Adapter(boolean pico8) { this.pico8 = pico8; }

        @Override public CodeResources importCode(String carrier) {
            if (pico8) return new CodeResources(ProjectStore.filesFromSource(carrier));
            Tic80Cartridge cartridge = Tic80Target.deserialize(carrier);
            return new CodeResources(Collections.singletonList(
                    new ProjectStore.ProjectFile("main.lua", cartridge.code())));
        }

        @Override public List<Diagnostic> validate(CodeResources resources) {
            List<Diagnostic> result = new ArrayList<>();
            CompiledCode compiled = compile(resources);
            if (!pico8 && compiled.source.getBytes(StandardCharsets.UTF_8).length
                    > Tic80Cartridge.BANK_SIZE * Tic80Cartridge.BANKS - 1) {
                result.add(new Diagnostic(Diagnostic.Severity.ERROR, "tic80.code.too_large",
                        "Lua code exceeds TIC-80's 512 KB cartridge code limit.",
                        resources.files.isEmpty() ? "src/main.lua"
                                : "src/" + resources.files.get(0).name,
                        null, null));
            }
            return result;
        }

        @Override public JSONObject editorProfile() throws JSONException {
            return new JSONObject().put("language", "lua").put("files", true)
                    .put("callbacks", new JSONArray(pico8
                            ? java.util.Arrays.asList("_init", "_update", "_update60", "_draw")
                            : java.util.Arrays.asList("TIC", "BOOT", "SCN", "BDR", "OVR", "MENU")))
                    .put("limits", new JSONObject().put("sourceBytes", pico8
                            ? JSONObject.NULL
                            : Tic80Cartridge.BANK_SIZE * Tic80Cartridge.BANKS - 1));
        }

        @Override public CompiledCode compile(CodeResources resources) {
            StringBuilder source = new StringBuilder();
            List<CompiledCode.Mapping> mappings = new ArrayList<>();
            List<String> preserved = new ArrayList<>();
            int luaIndex = 0;
            int generatedLine = 1;
            for (ProjectStore.ProjectFile file : resources.files) {
                if (!file.name.toLowerCase(java.util.Locale.ROOT).endsWith(".lua")) {
                    preserved.add(file.name);
                    continue;
                }
                String content = file.content.replace("\r\n", "\n").replace('\r', '\n');
                if (luaIndex > 0) {
                    String boundary = pico8 ? "-->8 " + file.name : "-- pixtridge:file " + file.name;
                    if (source.length() > 0) {
                        source.append('\n');
                        generatedLine++;
                    }
                    source.append(boundary).append('\n');
                    generatedLine++;
                }
                int lines = lineCount(content);
                int start = generatedLine;
                source.append(content);
                mappings.add(new CompiledCode.Mapping(start, start + lines - 1,
                        "src/" + file.name, 1));
                generatedLine += lines - 1;
                luaIndex++;
            }
            return new CompiledCode(source.toString(), mappings, preserved);
        }

        private static int lineCount(String value) {
            int result = 1;
            for (int index = 0; index < value.length(); index++) {
                if (value.charAt(index) == '\n') result++;
            }
            return result;
        }
    }
}

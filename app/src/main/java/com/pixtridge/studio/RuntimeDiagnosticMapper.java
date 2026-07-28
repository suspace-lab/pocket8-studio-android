package com.pixtridge.studio;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class RuntimeDiagnosticMapper {
    private static final Pattern LINE = Pattern.compile(":(\\d+):");

    static final class Location {
        final String message;
        final String file;
        final int line;
        final int fileIndex;

        Location(String message, String file, int line, int fileIndex) {
            this.message = message;
            this.file = file;
            this.line = line;
            this.fileIndex = fileIndex;
        }
    }

    private RuntimeDiagnosticMapper() {}

    static Location map(ProjectStore.Project project, String message) {
        if (project == null) return null;
        Matcher matcher = LINE.matcher(String.valueOf(message));
        if (!matcher.find()) return null;
        int generatedLine;
        try {
            generatedLine = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException ignored) {
            return null;
        }
        CompiledCode code = CodeTargetAdapters.require(project.target).compile(project.files);
        CompiledCode.Mapping mapping = code.mappingForGeneratedLine(generatedLine);
        if (mapping == null) return null;
        String name = mapping.file.startsWith("src/")
                ? mapping.file.substring("src/".length()) : mapping.file;
        int fileIndex = -1;
        for (int index = 0; index < project.files.size(); index++) {
            if (name.equals(project.files.get(index).name)) {
                fileIndex = index;
                break;
            }
        }
        return new Location(message, mapping.file, mapping.sourceLine(generatedLine), fileIndex);
    }
}

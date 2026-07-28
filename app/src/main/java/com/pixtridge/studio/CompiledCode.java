package com.pixtridge.studio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class CompiledCode {
    static final class Mapping {
        final int generatedStartLine;
        final int generatedEndLine;
        final String file;
        final int sourceStartLine;

        Mapping(int generatedStartLine, int generatedEndLine, String file, int sourceStartLine) {
            this.generatedStartLine = generatedStartLine;
            this.generatedEndLine = generatedEndLine;
            this.file = file;
            this.sourceStartLine = sourceStartLine;
        }

        int sourceLine(int generatedLine) {
            return sourceStartLine + generatedLine - generatedStartLine;
        }
    }

    final String source;
    final List<Mapping> mappings;
    final List<String> preservedFiles;

    CompiledCode(String source, List<Mapping> mappings, List<String> preservedFiles) {
        this.source = source;
        this.mappings = Collections.unmodifiableList(new ArrayList<>(mappings));
        this.preservedFiles = Collections.unmodifiableList(new ArrayList<>(preservedFiles));
    }

    Mapping mappingForGeneratedLine(int line) {
        for (Mapping mapping : mappings) {
            if (line >= mapping.generatedStartLine && line <= mapping.generatedEndLine) {
                return mapping;
            }
        }
        return null;
    }
}

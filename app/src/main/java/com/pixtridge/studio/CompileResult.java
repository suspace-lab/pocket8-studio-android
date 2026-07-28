package com.pixtridge.studio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class CompileResult {
    final String filename;
    final byte[] cartridge;
    final List<Diagnostic> diagnostics;

    CompileResult(String filename, byte[] cartridge, List<Diagnostic> diagnostics) {
        this.filename = filename;
        this.cartridge = cartridge == null ? null : cartridge.clone();
        this.diagnostics = Collections.unmodifiableList(new ArrayList<>(diagnostics));
    }

    boolean succeeded() {
        if (cartridge == null) return false;
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic.severity == Diagnostic.Severity.ERROR) return false;
        }
        return true;
    }
}

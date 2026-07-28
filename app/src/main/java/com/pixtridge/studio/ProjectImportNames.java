package com.pixtridge.studio;

import java.util.Locale;

final class ProjectImportNames {
    private ProjectImportNames() {}

    static String projectName(String value) {
        String name = value == null ? "" : value.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".p8.png")) {
            return name.substring(0, name.length() - ".p8.png".length());
        }
        if (lower.endsWith(".pocket")) {
            return name.substring(0, name.length() - ".pocket".length());
        }
        if (lower.endsWith(".p8")) {
            return name.substring(0, name.length() - ".p8".length());
        }
        if (lower.endsWith(".tic")) {
            return name.substring(0, name.length() - ".tic".length());
        }
        if (lower.endsWith(".png")) {
            return name.substring(0, name.length() - ".png".length());
        }
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}

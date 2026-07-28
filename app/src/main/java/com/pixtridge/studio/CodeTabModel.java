package com.pixtridge.studio;

import java.util.ArrayList;
import java.util.List;

final class CodeTabModel {
    static List<String> names(String cartSource) {
        String lua = luaSection(cartSource == null ? "" : cartSource);
        String[] lines = lua.split("\\n", -1);
        List<String> result = new ArrayList<>();
        result.add("main.lua");
        for (String line : lines) {
            if (!line.startsWith("-->8")) continue;
            String requested = line.substring(4).trim();
            if (requested.isEmpty()) requested = "tab" + (result.size() + 1) + ".lua";
            if (!requested.toLowerCase(java.util.Locale.US).endsWith(".lua")) requested += ".lua";
            result.add(cleanName(requested));
        }
        return result;
    }

    private static String luaSection(String source) {
        String marker = "__lua__";
        int start = source.indexOf(marker);
        if (start < 0) return source;
        start += marker.length();
        if (start < source.length() && source.charAt(start) == '\r') start++;
        if (start < source.length() && source.charAt(start) == '\n') start++;
        int end = source.length();
        int cursor = start;
        while (cursor < source.length()) {
            int nextLine = source.indexOf('\n', cursor);
            if (nextLine < 0) nextLine = source.length();
            String line = source.substring(cursor, nextLine).trim();
            if (line.matches("__[a-zA-Z0-9_]+__")) { end = cursor; break; }
            cursor = nextLine + 1;
        }
        return source.substring(start, end);
    }

    private static String cleanName(String value) {
        String clean = value.replaceAll("[^a-zA-Z0-9._ -]+", "-").trim();
        if (clean.isEmpty()) clean = "tab.lua";
        return clean.substring(0, Math.min(48, clean.length()));
    }

    private CodeTabModel() {}
}

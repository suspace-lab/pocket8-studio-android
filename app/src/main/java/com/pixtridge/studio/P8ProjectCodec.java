package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class P8ProjectCodec {
    private static final Pattern SECTION = Pattern.compile("(?m)^__([a-z0-9_:.-]+)__\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final List<String> DEFAULT_ORDER = Collections.unmodifiableList(Arrays.asList(
            "lua", "gfx", "label", "gff", "map", "sfx", "music"));

    static final class Document {
        final String header;
        final List<String> order;
        final Map<String, String> sections;
        final Map<String, String> markers;

        Document(String header, List<String> order, Map<String, String> sections) {
            this(header, order, sections, null);
        }

        Document(String header, List<String> order, Map<String, String> sections,
                Map<String, String> markers) {
            this.header = normalize(header);
            this.order = Collections.unmodifiableList(new ArrayList<>(order));
            this.sections = Collections.unmodifiableMap(new LinkedHashMap<>(sections));
            Map<String, String> resolved = new LinkedHashMap<>();
            for (String key : sections.keySet()) resolved.put(key,
                    markers != null && markers.containsKey(key) ? markers.get(key) : key);
            this.markers = Collections.unmodifiableMap(resolved);
        }

        String section(String name) {
            String value = sections.get(name.toLowerCase(Locale.ROOT));
            return value == null ? "" : value;
        }

        List<String> lines(String name) {
            String value = section(name);
            if (value.isEmpty()) return new ArrayList<>();
            return new ArrayList<>(Arrays.asList(value.split("\\n", -1)));
        }
    }

    private P8ProjectCodec() {}

    static Document parse(String source) {
        String normalized = normalize(source);
        Matcher matcher = SECTION.matcher(normalized);
        if (!matcher.find()) {
            Map<String, String> sections = new LinkedHashMap<>();
            sections.put("lua", trimFinalNewline(normalized));
            return new Document(defaultHeader(), Collections.singletonList("lua"), sections);
        }
        String header = normalized.substring(0, matcher.start());
        List<String> order = new ArrayList<>();
        Map<String, String> sections = new LinkedHashMap<>();
        Map<String, String> markers = new LinkedHashMap<>();
        int bodyStart = matcher.end();
        String name = matcher.group(1).toLowerCase(Locale.ROOT);
        while (true) {
            if (bodyStart < normalized.length() && normalized.charAt(bodyStart) == '\n') bodyStart++;
            boolean hasNext = matcher.find();
            int bodyEnd = hasNext ? matcher.start() : normalized.length();
            String unique = name;
            int suffix = 2;
            while (sections.containsKey(unique)) unique = name + ":" + suffix++;
            order.add(unique);
            sections.put(unique, trimFinalNewline(normalized.substring(bodyStart, bodyEnd)));
            markers.put(unique, name);
            if (!hasNext) break;
            name = matcher.group(1).toLowerCase(Locale.ROOT);
            bodyStart = matcher.end();
        }
        return new Document(header.isEmpty() ? defaultHeader() : header, order, sections, markers);
    }

    static String assemble(Document document) {
        StringBuilder result = new StringBuilder(normalize(document.header));
        if (result.length() > 0 && result.charAt(result.length() - 1) != '\n') result.append('\n');
        List<String> order = new ArrayList<>(document.order);
        for (String fallback : DEFAULT_ORDER) {
            if (document.sections.containsKey(fallback) && !order.contains(fallback)) order.add(fallback);
        }
        for (String name : order) {
            if (!document.sections.containsKey(name)) continue;
            result.append("__").append(document.markers.containsKey(name)
                    ? document.markers.get(name) : name).append("__\n");
            String body = trimFinalNewline(document.sections.get(name));
            result.append(body).append('\n');
        }
        return result.toString();
    }

    static Document withLua(Document base, String lua) {
        Map<String, String> sections = new LinkedHashMap<>(base.sections);
        sections.put("lua", trimFinalNewline(lua));
        List<String> order = new ArrayList<>(base.order);
        if (!order.contains("lua")) order.add(0, "lua");
        return new Document(base.header, order, sections, base.markers);
    }

    static Document fromParts(String header, List<String> order, Map<String, String> sections) {
        return new Document(header, order, sections);
    }

    static Document fromParts(String header, List<String> order, Map<String, String> sections,
            Map<String, String> markers) {
        return new Document(header, order, sections, markers);
    }

    static Document withResources(Document base, JSONObject resources, String lua)
            throws JSONException {
        Map<String, String> sections = new LinkedHashMap<>(base.sections);
        List<String> order = new ArrayList<>(base.order);
        sections.put("lua", trimFinalNewline(lua));
        if (!order.contains("lua")) order.add(0, "lua");
        for (String name : Arrays.asList("gfx", "label", "gff", "map", "sfx", "music")) {
            JSONArray lines = resources.optJSONArray(name);
            if (lines == null) continue;
            List<String> values = new ArrayList<>();
            for (int index = 0; index < lines.length(); index++) values.add(lines.getString(index));
            sections.put(name, joinLines(values));
            if (!order.contains(name)) order.add(name);
        }
        return new Document(base.header, order, sections, base.markers);
    }

    static String joinLines(List<String> lines) {
        return trimFinalNewline(String.join("\n", lines == null ? Collections.emptyList() : lines));
    }

    private static String defaultHeader() {
        return "pico-8 cartridge // http://www.pico-8.com\nversion 42\n";
    }

    private static String normalize(String value) {
        return (value == null ? "" : value).replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String trimFinalNewline(String value) {
        return normalize(value).replaceFirst("\\n+$", "");
    }
}

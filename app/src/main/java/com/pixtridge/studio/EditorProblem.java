package com.pixtridge.studio;

import org.json.JSONObject;

final class EditorProblem {
    final int from;
    final int to;
    final int line;
    final int column;
    final String severity;
    final String message;
    final String source;

    EditorProblem(int from, int to, int line, int column, String severity, String message, String source) {
        this.from = Math.max(0, from);
        this.to = Math.max(this.from, to);
        this.line = Math.max(0, line);
        this.column = Math.max(0, column);
        this.severity = "error".equals(severity) ? "error" : "info".equals(severity) ? "info" : "warning";
        this.message = message == null || message.isEmpty() ? "Problem" : message;
        this.source = source == null || source.isEmpty() ? "pico8" : source;
    }

    static EditorProblem fromJson(JSONObject json) {
        return new EditorProblem(json.optInt("from"), json.optInt("to"), json.optInt("line"),
                json.optInt("column"), json.optString("severity"), json.optString("message"),
                json.optString("source"));
    }
}

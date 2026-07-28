package com.pixtridge.studio;

import org.json.JSONException;
import org.json.JSONObject;

final class Diagnostic {
    enum Severity { INFO, WARNING, ERROR }

    final Severity severity;
    final String code;
    final String message;
    final String file;
    final Integer line;
    final String resourceId;

    Diagnostic(Severity severity, String code, String message) {
        this(severity, code, message, null, null, null);
    }

    Diagnostic(Severity severity, String code, String message, String file,
            Integer line, String resourceId) {
        this.severity = severity;
        this.code = code;
        this.message = message;
        this.file = file;
        this.line = line;
        this.resourceId = resourceId;
    }

    JSONObject toJson() throws JSONException {
        JSONObject result = new JSONObject()
                .put("severity", severity.name().toLowerCase())
                .put("code", code)
                .put("message", message);
        if (file != null) result.put("file", file);
        if (line != null) result.put("line", line);
        if (resourceId != null) result.put("resourceId", resourceId);
        return result;
    }

    @Override public String toString() {
        return severity + " " + code + ": " + message
                + (file == null ? "" : " (" + file + ")");
    }
}

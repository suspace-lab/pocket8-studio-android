package com.pixtridge.studio;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class EditorMessage {
    private static final int MAX_MESSAGE_CHARS = 256 * 1024;
    private static final Set<String> ALLOWED_TYPES = new HashSet<>(Arrays.asList(
            "editorReady", "projectOpened", "projectRenamed", "documentChanged",
            "saveStateChanged", "selectionChanged", "focusChanged", "diagnosticsChanged",
            "tokenStatsChanged", "completionVisibilityChanged", "modeChanged",
            "runStateChanged", "editorStateChanged", "codeTabsChanged"
    ));

    final String type;
    final JSONObject data;

    private EditorMessage(String type, JSONObject data) {
        this.type = type;
        this.data = data;
    }

    static EditorMessage parse(String raw) throws JSONException {
        if (raw == null || raw.isEmpty()) throw new JSONException("Empty editor message");
        if (raw.length() > MAX_MESSAGE_CHARS) throw new JSONException("Editor message is too large");
        JSONObject json = new JSONObject(raw);
        String type = json.optString("type", "");
        if (!ALLOWED_TYPES.contains(type)) throw new JSONException("Unsupported editor message: " + type);
        return new EditorMessage(type, json);
    }
}

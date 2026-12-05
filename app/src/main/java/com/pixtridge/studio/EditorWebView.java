package com.pixtridge.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

@SuppressLint("ViewConstructor")
final class EditorWebView extends WebView {
    interface ResultCallback { void onResult(JSONObject result); }

    private final List<JSONObject> pendingCommands = new ArrayList<>();
    private boolean pageLoaded;

    @SuppressLint("SetJavaScriptEnabled")
    EditorWebView(Context context, EditorBridge bridge) {
        super(context);
        setBackgroundColor(IdeTheme.BACKGROUND_EDITOR);
        WebSettings settings = getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSafeBrowsingEnabled(true);
        addJavascriptInterface(bridge, "AndroidHost");
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !request.getUrl().toString().startsWith("file:///android_asset/editor/");
            }

            @Override public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                for (JSONObject command : new ArrayList<>(pendingCommands)) dispatch(command);
                pendingCommands.clear();
            }
        });
        loadUrl("file:///android_asset/editor/index.html");
    }

    @Override public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        InputConnection connection = super.onCreateInputConnection(outAttrs);
        outAttrs.inputType &= ~(InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_MASK_VARIATION);
        outAttrs.inputType |= InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        outAttrs.imeOptions |= EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        return connection;
    }

    @Override public boolean requestRectangleOnScreen(Rect rectangle, boolean immediate) {
        // CodeMirror scrolls its own DOM viewport. Letting WebView forward this request would
        // additionally pan the Activity and desynchronise native QuickTools touch coordinates.
        return false;
    }

    void setMode(String mode) { send(command("setMode", "mode", mode)); }
    void selectCodeTab(int index) { send(command("selectCodeTab", "index", index)); }
    void addCodeTab(String name) { send(command("addCodeTab", "name", name)); }
    void deleteCodeTab(int index, String name) {
        send(command("deleteCodeTab", "index", index, "name", name));
    }
    void openProject(String id, boolean discardCurrent) { send(command("openProject", "id", id, "discardCurrent", discardCurrent)); }
    void playProject(String id) { send(command("playProject", "id", id)); }
    void clearProject() { send(command("clearProject")); }
    void renameProject(String name) { send(command("renameProject", "name", name)); }
    void runCart() { send(command("run")); }
    void flushSave() { send(command("flushSave")); }
    void focusEditor() { send(command("focusEditor")); }
    void insertText(String text) { send(command("insertText", "text", text)); }
    void insertSnippet(String text, int cursorOffset) { send(command("insertText", "text", text, "cursorOffset", cursorOffset)); }
    void wrapSelection(String prefix, String suffix) { send(command("wrapSelection", "prefix", prefix, "suffix", suffix)); }
    void undo() { send(command("undo")); }
    void redo() { send(command("redo")); }
    void indent() { send(command("indent")); }
    void format() { send(command("format")); }
    void find() { send(command("find")); }
    void gotoDialog() { send(command("goto")); }
    void scrollToLine(int line, int column) { send(command("scrollToLine", "line", line, "column", column)); }
    void setDiagnostics(org.json.JSONArray items) {
        send(command("setDiagnostics", "items", items == null ? new org.json.JSONArray() : items));
    }
    void setViewportInset(float bottomDp) { send(command("setViewportInset", "bottom", bottomDp)); }
    void setImeVisible(boolean visible) { send(command("setImeVisibility", "visible", visible)); }
    void showRuntimeError(String message) { send(command("showRuntimeError", "message", message)); }
    void showRuntimeError(String message, int fileIndex, int line) {
        send(command("showRuntimeError", "message", message,
                "fileIndex", fileIndex, "line", line));
    }
    void restoreState(int from, int to, int scrollTop) { send(command("restoreEditorState", "from", from, "to", to, "scrollTop", scrollTop)); }

    void requestDocument(ResultCallback callback) {
        request(command("getDocument"), callback);
    }

    void requestState(ResultCallback callback) {
        request(command("requestEditorState"), callback);
    }

    private void send(JSONObject command) {
        if (!pageLoaded) {
            pendingCommands.add(command);
            return;
        }
        dispatch(command);
    }

    private void dispatch(JSONObject command) {
        String script = "window.pixtridgeIde&&window.pixtridgeIde.receive(" + command + ")";
        evaluateJavascript(script, null);
    }

    private void request(JSONObject command, ResultCallback callback) {
        if (!pageLoaded) {
            postDelayed(() -> request(command, callback), 120);
            return;
        }
        String script = "window.pixtridgeIde&&window.pixtridgeIde.request(" + command + ")";
        evaluateJavascript(script, raw -> {
            try {
                Object value = new JSONTokener(raw == null ? "null" : raw).nextValue();
                if (value instanceof String) value = new JSONTokener((String) value).nextValue();
                callback.onResult(value instanceof JSONObject ? (JSONObject) value : new JSONObject());
            } catch (Exception error) {
                callback.onResult(new JSONObject());
            }
        });
    }

    private static JSONObject command(String type, Object... pairs) {
        try {
            JSONObject result = new JSONObject().put("type", type);
            for (int index = 0; index + 1 < pairs.length; index += 2) result.put(String.valueOf(pairs[index]), pairs[index + 1]);
            return result;
        } catch (Exception impossible) { throw new IllegalStateException(impossible); }
    }

    void destroyEditor() {
        evaluateJavascript("window.pixtridgeIde&&window.pixtridgeIde.destroy()", null);
        removeJavascriptInterface("AndroidHost");
        loadUrl("about:blank");
        clearHistory();
        destroy();
    }
}

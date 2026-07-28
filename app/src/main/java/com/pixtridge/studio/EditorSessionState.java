package com.pixtridge.studio;

final class EditorSessionState {
    String mode = "code";
    int selectionFrom;
    int selectionTo;
    int line = 1;
    int column = 1;
    int scrollTop;
    int tokenCount;
    int tokenLimit = 8192;
    boolean tokenEstimate = true;
    boolean canUndo;
    boolean canRedo;

    void restore(String restoredMode, int from, int to, int restoredScrollTop) {
        mode = isMode(restoredMode) ? restoredMode : "code";
        selectionFrom = Math.max(0, from);
        selectionTo = Math.max(selectionFrom, to);
        scrollTop = Math.max(0, restoredScrollTop);
    }

    static boolean isMode(String value) {
        return "code".equals(value) || "sprite".equals(value) || "map".equals(value)
                || "sfx".equals(value) || "music".equals(value)
                || "flags".equals(value) || "label".equals(value);
    }
}

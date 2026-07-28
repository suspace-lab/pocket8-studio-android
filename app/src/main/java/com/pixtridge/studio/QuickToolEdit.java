package com.pixtridge.studio;

final class QuickToolEdit {
    final String text;
    final int selectionStart;
    final int selectionEnd;

    private QuickToolEdit(String text, int selectionStart, int selectionEnd) {
        this.text = text;
        this.selectionStart = selectionStart;
        this.selectionEnd = selectionEnd;
    }

    static QuickToolEdit wrap(String document, int from, int to, String prefix, String suffix) {
        String text = document == null ? "" : document;
        int start = Math.max(0, Math.min(text.length(), from));
        int end = Math.max(start, Math.min(text.length(), to));
        String left = prefix == null ? "" : prefix;
        String right = suffix == null ? "" : suffix;
        String selected = text.substring(start, end);
        String result = text.substring(0, start) + left + selected + right + text.substring(end);
        int innerStart = start + left.length();
        int innerEnd = selected.isEmpty() ? innerStart : innerStart + selected.length();
        return new QuickToolEdit(result, innerStart, innerEnd);
    }
}

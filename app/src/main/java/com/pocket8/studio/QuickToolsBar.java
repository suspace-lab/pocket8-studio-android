package com.pocket8.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

@SuppressLint("ViewConstructor")
final class QuickToolsBar extends LinearLayout {
    interface Listener { void onQuickTool(String action); }

    private final LinearLayout contextualRow;
    private final Map<String, TextView> tools = new HashMap<>();

    QuickToolsBar(Context context, Listener listener, boolean compact) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(IdeTheme.BACKGROUND_APP);
        LinearLayout primary = addRow();
        addTool(primary, "tab", "Tab", false, listener);
        addTool(primary, "undo", "Undo", false, listener);
        addTool(primary, "redo", "Redo", false, listener);
        addTool(primary, "paren", "( )", false, listener);
        addTool(primary, "bracket", "[ ]", false, listener);
        addTool(primary, "brace", "{ }", false, listener);
        addTool(primary, "equals", "=", false, listener);
        addTool(primary, "comma", ",", false, listener);
        addTool(primary, "period", ".", false, listener);
        addTool(primary, "find", "Find", false, listener);

        contextualRow = addRow();
        addTool(contextualRow, "colon", ":", false, listener);
        addTool(contextualRow, "init", "_init", true, listener);
        addTool(contextualRow, "update", "_update", true, listener);
        addTool(contextualRow, "draw", "_draw", true, listener);
        addTool(contextualRow, "end", "end", true, listener);
        addTool(contextualRow, "problems", "Problems", true, listener);
        setCompact(compact);
        setUndoRedo(false, false);
    }

    void setCompact(boolean compact) { ((ViewGroup) contextualRow.getParent()).setVisibility(compact ? GONE : VISIBLE); }

    void setUndoRedo(boolean canUndo, boolean canRedo) {
        setEnabled("undo", canUndo);
        setEnabled("redo", canRedo);
    }

    private LinearLayout addRow() {
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(IdeTheme.dp(getContext(), 8), IdeTheme.dp(getContext(), 3), IdeTheme.dp(getContext(), 8), IdeTheme.dp(getContext(), 3));
        scroll.addView(row, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, IdeTheme.dp(getContext(), 50)));
        return row;
    }

    private void addTool(LinearLayout row, String action, String label, boolean contextual, Listener listener) {
        TextView button = new TextView(getContext());
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        button.setPadding(IdeTheme.dp(getContext(), 13), 0, IdeTheme.dp(getContext(), 13), 0);
        button.setMinHeight(IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        button.setMinWidth(IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        button.setFocusable(false);
        button.setClickable(true);
        button.setContentDescription("Code quick tool: " + label);
        IdeTheme.text(button, 12, IdeTheme.TEXT_PRIMARY, false);
        button.setBackground(IdeTheme.ripple(getContext(), contextual ? IdeTheme.ACCENT_SOFT : IdeTheme.SURFACE_CONTROL, IdeTheme.RADIUS_SMALL));
        button.setOnClickListener(view -> listener.onQuickTool(action));
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        params.setMarginEnd(IdeTheme.dp(getContext(), 6));
        row.addView(button, params);
        tools.put(action, button);
    }

    private void setEnabled(String action, boolean enabled) {
        TextView button = tools.get(action);
        if (button == null) return;
        button.setEnabled(enabled);
        button.setTextColor(enabled ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_DISABLED);
        button.setAlpha(enabled ? 1f : .68f);
    }
}

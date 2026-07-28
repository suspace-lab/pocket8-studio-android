package com.pixtridge.studio;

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

    private final Map<String, TextView> tools = new HashMap<>();

    QuickToolsBar(Context context, Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(IdeTheme.BACKGROUND_APP);
        LinearLayout primary = addRow();
        addTool(primary, "tab", "Tab", listener);
        addTool(primary, "format", "Format", listener);
        addTool(primary, "undo", "Undo", listener);
        addTool(primary, "redo", "Redo", listener);
        addTool(primary, "paren", "( )", listener);
        addTool(primary, "bracket", "[ ]", listener);
        addTool(primary, "brace", "{ }", listener);
        addTool(primary, "equals", "=", listener);
        addTool(primary, "comma", ",", listener);
        addTool(primary, "period", ".", listener);
        addTool(primary, "find", "Find", listener);
        setUndoRedo(false, false);
    }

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

    private void addTool(LinearLayout row, String action, String label, Listener listener) {
        TextView button = new TextView(getContext());
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        IdeTheme.singleLine(button);
        button.setPadding(IdeTheme.dp(getContext(), 13), 0, IdeTheme.dp(getContext(), 13), 0);
        button.setMinHeight(IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        button.setMinWidth(IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        button.setFocusable(false);
        button.setClickable(true);
        button.setContentDescription("Code quick tool: " + label);
        IdeTheme.text(button, 12, IdeTheme.TEXT_PRIMARY, false);
        int icon = iconForAction(action);
        if (icon != 0) IdeTheme.startIcon(button, icon, 16, IdeTheme.TEXT_PRIMARY, 6);
        button.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_CONTROL, IdeTheme.RADIUS_SMALL));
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
        int icon = iconForAction(action);
        if (icon != 0) IdeTheme.startIcon(button, icon, 16,
                enabled ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_DISABLED, 6);
        button.setAlpha(enabled ? 1f : .68f);
    }

    private int iconForAction(String action) {
        switch (action) {
            case "tab": return R.drawable.ic_lucide_list_indent_increase;
            case "format": return R.drawable.ic_lucide_code;
            case "undo": return R.drawable.ic_lucide_undo_2;
            case "redo": return R.drawable.ic_lucide_redo_2;
            case "find": return R.drawable.ic_lucide_search;
            case "problems": return R.drawable.ic_lucide_circle_alert;
            default: return 0;
        }
    }
}

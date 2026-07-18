package com.pocket8.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

@SuppressLint("ViewConstructor")
final class ModeTabBar extends HorizontalScrollView {
    interface Listener { void onModeSelected(String mode); }

    private final LinearLayout row;
    private final Map<String, TextView> tabs = new LinkedHashMap<>();
    private String selectedMode = "code";

    ModeTabBar(Context context, Listener listener) {
        super(context);
        setHorizontalScrollBarEnabled(false);
        setFillViewport(false);
        setBackgroundColor(IdeTheme.SURFACE_PRIMARY);
        setPadding(IdeTheme.dp(context, IdeTheme.SPACE_2), IdeTheme.dp(context, 5),
                IdeTheme.dp(context, IdeTheme.SPACE_2), IdeTheme.dp(context, 5));
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addTab("code", "‹/›  Code", "Code editor", listener);
        addTab("sprite", "▣  Sprite", "Sprite editor", listener);
        addTab("map", "⊞  Map", "Map editor", listener);
        addTab("sfx", "◖  SFX", "Sound effect editor", listener);
        addTab("music", "♫  Music", "Music editor", listener);
        setSelectedMode("code");
    }

    void setSelectedMode(String mode) {
        if (!tabs.containsKey(mode)) {
            selectedMode = mode;
            for (Map.Entry<String, TextView> entry : tabs.entrySet()) {
                TextView tab = entry.getValue();
                tab.setSelected(false);
                tab.setTextColor(IdeTheme.TEXT_SECONDARY);
                tab.setBackground(tabBackground(false));
                tab.setContentDescription(String.valueOf(tab.getTag()));
            }
            return;
        }
        selectedMode = mode;
        for (Map.Entry<String, TextView> entry : tabs.entrySet()) {
            boolean selected = entry.getKey().equals(mode);
            TextView tab = entry.getValue();
            tab.setSelected(selected);
            tab.setTextColor(selected ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_SECONDARY);
            tab.setBackground(tabBackground(selected));
            tab.setContentDescription(tab.getTag() + (selected ? ", selected" : ""));
        }
        TextView selected = tabs.get(mode);
        post(() -> smoothScrollTo(Math.max(0, selected.getLeft() - IdeTheme.dp(getContext(), 16)), 0));
    }

    String selectedMode() { return selectedMode; }

    void setCompact(boolean compact) {
        int horizontal = IdeTheme.dp(getContext(), IdeTheme.SPACE_2);
        int vertical = IdeTheme.dp(getContext(), compact ? 0 : 5);
        setPadding(horizontal, vertical, horizontal, vertical);
    }

    private void addTab(String mode, String label, String description, Listener listener) {
        TextView tab = new TextView(getContext());
        tab.setText(label);
        tab.setTag(description);
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(IdeTheme.dp(getContext(), 14), 0, IdeTheme.dp(getContext(), 14), 0);
        tab.setMinHeight(IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        tab.setFocusable(true);
        tab.setClickable(true);
        IdeTheme.text(tab, 13, IdeTheme.TEXT_SECONDARY, false);
        tab.setOnClickListener(view -> {
            // Keep visual and accessibility selection state synchronous with the tap.
            // The listener also updates the editor, but that work may cross the WebView
            // bridge and must not leave TalkBack announcing the previous tab meanwhile.
            setSelectedMode(mode);
            listener.onModeSelected(mode);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        params.setMarginEnd(IdeTheme.dp(getContext(), 6));
        row.addView(tab, params);
        tabs.put(mode, tab);
    }

    private Drawable tabBackground(boolean selected) {
        return IdeTheme.ripple(getContext(), selected ? IdeTheme.ACCENT_SOFT : IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_CONTROL);
    }
}

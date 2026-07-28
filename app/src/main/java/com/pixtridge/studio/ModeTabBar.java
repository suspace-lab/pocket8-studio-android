package com.pixtridge.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;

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
        addTab("code", "Code", R.drawable.ic_lucide_code, "Code editor", listener);
        addTab("sprite", "Sprite", R.drawable.ic_lucide_image, "Sprite editor", listener);
        addTab("map", "Map", R.drawable.ic_lucide_map, "Map editor", listener);
        addTab("sfx", "SFX", R.drawable.ic_lucide_audio_waveform, "Sound effect editor", listener);
        addTab("music", "Music", R.drawable.ic_lucide_music_2, "Music editor", listener);
        setSelectedMode("code");
    }

    void setSelectedMode(String mode) {
        if (!tabs.containsKey(mode)) {
            selectedMode = mode;
            for (Map.Entry<String, TextView> entry : tabs.entrySet()) {
                TextView tab = entry.getValue();
                tab.setSelected(false);
                tab.setTextColor(IdeTheme.TEXT_SECONDARY);
                IdeTheme.startIcon(tab, iconForMode(entry.getKey()), 16,
                        IdeTheme.TEXT_SECONDARY, 6);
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
            IdeTheme.startIcon(tab, iconForMode(entry.getKey()), 16,
                    selected ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_SECONDARY, 6);
            tab.setBackground(tabBackground(selected));
            tab.setContentDescription(tab.getTag() + (selected ? ", selected" : ""));
        }
        TextView selected = tabs.get(mode);
        post(() -> smoothScrollTo(Math.max(0, selected.getLeft() - IdeTheme.dp(getContext(), 16)), 0));
    }

    String selectedMode() { return selectedMode; }

    void setCapabilities(TargetCapabilities capabilities) {
        setAvailable("code", capabilities == null || capabilities.codeEditor);
        setAvailable("sprite", capabilities == null || capabilities.spriteEditor);
        setAvailable("map", capabilities == null || capabilities.mapEditor);
        setAvailable("sfx", capabilities == null || capabilities.sfxEditor);
        setAvailable("music", capabilities == null || capabilities.musicEditor);
        if (tabs.get(selectedMode) != null
                && tabs.get(selectedMode).getVisibility() != View.VISIBLE) {
            setSelectedMode("code");
        }
    }

    boolean isAvailable(String mode) {
        TextView tab = tabs.get(mode);
        return tab != null && tab.getVisibility() == View.VISIBLE;
    }

    private void setAvailable(String mode, boolean available) {
        TextView tab = tabs.get(mode);
        if (tab != null) tab.setVisibility(available ? View.VISIBLE : View.GONE);
    }

    void setCompact(boolean compact) {
        int horizontal = IdeTheme.dp(getContext(), IdeTheme.SPACE_2);
        int vertical = IdeTheme.dp(getContext(), compact ? 0 : 5);
        setPadding(horizontal, vertical, horizontal, vertical);
    }

    private void addTab(String mode, String label, int icon, String description, Listener listener) {
        TextView tab = new TextView(getContext());
        tab.setText(label);
        tab.setTag(description);
        tab.setGravity(Gravity.CENTER);
        tab.setSingleLine(true);
        tab.setEllipsize(TextUtils.TruncateAt.END);
        tab.setPadding(IdeTheme.dp(getContext(), 9), 0, IdeTheme.dp(getContext(), 9), 0);
        tab.setMinHeight(IdeTheme.dp(getContext(), IdeTheme.TOUCH_TARGET));
        tab.setFocusable(true);
        tab.setClickable(true);
        IdeTheme.text(tab, 13, IdeTheme.TEXT_SECONDARY, false);
        IdeTheme.startIcon(tab, icon, 16, IdeTheme.TEXT_SECONDARY, 6);
        tab.setOnClickListener(view -> {
            // Keep visual and accessibility selection state synchronous with the tap.
            // The listener also updates the editor, but that work may cross the WebView
            // bridge and must not leave TalkBack announcing the previous tab meanwhile.
            setSelectedMode(mode);
            listener.onModeSelected(mode);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        params.setMarginEnd(IdeTheme.dp(getContext(), 4));
        row.addView(tab, params);
        tabs.put(mode, tab);
    }

    private int iconForMode(String mode) {
        switch (mode) {
            case "sprite": return R.drawable.ic_lucide_image;
            case "map": return R.drawable.ic_lucide_map;
            case "sfx": return R.drawable.ic_lucide_audio_waveform;
            case "music": return R.drawable.ic_lucide_music_2;
            default: return R.drawable.ic_lucide_code;
        }
    }

    private Drawable tabBackground(boolean selected) {
        return IdeTheme.ripple(getContext(), selected ? IdeTheme.ACCENT_SOFT : IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_CONTROL);
    }
}

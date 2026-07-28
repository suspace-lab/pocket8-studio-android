package com.pixtridge.studio;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Debug-only stable entry points for visual review and automated capture. */
public final class UiCatalogActivity extends Activity {
    private static final String[][] SCREENS = {
            {"projects", "Projects"},
            {"code", "Code"},
            {"sprite", "Sprite"},
            {"map", "Map"},
            {"sfx", "SFX"},
            {"music", "Music"},
            {"player", "Player portrait"}
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(IdeTheme.BACKGROUND_APP);
        getWindow().setNavigationBarColor(IdeTheme.BACKGROUND_APP);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(24));
        content.setBackgroundColor(IdeTheme.BACKGROUND_APP);

        TextView title = new TextView(this);
        title.setText("UI Catalog");
        IdeTheme.text(title, 24, IdeTheme.TEXT_PRIMARY, true);
        content.addView(title, matchWrap());

        TextView help = new TextView(this);
        help.setText("Stable debug entry points for contracts, screenshots, and geometry tests.");
        help.setPadding(0, dp(8), 0, dp(16));
        IdeTheme.text(help, 14, IdeTheme.TEXT_SECONDARY, false);
        content.addView(help, matchWrap());

        for (String[] screen : SCREENS) {
            TextView button = new TextView(this);
            button.setText(screen[1]);
            button.setGravity(Gravity.CENTER_VERTICAL);
            button.setPadding(dp(16), 0, dp(16), 0);
            button.setMinHeight(dp(IdeTheme.TOUCH_TARGET));
            button.setClickable(true);
            button.setFocusable(true);
            button.setContentDescription("Open UI review screen " + screen[0]);
            button.setBackground(IdeTheme.ripple(this, IdeTheme.SURFACE_CONTROL,
                    IdeTheme.RADIUS_CONTROL));
            IdeTheme.text(button, 15, IdeTheme.TEXT_PRIMARY, true);
            button.setOnClickListener(view -> open(screen[0]));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
            params.bottomMargin = dp(8);
            content.addView(button, params);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private void open(String screen) {
        startActivity(new Intent(this, MainActivity.class)
                .putExtra(MainActivity.EXTRA_UI_REVIEW_SCREEN, screen)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) { return IdeTheme.dp(this, value); }
}

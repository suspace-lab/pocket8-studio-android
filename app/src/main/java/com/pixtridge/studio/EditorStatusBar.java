package com.pixtridge.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

@SuppressLint("ViewConstructor")
final class EditorStatusBar extends LinearLayout {
    private final TextView position;
    private final TextView tokens;
    private final TextView problems;
    private int tokenCount;
    private int tokenLimit = 8192;
    private boolean estimated = true;

    EditorStatusBar(Context context, Runnable onProblems, Runnable onStats) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(IdeTheme.dp(context, 12), IdeTheme.dp(context, 4), IdeTheme.dp(context, 12), IdeTheme.dp(context, 4));
        setBackground(IdeTheme.bordered(context, IdeTheme.SURFACE_PRIMARY, IdeTheme.RADIUS_CONTROL, IdeTheme.BORDER_SUBTLE));
        position = item(getResources().getString(R.string.editor_position, 1, 1));
        tokens = item(getResources().getQuantityString(R.plurals.editor_tokens_estimated, 0, 0, 8192));
        problems = item(getResources().getQuantityString(R.plurals.editor_problem_count, 0, 0));
        IdeTheme.startIcon(problems, R.drawable.ic_lucide_circle_alert, 13,
                IdeTheme.SUCCESS, 5);
        problems.setContentDescription("Open Problems panel");
        problems.setClickable(true);
        problems.setFocusable(true);
        problems.setOnClickListener(view -> onProblems.run());
        tokens.setContentDescription("Open token statistics");
        tokens.setClickable(true);
        tokens.setFocusable(true);
        tokens.setOnClickListener(view -> onStats.run());
        addView(position, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        addView(tokens, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LayoutParams problemParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        problemParams.setMarginStart(IdeTheme.dp(context, 14));
        addView(problems, problemParams);
    }

    void setPosition(int line, int column) {
        position.setText(getResources().getString(R.string.editor_position,
                Math.max(1, line), Math.max(1, column)));
    }

    void setTokens(int count, int limit, boolean isEstimated) {
        tokenCount = Math.max(0, count);
        tokenLimit = Math.max(1, limit);
        estimated = isEstimated;
        tokens.setText(getResources().getQuantityString(estimated
                ? R.plurals.editor_tokens_estimated : R.plurals.editor_tokens_exact,
                tokenCount, tokenCount, tokenLimit));
    }

    void setProblemCount(int errors, int warnings) {
        int count = Math.max(0, errors) + Math.max(0, warnings);
        problems.setText(getResources().getQuantityString(R.plurals.editor_problem_count, count, count));
        int color = errors > 0 ? IdeTheme.ERROR : warnings > 0 ? IdeTheme.WARNING : IdeTheme.SUCCESS;
        problems.setTextColor(color);
        IdeTheme.startIcon(problems, R.drawable.ic_lucide_circle_alert, 13, color, 5);
    }

    int tokenCount() { return tokenCount; }
    int tokenLimit() { return tokenLimit; }
    boolean isEstimated() { return estimated; }

    private TextView item(String text) {
        TextView item = new TextView(getContext());
        item.setText(text);
        item.setGravity(Gravity.CENTER_VERTICAL);
        IdeTheme.singleLine(item);
        item.setPadding(IdeTheme.dp(getContext(), 4), 0, IdeTheme.dp(getContext(), 4), 0);
        item.setMinHeight(IdeTheme.dp(getContext(), 36));
        IdeTheme.text(item, 11, IdeTheme.TEXT_SECONDARY, false);
        return item;
    }
}

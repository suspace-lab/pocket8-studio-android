package com.pocket8.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

@SuppressLint("ViewConstructor")
final class ProblemsPanel extends LinearLayout {
    interface Listener {
        void onProblemSelected(EditorProblem problem);
        void onVisibilityInsetChanged(float bottomDp);
    }

    private final Listener listener;
    private final TextView count;
    private final LinearLayout problemList;
    private final LinearLayout docsCard;
    private final TextView docsSignature;
    private final TextView docsBody;
    private final TextView empty;
    private final int handleHeight;
    private float dragStartY;
    private float dragStartTranslation;
    private boolean expanded;
    private boolean restoreAfterCompletion;

    ProblemsPanel(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        handleHeight = IdeTheme.dp(context, 58);
        setOrientation(VERTICAL);
        setElevation(IdeTheme.dp(context, 16));
        setBackground(IdeTheme.topRounded(context, IdeTheme.SURFACE_RAISED, IdeTheme.RADIUS_SHEET));
        setVisibility(GONE);

        TouchHeader header = new TouchHeader(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(IdeTheme.dp(context, 16), 0, IdeTheme.dp(context, 10), 0);
        TextView title = text("Problems", 17, IdeTheme.TEXT_PRIMARY, true);
        count = text("No problems", 12, IdeTheme.TEXT_SECONDARY, false);
        count.setPadding(IdeTheme.dp(context, 10), 0, 0, 0);
        TextView collapse = headerAction("⌄", "Collapse Problems panel", view -> collapse());
        TextView close = headerAction("×", "Close Problems panel", view -> close());
        header.addView(title, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        header.addView(count, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        header.addView(collapse, new LayoutParams(IdeTheme.dp(context, 44), ViewGroup.LayoutParams.MATCH_PARENT));
        header.addView(close, new LayoutParams(IdeTheme.dp(context, 44), ViewGroup.LayoutParams.MATCH_PARENT));
        header.setClickable(true);
        header.setOnClickListener(view -> { if (expanded) collapse(); else showExpanded(); });
        header.setOnTouchListener(this::dragHeader);
        addView(header, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, handleHeight));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(VERTICAL);
        body.setPadding(IdeTheme.dp(context, 12), 0, IdeTheme.dp(context, 12), IdeTheme.dp(context, 16));
        problemList = new LinearLayout(context);
        problemList.setOrientation(VERTICAL);
        empty = text("✓  No problems found", 14, IdeTheme.SUCCESS, false);
        empty.setGravity(Gravity.CENTER);
        empty.setMinHeight(IdeTheme.dp(context, 92));
        problemList.addView(empty, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(problemList, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        docsCard = new LinearLayout(context);
        docsCard.setOrientation(VERTICAL);
        docsCard.setPadding(IdeTheme.dp(context, 14), IdeTheme.dp(context, 12), IdeTheme.dp(context, 14), IdeTheme.dp(context, 12));
        docsCard.setBackground(IdeTheme.bordered(context, IdeTheme.SURFACE_PRIMARY, IdeTheme.RADIUS_CONTROL, IdeTheme.BORDER_SUBTLE));
        TextView docsTitle = text("▤  Docs", 13, IdeTheme.TEXT_SECONDARY, true);
        docsSignature = text("Select a PICO-8 API in the editor", 14, IdeTheme.TEXT_PRIMARY, true);
        docsBody = text("Function signatures and concise documentation appear here.", 12, IdeTheme.TEXT_SECONDARY, false);
        docsSignature.setPadding(0, IdeTheme.dp(context, 10), 0, IdeTheme.dp(context, 4));
        docsCard.addView(docsTitle);
        docsCard.addView(docsSignature);
        docsCard.addView(docsBody);
        LayoutParams docsParams = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        docsParams.topMargin = IdeTheme.dp(context, 10);
        body.addView(docsCard, docsParams);
        scroll.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }

    void setProblems(List<EditorProblem> problems) {
        problemList.removeAllViews();
        int errors = 0;
        int warnings = 0;
        for (EditorProblem problem : problems) {
            if ("error".equals(problem.severity)) errors++;
            else if ("warning".equals(problem.severity)) warnings++;
            problemList.addView(problemRow(problem), rowParams());
        }
        if (problems.isEmpty()) problemList.addView(empty, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String errorCount = getResources().getQuantityString(R.plurals.problem_error_count, errors, errors);
        String warningCount = getResources().getQuantityString(R.plurals.problem_warning_count, warnings, warnings);
        count.setText(getResources().getString(R.string.problems_summary, errorCount, warningCount));
    }

    void setDocumentation(JSONObject docs) {
        if (docs == null || docs.length() == 0) {
            docsSignature.setText(R.string.docs_select_api);
            docsBody.setText(R.string.docs_placeholder);
            return;
        }
        docsSignature.setText(docs.optString("signature", docs.optString("label", "PICO-8 API")));
        docsBody.setText(docs.optString("documentation", docs.optString("detail", "")));
    }

    void setCompletionVisible(boolean visible) {
        if (visible) {
            if (!isExpanded()) return;
            restoreAfterCompletion = true;
            expanded = false;
            animate().cancel();
            setTranslationY(Math.max(0, getHeight() - handleHeight));
            listener.onVisibilityInsetChanged(0);
        } else if (restoreAfterCompletion) {
            restoreAfterCompletion = false;
            showExpanded();
        }
    }

    void showExpanded() {
        setVisibility(VISIBLE);
        expanded = true;
        animate().translationY(0).setDuration(IdeTheme.motionDuration(getContext(), 160))
                .withEndAction(() -> listener.onVisibilityInsetChanged(heightDp())).start();
    }

    void collapse() {
        if (getVisibility() != VISIBLE) return;
        expanded = false;
        float target = Math.max(0, getHeight() - handleHeight);
        animate().translationY(target).setDuration(IdeTheme.motionDuration(getContext(), 140))
                .withEndAction(() -> listener.onVisibilityInsetChanged(0)).start();
    }

    void close() {
        expanded = false;
        restoreAfterCompletion = false;
        animate().translationY(getHeight()).setDuration(IdeTheme.motionDuration(getContext(), 130)).withEndAction(() -> {
            setVisibility(GONE);
            setTranslationY(0);
            listener.onVisibilityInsetChanged(0);
        }).start();
    }

    boolean isExpanded() { return expanded && getVisibility() == VISIBLE; }

    private View problemRow(EditorProblem problem) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(IdeTheme.dp(getContext(), 12), IdeTheme.dp(getContext(), 8), IdeTheme.dp(getContext(), 12), IdeTheme.dp(getContext(), 8));
        row.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_PRIMARY, IdeTheme.RADIUS_CONTROL));
        TextView severity = text("●", 13, severityColor(problem), false);
        severity.setContentDescription(problem.severity);
        TextView line = text(problem.line > 0 ? String.valueOf(problem.line) : "—", 12, IdeTheme.TEXT_SECONDARY, false);
        line.setGravity(Gravity.CENTER);
        LinearLayout message = new LinearLayout(getContext());
        message.setOrientation(VERTICAL);
        TextView primary = text(problem.message, 13, IdeTheme.TEXT_PRIMARY, false);
        primary.setMaxLines(2);
        TextView secondary = text(problem.source + (problem.line > 0 ? " · main.lua" : ""), 11, IdeTheme.TEXT_MUTED, false);
        message.addView(primary);
        message.addView(secondary);
        TextView arrow = text("›", 22, IdeTheme.TEXT_SECONDARY, false);
        row.addView(severity, new LayoutParams(IdeTheme.dp(getContext(), 24), ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(line, new LayoutParams(IdeTheme.dp(getContext(), 42), ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(message, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(arrow, new LayoutParams(IdeTheme.dp(getContext(), 28), ViewGroup.LayoutParams.MATCH_PARENT));
        row.setContentDescription(problem.severity + ", line " + (problem.line > 0 ? problem.line : "not applicable") + ", " + problem.message);
        row.setFocusable(true);
        row.setClickable(problem.line > 0);
        if (problem.line > 0) row.setOnClickListener(view -> listener.onProblemSelected(problem));
        return row;
    }

    private LayoutParams rowParams() {
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = IdeTheme.dp(getContext(), 6);
        return params;
    }

    private boolean dragHeader(View view, MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            dragStartY = event.getRawY();
            dragStartTranslation = getTranslationY();
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float next = Math.max(0, Math.min(getHeight() - handleHeight, dragStartTranslation + event.getRawY() - dragStartY));
            setTranslationY(next);
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    && Math.abs(event.getRawY() - dragStartY) < IdeTheme.dp(getContext(), 6)) {
                view.performClick();
                return true;
            }
            if (getTranslationY() > getHeight() * .32f) collapse(); else showExpanded();
            return true;
        }
        return false;
    }

    private float heightDp() { return getHeight() / getResources().getDisplayMetrics().density; }

    private int severityColor(EditorProblem problem) {
        return "error".equals(problem.severity) ? IdeTheme.ERROR : "warning".equals(problem.severity) ? IdeTheme.WARNING : IdeTheme.ACCENT_PRIMARY_PRESSED;
    }

    private TextView headerAction(String label, String description, OnClickListener listener) {
        TextView action = text(label, 22, IdeTheme.TEXT_SECONDARY, false);
        action.setGravity(Gravity.CENTER);
        action.setContentDescription(description);
        action.setClickable(true);
        action.setFocusable(true);
        action.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_RAISED, 999));
        action.setOnClickListener(listener);
        return action;
    }

    private TextView text(String value, float size, int color, boolean medium) {
        TextView text = new TextView(getContext());
        text.setText(value);
        text.setGravity(Gravity.CENTER_VERTICAL);
        IdeTheme.text(text, size, color, medium);
        return text;
    }

    private static final class TouchHeader extends LinearLayout {
        TouchHeader(Context context) { super(context); }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}

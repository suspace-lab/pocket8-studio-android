package com.pixtridge.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

@SuppressLint("ViewConstructor")
final class ProblemsPanel extends LinearLayout {
    interface Listener {
        void onProblemSelected(EditorProblem problem);
        void onVisibilityInsetChanged(float bottomDp);
    }

    private final Listener listener;
    private final TextView count;
    private final LinearLayout problemList;
    private final View empty;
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
        IdeTheme.singleLine(title);
        IdeTheme.singleLine(count);
        count.setPadding(IdeTheme.dp(context, 10), 0, 0, 0);
        TextView collapse = headerAction(R.drawable.ic_lucide_chevron_down,
                "Collapse Problems panel", view -> collapse());
        TextView close = headerAction(R.drawable.ic_lucide_x,
                "Close Problems panel", view -> close());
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
        empty = centeredMessage("No problems found", R.drawable.ic_lucide_circle_check,
                IdeTheme.SUCCESS);
        problemList.addView(empty, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(problemList, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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

    boolean isShowing() { return getVisibility() == VISIBLE; }

    private View problemRow(EditorProblem problem) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setBackground(IdeTheme.shape(getContext(), IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_CONTROL));
        card.setClipToOutline(true);

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(IdeTheme.dp(getContext(), 12), IdeTheme.dp(getContext(), 8),
                IdeTheme.dp(getContext(), 2), IdeTheme.dp(getContext(), 8));
        row.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_CONTROL));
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
        TextView arrow = text("", 22, IdeTheme.TEXT_SECONDARY, false);
        arrow.setGravity(Gravity.CENTER);
        IdeTheme.centeredIcon(arrow, R.drawable.ic_lucide_chevron_right, 18,
                IdeTheme.TEXT_SECONDARY);
        arrow.setContentDescription("Show problem details");
        arrow.setClickable(true);
        arrow.setFocusable(true);
        arrow.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_PRIMARY, 999));
        row.addView(severity, new LayoutParams(IdeTheme.dp(getContext(), 24), ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(line, new LayoutParams(IdeTheme.dp(getContext(), 42), ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(message, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(arrow, new LayoutParams(IdeTheme.dp(getContext(), 44), IdeTheme.dp(getContext(), 44)));
        row.setContentDescription(problem.severity + ", line " + (problem.line > 0 ? problem.line : "not applicable") + ", " + problem.message);
        row.setFocusable(problem.line > 0);
        row.setClickable(problem.line > 0);
        if (problem.line > 0) row.setOnClickListener(view -> listener.onProblemSelected(problem));

        LinearLayout details = new LinearLayout(getContext());
        details.setOrientation(VERTICAL);
        details.setPadding(IdeTheme.dp(getContext(), 78), IdeTheme.dp(getContext(), 2),
                IdeTheme.dp(getContext(), 14), IdeTheme.dp(getContext(), 14));
        details.setVisibility(GONE);
        TextView detailTitle = text(problem.severity.toUpperCase(Locale.ROOT) + " DETAILS",
                11, severityColor(problem), true);
        TextView detailMessage = text(problem.message, 13, IdeTheme.TEXT_PRIMARY, false);
        detailMessage.setPadding(0, IdeTheme.dp(getContext(), 6), 0,
                IdeTheme.dp(getContext(), 7));
        String location = problem.line > 0
                ? "main.lua · Ln " + problem.line + ", Col " + Math.max(1, problem.column)
                : "Project-wide diagnostic";
        TextView detailMeta = text(location + " · Source: " + problem.source, 11,
                IdeTheme.TEXT_MUTED, false);
        details.addView(detailTitle);
        details.addView(detailMessage);
        details.addView(detailMeta);
        if (problem.line > 0) {
            TextView detailAction = text("Tap to jump to this code", 11,
                    IdeTheme.ACCENT_PRIMARY_PRESSED, true);
            detailAction.setPadding(0, IdeTheme.dp(getContext(), 9), 0, 0);
            IdeTheme.startIcon(detailAction, R.drawable.ic_lucide_chevron_right, 14,
                    IdeTheme.ACCENT_PRIMARY_PRESSED, 5);
            details.addView(detailAction);
        }
        details.setContentDescription("Problem details. " + problem.message + ". " + location);
        details.setFocusable(problem.line > 0);
        details.setClickable(problem.line > 0);
        if (problem.line > 0) {
            details.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_PRIMARY,
                    IdeTheme.RADIUS_SMALL));
            details.setOnClickListener(view -> listener.onProblemSelected(problem));
        }

        arrow.setOnClickListener(view -> {
            boolean expand = details.getVisibility() != VISIBLE;
            AutoTransition transition = new AutoTransition();
            transition.setDuration(IdeTheme.motionDuration(getContext(), 160));
            TransitionManager.beginDelayedTransition(problemList, transition);
            details.setVisibility(expand ? VISIBLE : GONE);
            arrow.animate().cancel();
            arrow.animate().rotation(expand ? 90f : 0f)
                    .setDuration(IdeTheme.motionDuration(getContext(), 140)).start();
            arrow.setContentDescription(expand ? "Hide problem details" : "Show problem details");
            arrow.announceForAccessibility(expand ? "Problem details expanded" : "Problem details collapsed");
        });

        card.addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(details, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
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

    private TextView headerAction(int icon, String description, OnClickListener listener) {
        TextView action = text("", 22, IdeTheme.TEXT_SECONDARY, false);
        action.setGravity(Gravity.CENTER);
        action.setContentDescription(description);
        action.setClickable(true);
        action.setFocusable(true);
        action.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_RAISED, 999));
        action.setOnClickListener(listener);
        IdeTheme.centeredIcon(action, icon, 20, IdeTheme.TEXT_SECONDARY);
        return action;
    }

    private View centeredMessage(String label, int icon, int color) {
        LinearLayout message = new LinearLayout(getContext());
        message.setGravity(Gravity.CENTER);
        message.setMinimumHeight(IdeTheme.dp(getContext(), 92));
        ImageView image = new ImageView(getContext());
        image.setImageDrawable(IdeTheme.icon(getContext(), icon, 18, color));
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams imageParams = new LayoutParams(IdeTheme.dp(getContext(), 18),
                IdeTheme.dp(getContext(), 18));
        imageParams.setMarginEnd(IdeTheme.dp(getContext(), 7));
        message.addView(image, imageParams);
        TextView text = text(label, 14, color, false);
        IdeTheme.singleLine(text);
        message.addView(text, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        message.setContentDescription(label);
        return message;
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

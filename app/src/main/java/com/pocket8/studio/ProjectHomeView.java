package com.pocket8.studio;

import android.content.Context;
import android.graphics.Typeface;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

final class ProjectHomeView extends LinearLayout {
    interface Listener {
        void onOpenProject(String projectId);
        void onCreateProject();
        void onCreateFile(String projectId);
        void onImportDocument();
        void onImportGitHub();
    }

    private final Listener listener;
    private final LinearLayout projectList;
    private final TextView empty;
    private final TextView addFile;

    ProjectHomeView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setBackgroundColor(IdeTheme.BACKGROUND_APP);

        LinearLayout heading = new LinearLayout(context);
        heading.setOrientation(VERTICAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView title = text("Carts", 24, IdeTheme.TEXT_PRIMARY, true);
        TextView subtitle = text("PICO-8 carts and code files", 12, IdeTheme.TEXT_SECONDARY, false);
        heading.addView(title);
        heading.addView(subtitle);
        addView(heading, new LayoutParams(LayoutParams.MATCH_PARENT, dp(76)));

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(VERTICAL);
        actions.setPadding(dp(16), 0, dp(16), dp(12));
        LinearLayout first = actionRow();
        first.addView(action("New Cart", view -> listener.onCreateProject()), weighted());
        addFile = action("Add Code File", view -> listener.onCreateFile(null));
        first.addView(addFile, weightedWithStart());
        LinearLayout second = actionRow();
        second.addView(action("Import P8 / PNG", view -> listener.onImportDocument()), weighted());
        second.addView(action("Import GitHub", view -> listener.onImportGitHub()), weightedWithStart());
        actions.addView(first, new LayoutParams(LayoutParams.MATCH_PARENT, dp(52)));
        LayoutParams secondParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(52));
        secondParams.topMargin = dp(8);
        actions.addView(second, secondParams);
        addView(actions);

        TextView section = text("RECENT CARTS", 11, IdeTheme.TEXT_MUTED, true);
        section.setPadding(dp(16), dp(4), dp(16), dp(8));
        addView(section);

        projectList = new LinearLayout(context);
        projectList.setOrientation(VERTICAL);
        projectList.setPadding(dp(16), 0, dp(16), dp(24));
        empty = text("No carts yet", 14, IdeTheme.TEXT_SECONDARY, false);
        empty.setGravity(Gravity.CENTER);
        projectList.addView(empty, new LayoutParams(LayoutParams.MATCH_PARENT, dp(96)));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(projectList, new ScrollView.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
    }

    void showProjects(List<ProjectStore.Project> projects, String currentId) {
        projectList.removeAllViews();
        ProjectStore.Project current = null;
        for (ProjectStore.Project project : projects) {
            if (project.id.equals(currentId)) { current = project; break; }
        }
        if (current == null) {
            addFile.setText("Add Code File");
            addFile.setContentDescription("Add a code file after creating a cart");
        } else {
            addFile.setText("Add to " + current.name + ".p8");
            addFile.setContentDescription("Add a code file to " + current.name + ".p8");
        }
        if (projects.isEmpty()) {
            projectList.addView(empty, new LayoutParams(LayoutParams.MATCH_PARENT, dp(96)));
            return;
        }
        for (ProjectStore.Project project : projects) {
            projectList.addView(projectCard(project, project.id.equals(currentId)), cardParams());
        }
    }

    private View projectCard(ProjectStore.Project project, boolean current) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(IdeTheme.bordered(getContext(), IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_PANEL, current ? IdeTheme.ACCENT_PRIMARY : IdeTheme.BORDER_SUBTLE));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription((current ? "Current cart " : "Open cart ") + project.name + ".p8");
        card.setOnClickListener(view -> listener.onOpenProject(project.id));

        LinearLayout titleRow = new LinearLayout(getContext());
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(project.name + ".p8", 16, IdeTheme.TEXT_PRIMARY, true);
        name.setSingleLine(true);
        titleRow.addView(name, new LayoutParams(0, dp(32), 1));
        if (current) {
            TextView badge = text("CURRENT", 10, IdeTheme.TEXT_PRIMARY, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(IdeTheme.ripple(getContext(), IdeTheme.ACCENT_SOFT, 999));
            titleRow.addView(badge, new LayoutParams(dp(68), dp(28)));
        }
        card.addView(titleRow);

        String updated = DateUtils.getRelativeTimeSpanString(project.modifiedAt,
                System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
        TextView metadata = text("Updated " + updated, 11, IdeTheme.TEXT_MUTED, false);
        card.addView(metadata, new LayoutParams(LayoutParams.MATCH_PARENT, dp(28)));

        List<String> tabs = CodeTabModel.names(project.source);
        TextView files = text(joinFiles(tabs), 12, IdeTheme.TEXT_SECONDARY, false);
        files.setTypeface(Typeface.MONOSPACE);
        files.setPadding(dp(10), dp(9), dp(10), dp(9));
        files.setBackground(IdeTheme.ripple(getContext(), IdeTheme.BACKGROUND_EDITOR, 8));
        card.addView(files, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = actionRow();
        TextView open = action("Open", view -> listener.onOpenProject(project.id));
        TextView add = action("+ Code File", view -> listener.onCreateFile(project.id));
        buttons.addView(open, weighted());
        buttons.addView(add, weightedWithStart());
        LayoutParams buttonParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(48));
        buttonParams.topMargin = dp(12);
        card.addView(buttons, buttonParams);
        return card;
    }

    private String joinFiles(List<String> files) {
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < files.size(); index++) {
            if (index > 0) result.append("   ");
            result.append(index == 0 ? "● " : "○ ").append(files.get(index));
        }
        return result.toString();
    }

    private LinearLayout actionRow() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        return row;
    }

    private TextView action(String label, OnClickListener click) {
        TextView action = text(label, 12, IdeTheme.TEXT_PRIMARY, true);
        action.setGravity(Gravity.CENTER);
        action.setClickable(true);
        action.setFocusable(true);
        action.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_CONTROL,
                IdeTheme.RADIUS_CONTROL));
        action.setOnClickListener(click);
        return action;
    }

    private LayoutParams weighted() { return new LayoutParams(0, LayoutParams.MATCH_PARENT, 1); }

    private LayoutParams weightedWithStart() {
        LayoutParams result = weighted();
        result.leftMargin = dp(8);
        return result;
    }

    private LayoutParams cardParams() {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        return params;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView text = new TextView(getContext());
        text.setText(value);
        IdeTheme.text(text, size, color, bold);
        return text;
    }

    private int dp(float value) { return IdeTheme.dp(getContext(), value); }
}

package com.pixtridge.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@SuppressLint("ViewConstructor")
final class ProjectHomeView extends LinearLayout {
    interface Listener {
        void onOpenProject(String projectId);
        void onPlayProject(String projectId);
        void onCreateProject();
        void onImportCart();
        void onToggleFavorite(String projectId, boolean favorite);
        void onShowProjectMenu(ProjectStore.Project project, View anchor);
        void onDeleteProject(String projectId);
    }

    private final Listener listener;
    private final LinearLayout projectList;
    private final EditText search;
    private final View clearSearch;
    private final List<ProjectStore.Project> projects = new ArrayList<>();
    private String currentId = "";
    private SwipeCartRow openRow;

    ProjectHomeView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setBackgroundColor(IdeTheme.BACKGROUND_APP);
        ViewCompat.setAccessibilityPaneTitle(this, "Projects");

        TextView title = text("Projects", 28, IdeTheme.TEXT_PRIMARY, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(16), dp(10), dp(16), 0);
        ViewCompat.setAccessibilityHeading(title, true);
        addView(title, new LayoutParams(LayoutParams.MATCH_PARENT, dp(64)));

        LinearLayout actions = new LinearLayout(context);
        actions.setPadding(dp(16), 0, dp(16), dp(12));
        actions.addView(action("New Project", R.drawable.ic_lucide_plus,
                view -> listener.onCreateProject()), weighted());
        LayoutParams importParams = weighted();
        importParams.setMarginStart(dp(8));
        actions.addView(action("Import", R.drawable.ic_lucide_import,
                view -> listener.onImportCart()), importParams);
        addView(actions, new LayoutParams(LayoutParams.MATCH_PARENT, dp(64)));

        LinearLayout searchBox = new LinearLayout(context);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(dp(12), 0, dp(4), 0);
        searchBox.setBackground(IdeTheme.bordered(context, IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_CONTROL, IdeTheme.BORDER_SUBTLE));
        ImageView searchIcon = icon(R.drawable.ic_lucide_search, 18, IdeTheme.TEXT_MUTED);
        searchIcon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBox.addView(searchIcon, new LayoutParams(dp(20), dp(20)));
        search = new EditText(context);
        search.setSingleLine(true);
        search.setHint("Search projects");
        search.setTextColor(IdeTheme.TEXT_PRIMARY);
        search.setHintTextColor(IdeTheme.TEXT_MUTED);
        search.setTextSize(14);
        search.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        search.setPadding(dp(10), 0, dp(8), 0);
        searchBox.addView(search, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        TextView clear = iconButton(R.drawable.ic_lucide_x, "Clear project search");
        clear.setOnClickListener(view -> search.setText(""));
        clearSearch = clear;
        searchBox.addView(clear, new LayoutParams(dp(44), LayoutParams.MATCH_PARENT));
        LayoutParams searchParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(48));
        searchParams.leftMargin = dp(16);
        searchParams.rightMargin = dp(16);
        searchParams.bottomMargin = dp(12);
        addView(searchBox, searchParams);

        projectList = new LinearLayout(context);
        projectList.setOrientation(VERTICAL);
        projectList.setPadding(dp(16), 0, dp(16), dp(24));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(projectList, new ScrollView.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { render(); }
            @Override public void afterTextChanged(Editable value) {}
        });
        render();
    }

    void showProjects(List<ProjectStore.Project> next, String selectedId) {
        projects.clear();
        projects.addAll(next);
        currentId = selectedId == null ? "" : selectedId;
        render();
    }

    private void render() {
        projectList.removeAllViews();
        openRow = null;
        String query = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (clearSearch != null) clearSearch.setVisibility(query.isEmpty() ? INVISIBLE : VISIBLE);
        List<ProjectStore.Project> favorites = new ArrayList<>();
        List<ProjectStore.Project> recent = new ArrayList<>();
        for (ProjectStore.Project project : projects) {
            if (!query.isEmpty() && !project.name.toLowerCase(Locale.ROOT).contains(query)) continue;
            (project.favorite ? favorites : recent).add(project);
        }
        if (favorites.isEmpty() && recent.isEmpty()) {
            emptyState(query);
            return;
        }
        if (!favorites.isEmpty()) {
            projectList.addView(section("FAVORITES"), sectionParams());
            for (ProjectStore.Project project : favorites) addProject(project);
        }
        if (!recent.isEmpty()) {
            projectList.addView(section(favorites.isEmpty() ? "RECENT PROJECTS" : "RECENT"), sectionParams());
            for (ProjectStore.Project project : recent) addProject(project);
        }
    }

    private void emptyState(String query) {
        LinearLayout empty = new LinearLayout(getContext());
        empty.setOrientation(VERTICAL);
        empty.setGravity(Gravity.CENTER);
        TextView title = text(query.isEmpty() ? "No projects yet" : "No matching projects",
                16, IdeTheme.TEXT_PRIMARY, true);
        title.setGravity(Gravity.CENTER);
        TextView detail = text(query.isEmpty()
                        ? "Create a project or import a .pocket / .tic / .p8 / .p8.png file"
                        : "Try another project name",
                13, IdeTheme.TEXT_SECONDARY, false);
        detail.setGravity(Gravity.CENTER);
        detail.setPadding(dp(24), dp(8), dp(24), 0);
        empty.addView(title);
        empty.addView(detail);
        projectList.addView(empty, new LayoutParams(LayoutParams.MATCH_PARENT, dp(180)));
    }

    private void addProject(ProjectStore.Project project) {
        SwipeCartRow row = projectRow(project, project.id.equals(currentId));
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, dp(92));
        params.bottomMargin = dp(10);
        projectList.addView(row, params);
    }

    private SwipeCartRow projectRow(ProjectStore.Project project, boolean current) {
        ActionButton favorite = swipeAction(project.favorite ? "Unfavorite" : "Favorite",
                R.drawable.ic_lucide_star, IdeTheme.ACCENT_PRIMARY);
        ActionButton delete = swipeAction("Delete", R.drawable.ic_lucide_trash_2, IdeTheme.ERROR);

        LinearLayout foreground = new LinearLayout(getContext());
        foreground.setGravity(Gravity.CENTER_VERTICAL);
        foreground.setPadding(dp(10), dp(9), dp(6), dp(9));
        foreground.setBackground(IdeTheme.bordered(getContext(), IdeTheme.SURFACE_PRIMARY,
                IdeTheme.RADIUS_CONTROL, current ? IdeTheme.ACCENT_PRIMARY : IdeTheme.BORDER_SUBTLE));
        foreground.setClickable(true);
        foreground.setFocusable(true);
        ViewCompat.setScreenReaderFocusable(foreground, true);
        foreground.setContentDescription((current ? "Current project, " : "Project, ")
                + project.name + ", " + project.files.size() + " files, output "
                + artifactName(project) + ", updated " + relativeTime(project.modifiedAt)
                + (project.favorite ? ", favorite" : ""));
        foreground.setOnClickListener(view -> listener.onOpenProject(project.id));

        FrameLayout cover = new FrameLayout(getContext());
        cover.setContentDescription((Tic80Target.ID.equals(project.target)
                ? "TIC-80 cartridge" : "P8 PNG") + " for project " + project.name);

        ImageView thumbnail = new ImageView(getContext());
        thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
        thumbnail.setBackgroundColor(IdeTheme.BACKGROUND_EDITOR);
        Bitmap bitmap = CartThumbnail.forProject(project);
        BitmapDrawable drawable = new BitmapDrawable(getResources(), bitmap);
        drawable.setFilterBitmap(false);
        thumbnail.setImageDrawable(drawable);
        thumbnail.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        cover.addView(thumbnail, new FrameLayout.LayoutParams(
                dp(38), dp(38), Gravity.CENTER));

        ImageView cartridge = new ImageView(getContext());
        cartridge.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cartridge.setImageResource(R.drawable.project_cartridge_shell);
        cartridge.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        cover.addView(cartridge, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        foreground.addView(cover, new LayoutParams(dp(68), dp(68)));

        LinearLayout identity = new LinearLayout(getContext());
        identity.setOrientation(VERTICAL);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setPadding(dp(12), 0, dp(6), 0);
        identity.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        TextView name = text(project.name, 15, IdeTheme.TEXT_PRIMARY, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(name, new LayoutParams(LayoutParams.MATCH_PARENT, dp(28)));
        LinearLayout metadata = new LinearLayout(getContext());
        metadata.setGravity(Gravity.CENTER_VERTICAL);
        if (project.favorite) {
            ImageView star = icon(R.drawable.ic_lucide_star, 13, IdeTheme.WARNING);
            LayoutParams starParams = new LayoutParams(dp(14), dp(14));
            starParams.setMarginEnd(dp(5));
            metadata.addView(star, starParams);
        }
        String fileSummary = project.files.size() + (project.files.size() == 1 ? " file" : " files")
                + " · " + artifactName(project) + " · " + compactTime(project.modifiedAt);
        TextView updated = text(fileSummary,
                11, IdeTheme.TEXT_MUTED, false);
        updated.setSingleLine(true);
        updated.setEllipsize(TextUtils.TruncateAt.END);
        metadata.addView(updated, new LayoutParams(0, dp(22), 1));
        identity.addView(metadata, new LayoutParams(LayoutParams.MATCH_PARENT, dp(22)));
        foreground.addView(identity, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));

        TextView play = iconButton(R.drawable.ic_lucide_play,
                "Play project " + project.name);
        play.setOnClickListener(view -> listener.onPlayProject(project.id));
        foreground.addView(play, new LayoutParams(dp(44), LayoutParams.MATCH_PARENT));
        TextView menu = iconButton(R.drawable.ic_lucide_ellipsis_vertical,
                "Manage project " + project.name);
        menu.setOnClickListener(view -> listener.onShowProjectMenu(project, view));
        foreground.addView(menu, new LayoutParams(dp(44), LayoutParams.MATCH_PARENT));

        final SwipeCartRow[] holder = new SwipeCartRow[1];
        SwipeCartRow row = new SwipeCartRow(getContext(), favorite, delete, foreground,
                () -> onRowOpening(holder[0]));
        row.setTag("project-row:" + project.name);
        holder[0] = row;
        favorite.setOnClickListener(view -> {
            row.close();
            listener.onToggleFavorite(project.id, !project.favorite);
        });
        delete.setOnClickListener(view -> {
            row.close();
            listener.onDeleteProject(project.id);
        });
        ViewCompat.addAccessibilityAction(foreground,
                project.favorite ? "Remove from favorites" : "Add to favorites",
                (view, arguments) -> {
                    listener.onToggleFavorite(project.id, !project.favorite);
                    return true;
                });
        ViewCompat.addAccessibilityAction(foreground, "Delete project", (view, arguments) -> {
            listener.onDeleteProject(project.id);
            return true;
        });
        return row;
    }

    private static String artifactName(ProjectStore.Project project) {
        String extension = Tic80Target.ID.equals(project.target) ? ".tic" : ".p8";
        return project.name.toLowerCase(Locale.ROOT).endsWith(extension)
                ? project.name : project.name + extension;
    }

    private void onRowOpening(SwipeCartRow row) {
        if (openRow != null && openRow != row) openRow.close();
        openRow = row;
    }

    private String relativeTime(long modifiedAt) {
        return DateUtils.getRelativeTimeSpanString(modifiedAt, System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS).toString();
    }

    private String compactTime(long modifiedAt) {
        long elapsed = Math.max(0, System.currentTimeMillis() - modifiedAt);
        long minutes = elapsed / DateUtils.MINUTE_IN_MILLIS;
        if (minutes < 1) return "now";
        if (minutes < 60) return minutes + "m";
        long hours = elapsed / DateUtils.HOUR_IN_MILLIS;
        if (hours < 24) return hours + "h";
        long days = elapsed / DateUtils.DAY_IN_MILLIS;
        return days < 365 ? days + "d" : (days / 365) + "y";
    }

    private TextView section(String value) {
        TextView section = text(value, 11, IdeTheme.TEXT_MUTED, true);
        section.setGravity(Gravity.CENTER_VERTICAL);
        ViewCompat.setAccessibilityHeading(section, true);
        return section;
    }

    private LayoutParams sectionParams() {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, dp(34));
        params.topMargin = dp(2);
        return params;
    }

    private ActionButton action(String label, int icon, OnClickListener click) {
        ActionButton action = new ActionButton(getContext(), label, icon, IdeTheme.TEXT_PRIMARY, false);
        action.setBackground(IdeTheme.ripple(getContext(), IdeTheme.SURFACE_CONTROL,
                IdeTheme.RADIUS_CONTROL));
        action.setOnClickListener(click);
        return action;
    }

    private ActionButton swipeAction(String label, int icon, int color) {
        ActionButton action = new ActionButton(getContext(), label, icon, IdeTheme.TEXT_PRIMARY, true);
        action.setBackground(IdeTheme.ripple(getContext(), color, IdeTheme.RADIUS_CONTROL));
        return action;
    }

    private TextView iconButton(int resource, String description) {
        TextView button = new TextView(getContext());
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setBackground(IdeTheme.ripple(getContext(), android.graphics.Color.TRANSPARENT, 999));
        IdeTheme.centeredIcon(button, resource, 19, IdeTheme.TEXT_SECONDARY);
        return button;
    }

    private ImageView icon(int resource, float size, int color) {
        ImageView icon = new ImageView(getContext());
        icon.setImageDrawable(IdeTheme.icon(getContext(), resource, size, color));
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView text = new TextView(getContext());
        text.setText(value);
        IdeTheme.text(text, size, color, bold);
        return text;
    }

    private LayoutParams weighted() { return new LayoutParams(0, LayoutParams.MATCH_PARENT, 1); }
    private int dp(float value) { return IdeTheme.dp(getContext(), value); }

    private static final class ActionButton extends LinearLayout {
        ActionButton(Context context, String label, int icon, int color, boolean vertical) {
            super(context);
            setOrientation(vertical ? VERTICAL : HORIZONTAL);
            setGravity(Gravity.CENTER);
            setClickable(true);
            setFocusable(true);
            setContentDescription(label);
            ImageView image = new ImageView(context);
            image.setImageDrawable(IdeTheme.icon(context, icon, vertical ? 20 : 17, color));
            image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams imageParams = new LayoutParams(IdeTheme.dp(context, vertical ? 20 : 17),
                    IdeTheme.dp(context, vertical ? 20 : 17));
            if (vertical) imageParams.bottomMargin = IdeTheme.dp(context, 5);
            else imageParams.setMarginEnd(IdeTheme.dp(context, 7));
            addView(image, imageParams);
            TextView text = new TextView(context);
            text.setText(label);
            text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            IdeTheme.text(text, vertical ? 10 : 12, color, true);
            IdeTheme.singleLine(text);
            addView(text, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }
    }

    private static final class SwipeCartRow extends FrameLayout {
        private static final int CLOSED = 0;
        private static final int FAVORITE_OPEN = 1;
        private static final int DELETE_OPEN = -1;

        private final View favoriteAction;
        private final View deleteAction;
        private final View foreground;
        private final Runnable opening;
        private final int actionWidth;
        private final int touchSlop;
        private float downX;
        private float downY;
        private float startTranslation;
        private boolean dragging;

        SwipeCartRow(Context context, View favoriteAction, View deleteAction,
                View foreground, Runnable opening) {
            super(context);
            this.favoriteAction = favoriteAction;
            this.deleteAction = deleteAction;
            this.foreground = foreground;
            this.opening = opening;
            actionWidth = IdeTheme.dp(context, 84);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            FrameLayout.LayoutParams favoriteParams = new FrameLayout.LayoutParams(actionWidth,
                    ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
            FrameLayout.LayoutParams deleteParams = new FrameLayout.LayoutParams(actionWidth,
                    ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
            addView(favoriteAction, favoriteParams);
            addView(deleteAction, deleteParams);
            addView(foreground, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            setAccessibleAction(CLOSED);
            foreground.setOnTouchListener(this::handleForegroundTouch);
        }

        private boolean handleForegroundTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startTranslation = foreground.getTranslationX();
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        dragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        opening.run();
                    }
                    if (dragging) {
                        foreground.setTranslationX(Math.max(-actionWidth,
                                Math.min(actionWidth, startTranslation + dx)));
                        return true;
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    settle(targetDirection());
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        settle(targetDirection());
                        getParent().requestDisallowInterceptTouchEvent(false);
                    } else if (foreground.getTranslationX() != 0) {
                        close();
                    } else {
                        foreground.performClick();
                    }
                    return true;
                default:
                    return false;
            }
        }

        private int targetDirection() {
            float translation = foreground.getTranslationX();
            if (translation < -actionWidth * .35f) return DELETE_OPEN;
            if (translation > actionWidth * .35f) return FAVORITE_OPEN;
            return CLOSED;
        }

        void close() { settle(CLOSED); }

        private void settle(int direction) {
            if (direction != CLOSED) opening.run();
            setAccessibleAction(direction);
            foreground.animate().translationX(direction * actionWidth)
                    .setDuration(IdeTheme.motionDuration(getContext(), 160)).start();
        }

        private void setAccessibleAction(int direction) {
            favoriteAction.setImportantForAccessibility(direction == FAVORITE_OPEN
                    ? IMPORTANT_FOR_ACCESSIBILITY_YES
                    : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            deleteAction.setImportantForAccessibility(direction == DELETE_OPEN
                    ? IMPORTANT_FOR_ACCESSIBILITY_YES
                    : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
    }
}

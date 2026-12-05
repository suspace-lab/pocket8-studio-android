package com.pixtridge.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.annotation.SuppressLint;
import android.animation.ValueAnimator;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.VelocityTracker;
import android.view.WindowInsets;
import android.view.ContextThemeWrapper;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity implements EditorBridge.Host {
    static final String EXTRA_UI_REVIEW_SCREEN = "pixtridge.ui_review.screen";
    private static final int REQUEST_IMPORT = 41;
    private static final int REQUEST_EXPORT = 42;
    private static final int MAX_IMPORT_BYTES = 16 * 1024 * 1024;
    private static final String STATE_MODE = "ide.mode";
    private static final String STATE_SELECTION_FROM = "ide.selection.from";
    private static final String STATE_SELECTION_TO = "ide.selection.to";
    private static final String STATE_SCROLL = "ide.scroll";
    private static final String STATE_MODE_TABS_COLLAPSED = "ide.mode.tabs.collapsed";
    private static final String RUN_PREFERENCES = "com.pixtridge.studio.RUN";
    private static final String RUN_MODE_KEY = "mode";
    private static final String RUN_MODE_PLAY = "play";
    private static final String RUN_MODE_PIP = "pip";

    private ProjectStore store;
    private ConsoleTargets targets;
    private NativeRuntime runtime;
    private RuntimeView runtimeView;
    private EditorWebView editor;
    private boolean editorReady;
    private BillingManager billing;
    private ProjectStore.Project currentProject;
    private byte[] pendingExport;

    private LinearLayout root;
    private View topAppBar;
    private ProjectHomeView projectHome;
    private LinearLayout editorColumn;
    private ModeTabBar modeTabs;
    private FrameLayout editorFrame;
    private View fileTabs;
    private LinearLayout fileTabsRow;
    private EditorStatusBar editorStatus;
    private QuickToolsBar quickTools;
    private ProblemsPanel problemsPanel;
    private TextView projectTitle;
    private TextView saveStatus;
    private LinearLayout runButton;
    private View runModeButton;
    private TextView runLabel;
    private ProgressBar runProgress;
    private PopupMenu runModePopup;
    private boolean keyboardVisible;
    private int systemTopInset;
    private int systemBottomInset;
    private boolean modeTabsCollapsed;
    private int modeTabsExpandedHeight;
    private ValueAnimator modeTabsAnimator;
    private VelocityTracker modeTabsVelocity;
    private boolean trackingModeTabsGesture;
    private boolean draggingModeTabs;
    private boolean modeTabsGestureStartedCollapsed;
    private float modeTabsGestureDownX;
    private float modeTabsGestureDownY;
    private int modeTabsGestureStartHeight;
    private final EditorSessionState session = new EditorSessionState();
    private final List<EditorProblem> problems = new ArrayList<>();
    private String uiReviewTarget;
    private String runMode = RUN_MODE_PLAY;
    private boolean mainRuntimeReleasedForPip;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(IdeTheme.BACKGROUND_APP);
        getWindow().setNavigationBarColor(IdeTheme.BACKGROUND_APP);
        if (state != null) {
            session.restore(state.getString(STATE_MODE, "code"),
                    state.getInt(STATE_SELECTION_FROM), state.getInt(STATE_SELECTION_TO),
                    state.getInt(STATE_SCROLL));
            modeTabsCollapsed = state.getBoolean(STATE_MODE_TABS_COLLAPSED, false);
        }
        store = new ProjectStore(this);
        targets = new ConsoleTargets(store.defaultCart());
        runMode = getSharedPreferences(RUN_PREFERENCES, MODE_PRIVATE)
                .getString(RUN_MODE_KEY, RUN_MODE_PLAY);
        if (!RUN_MODE_PIP.equals(runMode)) runMode = RUN_MODE_PLAY;
        runtime = new NativeRuntime();
        runtime.create(this);
        billing = new BillingManager(this, (pro, message) -> runOnUiThread(() -> {
            if (message != null && !message.isEmpty()) Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }));
        buildUi();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        handleIncomingIntent(getIntent());
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(IdeTheme.BACKGROUND_APP);
        root.setOnApplyWindowInsetsListener((view, insets) -> applyRootInsets(insets));
        topAppBar = buildTopAppBar();
        root.addView(topAppBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        modeTabs = new ModeTabBar(this, this::selectMode);
        root.addView(modeTabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        FrameLayout content = new FrameLayout(this);
        editorColumn = new LinearLayout(this);
        editorColumn.setOrientation(LinearLayout.VERTICAL);
        editorColumn.setBackgroundColor(IdeTheme.BACKGROUND_EDITOR);
        fileTabs = buildFileTabs();
        editorColumn.addView(fileTabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        editorFrame = new FrameLayout(this);
        EditorBridge bridge = new EditorBridge(store, this, getAssets());
        editor = new EditorWebView(this, bridge);
        editorFrame.addView(editor, fill());
        problemsPanel = new ProblemsPanel(this, new ProblemsPanel.Listener() {
            @Override public void onProblemSelected(EditorProblem problem) {
                editor.scrollToLine(problem.line, problem.column);
                problemsPanel.collapse();
            }
            @Override public void onVisibilityInsetChanged(float bottomDp) { editor.setViewportInset(bottomDp); }
        });
        FrameLayout.LayoutParams problemParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360), Gravity.BOTTOM);
        problemParams.leftMargin = dp(8);
        problemParams.rightMargin = dp(8);
        editorFrame.addView(problemsPanel, problemParams);
        editorColumn.addView(editorFrame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        quickTools = new QuickToolsBar(this, this::handleQuickTool);
        editorColumn.addView(quickTools, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        editorStatus = new EditorStatusBar(this, this::toggleProblems, this::showTokenStats);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        statusParams.leftMargin = dp(8);
        statusParams.rightMargin = dp(8);
        statusParams.topMargin = dp(4);
        editorColumn.addView(editorStatus, statusParams);
        content.addView(editorColumn, fill());

        runtimeView = new RuntimeView(this, runtime, new RuntimeView.Listener() {
            @Override public void onRuntimeError(String error) {
                showEditor();
                showMappedRuntimeError(error);
                showMessage(error);
            }

            @Override public void onExit() { showEditor(); }

            @Override public void onMenu() { showPlayerMenu(); }

            @Override public boolean onSaveState() {
                boolean saved = runtime.saveState();
                showMessage(saved ? "State saved" : "Could not save state");
                return saved;
            }

            @Override public boolean onLoadState() {
                boolean loaded = runtime.loadState();
                showMessage(loaded ? "State loaded" : "No compatible state is available");
                return loaded;
            }

            @Override public void onScreenshot(Bitmap bitmap) { saveRuntimeScreenshot(bitmap); }

            @Override public void onRestart() {
                runtime.reset();
                showMessage("Cart restarted");
            }

            @Override public void onControls() { showPlayerControls(); }
        });
        runtimeView.setVisibility(View.GONE);
        content.addView(runtimeView, fill());
        projectHome = new ProjectHomeView(this, new ProjectHomeView.Listener() {
            @Override public void onOpenProject(String projectId) {
                editor.openProject(projectId, false);
                showEditor();
            }

            @Override public void onPlayProject(String projectId) {
                editor.playProject(projectId);
            }

            @Override public void onCreateProject() { promptNewProject(); }

            @Override public void onImportCart() { showImportChooser(); }

            @Override public void onToggleFavorite(String projectId, boolean favorite) {
                setProjectFavorite(projectId, favorite);
            }

            @Override public void onShowProjectMenu(ProjectStore.Project project, View anchor) {
                showCartManagementMenu(project, anchor);
            }

            @Override public void onDeleteProject(String projectId) { confirmDelete(projectId); }
        });
        projectHome.setVisibility(View.GONE);
        content.addView(projectHome, fill());
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        root.requestApplyInsets();
        root.post(this::updateResponsiveLayout);
        setSaveState("saved", null);
        setRunState("idle");
    }

    private void showMappedRuntimeError(String error) {
        RuntimeDiagnosticMapper.Location location =
                RuntimeDiagnosticMapper.map(currentProject, error);
        if (location != null && location.fileIndex >= 0) {
            editor.showRuntimeError(error, location.fileIndex, location.line);
        } else {
            editor.showRuntimeError(error);
        }
    }

    private View buildTopAppBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        bar.setBackgroundColor(IdeTheme.BACKGROUND_APP);
        View back = iconButton(R.drawable.ic_lucide_arrow_left, "Back", view -> handleBack());
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout identity = new LinearLayout(this);
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setPadding(dp(4), 0, dp(8), 0);
        projectTitle = new TextView(this);
        projectTitle.setText(R.string.app_loading);
        projectTitle.setSingleLine(true);
        projectTitle.setEllipsize(TextUtils.TruncateAt.END);
        projectTitle.setGravity(Gravity.CENTER_VERTICAL);
        IdeTheme.text(projectTitle, 15, IdeTheme.TEXT_PRIMARY, true);
        saveStatus = new TextView(this);
        IdeTheme.singleLine(saveStatus);
        saveStatus.setGravity(Gravity.CENTER_VERTICAL);
        IdeTheme.text(saveStatus, 11, IdeTheme.SUCCESS, false);
        identity.addView(projectTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        identity.addView(saveStatus, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        identity.setClickable(true);
        identity.setFocusable(true);
        identity.setContentDescription("Current project. Open project navigation");
        identity.setOnClickListener(view -> showProjectPicker());
        bar.addView(identity, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));

        runButton = new LinearLayout(this);
        runButton.setGravity(Gravity.CENTER);
        runButton.setPadding(dp(14), 0, dp(14), 0);
        runButton.setBackground(IdeTheme.ripple(this,
                android.graphics.Color.TRANSPARENT, 0));
        runButton.setFocusable(true);
        runButton.setClickable(true);
        runProgress = new ProgressBar(this);
        runProgress.setIndeterminate(true);
        runProgress.setIndeterminateTintList(ColorStateList.valueOf(IdeTheme.TEXT_PRIMARY));
        runLabel = new TextView(this);
        IdeTheme.singleLine(runLabel);
        IdeTheme.text(runLabel, 13, IdeTheme.TEXT_PRIMARY, true);
        runLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(18), dp(18));
        progressParams.setMarginEnd(dp(7));
        runButton.addView(runProgress, progressParams);
        runButton.addView(runLabel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        runButton.setOnClickListener(view -> runSelectedMode());

        runModeButton = iconButton(R.drawable.ic_lucide_chevron_down,
                "Choose run mode", this::showRunModeMenu);
        runModeButton.setBackground(IdeTheme.ripple(this,
                android.graphics.Color.TRANSPARENT, 0));

        LinearLayout runGroup = new LinearLayout(this);
        runGroup.setGravity(Gravity.CENTER_VERTICAL);
        runGroup.setBackground(IdeTheme.bordered(this, IdeTheme.ACCENT_PRIMARY,
                IdeTheme.RADIUS_CONTROL, IdeTheme.ACCENT_PRIMARY_PRESSED));
        runGroup.setClipToOutline(true);
        runGroup.setElevation(dp(2));
        runGroup.addView(runButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View runDivider = new View(this);
        runDivider.setBackgroundColor(IdeTheme.ACCENT_PRIMARY_PRESSED);
        runGroup.addView(runDivider, new LinearLayout.LayoutParams(
                dp(1), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(
                dp(44), ViewGroup.LayoutParams.MATCH_PARENT);
        runGroup.addView(runModeButton, arrowParams);

        LinearLayout.LayoutParams runParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        runParams.setMarginEnd(dp(4));
        bar.addView(runGroup, runParams);

        View overflow = iconButton(R.drawable.ic_lucide_ellipsis_vertical, "More IDE actions", this::showOverflowMenu);
        bar.addView(overflow, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
        return bar;
    }

    private void runSelectedMode() {
        if (runtimeView.getVisibility() == View.VISIBLE && RUN_MODE_PLAY.equals(runMode)) {
            showEditor();
            return;
        }
        setRunState("starting");
        editor.runCart();
    }

    private void showRunModeMenu(View anchor) {
        runModePopup = new PopupMenu(this, anchor);
        Menu menu = runModePopup.getMenu();
        android.view.MenuItem play = menu.add(0, 1, 0, "Play");
        android.view.MenuItem pip = menu.add(0, 2, 1, "Picture in picture");
        menu.setGroupCheckable(0, true, true);
        play.setCheckable(true).setChecked(RUN_MODE_PLAY.equals(runMode));
        pip.setCheckable(true).setChecked(RUN_MODE_PIP.equals(runMode));
        runModePopup.setOnMenuItemClickListener(item -> {
            setRunMode(item.getItemId() == 2 ? RUN_MODE_PIP : RUN_MODE_PLAY);
            return true;
        });
        runModePopup.setOnDismissListener(menuPopup -> runModePopup = null);
        runModePopup.show();
    }

    private void setRunMode(String mode) {
        runMode = RUN_MODE_PIP.equals(mode) ? RUN_MODE_PIP : RUN_MODE_PLAY;
        getSharedPreferences(RUN_PREFERENCES, MODE_PRIVATE).edit()
                .putString(RUN_MODE_KEY, runMode).apply();
        setRunState("idle");
        showMessage(RUN_MODE_PIP.equals(runMode)
                ? "Run mode: picture in picture" : "Run mode: play");
    }

    void setRunModeForTesting(String mode) { setRunMode(mode); }

    void onPipRuntimeClosed() {
        runOnUiThread(() -> setRunState("idle"));
    }

    private View buildFileTabs() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setBackground(IdeTheme.bottomBorder(
                this, IdeTheme.SURFACE_PRIMARY, IdeTheme.BORDER_STRONG));
        fileTabsRow = new LinearLayout(this);
        fileTabsRow.setGravity(Gravity.BOTTOM);
        fileTabsRow.setPadding(0, dp(5), dp(8), 0);
        updateCodeTabs(new JSONArray().put("main.lua"), 0);
        scroll.addView(fileTabsRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return scroll;
    }

    private void updateCodeTabs(JSONArray tabs, int current) {
        if (fileTabsRow == null) return;
        fileTabsRow.removeAllViews();
        int count = Math.max(1, tabs == null ? 0 : tabs.length());
        for (int index = 0; index < count; index++) {
            String name = tabs == null ? "main.lua" : tabs.optString(index, "tab" + (index + 1) + ".lua");
            final int selectedIndex = index;
            boolean selected = index == current;
            TextView tab = fileTab(name, selected);
            boolean requiredEntryFile = "main.lua".equalsIgnoreCase(name);
            tab.setContentDescription((selected ? "Current file " : "Open file ") + name
                    + (requiredEntryFile
                    ? ". Required entry file; cannot be deleted"
                    : ". Long press to delete"));
            tab.setOnClickListener(view -> editor.selectCodeTab(selectedIndex));
            tab.setOnLongClickListener(view -> {
                confirmDeleteCodeFile(selectedIndex, name, count);
                return true;
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(47));
            if (index > 0) params.setMarginStart(dp(-1));
            fileTabsRow.addView(tab, params);
        }
        View add = fileTabAddButton();
        add.setContentDescription("Add project file");
        add.setOnClickListener(view -> promptNewCodeFile(currentProject == null ? null : currentProject.id));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(dp(44), dp(47));
        fileTabsRow.addView(add, addParams);
    }

    private void selectMode(String mode) {
        if (!EditorSessionState.isMode(mode)) return;
        if (runtimeView.getVisibility() == View.VISIBLE) showEditor();
        String tabMode = "flags".equals(mode) || "label".equals(mode) ? "sprite" : mode;
        if (!modeTabs.isAvailable(tabMode)) {
            showMessage(tabMode.toUpperCase(Locale.ROOT)
                    + " editing is not available for this target yet");
            return;
        }
        session.mode = tabMode;
        modeTabs.setSelectedMode(tabMode);
        editor.setMode(mode);
        boolean code = "code".equals(tabMode);
        editorStatus.setVisibility(code ? View.VISIBLE : View.GONE);
        quickTools.setVisibility(code ? View.VISIBLE : View.GONE);
        updateResponsiveLayout();
        if (!code) {
            problemsPanel.close();
            hideKeyboard();
        }
    }

    private void handleQuickTool(String action) {
        switch (action) {
            case "tab": editor.indent(); break;
            case "format": editor.format(); break;
            case "undo": editor.undo(); break;
            case "redo": editor.redo(); break;
            case "paren": editor.wrapSelection("(", ")"); break;
            case "bracket": editor.wrapSelection("[", "]"); break;
            case "brace": editor.wrapSelection("{", "}"); break;
            case "equals": editor.insertText("="); break;
            case "comma": editor.insertText(","); break;
            case "period": editor.insertText("."); break;
            case "find": editor.find(); break;
        }
        editor.focusEditor();
    }

    @Override public void onEditorMessage(EditorMessage message) {
        runOnUiThread(() -> handleEditorMessage(message));
    }

    private void handleEditorMessage(EditorMessage message) {
        JSONObject data = message.data;
        switch (message.type) {
            case "editorReady":
                editorReady = true;
                if (currentProject == null) showProjectHome();
                else {
                    selectMode(session.mode);
                    editor.restoreState(session.selectionFrom, session.selectionTo, session.scrollTop);
                }
                applyUiReviewTarget();
                break;
            case "documentChanged":
                setSaveState("unsaved", null);
                break;
            case "saveStateChanged":
                setSaveState(data.optString("state", "saved"), data.optString("message", null));
                break;
            case "selectionChanged": {
                JSONObject selection = data.optJSONObject("selection");
                if (selection != null) {
                    session.selectionFrom = Math.max(0, selection.optInt("from"));
                    session.selectionTo = Math.max(session.selectionFrom, selection.optInt("to"));
                }
                session.line = Math.max(1, data.optInt("line", 1));
                session.column = Math.max(1, data.optInt("column", 1));
                session.scrollTop = Math.max(0, data.optInt("scrollTop"));
                session.canUndo = data.optBoolean("canUndo");
                session.canRedo = data.optBoolean("canRedo");
                editorStatus.setPosition(session.line, session.column);
                quickTools.setUndoRedo(session.canUndo, session.canRedo);
                break;
            }
            case "tokenStatsChanged":
                session.tokenCount = Math.max(0, data.optInt("count"));
                session.tokenLimit = Math.max(1, data.optInt("limit", 8192));
                session.tokenEstimate = data.optBoolean("estimated", true);
                editorStatus.setTokens(session.tokenCount, session.tokenLimit, session.tokenEstimate);
                break;
            case "diagnosticsChanged":
                updateProblems(data.optJSONArray("items"));
                break;
            case "completionVisibilityChanged":
                problemsPanel.setCompletionVisible(data.optBoolean("visible"));
                break;
            case "modeChanged": {
                String mode = data.optString("mode");
                if (!EditorSessionState.isMode(mode)) break;
                session.mode = mode;
                modeTabs.setSelectedMode(mode);
                boolean code = "code".equals(mode);
                editorStatus.setVisibility(code ? View.VISIBLE : View.GONE);
                quickTools.setVisibility(code ? View.VISIBLE : View.GONE);
                updateResponsiveLayout();
                if (!code) {
                    problemsPanel.close();
                    hideKeyboard();
                }
                break;
            }
            case "runStateChanged":
                setRunState(data.optString("state", "idle"));
                break;
            case "codeTabsChanged":
                updateCodeTabs(data.optJSONArray("tabs"), Math.max(0, data.optInt("current", 0)));
                break;
            case "projectRenamed": {
                JSONObject project = data.optJSONObject("project");
                if (project != null && currentProject != null) {
                    projectTitle.setText(project.optString("name", currentProject.name));
                }
                break;
            }
        }
    }

    boolean isEditorReady() { return editorReady; }

    private void captureUiReviewTarget(Intent intent) {
        if (!isDebugBuild() || intent == null) return;
        String target = intent.getStringExtra(EXTRA_UI_REVIEW_SCREEN);
        if (isUiReviewTarget(target)) uiReviewTarget = target;
    }

    private boolean isUiReviewTarget(String target) {
        return "projects".equals(target) || "code".equals(target) || "sprite".equals(target)
                || "map".equals(target) || "sfx".equals(target) || "music".equals(target)
                || "player".equals(target);
    }

    private boolean isDebugBuild() {
        return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    private void applyUiReviewTarget() {
        if (!isDebugBuild() || !editorReady || uiReviewTarget == null) return;
        String target = uiReviewTarget;
        if ("projects".equals(target)) {
            uiReviewTarget = null;
            editor.postDelayed(this::showProjectHome, 80);
            return;
        }
        if (currentProject == null) return;
        uiReviewTarget = null;
        if ("player".equals(target)) {
            String projectId = currentProject.id;
            editor.postDelayed(() -> editor.playProject(projectId), 250);
        } else {
            editor.postDelayed(() -> {
                showEditor();
                selectMode(target);
            }, 80);
        }
    }

    private void updateProblems(JSONArray items) {
        problems.clear();
        int errors = 0;
        int warnings = 0;
        if (items != null) for (int index = 0; index < items.length(); index++) {
            JSONObject item = items.optJSONObject(index);
            if (item == null) continue;
            EditorProblem problem = EditorProblem.fromJson(item);
            problems.add(problem);
            if ("error".equals(problem.severity)) errors++;
            else if ("warning".equals(problem.severity)) warnings++;
        }
        problemsPanel.setProblems(problems);
        editorStatus.setProblemCount(errors, warnings);
    }

    private void toggleProblems() {
        if (problemsPanel.isShowing()) problemsPanel.close(); else problemsPanel.showExpanded();
    }

    private void showTokenStats() {
        String prefix = editorStatus.isEstimated() ? "Estimated " : "";
        new AlertDialog.Builder(this)
                .setTitle("Cartridge statistics")
                .setMessage(prefix + "PICO-8 tokens: " + editorStatus.tokenCount() + " / " + editorStatus.tokenLimit()
                        + "\n\nCompressed percentage is hidden until an accurate compressor-backed value is available.")
                .setPositiveButton("Close", null)
                .show();
    }

    private void setSaveState(String state, String message) {
        int icon;
        int color;
        switch (state) {
            case "unsaved":
                saveStatus.setText(R.string.save_status_unsaved);
                icon = R.drawable.ic_lucide_circle;
                color = IdeTheme.WARNING;
                break;
            case "saving":
                saveStatus.setText(R.string.save_status_saving);
                icon = R.drawable.ic_lucide_loader_circle;
                color = IdeTheme.TEXT_SECONDARY;
                break;
            case "error":
                saveStatus.setText(R.string.save_status_problem);
                icon = R.drawable.ic_lucide_circle_alert;
                color = IdeTheme.ERROR;
                break;
            default:
                saveStatus.setText(R.string.save_status_saved);
                icon = R.drawable.ic_lucide_circle_check;
                color = IdeTheme.SUCCESS;
                break;
        }
        saveStatus.setTextColor(color);
        IdeTheme.startIcon(saveStatus, icon, 12, color, 4);
        saveStatus.setContentDescription(saveStatus.getText());
    }

    private void setRunState(String state) {
        boolean starting = "starting".equals(state);
        boolean running = "running".equals(state) || runtimeView != null && runtimeView.getVisibility() == View.VISIBLE;
        boolean pipReload = RUN_MODE_PIP.equals(runMode) && PipRuntimeActivity.isRunning();
        runProgress.setVisibility(starting ? View.VISIBLE : View.GONE);
        runLabel.setText(starting ? getString(R.string.run_starting)
                : running ? getString(R.string.action_stop)
                : pipReload ? "Reload" : getString(R.string.action_run));
        IdeTheme.startIcon(runLabel, starting ? 0 : running
                ? R.drawable.ic_lucide_square : pipReload
                ? R.drawable.ic_lucide_rotate_ccw : R.drawable.ic_lucide_play,
                17, IdeTheme.TEXT_PRIMARY, 7);
        runButton.setEnabled(!starting);
        runButton.setAlpha(starting ? .72f : 1f);
        runButton.setContentDescription(starting ? "Starting cart" : running ? "Stop cart"
                : pipReload ? "Reload picture in picture"
                : RUN_MODE_PIP.equals(runMode) ? "Run in picture in picture" : "Run cart");
        runModeButton.setEnabled(!starting);
        runModeButton.setAlpha(starting ? .72f : 1f);
        runModeButton.setContentDescription("Choose run mode. Current mode: "
                + (RUN_MODE_PIP.equals(runMode) ? "picture in picture" : "play"));
    }

    @Override public void onProjectChanged(ProjectStore.Project project) {
        currentProject = project;
        runOnUiThread(() -> {
            modeTabs.setCapabilities(targets.require(project.target).capabilities());
            projectTitle.setText(project.name);
            projectTitle.setContentDescription("Current project " + project.name);
            setSaveState("saved", null);
            if (projectHome != null && projectHome.getVisibility() == View.VISIBLE) refreshProjectHome();
            applyUiReviewTarget();
        });
    }

    @Override public void onProjectsEmpty() {
        currentProject = null;
        runOnUiThread(() -> {
            projectTitle.setText(R.string.no_project);
            setSaveState("saved", null);
            if (projectHome != null && projectHome.getVisibility() == View.VISIBLE) refreshProjectHome();
        });
    }

    @Override public void runProject(String projectId) {
        runOnUiThread(() -> {
            try {
                ProjectStore.Project project = store.get(projectId);
                if (project == null) throw new IllegalArgumentException("Project not found");
                CompileResult build = compileProject(project);
                showCompileDiagnostics(build);
                if (!build.succeeded()) throw new IllegalArgumentException(firstError(build));
                if (RUN_MODE_PIP.equals(runMode)) {
                    if (!getPackageManager().hasSystemFeature(
                            PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                        throw new IllegalStateException(
                                "Picture-in-picture is not supported on this device");
                    }
                    if (!PipRuntimeActivity.isRunning() && !mainRuntimeReleasedForPip) {
                        runtimeView.setActive(false);
                        runtime.destroy();
                        mainRuntimeReleasedForPip = true;
                    }
                    PipPlaybackSession.publish(project, build);
                    PipRuntimeActivity.Delivery delivery =
                            PipRuntimeActivity.showOrReload(this);
                    setRunState("idle");
                    showMessage(delivery == PipRuntimeActivity.Delivery.RELOADED
                            ? "Picture-in-picture reloaded"
                            : "Picture-in-picture started");
                    return;
                }
                PipRuntimeActivity.stopIfRunning();
                mainRuntimeReleasedForPip = false;
                if (Tic80Target.ID.equals(project.target)) {
                    runtime.loadTic80Cart(build.cartridge, projectId);
                } else {
                    runtime.loadCart(build.cartridge, build.filename, projectId);
                }
                showRuntime();
            } catch (Exception error) {
                setRunState("idle");
                editor.showRuntimeError("Run failed: " + error.getMessage());
                showMessage("Run failed: " + error.getMessage());
            }
        });
    }

    private void showRuntime() {
        problemsPanel.close();
        projectHome.setVisibility(View.GONE);
        topAppBar.setVisibility(View.GONE);
        editorColumn.setVisibility(View.GONE);
        modeTabs.setVisibility(View.GONE);
        runtimeView.setCartTitle(currentProject == null ? "PICO-8 Cart" : currentProject.name);
        runtimeView.setVisibility(View.VISIBLE);
        getWindow().setNavigationBarColor(PlayerTheme.DEVICE);
        applyRootPadding(false, systemBottomInset);
        runtimeView.setActive(true);
        setRunState("running");
    }

    private void showEditor() {
        if (currentProject == null) {
            showProjectHome();
            return;
        }
        runtimeView.setActive(false);
        runtimeView.setVisibility(View.GONE);
        projectHome.setVisibility(View.GONE);
        topAppBar.setVisibility(View.VISIBLE);
        modeTabs.setVisibility(View.VISIBLE);
        editorColumn.setVisibility(View.VISIBLE);
        getWindow().setNavigationBarColor(IdeTheme.BACKGROUND_APP);
        applyRootPadding(false, systemBottomInset);
        setRunState("idle");
        selectMode(session.mode);
    }

    private void showProjectHome() {
        showProjectHome(true);
    }

    private void showProjectHome(boolean flushEditor) {
        runtimeView.setActive(false);
        runtimeView.setVisibility(View.GONE);
        problemsPanel.close();
        if (flushEditor) editor.flushSave();
        topAppBar.setVisibility(View.GONE);
        modeTabs.setVisibility(View.GONE);
        editorColumn.setVisibility(View.GONE);
        projectHome.setVisibility(View.VISIBLE);
        getWindow().setNavigationBarColor(IdeTheme.BACKGROUND_APP);
        applyRootPadding(false, systemBottomInset);
        setRunState("idle");
        refreshProjectHome();
    }

    private void refreshProjectHome() {
        try {
            projectHome.showProjects(store.list(), currentProject == null ? "" : currentProject.id);
        } catch (Exception error) {
            showMessage(error.getMessage() == null ? "Could not load projects" : error.getMessage());
        }
    }

    private void showPlayerMenu() {
        String[] actions = {"Screenshot", "Restart cart", "Customize controls", "Controls",
                "Clear runtime data…", "Back to editor"};
        new AlertDialog.Builder(this)
                .setTitle("Player menu")
                .setItems(actions, (dialog, which) -> {
                    switch (which) {
                        case 0: saveRuntimeScreenshot(runtimeView.snapshotFrame()); break;
                        case 1: runtimeView.restartCart(); break;
                        case 2: showControlLayoutEditor(); break;
                        case 3: showPlayerControls(); break;
                        case 4: confirmClearRuntimeData(); break;
                        case 5: showEditor(); break;
                        default: break;
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showControlLayoutEditor() {
        new AlertDialog.Builder(this)
                .setTitle("Customize controls")
                .setMessage("Drag the D-pad, A, B, or Menu button to move it. Use the size slider "
                        + "or -5% and +5% to resize it. Portrait and landscape "
                        + "layouts are saved separately.")
                .setPositiveButton("Customize", (dialog, which) -> runtimeView.beginControlLayoutEditing())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPlayerControls() {
        new AlertDialog.Builder(this)
                .setTitle("Player controls")
                .setMessage("Touch\n"
                        + "D-pad  Move\nA  PICO-8 ❎\nB  PICO-8 🅾️\n"
                        + "Menu  PICO-8 menu button\nSpeed  0.5× / 1× / 2× / 4×\n\n"
                        + "Customize\nPlayer menu → Customize controls\n"
                        + "Drag to move; use the size slider or -5% / +5% to resize.\n\n"
                        + "Keyboard / controller\nArrow keys  Move\nX / gamepad A  ❎\n"
                        + "Z / gamepad B  🅾️\nEnter / Start  PICO-8 menu button")
                .setPositiveButton("Close", null)
                .show();
    }

    private void saveRuntimeScreenshot(Bitmap bitmap) {
        String cart = currentProject == null ? "pico8" : safeFilename(currentProject.name);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        String filename = cart + "-" + stamp + ".png";
        Uri pendingUri = null;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Pixtridge");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                pendingUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (pendingUri == null) throw new IllegalStateException("Could not create screenshot");
                try (OutputStream output = getContentResolver().openOutputStream(pendingUri)) {
                    if (output == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw new IllegalStateException("Could not encode screenshot");
                    }
                }
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(pendingUri, values, null, null);
                pendingUri = null;
                showMessage("Screenshot saved to Pictures/Pixtridge");
            } else {
                File directory = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Pixtridge");
                if (!directory.mkdirs() && !directory.isDirectory()) throw new IllegalStateException("Could not create screenshot folder");
                try (FileOutputStream output = new FileOutputStream(new File(directory, filename))) {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw new IllegalStateException("Could not encode screenshot");
                    }
                }
                showMessage("Screenshot saved to the app Pictures folder");
            }
        } catch (Exception error) {
            if (pendingUri != null) getContentResolver().delete(pendingUri, null, null);
            showMessage("Screenshot failed: " + (error.getMessage() == null ? "unknown error" : error.getMessage()));
        } finally {
            bitmap.recycle();
        }
    }

    @Override public void clearRuntimeData(String projectId) {
        runtime.clearProjectData(projectId);
        runOnUiThread(() -> {
            showEditor();
            showMessage("Runtime save data cleared for this project");
        });
    }

    @Override public void showMessage(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }

    @Override public boolean isPro() { return billing != null && billing.isPro(); }
    @Override public void purchasePro() { runOnUiThread(() -> billing.purchase()); }

    private void showOverflowMenu(View anchor) {
        boolean waitForIme = keyboardVisible;
        hideKeyboard();
        editor.clearFocus();
        anchor.requestFocus();
        PopupMenu popup = new PopupMenu(new ContextThemeWrapper(this, R.style.AppPopupMenuTheme), anchor);
        Menu menu = popup.getMenu();
        menu.add("Projects…").setOnMenuItemClickListener(item -> { showProjectPicker(); return true; });
        menu.add("New project…").setOnMenuItemClickListener(item -> { promptNewProject(); return true; });
        menu.add("Rename project…").setOnMenuItemClickListener(item -> { promptRename(); return true; });
        menu.add("Duplicate project").setOnMenuItemClickListener(item -> { duplicateProject(); return true; });
        menu.add("Restore latest snapshot").setOnMenuItemClickListener(item -> { confirmRestore(); return true; });
        menu.add("Delete project…").setOnMenuItemClickListener(item -> { confirmDelete(); return true; });
        SubMenu documents = menu.addSubMenu("Import / Export");
        documents.add("Import .pocket / .tic / .p8 / .p8.png…").setOnMenuItemClickListener(item -> { importDocument(); return true; });
        documents.add("Export project archive (.pocket)…").setOnMenuItemClickListener(item -> {
            requestPocketExport(currentProject == null ? null : currentProject.id); return true;
        });
        String exportLabel = currentProject != null && Tic80Target.ID.equals(currentProject.target)
                ? "Export TIC-80 cartridge (.tic)…" : "Export PICO-8 source (.p8)…";
        documents.add(exportLabel).setOnMenuItemClickListener(item -> { requestEditorExport(false); return true; });
        if (currentProject == null || !Tic80Target.ID.equals(currentProject.target)) {
            documents.add("Export playable HTML…").setOnMenuItemClickListener(item -> { requestEditorExport(true); return true; });
        }
        SubMenu advanced = menu.addSubMenu("More editors");
        advanced.add("Sprite Flags").setOnMenuItemClickListener(item -> { selectMode("flags"); return true; });
        advanced.add("Cartridge Label").setOnMenuItemClickListener(item -> { selectMode("label"); return true; });
        menu.add("Clear runtime save data…").setOnMenuItemClickListener(item -> { confirmClearRuntimeData(); return true; });
        menu.add("Pixtridge Pro…").setOnMenuItemClickListener(item -> { showPro(); return true; });
        menu.add("Privacy & terms").setOnMenuItemClickListener(item -> { showLegal(); return true; });
        menu.add("About & licenses").setOnMenuItemClickListener(item -> { showAbout(); return true; });
        if (waitForIme) anchor.postDelayed(popup::show, 140); else popup.show();
    }

    private void showProjectPicker() {
        try {
            List<ProjectStore.Project> projects = store.list();
            String[] labels = new String[projects.size()];
            int selected = -1;
            for (int index = 0; index < projects.size(); index++) {
                labels[index] = projects.get(index).name + "  ·  " + cartFilename(projects.get(index));
                if (currentProject != null && currentProject.id.equals(projects.get(index).id)) selected = index;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Open project")
                    .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                        editor.openProject(projects.get(which).id, false);
                        dialog.dismiss();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Exception error) { showMessage(error.getMessage()); }
    }

    private void showCartManagementMenu(ProjectStore.Project project, View anchor) {
        PopupMenu popup = new PopupMenu(new ContextThemeWrapper(this, R.style.AppPopupMenuTheme), anchor);
        Menu menu = popup.getMenu();
        menu.add(project.favorite ? "Remove from favorites" : "Add to favorites")
                .setOnMenuItemClickListener(item -> {
                    setProjectFavorite(project.id, !project.favorite);
                    return true;
                });
        menu.add("Rename…").setOnMenuItemClickListener(item -> {
            promptRenameProject(project.id);
            return true;
        });
        menu.add("Duplicate").setOnMenuItemClickListener(item -> {
            duplicateStoredProject(project.id);
            return true;
        });
        SubMenu export = menu.addSubMenu("Export");
        export.add(Tic80Target.ID.equals(project.target)
                ? "TIC-80 cartridge (.tic)…" : "PICO-8 source (.p8)…").setOnMenuItemClickListener(item -> {
            requestProjectExport(project.id, false);
            return true;
        });
        export.add("Project archive (.pocket)…").setOnMenuItemClickListener(item -> {
            requestPocketExport(project.id);
            return true;
        });
        if (!Tic80Target.ID.equals(project.target)) {
            export.add("Playable HTML…").setOnMenuItemClickListener(item -> {
                requestProjectExport(project.id, true);
                return true;
            });
        }
        android.view.MenuItem restore = menu.add("Restore latest snapshot…")
                .setOnMenuItemClickListener(item -> {
                    confirmRestore(project.id);
                    return true;
                });
        restore.setEnabled(store.hasSnapshot(project.id));
        menu.add("Clear runtime save data…").setOnMenuItemClickListener(item -> {
            confirmClearRuntimeData(project.id);
            return true;
        });
        menu.add("Delete project…").setOnMenuItemClickListener(item -> {
            confirmDelete(project.id);
            return true;
        });
        popup.show();
    }

    private void setProjectFavorite(String projectId, boolean favorite) {
        try {
            ProjectStore.Project updated = store.setFavorite(projectId, favorite);
            if (currentProject != null && currentProject.id.equals(projectId)) currentProject = updated;
            refreshProjectHome();
            projectHome.announceForAccessibility((favorite ? "Added " : "Removed ")
                    + updated.name + (favorite ? " to favorites" : " from favorites"));
        } catch (Exception error) {
            showMessage(error.getMessage() == null ? "Could not update favorite" : error.getMessage());
        }
    }

    private void promptRenameProject(String projectId) {
        try {
            ProjectStore.Project project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
            prompt("Rename project", project.name, "Rename", name -> {
                try {
                    ProjectStore.Project renamed = store.save(project.id, name, project.source,
                            project.files);
                    if (currentProject != null && currentProject.id.equals(project.id)) {
                        onProjectChanged(renamed);
                        editor.openProject(renamed.id, true);
                    }
                    refreshProjectHome();
                } catch (Exception error) { showMessage(error.getMessage()); }
            });
        } catch (Exception error) { showMessage(error.getMessage()); }
    }

    private void duplicateStoredProject(String projectId) {
        try {
            ProjectStore.Project project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
            ProjectStore.Project copy = store.create(project.name + " copy", project.source,
                    project.coverPng, project.files);
            refreshProjectHome();
            showMessage("Project “" + copy.name + "” created");
        } catch (Exception error) { showMessage(error.getMessage()); }
    }

    private void requestProjectExport(String projectId, boolean html) {
        try {
            ProjectStore.Project project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
            CompileResult build = compileProject(project);
            if (!build.succeeded()) throw new IllegalArgumentException(firstError(build));
            if (html && !Pico8CompatibleTarget.ID.equals(project.target)) {
                throw new IllegalArgumentException("HTML export is not supported for TIC-80 projects.");
            }
            pendingExport = html ? HtmlExporter.build(getAssets(), project.id, project.name,
                    new String(build.cartridge, StandardCharsets.UTF_8)) : build.cartridge;
            String extension = targets.require(project.target).capabilities().cartridgeExtension;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(html ? "text/html" : "application/octet-stream")
                    .putExtra(Intent.EXTRA_TITLE, safeFilename(project.name)
                            + (html ? ".html" : extension));
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (Exception error) {
            showMessage("Export failed: " + (error.getMessage() == null ? "unknown error" : error.getMessage()));
        }
    }

    private void requestPocketExport(String projectId) {
        if (projectId == null) return;
        try {
            ProjectStore.Project project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
            ByteArrayOutputStream archive = new ByteArrayOutputStream();
            store.exportPocket(projectId, archive);
            pendingExport = archive.toByteArray();
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE, safeFilename(project.name) + ".pocket");
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (Exception error) {
            showMessage("Export failed: " + (error.getMessage() == null ? "unknown error" : error.getMessage()));
        }
    }

    private void promptNewProject() {
        String[] targets = {"TIC-80\nLua fantasy console project",
                "PICO-8 Compatible\nThird-party compatibility mode"};
        new AlertDialog.Builder(this)
                .setTitle("New Project")
                .setItems(targets, (dialog, which) -> promptNewProjectName(
                        which == 0 ? Tic80Target.ID : Pico8CompatibleTarget.ID))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void promptNewProjectName(String targetId) {
        prompt("New project", "Untitled", "Create", name -> {
            try {
                if (currentProject != null) editor.flushSave();
                ProjectStore.Project project = store.createForTarget(name, targetId);
                onProjectChanged(project);
                editor.openProject(project.id, true);
                showEditor();
                selectMode("code");
            } catch (Exception error) { showMessage(error.getMessage()); }
        });
    }

    private void promptNewCodeFile(String projectId) {
        String target = projectId != null ? projectId : currentProject == null ? null : currentProject.id;
        if (target == null) {
            showMessage("Create a project before adding a file");
            return;
        }
        prompt("New project file", "helpers.lua", "Create", name -> {
            editor.openProject(target, false);
            editor.addCodeTab(name);
            showEditor();
            selectMode("code");
        });
    }

    private void confirmDeleteCodeFile(int index, String name, int fileCount) {
        if ("main.lua".equalsIgnoreCase(name)) {
            showMessage("main.lua is the required entry file and cannot be deleted");
            return;
        }
        if (fileCount <= 1) {
            showMessage("A project must contain at least one file");
            return;
        }
        hideKeyboard();
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Delete “" + name + "”?")
                .setMessage("This permanently removes this file from the project. "
                        + "This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (ignored, which) ->
                        editor.deleteCodeTab(index, name))
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(IdeTheme.ERROR));
        dialog.show();
    }

    private void promptRename() {
        if (currentProject == null) return;
        prompt("Rename project", currentProject.name, "Rename", name -> {
            editor.renameProject(name);
            projectTitle.setText(name);
        });
    }

    private void duplicateProject() {
        if (currentProject == null) return;
        editor.requestDocument(result -> {
            try {
                ProjectStore.Project latest = store.get(currentProject.id);
                if (latest == null) throw new IllegalArgumentException("Project not found");
                ProjectStore.Project copy = store.duplicate(latest.id, latest.name + " copy");
                onProjectChanged(copy);
                editor.openProject(copy.id, true);
            } catch (Exception error) { showMessage(error.getMessage()); }
        });
    }

    private void confirmRestore() {
        if (currentProject == null) return;
        confirmRestore(currentProject.id);
    }

    private void confirmRestore(String projectId) {
        ProjectStore.Project project;
        try {
            project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
        } catch (Exception error) {
            showMessage(error.getMessage());
            return;
        }
        long snapshotTime = store.latestSnapshotTime(projectId);
        String available = snapshotTime <= 0 ? "No recovery snapshot is available."
                : "Latest snapshot: " + DateUtils.getRelativeTimeSpanString(snapshotTime,
                System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS) + ".";
        new AlertDialog.Builder(this)
                .setTitle("Restore “" + project.name + "”?")
                .setMessage(available + " The current version will also be preserved as a recovery snapshot.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore", (dialog, which) -> {
                    try {
                        ProjectStore.Project restored = store.restoreLatest(projectId);
                        if (currentProject != null && currentProject.id.equals(projectId)) {
                            onProjectChanged(restored);
                            editor.openProject(restored.id, true);
                        }
                        refreshProjectHome();
                    } catch (Exception error) { showMessage(error.getMessage()); }
                }).show();
    }

    private void confirmDelete() {
        if (currentProject == null) return;
        confirmDelete(currentProject.id);
    }

    private void confirmDelete(String projectId) {
        ProjectStore.Project project;
        try {
            project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
        } catch (Exception error) {
            showMessage(error.getMessage());
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Delete “" + project.name + "”?")
                .setMessage("This permanently removes the project folder, source files, "
                        + "recovery snapshots, and runtime save data. This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (ignored, which) -> {
                    try {
                        store.delete(projectId);
                        runtime.clearProjectData(projectId);
                        if (currentProject != null && currentProject.id.equals(projectId)) {
                            List<ProjectStore.Project> remaining = store.list();
                            if (remaining.isEmpty()) {
                                editor.clearProject();
                                onProjectsEmpty();
                            }
                            else {
                                ProjectStore.Project next = remaining.get(0);
                                onProjectChanged(next);
                                editor.openProject(next.id, true);
                            }
                        }
                        refreshProjectHome();
                        showProjectHome(false);
                        showMessage("Project “" + project.name + "” deleted");
                    } catch (Exception error) { showMessage(error.getMessage()); }
                }).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(IdeTheme.ERROR));
        dialog.show();
    }

    private void confirmClearRuntimeData() {
        if (currentProject == null) return;
        confirmClearRuntimeData(currentProject.id);
    }

    private void confirmClearRuntimeData(String projectId) {
        ProjectStore.Project project;
        try {
            project = store.get(projectId);
            if (project == null) throw new IllegalArgumentException("Project not found");
        } catch (Exception error) {
            showMessage(error.getMessage());
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Clear data for “" + project.name + "”?")
                .setMessage("Project source and recovery snapshots are not affected.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear data", (dialog, which) -> {
                    runtime.clearProjectData(projectId);
                    showMessage("Runtime save data cleared for " + cartFilename(project));
                })
                .show();
    }

    private void showPro() {
        if (isPro()) { showMessage("Pixtridge Pro is active"); return; }
        new AlertDialog.Builder(this)
                .setTitle("Pixtridge Pro")
                .setMessage("Pixtridge Pro is a one-time Google Play purchase.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue to Google Play", (dialog, which) -> purchasePro())
                .show();
    }

    private void showAbout() {
        showTextDocument("About & licenses", getString(R.string.about_content, readNotices()));
    }

    private void showLegal() {
        try {
            showTextDocument("Privacy & terms",
                    readAsset("legal/PRIVACY_POLICY.md") + "\n\n---\n\n"
                            + readAsset("legal/TERMS_OF_USE.md"));
        } catch (Exception error) {
            showMessage("Legal documents are unavailable: " + error.getMessage());
        }
    }

    private void showTextDocument(String title, String value) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextIsSelectable(true);
        text.setPadding(dp(20), dp(12), dp(20), dp(24));
        text.setTypeface(Typeface.MONOSPACE);
        IdeTheme.text(text, 12, IdeTheme.TEXT_SECONDARY, false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton("Close", null).show();
    }

    private String readNotices() {
        try {
            return readAsset("licenses/THIRD_PARTY_NOTICES.md") + "\n\n---\n\n"
                    + readAsset("licenses/HTML_EXPORT_TOOLCHAIN_NOTICES.md") + "\n\n---\n\n"
                    + readAsset("licenses/APACHE-2.0.txt") + "\n\n---\n\n"
                    + readAsset("licenses/TIC-80-MIT.txt") + "\n\n---\n\n"
                    + readAsset("licenses/BLIP-BUF-LGPL-2.1.txt");
        } catch (Exception error) { return error.getMessage(); }
    }

    private String readAsset(String path) throws Exception {
        try (InputStream input = getAssets().open(path)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private interface TextResult { void onResult(String value); }

    private void prompt(String title, String initial, String positive, TextResult result) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(initial);
        input.selectAll();
        input.setPadding(dp(14), 0, dp(14), 0);
        input.setBackground(IdeTheme.bordered(this, IdeTheme.SURFACE_CONTROL, IdeTheme.RADIUS_CONTROL, IdeTheme.BORDER_STRONG));
        LinearLayout host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        host.setPadding(dp(20), dp(8), dp(20), 0);
        host.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        TextView error = validationMessage();
        LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = dp(6);
        host.addView(error, errorParams);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(host)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(positive, null)
                .create();
        dialog.setOnShowListener(ignored -> {
            TextView confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            bindRequiredInput(input, error, confirm);
            confirm.setOnClickListener(view -> {
                String value = input.getText().toString().trim();
                if (value.isEmpty()) return;
                result.onResult(value.substring(0, Math.min(80, value.length())));
                dialog.dismiss();
            });
            input.requestFocus();
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        });
        dialog.show();
    }

    private void showImportChooser() {
        String[] sources = {"Files (.pocket / .tic / .p8 / .p8.png)", "GitHub URL"};
        new AlertDialog.Builder(this)
                .setTitle("Import as project")
                .setItems(sources, (dialog, which) -> {
                    if (which == 0) importDocument();
                    else promptGitHubImport();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void importDocument() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"text/plain", "application/octet-stream", "application/zip", "image/png"});
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    private void promptGitHubImport() {
        EditText input = new EditText(this);
        input.setSingleLine(false);
        input.setMinLines(2);
        input.setHint("https://github.com/owner/repo/blob/main/game.p8");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setBackground(IdeTheme.bordered(this, IdeTheme.SURFACE_CONTROL,
                IdeTheme.RADIUS_CONTROL, IdeTheme.BORDER_STRONG));
        LinearLayout host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        host.setPadding(dp(20), dp(8), dp(20), 0);
        host.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(88)));
        TextView error = validationMessage();
        LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = dp(6);
        host.addView(error, errorParams);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Import from GitHub")
                .setMessage("Paste a public GitHub .p8 or .png URL. Import only content you own or have permission to use; public does not mean licensed. The URL and connection metadata are sent directly to GitHub over HTTPS.")
                .setView(host)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Import", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            TextView confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            bindRequiredInput(input, error, confirm);
            confirm.setOnClickListener(view -> {
                    String url = input.getText().toString().trim();
                    try { GitHubImporter.rawUrl(url); }
                    catch (Exception invalid) {
                        error.setText(invalid.getMessage());
                        error.setVisibility(View.VISIBLE);
                        return;
                    }
                    dialog.dismiss();
                    importFromGitHub(url);
                });
        });
        dialog.show();
    }

    private TextView validationMessage() {
        TextView message = new TextView(this);
        message.setVisibility(View.GONE);
        message.setGravity(Gravity.START);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        IdeTheme.text(message, 12, IdeTheme.ERROR, false);
        return message;
    }

    private void bindRequiredInput(EditText input, TextView error, TextView confirm) {
        confirm.setEnabled(!input.getText().toString().trim().isEmpty());
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) {
                confirm.setEnabled(!value.toString().trim().isEmpty());
                error.setVisibility(View.GONE);
            }
        });
    }

    private void importFromGitHub(String url) {
        showMessage("Downloading from GitHub…");
        new Thread(() -> {
            try {
                byte[] bytes = GitHubImporter.download(url, MAX_IMPORT_BYTES);
                String name = GitHubImporter.filename(url);
                runOnUiThread(() -> {
                    try { importBytes(bytes, name); }
                    catch (Exception error) { showMessage(error.getMessage()); }
                });
            } catch (Exception error) {
                runOnUiThread(() -> showMessage("GitHub import failed: "
                        + (error.getMessage() == null ? "unknown error" : error.getMessage())));
            }
        }, "pixtridge-github-import").start();
    }

    private void confirmSharedGitHubImport(String url) {
        new AlertDialog.Builder(this)
                .setTitle("Import shared GitHub file?")
                .setMessage("Import only content you own or have permission to use; public does not mean licensed. The URL and connection metadata are sent directly to GitHub over HTTPS.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Import", (dialog, which) -> importFromGitHub(url))
                .show();
    }

    private void requestEditorExport(boolean html) {
        editor.requestDocument(result -> {
            try {
                ProjectStore.Project project = currentProject == null ? null : store.get(currentProject.id);
                if (project == null) throw new IllegalArgumentException("Project not found");
                CompileResult build = compileProject(project);
                if (!build.succeeded()) throw new IllegalArgumentException(firstError(build));
                if (html && !Pico8CompatibleTarget.ID.equals(project.target)) {
                    throw new IllegalArgumentException("HTML export is not supported for TIC-80 projects.");
                }
                String name = project.name;
                pendingExport = html ? HtmlExporter.build(getAssets(), project.id, name,
                        new String(build.cartridge, StandardCharsets.UTF_8)) : build.cartridge;
                String extension = targets.require(project.target).capabilities().cartridgeExtension;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(html ? "text/html" : "application/octet-stream")
                        .putExtra(Intent.EXTRA_TITLE, safeFilename(name)
                                + (html ? ".html" : extension));
                startActivityForResult(intent, REQUEST_EXPORT);
            } catch (Exception error) { showMessage("Export failed: " + error.getMessage()); }
        });
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (requestCode == REQUEST_IMPORT) importUri(data.getData());
            if (requestCode == REQUEST_EXPORT) exportUri(data.getData());
        } catch (Exception error) { showMessage(error.getMessage() == null ? "Document operation failed" : error.getMessage()); }
    }

    private void importUri(Uri uri) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Cannot open document");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (output.size() + read > MAX_IMPORT_BYTES) {
                    throw new IllegalArgumentException("Project import is larger than 4 MB");
                }
                output.write(buffer, 0, read);
            }
        }
        importBytes(output.toByteArray(), displayName(uri));
    }

    private void importBytes(byte[] bytes, String name) throws Exception {
        if (isZip(bytes) || name.toLowerCase(Locale.ROOT).endsWith(".pocket")) {
            ProjectStore.Project project = store.importPocket(new ByteArrayInputStream(bytes));
            onProjectChanged(project);
            editor.openProject(project.id, true);
            showEditor();
            selectMode("code");
            showMessage("Project archive imported");
            return;
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".tic")) {
            ProjectStore.Project project = store.importTic80(
                    ProjectImportNames.projectName(name), bytes);
            onProjectChanged(project);
            editor.openProject(project.id, true);
            showEditor();
            selectMode("code");
            showMessage("TIC-80 Lua cartridge imported. Unknown chunks are preserved.");
            return;
        }
        if (isPng(bytes)) {
            String identity = "import-" + Integer.toHexString(java.util.Arrays.hashCode(bytes));
            runtime.loadCart(bytes, name, identity);
            ProjectStore.Project project = store.create(ProjectImportNames.projectName(name),
                    P8ResourceSource.fromMemory(runtime.extractResources(),
                            runtime.extractLuaSource()),
                    CartThumbnail.normalizeImportedPng(bytes));
            onProjectChanged(project);
            editor.openProject(project.id, true);
            showRuntime();
            showMessage("PNG cartridge imported with its Lua code and resources.");
            return;
        }
        String source = new String(bytes, StandardCharsets.UTF_8);
        ProjectStore.Project project = store.create(ProjectImportNames.projectName(name), source);
        onProjectChanged(project);
        editor.openProject(project.id, true);
        showEditor();
        selectMode("code");
    }

    private CompileResult compileProject(ProjectStore.Project project) {
        return targets.require(project.target).compile(project);
    }

    private static String firstError(CompileResult result) {
        for (Diagnostic diagnostic : result.diagnostics) {
            if (diagnostic.severity == Diagnostic.Severity.ERROR) return diagnostic.message;
        }
        return "Compilation failed.";
    }

    private void showCompileDiagnostics(CompileResult result) {
        org.json.JSONArray items = new org.json.JSONArray();
        for (Diagnostic diagnostic : result.diagnostics) {
            try {
                items.put(new JSONObject()
                        .put("from", 0)
                        .put("to", 1)
                        .put("severity", diagnostic.severity.name().toLowerCase(Locale.ROOT))
                        .put("source", diagnostic.code)
                        .put("message", diagnostic.message));
            } catch (Exception ignored) {}
        }
        editor.setDiagnostics(items);
    }

    private void exportUri(Uri uri) throws Exception {
        try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
            if (output == null) throw new IllegalStateException("Cannot create document");
            output.write(pendingExport == null ? new byte[0] : pendingExport);
        }
        pendingExport = null;
        showMessage("Project exported");
    }

    private void handleIncomingIntent(Intent intent) {
        captureUiReviewTarget(intent);
        applyUiReviewTarget();
        if (intent != null && intent.hasExtra(PipRuntimeActivity.EXTRA_RUNTIME_ERROR)) {
            String error = intent.getStringExtra(PipRuntimeActivity.EXTRA_RUNTIME_ERROR);
            intent.removeExtra(PipRuntimeActivity.EXTRA_RUNTIME_ERROR);
            showEditor();
            showMappedRuntimeError(error);
            showMessage(error);
        } else if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            editor.postDelayed(() -> {
                try { importUri(intent.getData()); } catch (Exception error) { showMessage(error.getMessage()); }
            }, 600);
        } else if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (shared != null && shared.contains("github.com")) {
                editor.postDelayed(() -> confirmSharedGitHubImport(shared.trim()), 600);
            }
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        }
        return "imported";
    }

    private void updateResponsiveLayout() {
        int screenHeightDp = getResources().getConfiguration().screenHeightDp;
        boolean compactChrome = EditorChromeLayout.useCompactChrome(
                screenHeightDp, keyboardVisible);
        boolean imeFocusMode = EditorChromeLayout.useImeFocusMode(
                screenHeightDp, keyboardVisible, session.mode);
        boolean editorVisible = editorColumn != null && editorColumn.getVisibility() == View.VISIBLE;
        if (topAppBar != null) {
            if (editorVisible) topAppBar.setVisibility(imeFocusMode ? View.GONE : View.VISIBLE);
            updateHeight(topAppBar, EditorChromeLayout.topAppBarHeight(compactChrome));
            topAppBar.setPadding(dp(8), dp(compactChrome ? 4 : 6), dp(8), dp(compactChrome ? 4 : 6));
        }
        if (modeTabs != null) {
            if (modeTabsAnimator != null) {
                modeTabsAnimator.cancel();
                modeTabsAnimator = null;
            }
            if (editorVisible) modeTabs.setVisibility(imeFocusMode ? View.GONE : View.VISIBLE);
            modeTabs.setCompact(compactChrome);
            modeTabsExpandedHeight = dp(EditorChromeLayout.modeTabsHeight(compactChrome));
            if (!imeFocusMode) {
                setModeTabsHeight(modeTabsCollapsed ? 0 : modeTabsExpandedHeight);
                updateModeTabsAccessibility();
            }
        }
        if (fileTabs != null) {
            fileTabs.setVisibility(EditorChromeLayout.showFileTabs(session.mode, compactChrome)
                    ? View.VISIBLE : View.GONE);
        }
        if (editorStatus != null) {
            editorStatus.setVisibility("code".equals(session.mode) && !keyboardVisible
                    ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams status = (LinearLayout.LayoutParams) editorStatus.getLayoutParams();
            status.height = dp(EditorChromeLayout.statusBarHeight(compactChrome));
            status.topMargin = dp(compactChrome ? 0 : 4);
            editorStatus.setLayoutParams(status);
        }
        if (quickTools != null) {
            quickTools.setVisibility("code".equals(session.mode) ? View.VISIBLE : View.GONE);
        }
        if (imeFocusMode && problemsPanel != null && problemsPanel.isShowing()) problemsPanel.close();
        if (editorFrame != null && problemsPanel != null && editorFrame.getHeight() > 0) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) problemsPanel.getLayoutParams();
            params.height = Math.min(editorFrame.getHeight(),
                    Math.min(dp(380), Math.max(dp(168), Math.round(editorFrame.getHeight() * .72f))));
            if (getResources().getConfiguration().screenWidthDp >= 840 && !isCompactHeight()) {
                params.width = dp(520);
                params.gravity = Gravity.BOTTOM | Gravity.END;
            } else {
                params.width = ViewGroup.LayoutParams.MATCH_PARENT;
                params.gravity = Gravity.BOTTOM;
            }
            problemsPanel.setLayoutParams(params);
        }
    }

    private boolean isCompactHeight() {
        return EditorChromeLayout.isCompactHeight(getResources().getConfiguration().screenHeightDp);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        observeModeTabsGesture(event);
        return super.dispatchTouchEvent(event);
    }

    private void observeModeTabsGesture(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!canStartModeTabsGesture(event.getRawX(), event.getRawY())) return;
                if (modeTabsAnimator != null) modeTabsAnimator.cancel();
                recycleModeTabsVelocity();
                modeTabsVelocity = VelocityTracker.obtain();
                modeTabsVelocity.addMovement(event);
                trackingModeTabsGesture = true;
                draggingModeTabs = false;
                modeTabsGestureStartedCollapsed = modeTabsCollapsed;
                modeTabsGestureDownX = event.getRawX();
                modeTabsGestureDownY = event.getRawY();
                modeTabsGestureStartHeight = modeTabs.getLayoutParams().height;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelModeTabsGesture();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!trackingModeTabsGesture) return;
                if (event.getPointerCount() != 1) {
                    cancelModeTabsGesture();
                    return;
                }
                modeTabsVelocity.addMovement(event);
                float dx = event.getRawX() - modeTabsGestureDownX;
                float dy = event.getRawY() - modeTabsGestureDownY;
                int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
                if (!draggingModeTabs) {
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        cancelModeTabsGesture();
                        return;
                    }
                    if (Math.abs(dy) <= touchSlop || Math.abs(dy) <= Math.abs(dx)) return;
                    draggingModeTabs = true;
                }
                setModeTabsHeight(EditorChromeLayout.clampModeTabsHeight(
                        modeTabsGestureStartHeight + Math.round(dy), modeTabsExpandedHeight));
                break;
            case MotionEvent.ACTION_UP:
                if (!trackingModeTabsGesture) return;
                modeTabsVelocity.addMovement(event);
                if (draggingModeTabs) {
                    modeTabsVelocity.computeCurrentVelocity(1000);
                    boolean collapse = EditorChromeLayout.settleModeTabsCollapsed(
                            modeTabs.getLayoutParams().height, modeTabsExpandedHeight,
                            modeTabsVelocity.getYVelocity(),
                            Math.max(ViewConfiguration.get(this).getScaledMinimumFlingVelocity(),
                                    dp(600)));
                    finishModeTabsGesture(collapse);
                } else {
                    cancelModeTabsGesture();
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelModeTabsGesture();
                break;
            default:
                break;
        }
    }

    private boolean canStartModeTabsGesture(float rawX, float rawY) {
        if (modeTabs == null || editorColumn == null || modeTabsExpandedHeight <= 0
                || modeTabs.getVisibility() != View.VISIBLE
                || editorColumn.getVisibility() != View.VISIBLE) return false;
        Rect bounds = new Rect();
        if (editorColumn.getGlobalVisibleRect(bounds)
                && bounds.contains((int) rawX, (int) rawY)) return true;
        return modeTabs.getGlobalVisibleRect(bounds)
                && bounds.contains((int) rawX, (int) rawY);
    }

    private void finishModeTabsGesture(boolean collapse) {
        recycleModeTabsVelocity();
        trackingModeTabsGesture = false;
        draggingModeTabs = false;
        animateModeTabs(collapse);
    }

    private void cancelModeTabsGesture() {
        if (!trackingModeTabsGesture) return;
        recycleModeTabsVelocity();
        trackingModeTabsGesture = false;
        draggingModeTabs = false;
        animateModeTabs(modeTabsGestureStartedCollapsed);
    }

    private void recycleModeTabsVelocity() {
        if (modeTabsVelocity == null) return;
        modeTabsVelocity.recycle();
        modeTabsVelocity = null;
    }

    private void animateModeTabs(boolean collapse) {
        modeTabsCollapsed = collapse;
        if (modeTabsAnimator != null) modeTabsAnimator.cancel();
        int start = modeTabs.getLayoutParams().height;
        int end = collapse ? 0 : modeTabsExpandedHeight;
        if (!collapse) {
            modeTabs.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            modeTabs.setAlpha(1f);
        }
        if (start == end) {
            setModeTabsHeight(end);
            updateModeTabsAccessibility();
            return;
        }
        modeTabsAnimator = ValueAnimator.ofInt(start, end);
        modeTabsAnimator.setDuration(IdeTheme.motionDuration(this, 220));
        modeTabsAnimator.setInterpolator(new DecelerateInterpolator());
        modeTabsAnimator.addUpdateListener(animation ->
                setModeTabsHeight((Integer) animation.getAnimatedValue()));
        modeTabsAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (animation != modeTabsAnimator) return;
                modeTabsAnimator = null;
                updateModeTabsAccessibility();
            }
        });
        modeTabsAnimator.start();
    }

    private void setModeTabsHeight(int height) {
        ViewGroup.LayoutParams params = modeTabs.getLayoutParams();
        int clamped = EditorChromeLayout.clampModeTabsHeight(height, modeTabsExpandedHeight);
        if (params.height != clamped) {
            params.height = clamped;
            modeTabs.setLayoutParams(params);
        }
        modeTabs.setAlpha(modeTabsExpandedHeight == 0 ? 0f
                : Math.min(1f, clamped / (modeTabsExpandedHeight * .72f)));
    }

    private void updateModeTabsAccessibility() {
        modeTabs.setImportantForAccessibility(modeTabsCollapsed
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        modeTabs.setAlpha(modeTabsCollapsed ? 0f : 1f);
    }

    private void updateHeight(View view, int heightDp) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        int height = dp(heightDp);
        if (params.height == height) return;
        params.height = height;
        view.setLayoutParams(params);
    }

    private WindowInsets applyRootInsets(WindowInsets insets) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
            systemTopInset = bars.top;
            systemBottomInset = bars.bottom;
            applyRootPadding(insets.isVisible(WindowInsets.Type.ime()),
                    Math.max(bars.bottom, ime.bottom));
            // Root owns system-bar and IME spacing. Zero those types before the
            // insets reach WebView so its visual viewport cannot apply the same
            // keyboard offset a second time on newer WebView versions.
            return new WindowInsets.Builder(insets)
                    .setInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime(),
                            android.graphics.Insets.NONE)
                    .build();
        } else {
            systemTopInset = insets.getSystemWindowInsetTop();
            systemBottomInset = insets.getSystemWindowInsetBottom();
            applyRootPadding(false, systemBottomInset);
            return insets.replaceSystemWindowInsets(0, 0, 0, 0);
        }
    }

    private void applyRootPadding(boolean imeVisible, int bottomInset) {
        boolean imeVisibilityChanged = keyboardVisible != imeVisible;
        keyboardVisible = imeVisible;
        if (imeVisibilityChanged && editor != null) editor.setImeVisible(imeVisible);
        boolean playerVisible = runtimeView != null && runtimeView.getVisibility() == View.VISIBLE;
        int bottom = playerVisible ? 0
                : imeVisible ? Math.max(systemBottomInset, bottomInset) : systemBottomInset;
        if (runtimeView != null) runtimeView.setBottomSafeInset(systemBottomInset);
        if (root.getPaddingTop() == systemTopInset && root.getPaddingBottom() == bottom) {
            if (imeVisibilityChanged) root.post(this::updateResponsiveLayout);
            return;
        }
        root.setPadding(0, systemTopInset, 0, bottom);
        root.post(this::updateResponsiveLayout);
    }

    private void hideKeyboard() {
        InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null) manager.hideSoftInputFromWindow(editor.getWindowToken(), 0);
    }

    private View iconButton(int icon, String description, View.OnClickListener listener) {
        FrameLayout button = IdeTheme.centeredIconView(
                this, icon, 22, IdeTheme.TEXT_PRIMARY);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setBackground(IdeTheme.ripple(this, IdeTheme.BACKGROUND_APP, 999));
        button.setOnClickListener(listener);
        return button;
    }

    private View iconPill(int icon, boolean selected) {
        FrameLayout view = IdeTheme.centeredIconView(this, icon, 20,
                selected ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_SECONDARY);
        view.setMinimumWidth(dp(44));
        view.setMinimumHeight(dp(44));
        view.setClickable(true);
        view.setFocusable(true);
        view.setSelected(selected);
        view.setBackground(IdeTheme.ripple(this,
                selected ? IdeTheme.SURFACE_RAISED : IdeTheme.SURFACE_CONTROL,
                IdeTheme.RADIUS_SMALL));
        return view;
    }

    private TextView fileTab(String label, boolean selected) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setGravity(Gravity.CENTER);
        IdeTheme.singleLine(view);
        view.setPadding(dp(20), 0, dp(20), 0);
        view.setMinWidth(dp(64));
        view.setClickable(true);
        view.setFocusable(true);
        view.setSelected(selected);
        view.setBackground(IdeTheme.topRoundedTabRipple(this,
                selected ? IdeTheme.BACKGROUND_EDITOR : IdeTheme.SURFACE_PRIMARY,
                selected ? IdeTheme.BORDER_SUBTLE : IdeTheme.BORDER_STRONG,
                12, selected));
        IdeTheme.text(view, 12,
                selected ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_SECONDARY, false);
        return view;
    }

    private View fileTabAddButton() {
        FrameLayout view = IdeTheme.centeredIconView(
                this, R.drawable.ic_lucide_plus, 20, IdeTheme.TEXT_SECONDARY);
        view.setClickable(true);
        view.setFocusable(true);
        view.setBackground(IdeTheme.ripple(this, android.graphics.Color.TRANSPARENT, 999));
        return view;
    }

    private TextView pill(String label, boolean selected) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setGravity(Gravity.CENTER);
        IdeTheme.singleLine(view);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setMinWidth(dp(44));
        view.setClickable(true);
        view.setFocusable(true);
        view.setSelected(selected);
        view.setBackground(IdeTheme.ripple(this, selected ? IdeTheme.SURFACE_RAISED : IdeTheme.SURFACE_CONTROL, IdeTheme.RADIUS_SMALL));
        IdeTheme.text(view, 12, selected ? IdeTheme.TEXT_PRIMARY : IdeTheme.TEXT_SECONDARY, selected);
        return view;
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length > 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47;
    }

    private static boolean isZip(byte[] bytes) {
        return bytes.length >= 4 && bytes[0] == 0x50 && bytes[1] == 0x4b
                && (bytes[2] == 0x03 || bytes[2] == 0x05 || bytes[2] == 0x07)
                && (bytes[3] == 0x04 || bytes[3] == 0x06 || bytes[3] == 0x08);
    }

    private static String cartFilename(String name) { return name.endsWith(".p8") ? name : name + ".p8"; }
    private static String cartFilename(ProjectStore.Project project) {
        String extension = Tic80Target.ID.equals(project.target) ? ".tic" : ".p8";
        return project.name.toLowerCase(Locale.ROOT).endsWith(extension)
                ? project.name : project.name + extension;
    }
    private static String safeFilename(String value) { return value.replaceAll("[^a-zA-Z0-9._-]+", "-"); }
    private int dp(float value) { return IdeTheme.dp(this, value); }
    private FrameLayout.LayoutParams fill() { return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }

    @Override protected void onPause() {
        runtimeView.setActive(false);
        // Manual Save is an explicit slot. Do not overwrite it with the current
        // machine state merely because the Activity is being backgrounded.
        if (currentProject != null) editor.flushSave();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        billing.connect();
        if (runtimeView.getVisibility() == View.VISIBLE) runtimeView.setActive(true);
        setRunState("idle");
    }

    @Override protected void onSaveInstanceState(Bundle output) {
        output.putString(STATE_MODE, session.mode);
        output.putInt(STATE_SELECTION_FROM, session.selectionFrom);
        output.putInt(STATE_SELECTION_TO, session.selectionTo);
        output.putInt(STATE_SCROLL, session.scrollTop);
        output.putBoolean(STATE_MODE_TABS_COLLAPSED, modeTabsCollapsed);
        super.onSaveInstanceState(output);
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (runtimeView != null) runtimeView.cancelControlLayoutEditing();
        root.post(this::updateResponsiveLayout);
    }

    private void handleBack() {
        if (runtimeView.getVisibility() == View.VISIBLE) {
            if (!runtimeView.cancelControlLayoutEditing()) showEditor();
        }
        else if (projectHome.getVisibility() == View.VISIBLE) finishAfterTransition();
        else if (problemsPanel.isShowing()) problemsPanel.close();
        else showProjectHome();
    }

    @SuppressLint("GestureBackNavigation") @Override public void onBackPressed() { handleBack(); }

    @Override protected void onDestroy() {
        runtimeView.destroy();
        runtime.destroy();
        billing.close();
        editor.destroyEditor();
        super.onDestroy();
    }
}

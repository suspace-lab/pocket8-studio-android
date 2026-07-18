package com.pocket8.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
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
import android.view.Gravity;
import android.view.Menu;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.ContextThemeWrapper;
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
    private static final int REQUEST_IMPORT = 41;
    private static final int REQUEST_EXPORT = 42;
    private static final int MAX_IMPORT_BYTES = 4 * 1024 * 1024;
    private static final String STATE_MODE = "ide.mode";
    private static final String STATE_SELECTION_FROM = "ide.selection.from";
    private static final String STATE_SELECTION_TO = "ide.selection.to";
    private static final String STATE_SCROLL = "ide.scroll";

    private ProjectStore store;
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
    private TextView runLabel;
    private ProgressBar runProgress;
    private boolean keyboardVisible;
    private int systemTopInset;
    private int systemBottomInset;
    private final EditorSessionState session = new EditorSessionState();
    private final List<EditorProblem> problems = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(IdeTheme.BACKGROUND_APP);
        getWindow().setNavigationBarColor(IdeTheme.BACKGROUND_APP);
        if (state != null) session.restore(state.getString(STATE_MODE, "code"),
                state.getInt(STATE_SELECTION_FROM), state.getInt(STATE_SELECTION_TO), state.getInt(STATE_SCROLL));
        store = new ProjectStore(this);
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

        editorStatus = new EditorStatusBar(this, this::toggleProblems, this::showTokenStats);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        statusParams.leftMargin = dp(8);
        statusParams.rightMargin = dp(8);
        statusParams.topMargin = dp(4);
        editorColumn.addView(editorStatus, statusParams);

        quickTools = new QuickToolsBar(this, this::handleQuickTool, isCompactHeight());
        editorColumn.addView(quickTools, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(editorColumn, fill());

        runtimeView = new RuntimeView(this, runtime, new RuntimeView.Listener() {
            @Override public void onRuntimeError(String error) {
                showEditor();
                editor.showRuntimeError(error);
                showMessage(error);
            }

            @Override public void onExit() { showEditor(); }

            @Override public void onMenu() { showPlayerMenu(); }

            @Override public void onSpeedMenu(int currentIndex) { showSpeedMenu(currentIndex); }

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

            @Override public void onCreateProject() { promptNewProject(); }

            @Override public void onCreateFile(String projectId) { promptNewCodeFile(projectId); }

            @Override public void onImportDocument() { importDocument(); }

            @Override public void onImportGitHub() { promptGitHubImport(); }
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

    private View buildTopAppBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        bar.setBackgroundColor(IdeTheme.BACKGROUND_APP);
        TextView back = iconButton("‹", "Back", view -> handleBack());
        back.setTextSize(30);
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout identity = new LinearLayout(this);
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setPadding(dp(4), 0, dp(8), 0);
        projectTitle = new TextView(this);
        projectTitle.setText(R.string.app_loading);
        projectTitle.setSingleLine(true);
        projectTitle.setEllipsize(TextUtils.TruncateAt.END);
        IdeTheme.text(projectTitle, 15, IdeTheme.TEXT_PRIMARY, true);
        saveStatus = new TextView(this);
        IdeTheme.text(saveStatus, 11, IdeTheme.SUCCESS, false);
        identity.addView(projectTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        identity.addView(saveStatus, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        identity.setClickable(true);
        identity.setFocusable(true);
        identity.setContentDescription("Current cart. Open project navigation");
        identity.setOnClickListener(view -> showProjectPicker());
        bar.addView(identity, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));

        runButton = new LinearLayout(this);
        runButton.setGravity(Gravity.CENTER);
        runButton.setPadding(dp(14), 0, dp(14), 0);
        runButton.setBackground(IdeTheme.ripple(this, IdeTheme.ACCENT_PRIMARY, IdeTheme.RADIUS_CONTROL));
        runButton.setFocusable(true);
        runButton.setClickable(true);
        runProgress = new ProgressBar(this);
        runProgress.setIndeterminate(true);
        runProgress.setIndeterminateTintList(ColorStateList.valueOf(IdeTheme.TEXT_PRIMARY));
        runLabel = new TextView(this);
        IdeTheme.text(runLabel, 13, IdeTheme.TEXT_PRIMARY, true);
        runLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(18), dp(18));
        progressParams.setMarginEnd(dp(7));
        runButton.addView(runProgress, progressParams);
        runButton.addView(runLabel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        runButton.setOnClickListener(view -> {
            if (runtimeView.getVisibility() == View.VISIBLE) showEditor();
            else {
                setRunState("starting");
                editor.runCart();
            }
        });
        LinearLayout.LayoutParams runParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        runParams.setMarginEnd(dp(4));
        bar.addView(runButton, runParams);

        TextView overflow = iconButton("⋮", "More IDE actions", this::showOverflowMenu);
        overflow.setTextSize(26);
        bar.addView(overflow, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
        return bar;
    }

    private View buildFileTabs() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(IdeTheme.SURFACE_PRIMARY);
        fileTabsRow = new LinearLayout(this);
        fileTabsRow.setGravity(Gravity.CENTER_VERTICAL);
        fileTabsRow.setPadding(dp(8), dp(5), dp(8), dp(5));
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
            TextView tab = pill(name, index == current);
            tab.setContentDescription((index == current ? "Current file " : "Open file ") + name);
            tab.setOnClickListener(view -> editor.selectCodeTab(selectedIndex));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
            if (index > 0) params.setMarginStart(dp(8));
            fileTabsRow.addView(tab, params);
        }
        TextView add = pill("＋", false);
        add.setContentDescription("Add code file");
        add.setOnClickListener(view -> promptNewCodeFile(currentProject == null ? null : currentProject.id));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(dp(44), dp(42));
        addParams.setMarginStart(dp(8));
        fileTabsRow.addView(add, addParams);
    }

    private void selectMode(String mode) {
        if (!EditorSessionState.isMode(mode)) return;
        if (runtimeView.getVisibility() == View.VISIBLE) showEditor();
        String tabMode = "flags".equals(mode) || "label".equals(mode) ? "sprite" : mode;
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
            case "undo": editor.undo(); break;
            case "redo": editor.redo(); break;
            case "paren": editor.wrapSelection("(", ")"); break;
            case "bracket": editor.wrapSelection("[", "]"); break;
            case "brace": editor.wrapSelection("{", "}"); break;
            case "equals": editor.insertText("="); break;
            case "comma": editor.insertText(","); break;
            case "period": editor.insertText("."); break;
            case "colon": editor.insertText(":"); break;
            case "end": editor.insertText("end"); break;
            case "init": editor.insertSnippet("function _init()\n  \nend", 19); break;
            case "update": editor.insertSnippet("function _update()\n  \nend", 21); break;
            case "draw": editor.insertSnippet("function _draw()\n  \nend", 19); break;
            case "find": editor.find(); break;
            case "problems": problemsPanel.showExpanded(); break;
        }
        if (!"problems".equals(action)) editor.focusEditor();
    }

    @Override public void onEditorMessage(EditorMessage message) {
        runOnUiThread(() -> handleEditorMessage(message));
    }

    private void handleEditorMessage(EditorMessage message) {
        JSONObject data = message.data;
        switch (message.type) {
            case "editorReady":
                editorReady = true;
                selectMode(session.mode);
                editor.restoreState(session.selectionFrom, session.selectionTo, session.scrollTop);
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
                problemsPanel.setDocumentation(data.optJSONObject("documentation"));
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
                if (project != null && currentProject != null) projectTitle.setText(cartFilename(project.optString("name", currentProject.name)));
                break;
            }
        }
    }

    boolean isEditorReady() { return editorReady; }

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
        if (problemsPanel.isExpanded()) problemsPanel.collapse(); else problemsPanel.showExpanded();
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
        switch (state) {
            case "unsaved": saveStatus.setText(R.string.save_status_unsaved); saveStatus.setTextColor(IdeTheme.WARNING); break;
            case "saving": saveStatus.setText(R.string.save_status_saving); saveStatus.setTextColor(IdeTheme.TEXT_SECONDARY); break;
            case "error": saveStatus.setText(R.string.save_status_problem); saveStatus.setTextColor(IdeTheme.ERROR); break;
            default: saveStatus.setText(R.string.save_status_saved); saveStatus.setTextColor(IdeTheme.SUCCESS); break;
        }
        saveStatus.setContentDescription(saveStatus.getText());
    }

    private void setRunState(String state) {
        boolean starting = "starting".equals(state);
        boolean running = "running".equals(state) || runtimeView != null && runtimeView.getVisibility() == View.VISIBLE;
        runProgress.setVisibility(starting ? View.VISIBLE : View.GONE);
        runLabel.setText(starting ? R.string.run_starting : running ? R.string.action_stop : R.string.action_run);
        runButton.setEnabled(!starting);
        runButton.setAlpha(starting ? .72f : 1f);
        runButton.setContentDescription(starting ? "Starting cart" : running ? "Stop cart" : "Run cart");
    }

    @Override public void onProjectChanged(ProjectStore.Project project) {
        currentProject = project;
        runOnUiThread(() -> {
            projectTitle.setText(cartFilename(project.name));
            projectTitle.setContentDescription("Current cart " + cartFilename(project.name));
            setSaveState("saved", null);
            if (projectHome != null && projectHome.getVisibility() == View.VISIBLE) refreshProjectHome();
        });
    }

    @Override public void runCart(String projectId, String source, String filename) {
        runOnUiThread(() -> {
            try {
                runtime.loadCart(source.getBytes(StandardCharsets.UTF_8), filename.endsWith(".p8") ? filename : filename + ".p8", projectId);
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
        runtimeView.setActive(false);
        runtimeView.setVisibility(View.GONE);
        problemsPanel.close();
        editor.flushSave();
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

    private void showSpeedMenu(int currentIndex) {
        String[] speeds = {"0.5×", "1×", "2×", "4×"};
        new AlertDialog.Builder(this)
                .setTitle("Playback speed")
                .setSingleChoiceItems(speeds, PlayerSpeed.clampIndex(currentIndex), (dialog, which) -> {
                    runtimeView.setSpeedIndex(which);
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPlayerMenu() {
        String[] actions = {"Screenshot", "Restart cart", "Controls",
                "Clear runtime data…", "Back to editor"};
        new AlertDialog.Builder(this)
                .setTitle("Player menu")
                .setItems(actions, (dialog, which) -> {
                    switch (which) {
                        case 0: saveRuntimeScreenshot(runtimeView.snapshotFrame()); break;
                        case 1: runtimeView.restartCart(); break;
                        case 2: showPlayerControls(); break;
                        case 3: confirmClearRuntimeData(); break;
                        case 4: showEditor(); break;
                        default: break;
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPlayerControls() {
        new AlertDialog.Builder(this)
                .setTitle("Player controls")
                .setMessage("Touch\n"
                        + "D-pad  Move\nA  PICO-8 ❎\nB  PICO-8 🅾️\n"
                        + "Menu  PICO-8 menu button\nSpeed  0.5× / 1× / 2× / 4×\n\n"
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
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Pocket8");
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
                showMessage("Screenshot saved to Pictures/Pocket8");
            } else {
                File directory = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Pocket8");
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
        menu.add("Carts…").setOnMenuItemClickListener(item -> { showProjectPicker(); return true; });
        menu.add("New cart…").setOnMenuItemClickListener(item -> { promptNewProject(); return true; });
        menu.add("Rename cart…").setOnMenuItemClickListener(item -> { promptRename(); return true; });
        menu.add("Duplicate cart").setOnMenuItemClickListener(item -> { duplicateProject(); return true; });
        menu.add("Restore latest snapshot").setOnMenuItemClickListener(item -> { confirmRestore(); return true; });
        menu.add("Delete cart…").setOnMenuItemClickListener(item -> { confirmDelete(); return true; });
        SubMenu documents = menu.addSubMenu("Import / Export");
        documents.add("Import .p8 / .p8.png…").setOnMenuItemClickListener(item -> { importDocument(); return true; });
        documents.add("Export PICO-8 source (.p8)…").setOnMenuItemClickListener(item -> { requestEditorExport(false); return true; });
        documents.add("Export playable HTML…").setOnMenuItemClickListener(item -> { requestEditorExport(true); return true; });
        SubMenu advanced = menu.addSubMenu("More editors");
        advanced.add("Sprite Flags").setOnMenuItemClickListener(item -> { selectMode("flags"); return true; });
        advanced.add("Cartridge Label").setOnMenuItemClickListener(item -> { selectMode("label"); return true; });
        menu.add("Clear runtime save data…").setOnMenuItemClickListener(item -> { confirmClearRuntimeData(); return true; });
        menu.add("Pocket-8 Pro…").setOnMenuItemClickListener(item -> { showPro(); return true; });
        menu.add("About & licenses").setOnMenuItemClickListener(item -> { showAbout(); return true; });
        if (waitForIme) anchor.postDelayed(popup::show, 140); else popup.show();
    }

    private void showProjectPicker() {
        try {
            List<ProjectStore.Project> projects = store.list();
            String[] labels = new String[projects.size()];
            int selected = -1;
            for (int index = 0; index < projects.size(); index++) {
                labels[index] = cartFilename(projects.get(index).name);
                if (currentProject != null && currentProject.id.equals(projects.get(index).id)) selected = index;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Open cart")
                    .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                        editor.openProject(projects.get(which).id, false);
                        dialog.dismiss();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Exception error) { showMessage(error.getMessage()); }
    }

    private void promptNewProject() {
        prompt("New cart", "Untitled", "Create", name -> {
            try {
                editor.flushSave();
                ProjectStore.Project project = store.create(name, ProjectStore.DEFAULT_CART);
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
            showMessage("Create a cart before adding a code file");
            return;
        }
        prompt("New code file", "helpers.lua", "Create", name -> {
            editor.openProject(target, false);
            editor.addCodeTab(name);
            showEditor();
            selectMode("code");
        });
    }

    private void promptRename() {
        if (currentProject == null) return;
        prompt("Rename cart", currentProject.name, "Rename", name -> {
            editor.renameProject(name);
            projectTitle.setText(cartFilename(name));
        });
    }

    private void duplicateProject() {
        if (currentProject == null) return;
        editor.requestDocument(result -> {
            try {
                String source = result.optString("source", currentProject.source);
                ProjectStore.Project copy = store.create(currentProject.name + " copy", source);
                onProjectChanged(copy);
                editor.openProject(copy.id, true);
            } catch (Exception error) { showMessage(error.getMessage()); }
        });
    }

    private void confirmRestore() {
        if (currentProject == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Restore latest snapshot?")
                .setMessage("The current version will also be preserved as a recovery snapshot.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore", (dialog, which) -> {
                    try {
                        ProjectStore.Project restored = store.restoreLatest(currentProject.id);
                        onProjectChanged(restored);
                        editor.openProject(restored.id, true);
                    } catch (Exception error) { showMessage(error.getMessage()); }
                }).show();
    }

    private void confirmDelete() {
        if (currentProject == null) return;
        String name = currentProject.name;
        new AlertDialog.Builder(this)
                .setTitle("Delete “" + name + "”?")
                .setMessage("A recovery snapshot will be kept.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    try {
                        store.delete(currentProject.id);
                        ProjectStore.Project next = store.ensureDefault();
                        onProjectChanged(next);
                        editor.openProject(next.id, true);
                    } catch (Exception error) { showMessage(error.getMessage()); }
                }).show();
    }

    private void confirmClearRuntimeData() {
        if (currentProject == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Clear runtime save data?")
                .setMessage("Project source and recovery snapshots are not affected.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear data", (dialog, which) -> clearRuntimeData(currentProject.id))
                .show();
    }

    private void showPro() {
        if (isPro()) { showMessage("Pocket-8 Pro is active"); return; }
        new AlertDialog.Builder(this)
                .setTitle("Pocket-8 Pro")
                .setMessage("Pocket-8 Pro is a one-time Google Play purchase.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue to Google Play", (dialog, which) -> purchasePro())
                .show();
    }

    private void showAbout() {
        TextView text = new TextView(this);
        text.setText(getString(R.string.about_content, readNotices()));
        text.setTextIsSelectable(true);
        text.setPadding(dp(20), dp(12), dp(20), dp(24));
        text.setTypeface(Typeface.MONOSPACE);
        IdeTheme.text(text, 12, IdeTheme.TEXT_SECONDARY, false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        new AlertDialog.Builder(this).setTitle("About & licenses").setView(scroll).setPositiveButton("Close", null).show();
    }

    private String readNotices() {
        try {
            return readAsset("licenses/THIRD_PARTY_NOTICES.md") + "\n\n---\n\n"
                    + readAsset("licenses/HTML_EXPORT_TOOLCHAIN_NOTICES.md") + "\n\n---\n\n"
                    + readAsset("licenses/APACHE-2.0.txt");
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

    private void importDocument() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"text/plain", "application/octet-stream", "image/png"});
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
                .setMessage("Paste a public GitHub .p8 or .png file URL. You can also share a public file URL from the GitHub app to Pocket-8.")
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
        }, "pocket8-github-import").start();
    }

    private void requestEditorExport(boolean html) {
        editor.requestDocument(result -> {
            try {
                String source = result.optString("source", currentProject == null ? "" : currentProject.source);
                String name = currentProject == null ? "cart" : currentProject.name;
                pendingExport = html ? HtmlExporter.build(getAssets(),
                        currentProject == null ? "cart" : currentProject.id, name, source)
                        : source.getBytes(StandardCharsets.UTF_8);
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(html ? "text/html" : "application/octet-stream")
                        .putExtra(Intent.EXTRA_TITLE, safeFilename(name) + (html ? ".html" : ".p8"));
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
                if (output.size() + read > MAX_IMPORT_BYTES) throw new IllegalArgumentException("Cart is larger than 4 MB");
                output.write(buffer, 0, read);
            }
        }
        importBytes(output.toByteArray(), displayName(uri));
    }

    private void importBytes(byte[] bytes, String name) throws Exception {
        if (isPng(bytes)) {
            String identity = "import-" + Integer.toHexString(java.util.Arrays.hashCode(bytes));
            runtime.loadCart(bytes, name, identity);
            ProjectStore.Project project = store.create(withoutExtension(name) + " resources",
                    P8ResourceSource.fromMemory(runtime.extractResources(), name));
            onProjectChanged(project);
            editor.openProject(project.id, true);
            showRuntime();
            showMessage("PNG is running. Its resources were copied into an editable project; original Lua cannot be recovered.");
            return;
        }
        String source = new String(bytes, StandardCharsets.UTF_8);
        ProjectStore.Project project = store.create(withoutExtension(name), source);
        onProjectChanged(project);
        editor.openProject(project.id, true);
        showEditor();
        selectMode("code");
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
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            editor.postDelayed(() -> {
                try { importUri(intent.getData()); } catch (Exception error) { showMessage(error.getMessage()); }
            }, 600);
        } else if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (shared != null && shared.contains("github.com")) {
                editor.postDelayed(() -> importFromGitHub(shared.trim()), 600);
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
        return "imported.p8";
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
            if (editorVisible) modeTabs.setVisibility(imeFocusMode ? View.GONE : View.VISIBLE);
            modeTabs.setCompact(compactChrome);
            updateHeight(modeTabs, EditorChromeLayout.modeTabsHeight(compactChrome));
        }
        if (fileTabs != null) {
            fileTabs.setVisibility(EditorChromeLayout.showFileTabs(session.mode, compactChrome)
                    ? View.VISIBLE : View.GONE);
        }
        if (editorStatus != null) {
            editorStatus.setVisibility("code".equals(session.mode) && !imeFocusMode ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams status = (LinearLayout.LayoutParams) editorStatus.getLayoutParams();
            status.height = dp(EditorChromeLayout.statusBarHeight(compactChrome));
            status.topMargin = dp(compactChrome ? 0 : 4);
            editorStatus.setLayoutParams(status);
        }
        if (quickTools != null) {
            quickTools.setVisibility("code".equals(session.mode) && !imeFocusMode ? View.VISIBLE : View.GONE);
            quickTools.setCompact(compactChrome);
        }
        if (imeFocusMode && problemsPanel != null && problemsPanel.isExpanded()) problemsPanel.close();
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

    private TextView iconButton(String label, String description, View.OnClickListener listener) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setBackground(IdeTheme.ripple(this, IdeTheme.BACKGROUND_APP, 999));
        button.setOnClickListener(listener);
        IdeTheme.text(button, 20, IdeTheme.TEXT_PRIMARY, false);
        return button;
    }

    private TextView pill(String label, boolean selected) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setGravity(Gravity.CENTER);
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

    private static String cartFilename(String name) { return name.endsWith(".p8") ? name : name + ".p8"; }
    private static String safeFilename(String value) { return value.replaceAll("[^a-zA-Z0-9._-]+", "-"); }
    private static String withoutExtension(String value) { int dot = value.lastIndexOf('.'); return dot > 0 ? value.substring(0, dot) : value; }
    private int dp(float value) { return IdeTheme.dp(this, value); }
    private FrameLayout.LayoutParams fill() { return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }

    @Override protected void onPause() {
        runtimeView.setActive(false);
        // Manual Save is an explicit slot. Do not overwrite it with the current
        // machine state merely because the Activity is being backgrounded.
        editor.flushSave();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        billing.connect();
        if (runtimeView.getVisibility() == View.VISIBLE) runtimeView.setActive(true);
    }

    @Override protected void onSaveInstanceState(Bundle output) {
        output.putString(STATE_MODE, session.mode);
        output.putInt(STATE_SELECTION_FROM, session.selectionFrom);
        output.putInt(STATE_SELECTION_TO, session.selectionTo);
        output.putInt(STATE_SCROLL, session.scrollTop);
        super.onSaveInstanceState(output);
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        root.post(this::updateResponsiveLayout);
    }

    private void handleBack() {
        if (runtimeView.getVisibility() == View.VISIBLE) showEditor();
        else if (projectHome.getVisibility() == View.VISIBLE) finishAfterTransition();
        else if (problemsPanel.isExpanded()) problemsPanel.close();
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

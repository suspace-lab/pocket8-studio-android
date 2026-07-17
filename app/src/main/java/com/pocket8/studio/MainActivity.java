package com.pocket8.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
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
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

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
    private BillingManager billing;
    private ProjectStore.Project currentProject;
    private byte[] pendingExport;

    private LinearLayout root;
    private LinearLayout editorColumn;
    private ModeTabBar modeTabs;
    private FrameLayout editorFrame;
    private View fileTabs;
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
        root.setOnApplyWindowInsetsListener((view, insets) -> { applyRootInsets(insets); return insets; });
        root.addView(buildTopAppBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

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

        runtimeView = new RuntimeView(this, runtime, error -> {
            showEditor();
            editor.showRuntimeError(error);
            showMessage(error);
        });
        runtimeView.setVisibility(View.GONE);
        content.addView(runtimeView, fill());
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
        projectTitle.setText("Loading…");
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
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(8), dp(5));
        TextView main = pill("main.lua", true);
        main.setContentDescription("Current file main.lua");
        row.addView(main, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)));
        TextView add = pill("＋", false);
        add.setContentDescription("Add file");
        add.setOnClickListener(view -> showMessage("PICO-8 carts currently use one Lua source. Multi-file tabs are ready for a future preprocessor."));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(dp(44), dp(42));
        addParams.setMarginStart(dp(7));
        row.addView(add, addParams);
        scroll.addView(row, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return scroll;
    }

    private void selectMode(String mode) {
        if (!EditorSessionState.isMode(mode)) return;
        if (runtimeView.getVisibility() == View.VISIBLE) showEditor();
        session.mode = mode;
        modeTabs.setSelectedMode(mode);
        editor.setMode(mode);
        boolean code = "code".equals(mode);
        fileTabs.setVisibility(code ? View.VISIBLE : View.GONE);
        editorStatus.setVisibility(code ? View.VISIBLE : View.GONE);
        quickTools.setVisibility(code ? View.VISIBLE : View.GONE);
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
            case "modeChanged":
                if (EditorSessionState.isMode(data.optString("mode"))) session.mode = data.optString("mode");
                break;
            case "runStateChanged":
                setRunState(data.optString("state", "idle"));
                break;
            case "projectRenamed": {
                JSONObject project = data.optJSONObject("project");
                if (project != null && currentProject != null) projectTitle.setText(cartFilename(project.optString("name", currentProject.name)));
                break;
            }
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
            case "unsaved": saveStatus.setText("● Unsaved"); saveStatus.setTextColor(IdeTheme.WARNING); break;
            case "saving": saveStatus.setText("◌ Saving…"); saveStatus.setTextColor(IdeTheme.TEXT_SECONDARY); break;
            case "error": saveStatus.setText("● " + (message == null || message.isEmpty() ? "Problem" : "Problem")); saveStatus.setTextColor(IdeTheme.ERROR); break;
            default: saveStatus.setText("● Saved"); saveStatus.setTextColor(IdeTheme.SUCCESS); break;
        }
        saveStatus.setContentDescription(saveStatus.getText());
    }

    private void setRunState(String state) {
        boolean starting = "starting".equals(state);
        boolean running = "running".equals(state) || runtimeView != null && runtimeView.getVisibility() == View.VISIBLE;
        runProgress.setVisibility(starting ? View.VISIBLE : View.GONE);
        runLabel.setText(starting ? "Starting…" : running ? "■ Stop" : "▶ Run");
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
        editorColumn.setVisibility(View.GONE);
        modeTabs.setVisibility(View.GONE);
        runtimeView.setVisibility(View.VISIBLE);
        runtimeView.setActive(true);
        setRunState("running");
    }

    private void showEditor() {
        runtimeView.setActive(false);
        runtimeView.setVisibility(View.GONE);
        modeTabs.setVisibility(View.VISIBLE);
        editorColumn.setVisibility(View.VISIBLE);
        setRunState("idle");
        selectMode(session.mode);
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
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add("Projects…").setOnMenuItemClickListener(item -> { showProjectPicker(); return true; });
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
        advanced.add("Sprite flags").setOnMenuItemClickListener(item -> { selectMode("flags"); return true; });
        advanced.add("Cartridge label").setOnMenuItemClickListener(item -> { selectMode("label"); return true; });
        menu.add("Clear runtime save data…").setOnMenuItemClickListener(item -> { confirmClearRuntimeData(); return true; });
        menu.add("Pocket-8 Pro…").setOnMenuItemClickListener(item -> { showPro(); return true; });
        menu.add("About & licenses").setOnMenuItemClickListener(item -> { showAbout(); return true; });
        popup.show();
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
                selectMode("code");
            } catch (Exception error) { showMessage(error.getMessage()); }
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
        text.setText("Pocket-8 Studio\n\nUnofficial, local-first fantasy-console creator. Not affiliated with or endorsed by Lexaloffle Games.\n\n" + readNotices());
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
        host.setPadding(dp(20), dp(8), dp(20), 0);
        host.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(host)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(positive, null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                String value = input.getText().toString().trim();
                if (value.isEmpty()) { input.setError("Name is required"); return; }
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
        byte[] bytes = output.toByteArray();
        String name = displayName(uri);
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
        }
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
        if (quickTools != null) quickTools.setCompact(keyboardVisible || isCompactHeight());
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

    private boolean isCompactHeight() { return getResources().getConfiguration().screenHeightDp < 560; }

    private void applyRootInsets(WindowInsets insets) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
            systemTopInset = bars.top;
            systemBottomInset = bars.bottom;
            applyRootPadding(insets.isVisible(WindowInsets.Type.ime()),
                    Math.max(bars.bottom, ime.bottom));
        } else {
            systemTopInset = insets.getSystemWindowInsetTop();
            systemBottomInset = insets.getSystemWindowInsetBottom();
            applyRootPadding(false, systemBottomInset);
        }
    }

    private void applyRootPadding(boolean imeVisible, int bottomInset) {
        keyboardVisible = imeVisible;
        int bottom = imeVisible ? Math.max(systemBottomInset, bottomInset) : systemBottomInset;
        if (root.getPaddingTop() == systemTopInset && root.getPaddingBottom() == bottom) return;
        root.setPadding(0, systemTopInset, 0, bottom);
        if (quickTools != null) quickTools.setCompact(keyboardVisible || isCompactHeight());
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
        runtime.saveState();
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
        else if (problemsPanel.isExpanded()) problemsPanel.close();
        else finishAfterTransition();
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

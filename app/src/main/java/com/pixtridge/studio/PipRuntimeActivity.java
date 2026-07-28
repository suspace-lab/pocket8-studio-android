package com.pixtridge.studio;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/**
 * A playback-only activity so the editor activity remains resumed and editable
 * underneath the system Picture-in-Picture window.
 */
public final class PipRuntimeActivity extends Activity {
    static final String EXTRA_RUNTIME_ERROR = "pixtridge.pip.runtime_error";
    private static WeakReference<PipRuntimeActivity> active =
            new WeakReference<>(null);
    private static WeakReference<MainActivity> editorActivity =
            new WeakReference<>(null);

    private NativeRuntime runtime;
    private RuntimeView runtimeView;
    private long loadedRevision;
    private boolean started;
    private boolean released;
    private final long instanceId = nextInstanceId();
    private static long instanceSequence;

    enum Delivery { STARTED, RELOADED }

    private static synchronized long nextInstanceId() {
        return ++instanceSequence;
    }

    static Delivery showOrReload(Activity editor) {
        PipPlaybackSession.Snapshot snapshot = PipPlaybackSession.current();
        if (snapshot == null) throw new IllegalStateException("No compiled cartridge is available");
        if (editor instanceof MainActivity) {
            editorActivity = new WeakReference<>((MainActivity) editor);
        }
        PipRuntimeActivity running = active.get();
        if (running != null && running.canReload()) {
            running.runOnUiThread(() -> running.load(snapshot, true));
            return Delivery.RELOADED;
        }
        if (running != null) running.runOnUiThread(running::releaseAndFinish);
        editor.startActivity(new Intent(editor, PipRuntimeActivity.class));
        return Delivery.STARTED;
    }

    static void stopIfRunning() {
        PipRuntimeActivity running = active.get();
        if (running != null) running.runOnUiThread(running::releaseAndFinish);
    }

    static boolean isRunning() {
        PipRuntimeActivity running = active.get();
        return running != null && running.canReload();
    }

    static long loadedRevisionForTests() {
        PipRuntimeActivity running = active.get();
        return running == null ? 0 : running.loadedRevision;
    }

    static boolean isInPictureInPictureModeForTests() {
        PipRuntimeActivity running = active.get();
        return running != null && running.isInPictureInPictureMode();
    }

    static long instanceIdForTests() {
        PipRuntimeActivity running = active.get();
        return running == null ? 0 : running.instanceId;
    }

    static void closeForTests() {
        PipRuntimeActivity running = active.get();
        if (running != null) running.runOnUiThread(running::finish);
    }

    private boolean canReload() {
        return started && !released && !isFinishing() && !isDestroyed();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        runtime = new NativeRuntime();
        runtime.create(this);
        runtimeView = new RuntimeView(this, runtime, new RuntimeView.Listener() {
            @Override public void onRuntimeError(String message) {
                Intent editor = new Intent(PipRuntimeActivity.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(EXTRA_RUNTIME_ERROR, message);
                startActivity(editor);
                finish();
            }

            @Override public void onExit() { finish(); }
            @Override public void onMenu() {}
            @Override public boolean onSaveState() { return runtime.saveState(); }
            @Override public boolean onLoadState() { return runtime.loadState(); }
            @Override public void onScreenshot(Bitmap bitmap) { bitmap.recycle(); }
            @Override public void onRestart() { runtime.reset(); }
            @Override public void onControls() {}
        });
        runtimeView.setPictureInPicturePresentation(true);
        runtimeView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setContentView(runtimeView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        active = new WeakReference<>(this);

        PipPlaybackSession.Snapshot snapshot = PipPlaybackSession.current();
        if (snapshot == null) {
            Toast.makeText(this, "No cartridge is available for picture-in-picture",
                    Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        load(snapshot, false);
        runtimeView.post(this::enterPip);
    }

    private void load(PipPlaybackSession.Snapshot snapshot, boolean announce) {
        if (snapshot == null || snapshot.revision <= loadedRevision) return;
        try {
            runtimeView.setActive(false);
            if (Tic80Target.ID.equals(snapshot.targetId)) {
                runtime.loadTic80Cart(snapshot.cartridge, snapshot.projectId);
            } else {
                runtime.loadCart(snapshot.cartridge, snapshot.filename, snapshot.projectId);
            }
            runtimeView.setCartTitle(snapshot.projectName);
            loadedRevision = snapshot.revision;
            runtimeView.setActive(true);
            updatePipParams(snapshot);
            if (announce) Toast.makeText(this, "Picture-in-picture reloaded",
                    Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Toast.makeText(this, "PiP reload failed: " + error.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void releaseAndFinish() {
        releaseRuntime();
        clearActiveIfThis();
        finish();
    }

    private void releaseRuntime() {
        if (released) return;
        released = true;
        if (runtimeView != null) {
            runtimeView.setActive(false);
            runtimeView.destroy();
            runtimeView = null;
        }
        if (runtime != null) {
            runtime.destroy();
            runtime = null;
        }
    }

    private void clearActiveIfThis() {
        PipRuntimeActivity running = active.get();
        if (running == this) active.clear();
    }

    private void notifyEditorClosed() {
        MainActivity editor = editorActivity.get();
        if (editor != null) editor.onPipRuntimeClosed();
    }

    private void enterPip() {
        if (isFinishing() || isInPictureInPictureMode()) return;
        if (!getPackageManager().hasSystemFeature(
                PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, "Picture-in-picture is not supported on this device",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        PipPlaybackSession.Snapshot snapshot = PipPlaybackSession.current();
        if (snapshot != null) {
            try {
                enterPictureInPictureMode(buildPipParams(snapshot));
            } catch (IllegalStateException error) {
                Toast.makeText(this, "Could not enter picture-in-picture",
                        Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    private void updatePipParams(PipPlaybackSession.Snapshot snapshot) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setPictureInPictureParams(buildPipParams(snapshot));
        }
    }

    private PictureInPictureParams buildPipParams(PipPlaybackSession.Snapshot snapshot) {
        boolean tic = Tic80Target.ID.equals(snapshot.targetId);
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(tic ? new Rational(240, 136) : new Rational(1, 1));
        Rect source = new Rect();
        if (runtimeView.getGlobalVisibleRect(source) && !source.isEmpty()) {
            builder.setSourceRectHint(source);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(true).setSeamlessResizeEnabled(true);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            builder.setTitle(snapshot.projectName).setSubtitle("Pixtridge preview");
        }
        return builder.build();
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (runtimeView != null) runtimeView.setActive(true);
    }

    @Override protected void onStop() {
        started = false;
        if (runtimeView != null) runtimeView.setActive(false);
        if (!isChangingConfigurations() && !isInPictureInPictureMode()) {
            releaseRuntime();
            clearActiveIfThis();
            notifyEditorClosed();
            if (!isFinishing()) finish();
        }
        super.onStop();
    }

    @Override public void onPictureInPictureModeChanged(boolean inPictureInPictureMode,
            Configuration configuration) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, configuration);
        if (runtimeView != null) runtimeView.setPictureInPicturePresentation(true);
    }

    @Override protected void onDestroy() {
        started = false;
        boolean wasActive = active.get() == this;
        clearActiveIfThis();
        releaseRuntime();
        if (wasActive) notifyEditorClosed();
        super.onDestroy();
    }
}

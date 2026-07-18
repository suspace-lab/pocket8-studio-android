package com.pocket8.studio;

import android.content.Context;
import android.graphics.Bitmap;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

final class NativeRuntime {
    static {
        System.loadLibrary("fake08");
        System.loadLibrary("pocket8");
    }

    private boolean created;
    private Context context;
    private String identity;
    private String cartHash;

    private static String safeIdentity(String requestedIdentity) {
        return requestedIdentity != null && requestedIdentity.matches("(?:[a-fA-F0-9-]{36}|import-[a-fA-F0-9-]+)")
                ? requestedIdentity : "temporary";
    }

    synchronized void create(Context context) {
        this.context = context.getApplicationContext();
    }

    private void createFor(String requestedIdentity) {
        if (context == null) throw new IllegalStateException("Runtime context is not initialized");
        String safe = safeIdentity(requestedIdentity);
        if (created && safe.equals(identity)) return;
        if (created) {
            nativeDestroy();
            created = false;
        }
        File save = new File(context.getFilesDir(), "runtime/projects/" + safe + "/cdata");
        File system = new File(context.getFilesDir(), "runtime/system");
        if (!save.mkdirs() && !save.isDirectory()) throw new IllegalStateException("Cannot create save directory");
        if (!system.mkdirs() && !system.isDirectory()) throw new IllegalStateException("Cannot create system directory");
        nativeCreate(save.getAbsolutePath(), system.getAbsolutePath());
        created = true;
        identity = safe;
    }

    synchronized void loadCart(byte[] cart, String filename, String projectIdentity) {
        createFor(projectIdentity);
        cartHash = Integer.toHexString(Arrays.hashCode(cart));
        nativeLoadCart(cart, filename);
        // The editor's Run action is always a cold start of the source currently
        // on screen. Restoring a prior machine snapshot here can silently replace
        // that cart with FAKE-08's BIOS (for example after a runtime error).
    }

    synchronized int runFrame(Bitmap target, short[] audio, int buttons) {
        return nativeRunFrame(target, audio, buttons);
    }

    synchronized void reset() {
        nativeReset();
    }

    synchronized byte[] extractResources() {
        if (!created) throw new IllegalStateException("Runtime is not initialized");
        byte[] resources = nativeExtractResources();
        if (resources == null || resources.length != 0x4300) throw new IllegalStateException("Could not extract cartridge resources");
        return resources;
    }

    synchronized String getLastError() {
        return created ? nativeGetLastError() : "";
    }

    synchronized boolean saveState() {
        if (!created || identity == null) return false;
        byte[] state = nativeSerialize();
        if (state == null || state.length == 0) return false;
        File target = stateFile();
        if (target == null) return false;
        File temporary = new File(target.getParentFile(), "state.tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(state);
            output.getFD().sync();
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            File[] obsolete = target.getParentFile().listFiles((dir, name) -> name.startsWith("state-") && name.endsWith(".bin") && !name.equals(target.getName()));
            if (obsolete != null) for (File file : obsolete) file.delete();
            return true;
        } catch (Exception ignored) {
            temporary.delete();
            return false;
        }
    }

    synchronized boolean loadState() {
        if (!created || identity == null) return false;
        File target = stateFile();
        if (target == null || !target.isFile()) return false;
        try {
            byte[] state = Files.readAllBytes(target.toPath());
            return state.length > 0 && nativeUnserialize(state);
        } catch (Exception ignored) {
            return false;
        }
    }

    synchronized void clearProjectData(String projectIdentity) {
        if (context == null) throw new IllegalStateException("Runtime context is not initialized");
        String safe = safeIdentity(projectIdentity);
        if (safe.equals(identity) && created) {
            nativeDestroy();
            created = false;
            identity = null;
            cartHash = null;
        }
        deleteTree(new File(context.getFilesDir(), "runtime/projects/" + safe));
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        if (!file.delete() && file.exists()) throw new IllegalStateException("Could not clear runtime data");
    }

    private File stateFile() {
        if (context == null || identity == null || cartHash == null) return null;
        File directory = new File(context.getFilesDir(), "runtime/projects/" + identity);
        if (!directory.mkdirs() && !directory.isDirectory()) return null;
        return new File(directory, "state-" + cartHash + ".bin");
    }

    synchronized void destroy() {
        if (!created) return;
        nativeDestroy();
        created = false;
        identity = null;
        cartHash = null;
    }

    private static native void nativeCreate(String saveDirectory, String systemDirectory);
    private static native void nativeLoadCart(byte[] cart, String filename);
    private static native int nativeRunFrame(Bitmap target, short[] audio, int buttons);
    private static native void nativeReset();
    private static native byte[] nativeSerialize();
    private static native boolean nativeUnserialize(byte[] state);
    private static native byte[] nativeExtractResources();
    private static native String nativeGetLastError();
    private static native void nativeDestroy();
}

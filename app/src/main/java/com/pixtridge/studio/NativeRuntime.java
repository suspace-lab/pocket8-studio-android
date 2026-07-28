package com.pixtridge.studio;

import android.content.Context;
import android.graphics.Bitmap;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class NativeRuntime {
    static {
        System.loadLibrary("fake08");
        System.loadLibrary("pixtridge");
        System.loadLibrary("tic80runtime");
    }

    private enum Backend { PICO8, TIC80 }
    private boolean created;
    private Context context;
    private String identity;
    private String cartHash;
    private Backend backend = Backend.PICO8;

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
        if (backend == Backend.TIC80) nativeTic80Destroy();
        backend = Backend.PICO8;
        createFor(projectIdentity);
        cartHash = Integer.toHexString(Arrays.hashCode(cart));
        nativeLoadCart(cart, filename);
        // The editor's Run action is always a cold start of the source currently
        // on screen. Restoring a prior machine snapshot here can silently replace
        // that cart with FAKE-08's BIOS (for example after a runtime error).
    }

    synchronized void loadTic80Cart(byte[] cart, String projectIdentity) {
        if (created) {
            nativeDestroy();
            created = false;
        }
        identity = safeIdentity(projectIdentity);
        cartHash = Integer.toHexString(Arrays.hashCode(cart));
        nativeTic80Load(cart);
        backend = Backend.TIC80;
    }

    synchronized int runFrame(Bitmap target, short[] audio, int buttons) {
        return backend == Backend.TIC80
                ? nativeTic80RunFrame(target, audio, buttons)
                : nativeRunFrame(target, audio, buttons);
    }

    synchronized void reset() {
        if (backend == Backend.TIC80) nativeTic80Reset(); else nativeReset();
    }

    synchronized int frameWidth() { return backend == Backend.TIC80 ? 240 : 128; }
    synchronized int frameHeight() { return backend == Backend.TIC80 ? 136 : 128; }

    synchronized byte[] extractResources() {
        if (!created) throw new IllegalStateException("Runtime is not initialized");
        byte[] resources = nativeExtractResources();
        if (resources == null || resources.length != 0x4300) throw new IllegalStateException("Could not extract cartridge resources");
        return resources;
    }

    synchronized String extractLuaSource() {
        if (!created) throw new IllegalStateException("Runtime is not initialized");
        byte[] source = nativeExtractLua();
        if (source == null) throw new IllegalStateException("Could not extract cartridge Lua");
        return new String(source, StandardCharsets.UTF_8);
    }

    synchronized String getLastError() {
        return backend == Backend.TIC80 ? nativeTic80GetLastError()
                : created ? nativeGetLastError() : "";
    }

    synchronized boolean saveState() {
        if (backend == Backend.TIC80) return false;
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
        if (backend == Backend.TIC80) return false;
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
        if (backend == Backend.TIC80 && safe.equals(identity)) {
            nativeTic80Destroy();
            backend = Backend.PICO8;
            identity = null;
            cartHash = null;
        }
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
        if (backend == Backend.TIC80) nativeTic80Destroy();
        if (created) nativeDestroy();
        created = false;
        backend = Backend.PICO8;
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
    private static native byte[] nativeExtractLua();
    private static native String nativeGetLastError();
    private static native void nativeDestroy();
    private static native void nativeTic80Load(byte[] cart);
    private static native int nativeTic80RunFrame(Bitmap target, short[] audio, int buttons);
    private static native void nativeTic80Reset();
    private static native String nativeTic80GetLastError();
    private static native void nativeTic80Destroy();
}

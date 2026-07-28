package com.pixtridge.studio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

@RunWith(AndroidJUnit4.class)
public final class ProjectImportCompileRoundTripTest {
    private Context context;
    private Context testContext;
    private File directory;
    private NativeRuntime runtime;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        testContext = InstrumentationRegistry.getInstrumentation().getContext();
        directory = new File(context.getCacheDir(), "import-compile-roundtrip-" + UUID.randomUUID());
        assertTrue(directory.mkdirs());
    }

    @After public void tearDown() throws Exception {
        if (runtime != null) runtime.destroy();
        deleteRecursively(directory);
    }

    @Test public void p8ImportThenCompileIsSemanticallyReversible() throws Exception {
        byte[] importedBytes = readAsset("carts/leaptower.p8");
        String importedSource = new String(importedBytes, StandardCharsets.UTF_8);
        ProjectStore store = new ProjectStore(directory, importedSource);

        ProjectStore.Project project = store.create(
                ProjectImportNames.projectName("leaptower.p8"), importedSource);
        assertEquals("leaptower", project.name);
        assertFalse(project.toEditorJson().has("source"));

        Pico8ProjectCompiler.Build build = new Pico8ProjectCompiler().compile(project);

        assertEquals("leaptower.p8", build.filename);
        String compiledSource = new String(build.cartridge, StandardCharsets.UTF_8);
        AudioResources expectedAudio = new Pico8AudioAdapter().importAudio(importedSource);
        AudioResources actualAudio = new Pico8AudioAdapter().importAudio(compiledSource);
        assertEquals(expectedAudio.toJson().toString(), actualAudio.toJson().toString());

        P8ProjectCodec.Document expected = P8ProjectCodec.parse(importedSource);
        P8ProjectCodec.Document actual = P8ProjectCodec.parse(compiledSource);
        assertEquals(expected.header, actual.header);
        assertEquals(expected.order, actual.order);
        for (String section : expected.sections.keySet()) {
            if (!"sfx".equals(section) && !"music".equals(section)) {
                assertEquals("section " + section,
                        expected.section(section), actual.section(section));
            }
        }
    }

    @Test public void p8PngImportThenCompilePreservesEveryRecoverableResourceByte()
            throws Exception {
        assertPngRoundTrip("carts/cartparsetest.p8.png", "game.p8.png");
    }

    @Test public void legacyCompressedP8PngAlsoPreservesLuaAndResources() throws Exception {
        assertPngRoundTrip("carts/test_legacypng_cart.p8.png", "legacy.p8.png");
    }

    private void assertPngRoundTrip(String asset, String importedName) throws Exception {
        byte[] importedPng = readAsset(testContext, asset);
        runtime = new NativeRuntime();
        runtime.create(context);
        runtime.loadCart(importedPng, importedName, UUID.randomUUID().toString());
        byte[] resourcesBefore = runtime.extractResources();
        String luaBefore = withoutFinalNewlines(runtime.extractLuaSource());

        String importedSource = P8ResourceSource.fromMemory(
                resourcesBefore, luaBefore);
        ProjectStore store = new ProjectStore(directory, importedSource);
        ProjectStore.Project project = store.create(
                ProjectImportNames.projectName(importedName), importedSource);
        assertEquals(ProjectImportNames.projectName(importedName), project.name);
        assertFalse(project.toEditorJson().has("source"));

        Pico8ProjectCompiler.Build build = new Pico8ProjectCompiler().compile(project);
        assertEquals(project.name + ".p8", build.filename);
        runtime.loadCart(build.cartridge, build.filename, UUID.randomUUID().toString());
        byte[] resourcesAfter = runtime.extractResources();

        assertEquals(0x4300, resourcesBefore.length);
        assertArrayEquals(resourcesBefore, resourcesAfter);
        String compiled = new String(build.cartridge, StandardCharsets.UTF_8);
        assertEquals(luaBefore, P8ProjectCodec.parse(compiled).section("lua"));
        assertEquals(luaBefore, withoutFinalNewlines(runtime.extractLuaSource()));
    }

    private static String withoutFinalNewlines(String value) {
        return value.replace("\r\n", "\n").replace('\r', '\n').replaceFirst("\\n+$", "");
    }

    private byte[] readAsset(String path) throws Exception {
        return readAsset(context, path);
    }

    private static byte[] readAsset(Context owner, String path) throws Exception {
        try (InputStream input = owner.getAssets().open(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }

    private static void deleteRecursively(File file) throws Exception {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        Files.deleteIfExists(file.toPath());
    }
}

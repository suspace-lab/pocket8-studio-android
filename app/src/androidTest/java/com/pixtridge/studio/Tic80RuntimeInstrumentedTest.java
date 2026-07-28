package com.pixtridge.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class Tic80RuntimeInstrumentedTest {
    @Test public void officialCoreLoadsAndRunsDefaultLuaCartridge() {
        Context context = ApplicationProvider.getApplicationContext();
        NativeRuntime runtime = new NativeRuntime();
        runtime.create(context);
        try {
            byte[] cartridge = Tic80Cartridge.defaultLua(Tic80Target.DEFAULT_CODE).encode();
            runtime.loadTic80Cart(cartridge, "temporary");

            Bitmap frame = Bitmap.createBitmap(240, 136, Bitmap.Config.RGB_565);
            short[] audio = new short[4096];
            int samples = 0;
            for (int tick = 0; tick < 4; tick++) {
                samples = runtime.runFrame(frame, audio, tick == 1 ? 1 << 3 : 0);
                assertTrue("TIC-80 returned an invalid audio sample count", samples >= 0);
                assertTrue("TIC-80 returned too many audio samples", samples <= audio.length / 2);
                assertEquals("", runtime.getLastError());
            }

            assertEquals(240, runtime.frameWidth());
            assertEquals(136, runtime.frameHeight());
            assertTrue("TIC-80 frame stayed blank", containsNonBlackPixel(frame));
        } finally {
            runtime.destroy();
        }
    }

    @Test public void standardFixtureRoundTripsSemanticallyAndRunsInOfficialCore()
            throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        byte[] fixture;
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("tic80/minimal-lua.tic.b64")) {
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            byte[] buffer = new byte[256];
            for (int read; (read = input.read(buffer)) >= 0; ) text.write(buffer, 0, read);
            fixture = Base64.getDecoder().decode(
                    text.toString(StandardCharsets.US_ASCII.name()).trim());
        }

        Tic80Target.Imported imported = Tic80Target.importCartridge(fixture);
        ProjectStore.Project project = new ProjectStore.Project(
                "fixture", "fixture", imported.source, 1L, 1L, false, null,
                imported.files, Tic80Target.ID, "src/main.lua");
        CompileResult build = new Tic80Target().compile(project);
        assertTrue(build.succeeded());
        Tic80Cartridge compiled = Tic80Cartridge.parse(build.cartridge);
        assertEquals(Tic80Cartridge.parse(fixture).code(), compiled.code());
        AudioResources compiledAudio = new Tic80AudioAdapter().importAudio(
                Tic80Target.serialize(compiled));
        assertEquals(project.audio.toJson().toString(), compiledAudio.toJson().toString());

        NativeRuntime runtime = new NativeRuntime();
        runtime.create(context);
        try {
            runtime.loadTic80Cart(build.cartridge, "temporary");
            Bitmap frame = Bitmap.createBitmap(240, 136, Bitmap.Config.RGB_565);
            assertTrue(runtime.runFrame(frame, new short[4096], 0) >= 0);
            assertEquals("", runtime.getLastError());
            assertTrue(containsNonBlackPixel(frame));
        } finally {
            runtime.destroy();
        }
    }

    @Test public void runawayLuaFrameIsInterruptedByInstructionHook() {
        Context context = ApplicationProvider.getApplicationContext();
        NativeRuntime runtime = new NativeRuntime();
        runtime.create(context);
        try {
            byte[] cart = Tic80Cartridge.defaultLua(
                    "function TIC()\n while true do end\nend").encode();
            runtime.loadTic80Cart(cart, "temporary");
            Bitmap frame = Bitmap.createBitmap(240, 136, Bitmap.Config.RGB_565);
            long started = SystemClock.uptimeMillis();
            runtime.runFrame(frame, new short[4096], 0);
            long elapsed = SystemClock.uptimeMillis() - started;

            assertTrue("Runaway Lua frame was not interrupted: " + elapsed + " ms",
                    elapsed < 2_000);
            assertTrue(runtime.getLastError().contains("execution timeout"));
        } finally {
            runtime.destroy();
        }
    }

    @Test public void compiledAudioIrSfxAndMusicProducePcmAndReleaseCleanly()
            throws Exception {
        AudioResources defaults = new Tic80AudioAdapter().createDefault();
        JSONObject sound = AudioResources.bank(defaults.sfx, 0)
                .getJSONArray("sounds").getJSONObject(0);
        sound.put("baseNote", 48);
        JSONObject lanes = sound.getJSONObject("lanes");
        fill(lanes.getJSONObject("waveform").getJSONArray("values"), 0);
        fill(lanes.getJSONObject("volume").getJSONArray("values"), 15);
        fill(lanes.getJSONObject("chord").getJSONArray("values"), 0);
        fill(lanes.getJSONObject("finePitch").getJSONArray("values"), 0);

        JSONObject musicBank = AudioResources.bank(defaults.music, 0);
        JSONArray rows = musicBank.getJSONArray("patterns").getJSONObject(0)
                .getJSONArray("rows");
        rows.getJSONObject(0).put("note", 48).put("sfx", 0);
        rows.getJSONObject(8).put("note", "off").put("sfx", 0);
        JSONObject sequence = musicBank.getJSONArray("sequences").getJSONObject(0);
        sequence.put("rows", 16);
        sequence.getJSONArray("frames").getJSONObject(0)
                .getJSONArray("channels").put(0,
                        new JSONObject().put("kind", "pattern").put("id", 0)
                                .put("enabled", true));
        AudioResources audio = new AudioResources(defaults.sfx, defaults.music);

        assertProducesPcm(compileAudioCart(
                "local started=false\n"
                        + "function TIC()\n"
                        + " if not started then sfx(0,48,30,0,15,0) started=true end\n"
                        + " cls(1)\n"
                        + "end", audio), "SFX");
        assertProducesPcm(compileAudioCart(
                "local started=false\n"
                        + "function TIC()\n"
                        + " if not started then music(0,0,0,false) started=true end\n"
                        + " cls(2)\n"
                        + "end", audio), "music");
    }

    private static byte[] compileAudioCart(String code, AudioResources audio) {
        String carrier = Tic80Target.serialize(Tic80Cartridge.defaultLua(code));
        ProjectStore.Project project = new ProjectStore.Project(
                "audio-runtime", "audio runtime", carrier, 1L, 1L,
                false, null,
                Collections.singletonList(new ProjectStore.ProjectFile("main.lua", code)),
                Tic80Target.ID, "src/main.lua", audio);
        CompileResult build = new Tic80Target().compile(project);
        assertTrue(build.diagnostics.toString(), build.succeeded());
        return build.cartridge;
    }

    private static void assertProducesPcm(byte[] cartridge, String label) {
        Context context = ApplicationProvider.getApplicationContext();
        NativeRuntime runtime = new NativeRuntime();
        runtime.create(context);
        try {
            runtime.loadTic80Cart(cartridge, "audio-" + label);
            Bitmap frame = Bitmap.createBitmap(240, 136, Bitmap.Config.RGB_565);
            short[] audio = new short[4096];
            boolean nonZeroPcm = false;
            int framesWithSamples = 0;
            for (int tick = 0; tick < 120; tick++) {
                Arrays.fill(audio, (short)0);
                int count = runtime.runFrame(frame, audio, 0);
                if (count > 0) framesWithSamples++;
                for (int index = 0; index < count; index++) {
                    if (audio[index] != 0) {
                        nonZeroPcm = true;
                        break;
                    }
                }
                assertEquals("", runtime.getLastError());
            }
            assertTrue(label + " produced no audio buffers", framesWithSamples > 0);
            assertTrue(label + " produced only silent PCM", nonZeroPcm);
        } finally {
            runtime.destroy();
        }
    }

    private static void fill(JSONArray values, int value) throws Exception {
        for (int index = 0; index < values.length(); index++) values.put(index, value);
    }

    private static boolean containsNonBlackPixel(Bitmap frame) {
        int[] pixels = new int[frame.getWidth() * frame.getHeight()];
        frame.getPixels(pixels, 0, frame.getWidth(), 0, 0,
                frame.getWidth(), frame.getHeight());
        for (int pixel : pixels) if ((pixel & 0x00ffffff) != 0) return true;
        return false;
    }
}

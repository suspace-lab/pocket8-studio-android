package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class AudioResourcesTest {
    @Test public void strictSchemaRejectsUnknownFieldsButKeepsNamespacedExtensions()
            throws Exception {
        AudioResources defaults = new Pico8AudioAdapter().createDefault();
        JSONObject sfx = AudioResources.deepCopy(defaults.sfx);
        sfx.put("extensions", new JSONObject().put("example.future",
                new JSONObject().put("value", 7)));
        AudioResources accepted = new AudioResources(sfx, defaults.music);
        assertEquals(7, accepted.sfx.getJSONObject("extensions")
                .getJSONObject("example.future").getInt("value"));
        assertEquals(accepted.toJson().toString(),
                new AudioResources(new JSONObject(sfx.toString()),
                        new JSONObject(defaults.music.toString())).toJson().toString());

        JSONObject portableSfx = AudioResources.deepCopy(defaults.sfx);
        JSONObject portableSound = AudioResources.bank(portableSfx, 0)
                .getJSONArray("sounds").getJSONObject(0);
        portableSound.remove("baseNote");
        portableSound.remove("stereo");
        portableSound.remove("reverseChord");
        portableSound.remove("pitchScale");
        portableSound.remove("playbackLoop");
        portableSound.getJSONObject("lanes").getJSONObject("volume").remove("loop");
        new AudioResources(portableSfx, defaults.music);

        sfx.put("unexpected", true);
        try {
            new AudioResources(sfx, defaults.music);
            fail("unknown root properties must be rejected");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage().contains("unexpected"));
        }

        JSONObject invalidLaneSfx = AudioResources.deepCopy(defaults.sfx);
        JSONObject sound = AudioResources.bank(invalidLaneSfx, 0)
                .getJSONArray("sounds").getJSONObject(0);
        sound.getJSONObject("lanes").getJSONObject("volume").put("raw", 1);
        try {
            new AudioResources(invalidLaneSfx, defaults.music);
            fail("unknown lane properties must be rejected");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage().contains("/raw"));
        }
    }

    @Test public void pico8RoundTripPreservesAllSemanticAudioAndIsDeterministic()
            throws Exception {
        Pico8AudioAdapter adapter = new Pico8AudioAdapter();
        Pico8CompatibleTarget target = new Pico8CompatibleTarget(
                "pico-8 cartridge\nversion 42\n__lua__\n__sfx__\n__music__\n");
        String carrier = target.defaultProjectSource();
        AudioResources audio = adapter.importAudio(carrier);
        JSONObject sound = AudioResources.bank(audio.sfx, 0)
                .getJSONArray("sounds").getJSONObject(63);
        sound.put("stepRate", AudioResources.rate(22_050, 183 * 9));
        sound.put("playbackLoop", AudioResources.loop(5, 19));
        JSONObject lanes = sound.getJSONObject("lanes");
        lanes.getJSONObject("note").getJSONArray("values").put(31, 63);
        lanes.getJSONObject("waveform").getJSONArray("values").put(31, 15);
        lanes.getJSONObject("volume").getJSONArray("values").put(31, 7);
        lanes.getJSONObject("effect").getJSONArray("values").put(31, 7);
        JSONObject frame = AudioResources.bank(audio.music, 0)
                .getJSONArray("sequences").getJSONObject(0)
                .getJSONArray("frames").getJSONObject(63);
        frame.getJSONArray("channels").put(3,
                new JSONObject().put("kind", "sfx").put("id", 63).put("enabled", true));
        frame.getJSONObject("flow").put("loopStart", true).put("stop", true);
        AudioResources edited = new AudioResources(audio.sfx, audio.music);
        String before = edited.toJson().toString();

        String first = adapter.compileIntoCarrier(carrier, edited);
        String second = adapter.compileIntoCarrier(carrier, edited);
        assertEquals(first, second);
        assertEquals(before, edited.toJson().toString());

        AudioResources decoded = adapter.importAudio(first);
        JSONObject decodedSound = AudioResources.bank(decoded.sfx, 0)
                .getJSONArray("sounds").getJSONObject(63);
        assertEquals(63, decodedSound.getJSONObject("lanes").getJSONObject("note")
                .getJSONArray("values").getInt(31));
        assertEquals(15, decodedSound.getJSONObject("lanes").getJSONObject("waveform")
                .getJSONArray("values").getInt(31));
        assertEquals(19, decodedSound.getJSONObject("playbackLoop").getInt("length"));
        JSONObject decodedFrame = AudioResources.bank(decoded.music, 0)
                .getJSONArray("sequences").getJSONObject(0)
                .getJSONArray("frames").getJSONObject(63);
        assertEquals(63, decodedFrame.getJSONArray("channels").getJSONObject(3).getInt("id"));
        assertTrue(decodedFrame.getJSONObject("flow").getBoolean("stop"));
    }

    @Test public void tic80RoundTripCoversNativeSfxTrackerCommandsAndReservedCarrierData()
            throws Exception {
        Tic80AudioAdapter adapter = new Tic80AudioAdapter();
        Tic80Cartridge base = Tic80Cartridge.defaultLua("function TIC() end");
        byte[] samples = new byte[64 * 66 + 3];
        samples[samples.length - 3] = 11;
        samples[samples.length - 2] = 22;
        samples[samples.length - 1] = 33;
        List<Tic80Cartridge.Chunk> chunks = new ArrayList<>(base.chunks());
        chunks.add(new Tic80Cartridge.Chunk(Tic80Cartridge.CHUNK_SAMPLES, 0, 91, samples));
        String carrier = Tic80Target.serialize(new Tic80Cartridge(chunks));
        AudioResources audio = adapter.importAudio(carrier);

        JSONObject sound = AudioResources.bank(audio.sfx, 0)
                .getJSONArray("sounds").getJSONObject(63);
        sound.put("stepRate", AudioResources.rate(120, 1))
                .put("baseNote", 95)
                .put("stereo", new JSONObject().put("left", false).put("right", true))
                .put("reverseChord", true).put("pitchScale", 16);
        JSONObject lanes = sound.getJSONObject("lanes");
        lanes.getJSONObject("waveform").getJSONArray("values").put(29, 15);
        lanes.getJSONObject("volume").getJSONArray("values").put(29, 15);
        lanes.getJSONObject("chord").getJSONArray("values").put(29, 15);
        lanes.getJSONObject("finePitch").getJSONArray("values").put(29, -8);
        lanes.getJSONObject("waveform").put("loop", AudioResources.loop(1, 15));
        lanes.getJSONObject("volume").put("loop", AudioResources.loop(2, 14));
        lanes.getJSONObject("chord").put("loop", AudioResources.loop(3, 13));
        lanes.getJSONObject("finePitch").put("loop", AudioResources.loop(4, 12));

        JSONObject musicBank = AudioResources.bank(audio.music, 0);
        JSONArray rows = musicBank.getJSONArray("patterns").getJSONObject(59)
                .getJSONArray("rows");
        String[] commands = {"none", "volume", "chord", "jump", "slide", "pitch",
                "vibrato", "delay"};
        for (int index = 0; index < commands.length; index++) {
            rows.getJSONObject(index).put("note", index == 1 ? "off" : 84 + index)
                    .put("sfx", 63).put("command", commands[index])
                    .put("param1", index).put("param2", 15 - index);
        }
        JSONObject track = musicBank.getJSONArray("sequences").getJSONObject(7);
        track.put("tempo", 255).put("speed", 31).put("rows", 64);
        track.getJSONArray("frames").getJSONObject(15).getJSONArray("channels").put(3,
                new JSONObject().put("kind", "pattern").put("id", 59)
                        .put("enabled", true));
        AudioResources edited = new AudioResources(audio.sfx, audio.music);
        String before = edited.toJson().toString();

        String compiled = adapter.compileIntoCarrier(carrier, edited);
        assertEquals(before, edited.toJson().toString());
        AudioResources decoded = adapter.importAudio(compiled);
        JSONObject decodedSound = AudioResources.bank(decoded.sfx, 0)
                .getJSONArray("sounds").getJSONObject(63);
        assertEquals(95, decodedSound.getInt("baseNote"));
        assertFalse(decodedSound.getJSONObject("stereo").getBoolean("left"));
        assertTrue(decodedSound.getBoolean("reverseChord"));
        assertEquals(-8, decodedSound.getJSONObject("lanes").getJSONObject("finePitch")
                .getJSONArray("values").getInt(29));
        assertEquals(12, decodedSound.getJSONObject("lanes").getJSONObject("finePitch")
                .getJSONObject("loop").getInt("length"));
        JSONArray decodedRows = AudioResources.bank(decoded.music, 0)
                .getJSONArray("patterns").getJSONObject(59).getJSONArray("rows");
        for (int index = 0; index < commands.length; index++) {
            assertEquals(commands[index], decodedRows.getJSONObject(index).getString("command"));
        }
        JSONObject decodedTrack = AudioResources.bank(decoded.music, 0)
                .getJSONArray("sequences").getJSONObject(7);
        assertEquals(59, decodedTrack.getJSONArray("frames").getJSONObject(15)
                .getJSONArray("channels").getJSONObject(3).getInt("id"));

        Tic80Cartridge compiledCart = Tic80Target.deserialize(compiled);
        Tic80Cartridge.Chunk compiledSamples = findChunk(compiledCart,
                Tic80Cartridge.CHUNK_SAMPLES, 0);
        assertEquals(91, compiledSamples.temp);
        assertEquals(11, compiledSamples.data[compiledSamples.data.length - 3]);
        assertEquals(22, compiledSamples.data[compiledSamples.data.length - 2]);
        assertEquals(33, compiledSamples.data[compiledSamples.data.length - 1]);
    }

    @Test public void unrepresentableRatesReturnPathAwareDiagnostics() throws Exception {
        AudioResources defaults = new Tic80AudioAdapter().createDefault();
        JSONObject sound = AudioResources.bank(defaults.sfx, 0)
                .getJSONArray("sounds").getJSONObject(4);
        sound.put("stepRate", AudioResources.rate(17, 3));
        AudioResources edited = new AudioResources(defaults.sfx, defaults.music);
        List<Diagnostic> diagnostics = new Tic80AudioAdapter().validate(edited);
        assertTrue(diagnostics.toString(), diagnostics.stream().anyMatch(item ->
                "audio.rate.unrepresentable".equals(item.code)
                        && item.file.contains("/sound/4")));
    }

    @Test public void tic80AuthoringLoweringReportsUnsupportedEffectsFlowAndProjectedPatterns()
            throws Exception {
        AudioResources defaults = new Tic80AudioAdapter().createDefault();
        JSONObject sound = AudioResources.bank(defaults.sfx, 0)
                .getJSONArray("sounds").getJSONObject(0);
        sound.getJSONObject("lanes").put("effect", AudioResources.lane(
                "effect-index", AudioResources.integers(30, 0), null));
        sound.getJSONObject("lanes").getJSONObject("effect")
                .getJSONArray("values").put(3, 2);
        JSONObject musicBank = AudioResources.bank(defaults.music, 0);
        musicBank.getJSONArray("sequences").getJSONObject(0)
                .getJSONArray("frames").getJSONObject(0)
                .getJSONObject("flow").put("stop", true);
        JSONArray rows = musicBank.getJSONArray("patterns").getJSONObject(0)
                .getJSONArray("rows");
        rows.getJSONObject(1).put("note", 48).put("sfx", 0);

        List<Diagnostic> diagnostics = new Tic80AudioAdapter().validate(
                new AudioResources(defaults.sfx, defaults.music));
        assertTrue(diagnostics.toString(), diagnostics.stream().anyMatch(item ->
                "tic80.sfx.effect.unrepresentable".equals(item.code)
                        && item.severity == Diagnostic.Severity.ERROR));
        assertTrue(diagnostics.toString(), diagnostics.stream().anyMatch(item ->
                "tic80.music.flow.unrepresentable".equals(item.code)
                        && item.severity == Diagnostic.Severity.ERROR));
        assertTrue(diagnostics.toString(), diagnostics.stream().anyMatch(item ->
                "tic80.music.import.projection".equals(item.code)
                        && item.severity == Diagnostic.Severity.WARNING));
    }

    private static Tic80Cartridge.Chunk findChunk(Tic80Cartridge cartridge, int type,
            int bank) {
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (chunk.type == type && chunk.bank == bank) return chunk;
        }
        throw new AssertionError("missing chunk");
    }
}

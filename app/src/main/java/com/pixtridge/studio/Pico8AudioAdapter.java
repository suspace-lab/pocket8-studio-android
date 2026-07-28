package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Pico8AudioAdapter implements AudioTargetAdapter {
    private static final int SFX_COUNT = 64;
    private static final int TICKS = 32;
    private static final int MUSIC_FRAMES = 64;
    private static final long PICO_CLOCK = 22_050;
    private static final long PICO_STEP_SAMPLES = 183;

    @Override public String targetId() { return Pico8CompatibleTarget.ID; }

    @Override public AudioResources createDefault() throws JSONException {
        return decode(P8ProjectCodec.parse(""));
    }

    @Override public AudioResources importAudio(String carrier) throws JSONException {
        return decode(P8ProjectCodec.parse(carrier));
    }

    private AudioResources decode(P8ProjectCodec.Document document) throws JSONException {
        String[] sfxLines = lines(document.section("sfx"), SFX_COUNT);
        JSONArray sounds = new JSONArray();
        for (int id = 0; id < SFX_COUNT; id++) sounds.put(decodeSound(id, sfxLines[id]));
        JSONObject sfxBank = new JSONObject().put("id", 0).put("waveforms", new JSONArray())
                .put("sounds", sounds);
        JSONObject sfx = AudioResources.sfxDocument(targetId(), "42",
                new JSONArray().put(sfxBank));

        String[] musicLines = lines(document.section("music"), MUSIC_FRAMES);
        JSONArray frames = new JSONArray();
        for (int id = 0; id < MUSIC_FRAMES; id++) frames.put(decodeFrame(id, musicLines[id]));
        JSONObject sequence = new JSONObject().put("id", 0).put("tempo", 120)
                .put("speed", 1).put("rows", 32).put("frames", frames);
        JSONObject musicBank = new JSONObject().put("id", 0).put("patterns", new JSONArray())
                .put("sequences", new JSONArray().put(sequence));
        JSONObject music = AudioResources.musicDocument(targetId(), "42",
                new JSONArray().put(musicBank));
        return new AudioResources(sfx, music);
    }

    @Override public List<Diagnostic> validate(AudioResources audio) {
        List<Diagnostic> result = new ArrayList<>(
                AudioResources.validateForTarget(audio, targetId()));
        if (!result.isEmpty()) return result;
        try {
            JSONObject sfxBank = AudioResources.bank(audio.sfx, 0);
            JSONObject musicBank = AudioResources.bank(audio.music, 0);
            if (sfxBank == null || musicBank == null) {
                result.add(AudioResources.error("audio.bank.required",
                        "PICO-8 audio requires bank 0.", "audio"));
                return result;
            }
            JSONArray sounds = sfxBank.getJSONArray("sounds");
            if (sounds.length() > SFX_COUNT) {
                result.add(AudioResources.error("pico8.sfx.capacity",
                        "PICO-8 supports 64 sound effects.", "audio/sfx.json"));
            }
            for (int index = 0; index < sounds.length(); index++) {
                validateSound(sounds.getJSONObject(index), result);
            }
            JSONArray sequences = musicBank.getJSONArray("sequences");
            if (sequences.length() != 1 || sequences.getJSONObject(0)
                    .getJSONArray("frames").length() > MUSIC_FRAMES) {
                result.add(AudioResources.error("pico8.music.capacity",
                        "PICO-8 music requires one sequence with at most 64 frames.",
                        "audio/music.json"));
            } else {
                JSONArray frames = sequences.getJSONObject(0).getJSONArray("frames");
                for (int frameIndex = 0; frameIndex < frames.length(); frameIndex++) {
                    JSONObject frame = frames.getJSONObject(frameIndex);
                    JSONArray channels = frame.getJSONArray("channels");
                    for (int channel = 0; channel < channels.length(); channel++) {
                        JSONObject source = channels.optJSONObject(channel);
                        if (source != null && (!"sfx".equals(source.optString("kind"))
                                || source.optInt("id", -1) < 0
                                || source.optInt("id", -1) >= SFX_COUNT)) {
                            result.add(AudioResources.error("pico8.sfx.reference",
                                    "Music frame references an invalid PICO-8 SFX.",
                                    "audio/music.json#frame/" + frame.optInt("id")
                                            + "/channel/" + channel));
                        }
                    }
                }
            }
        } catch (JSONException error) {
            result.add(AudioResources.error("audio.document.invalid", error.getMessage(), "audio"));
        }
        return result;
    }

    @Override public String compileIntoCarrier(String carrier, AudioResources audio)
            throws JSONException {
        List<Diagnostic> diagnostics = validate(audio);
        if (!diagnostics.isEmpty()) {
            throw new JSONException(diagnostics.get(0).code + ": " + diagnostics.get(0).message);
        }
        JSONArray sounds = AudioResources.bank(audio.sfx, 0).getJSONArray("sounds");
        JSONArray sfxLines = new JSONArray();
        for (int id = 0; id < SFX_COUNT; id++) {
            JSONObject sound = AudioResources.item(sounds, id);
            sfxLines.put(encodeSound(sound == null ? blankSound(id) : sound));
        }
        JSONArray sequence = AudioResources.bank(audio.music, 0).getJSONArray("sequences")
                .getJSONObject(0).getJSONArray("frames");
        JSONArray musicLines = new JSONArray();
        for (int id = 0; id < MUSIC_FRAMES; id++) {
            JSONObject frame = AudioResources.item(sequence, id);
            musicLines.put(encodeFrame(frame == null ? blankFrame(id) : frame));
        }
        JSONObject resources = new JSONObject().put("sfx", sfxLines).put("music", musicLines);
        P8ProjectCodec.Document base = P8ProjectCodec.parse(carrier);
        return P8ProjectCodec.assemble(P8ProjectCodec.withResources(
                base, resources, base.section("lua")));
    }

    @Override public JSONObject previewProfile() throws JSONException {
        return new JSONObject().put("id", targetId()).put("banks", 1)
                .put("sfxCount", SFX_COUNT).put("sfxPerBank", SFX_COUNT)
                .put("tickCount", TICKS).put("tickCounts", new JSONArray().put(TICKS))
                .put("volumeMin", 0).put("volumeMax", 7)
                .put("waveformMin", 0).put("waveformMax", 15)
                .put("waveformCount", 16)
                .put("lanes", new JSONArray(Arrays.asList(
                        "note", "waveform", "volume", "effect")))
                .put("laneRanges", new JSONObject()
                        .put("note", new JSONArray().put(0).put(63))
                        .put("waveform", new JSONArray().put(0).put(15))
                        .put("volume", new JSONArray().put(0).put(7))
                        .put("effect", new JSONArray().put(0).put(7)))
                .put("independentLoops", false)
                .put("loopKinds", new JSONArray().put("playback"))
                .put("musicSequences", 1).put("musicTracks", 1)
                .put("musicFrames", MUSIC_FRAMES).put("musicPatterns", 0)
                .put("musicRows", 0).put("musicChannels", 4)
                .put("musicSourceKind", "sfx")
                .put("musicSourceKinds", new JSONArray().put("sfx"))
                .put("commands", new JSONArray());
    }

    private static JSONObject decodeSound(int id, String line) throws JSONException {
        line = padHex(line, 168);
        int editorMode = hex(line, 0, 2);
        int speed = Math.max(1, hex(line, 2, 4));
        int loopStart = hex(line, 4, 6);
        int loopEnd = hex(line, 6, 8);
        JSONArray notes = new JSONArray();
        JSONArray waveforms = new JSONArray();
        JSONArray volumes = new JSONArray();
        JSONArray effects = new JSONArray();
        for (int tick = 0; tick < TICKS; tick++) {
            int offset = 8 + tick * 5;
            notes.put(hex(line, offset, offset + 2) & 0x3f);
            waveforms.put(hex(line, offset + 2, offset + 3) & 0xf);
            volumes.put(hex(line, offset + 3, offset + 4) & 0x7);
            effects.put(hex(line, offset + 4, offset + 5) & 0x7);
        }
        JSONObject lanes = new JSONObject()
                .put("note", AudioResources.lane("absolute-semitone", notes, null))
                .put("waveform", AudioResources.lane("waveform-index", waveforms, null))
                .put("volume", AudioResources.lane("amplitude", volumes, null))
                .put("effect", AudioResources.lane("effect-index", effects, null));
        JSONObject extension = new JSONObject().put("editorMode", editorMode)
                .put("nativeSpeed", speed).put("rawLoopStart", loopStart)
                .put("rawLoopEnd", loopEnd);
        return new JSONObject().put("id", id).put("tickCount", TICKS)
                .put("stepRate", AudioResources.rate(PICO_CLOCK, PICO_STEP_SAMPLES * speed))
                .put("baseNote", JSONObject.NULL)
                .put("stereo", new JSONObject().put("left", true).put("right", true))
                .put("reverseChord", false).put("pitchScale", 1)
                .put("playbackLoop", loopStart < loopEnd
                        ? AudioResources.loop(loopStart, loopEnd - loopStart) : JSONObject.NULL)
                .put("lanes", lanes)
                .put("extensions", new JSONObject().put("pico8", extension));
    }

    private static JSONObject decodeFrame(int id, String line) throws JSONException {
        line = line == null ? "" : line.trim();
        String compact = line.replace(" ", "");
        compact = padHex(compact, 10);
        int flags = hex(compact, 0, 2);
        JSONArray channels = new JSONArray();
        for (int channel = 0; channel < 4; channel++) {
            int value = hex(compact, 2 + channel * 2, 4 + channel * 2);
            channels.put(new JSONObject().put("kind", "sfx").put("id", value & 0x3f)
                    .put("enabled", (value & 0x40) == 0));
        }
        return new JSONObject().put("id", id).put("channels", channels)
                .put("flow", new JSONObject().put("loopStart", (flags & 1) != 0)
                        .put("loopEnd", (flags & 2) != 0).put("stop", (flags & 4) != 0))
                .put("extensions", new JSONObject().put("pico8",
                        new JSONObject().put("rawFlags", flags)));
    }

    private static void validateSound(JSONObject sound, List<Diagnostic> result)
            throws JSONException {
        int id = sound.getInt("id");
        String path = "audio/sfx.json#bank/0/sound/" + id;
        if (id < 0 || id >= SFX_COUNT || sound.getInt("tickCount") != TICKS) {
            result.add(AudioResources.error("pico8.sfx.shape",
                    "PICO-8 SFX ids are 0-63 and contain exactly 32 ticks.", path));
        }
        if (nativeSpeed(sound) < 1) {
            result.add(AudioResources.error("audio.rate.unrepresentable",
                    "SFX stepRate is not representable as a PICO-8 speed.", path));
        }
        JSONObject lanes = sound.getJSONObject("lanes");
        validateLane(lanes, "note", TICKS, 0, 63, path, result);
        validateLane(lanes, "waveform", TICKS, 0, 15, path, result);
        validateLane(lanes, "volume", TICKS, 0, 7, path, result);
        validateLane(lanes, "effect", TICKS, 0, 7, path, result);
        JSONObject loop = AudioResources.optionalObject(sound, "playbackLoop");
        if (loop != null && (loop.getInt("start") < 0 || loop.getInt("length") < 1
                || loop.getInt("start") + loop.getInt("length") > 31)) {
            result.add(AudioResources.error("pico8.sfx.loop.range",
                    "PICO-8 loop must fit between ticks 0 and 31.", path));
        }
    }

    private static void validateLane(JSONObject lanes, String name, int count, int min, int max,
            String path, List<Diagnostic> result) throws JSONException {
        JSONObject lane = lanes.optJSONObject(name);
        if (lane == null || lane.getJSONArray("values").length() != count) {
            result.add(AudioResources.error("audio.lane.length",
                    name + " lane must contain " + count + " values.", path));
            return;
        }
        JSONArray values = lane.getJSONArray("values");
        for (int index = 0; index < values.length(); index++) {
            int value = values.getInt(index);
            if (value < min || value > max) {
                result.add(AudioResources.error("audio.lane.range",
                        name + " value at tick " + index + " is out of range.", path));
                return;
            }
        }
    }

    private static String encodeSound(JSONObject sound) throws JSONException {
        int speed = nativeSpeed(sound);
        JSONObject pico = sound.optJSONObject("extensions") == null ? null
                : sound.optJSONObject("extensions").optJSONObject("pico8");
        int editorMode = pico == null ? 0 : pico.optInt("editorMode", 0);
        JSONObject loop = AudioResources.optionalObject(sound, "playbackLoop");
        int loopStart = loop == null ? 0 : loop.getInt("start");
        int loopEnd = loop == null ? 0 : loopStart + loop.getInt("length");
        StringBuilder result = new StringBuilder(168);
        result.append(byteHex(editorMode)).append(byteHex(speed))
                .append(byteHex(loopStart)).append(byteHex(loopEnd));
        JSONObject lanes = sound.getJSONObject("lanes");
        JSONArray notes = lanes.getJSONObject("note").getJSONArray("values");
        JSONArray waveforms = lanes.getJSONObject("waveform").getJSONArray("values");
        JSONArray volumes = lanes.getJSONObject("volume").getJSONArray("values");
        JSONArray effects = lanes.getJSONObject("effect").getJSONArray("values");
        for (int tick = 0; tick < TICKS; tick++) {
            result.append(byteHex(notes.getInt(tick)))
                    .append(Integer.toHexString(waveforms.getInt(tick)))
                    .append(Integer.toHexString(volumes.getInt(tick)))
                    .append(Integer.toHexString(effects.getInt(tick)));
        }
        return result.toString();
    }

    private static String encodeFrame(JSONObject frame) throws JSONException {
        JSONObject flow = frame.getJSONObject("flow");
        int flags = (flow.getBoolean("loopStart") ? 1 : 0)
                | (flow.getBoolean("loopEnd") ? 2 : 0)
                | (flow.getBoolean("stop") ? 4 : 0);
        StringBuilder result = new StringBuilder(11).append(byteHex(flags)).append(' ');
        JSONArray channels = frame.getJSONArray("channels");
        for (int channel = 0; channel < 4; channel++) {
            JSONObject source = channels.optJSONObject(channel);
            int id = source == null ? 0 : source.getInt("id");
            boolean enabled = source != null && source.optBoolean("enabled", true);
            result.append(byteHex((enabled ? 0 : 0x40) | id));
        }
        return result.toString();
    }

    private static int nativeSpeed(JSONObject sound) throws JSONException {
        JSONObject rate = sound.getJSONObject("stepRate");
        long numerator = rate.getLong("numerator");
        long denominator = rate.getLong("denominator");
        for (int speed = 1; speed <= 255; speed++) {
            if (sameFraction(numerator, denominator,
                    PICO_CLOCK, PICO_STEP_SAMPLES * speed)) return speed;
        }
        return -1;
    }

    private static JSONObject blankSound(int id) throws JSONException {
        return decodeSound(id, "");
    }

    private static JSONObject blankFrame(int id) throws JSONException {
        return decodeFrame(id, "");
    }

    private static String[] lines(String body, int count) {
        String[] source = body == null || body.isEmpty() ? new String[0] : body.split("\\n", -1);
        String[] result = new String[count];
        for (int index = 0; index < count; index++) {
            result[index] = index < source.length ? source[index].trim() : "";
        }
        return result;
    }

    private static String padHex(String value, int length) {
        StringBuilder result = new StringBuilder(value == null ? "" : value.trim().toLowerCase());
        while (result.length() < length) result.append('0');
        if (result.length() > length) return result.substring(0, length);
        return result.toString();
    }

    private static int hex(String value, int start, int end) {
        try {
            return Integer.parseInt(value.substring(start, end), 16);
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private static String byteHex(int value) {
        return String.format("%02x", value & 0xff);
    }

    private static boolean sameFraction(long leftNumerator, long leftDenominator,
            long rightNumerator, long rightDenominator) {
        return leftNumerator * rightDenominator == rightNumerator * leftDenominator;
    }
}

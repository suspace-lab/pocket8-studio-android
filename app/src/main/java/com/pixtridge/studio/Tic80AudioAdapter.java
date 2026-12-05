package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Tic80AudioAdapter implements AudioTargetAdapter {
    private static final String PROFILE_VERSION = "1.1.2837";
    private static final int BANKS = 8;
    private static final int SFX_COUNT = 64;
    private static final int SFX_TICKS = 30;
    private static final int SAMPLE_SIZE = 66;
    private static final int WAVEFORMS = 16;
    private static final int WAVEFORM_SAMPLES = 32;
    private static final int WAVEFORM_SIZE = 16;
    private static final int TRACKS = 8;
    private static final int FRAMES = 16;
    private static final int TRACK_SIZE = 51;
    private static final int PATTERNS = 60;
    private static final int PATTERN_ROWS = 64;
    private static final int PATTERN_SIZE = 192;
    private static final String[] COMMANDS = {
            "none", "volume", "chord", "jump", "slide", "pitch", "vibrato", "delay"
    };
    private static final byte[] DEFAULT_WAVEFORMS = {
            0x00, 0x00, 0x00, 0x00, (byte)0xff, (byte)0xff, (byte)0xff, (byte)0xff,
            0x00, 0x00, 0x00, 0x00, (byte)0xff, (byte)0xff, (byte)0xff, (byte)0xff,
            0x10, 0x32, 0x54, 0x76, (byte)0x98, (byte)0xba, (byte)0xdc, (byte)0xfe,
            (byte)0xef, (byte)0xcd, (byte)0xab, (byte)0x89, 0x67, 0x45, 0x23, 0x01,
            0x10, 0x32, 0x54, 0x76, (byte)0x98, (byte)0xba, (byte)0xdc, (byte)0xfe,
            0x10, 0x32, 0x54, 0x76, (byte)0x98, (byte)0xba, (byte)0xdc, (byte)0xfe
    };

    @Override public String targetId() { return Tic80Target.ID; }

    @Override public AudioResources createDefault() throws JSONException {
        return decode(Tic80Cartridge.defaultLua(""));
    }

    @Override public AudioResources importAudio(String carrier) throws JSONException {
        return decode(Tic80Target.deserialize(carrier));
    }

    private AudioResources decode(Tic80Cartridge cartridge) throws JSONException {
        JSONArray sfxBanks = new JSONArray();
        JSONArray musicBanks = new JSONArray();
        for (int bank = 0; bank < BANKS; bank++) {
            boolean include = bank == 0 || hasAudio(cartridge, bank);
            if (!include) continue;
            byte[] samples = chunkData(cartridge, Tic80Cartridge.CHUNK_SAMPLES,
                    bank, SFX_COUNT * SAMPLE_SIZE);
            byte[] waveforms = chunkData(cartridge, Tic80Cartridge.CHUNK_WAVEFORM,
                    bank, WAVEFORMS * WAVEFORM_SIZE);
            if (bank == 0 && isZero(waveforms) && hasChunk(
                    cartridge, Tic80Cartridge.CHUNK_DEFAULT, bank)) {
                System.arraycopy(DEFAULT_WAVEFORMS, 0, waveforms, 0,
                        Math.min(DEFAULT_WAVEFORMS.length, waveforms.length));
            }
            JSONArray waveformJson = new JSONArray();
            for (int id = 0; id < WAVEFORMS; id++) {
                JSONArray values = new JSONArray();
                int base = id * WAVEFORM_SIZE;
                for (int sample = 0; sample < WAVEFORM_SAMPLES; sample++) {
                    int packed = waveforms[base + sample / 2] & 0xff;
                    values.put((sample & 1) == 0 ? packed & 15 : packed >>> 4);
                }
                waveformJson.put(new JSONObject().put("id", id).put("samples", values));
            }
            JSONArray sounds = new JSONArray();
            for (int id = 0; id < SFX_COUNT; id++) {
                sounds.put(decodeSound(id, samples, id * SAMPLE_SIZE));
            }
            sfxBanks.put(new JSONObject().put("id", bank)
                    .put("waveforms", waveformJson).put("sounds", sounds));

            byte[] patterns = chunkData(cartridge, Tic80Cartridge.CHUNK_PATTERNS,
                    bank, PATTERNS * PATTERN_SIZE);
            byte[] tracks = chunkData(cartridge, Tic80Cartridge.CHUNK_MUSIC,
                    bank, TRACKS * TRACK_SIZE);
            JSONArray patternJson = new JSONArray();
            for (int id = 0; id < PATTERNS; id++) {
                patternJson.put(decodePattern(id, patterns, id * PATTERN_SIZE));
            }
            JSONArray sequences = new JSONArray();
            for (int id = 0; id < TRACKS; id++) {
                sequences.put(decodeSequence(id, tracks, id * TRACK_SIZE));
            }
            musicBanks.put(new JSONObject().put("id", bank)
                    .put("patterns", patternJson).put("sequences", sequences));
        }
        return new AudioResources(
                AudioResources.sfxDocument(targetId(), PROFILE_VERSION, sfxBanks),
                AudioResources.musicDocument(targetId(), PROFILE_VERSION, musicBanks));
    }

    @Override public List<Diagnostic> validate(AudioResources audio) {
        List<Diagnostic> result = new ArrayList<>(
                AudioResources.validateForTarget(audio, targetId()));
        if (!result.isEmpty()) return result;
        try {
            JSONArray banks = audio.sfx.getJSONArray("banks");
            for (int bankIndex = 0; bankIndex < banks.length(); bankIndex++) {
                JSONObject bank = banks.getJSONObject(bankIndex);
                int bankId = bank.getInt("id");
                JSONArray waveforms = bank.getJSONArray("waveforms");
                JSONArray sounds = bank.getJSONArray("sounds");
                if (waveforms.length() > WAVEFORMS || sounds.length() > SFX_COUNT) {
                    result.add(AudioResources.error("tic80.sfx.capacity",
                            "Each TIC-80 bank supports 16 waveforms and 64 SFX.",
                            "audio/sfx.json#bank/" + bankId));
                }
                for (int index = 0; index < waveforms.length(); index++) {
                    JSONObject waveform = waveforms.getJSONObject(index);
                    JSONArray values = waveform.getJSONArray("samples");
                    if (waveform.getInt("id") < 0 || waveform.getInt("id") >= WAVEFORMS
                            || values.length() != WAVEFORM_SAMPLES) {
                        result.add(AudioResources.error("tic80.waveform.shape",
                                "TIC-80 waveforms contain exactly 32 samples.",
                                "audio/sfx.json#bank/" + bankId + "/waveform/"
                                        + waveform.optInt("id")));
                    }
                }
                for (int index = 0; index < sounds.length(); index++) {
                    validateSound(bankId, sounds.getJSONObject(index), result);
                }
            }
            validateMusic(audio.music, result);
        } catch (JSONException error) {
            result.add(AudioResources.error("audio.document.invalid", error.getMessage(), "audio"));
        }
        return result;
    }

    @Override public String compileIntoCarrier(String carrier, AudioResources audio)
            throws JSONException {
        List<Diagnostic> diagnostics = validate(audio);
        Diagnostic error = firstError(diagnostics);
        if (error != null) {
            throw new JSONException(error.code + ": " + error.message);
        }
        Tic80Cartridge original = Tic80Target.deserialize(carrier);
        List<Tic80Cartridge.Chunk> chunks = new ArrayList<>();
        for (Tic80Cartridge.Chunk chunk : original.chunks()) {
            if (!isAudioType(chunk.type)) chunks.add(chunk);
        }
        Set<Integer> bankIds = new HashSet<>();
        JSONArray sfxBanks = audio.sfx.getJSONArray("banks");
        for (int index = 0; index < sfxBanks.length(); index++) {
            JSONObject bank = sfxBanks.getJSONObject(index);
            int id = bank.getInt("id");
            bankIds.add(id);
            chunks.add(audioChunk(original, Tic80Cartridge.CHUNK_WAVEFORM,
                    id, encodeWaveforms(bank)));
            chunks.add(audioChunk(original, Tic80Cartridge.CHUNK_SAMPLES,
                    id, encodeSounds(bank)));
        }
        JSONArray musicBanks = audio.music.getJSONArray("banks");
        for (int index = 0; index < musicBanks.length(); index++) {
            JSONObject bank = musicBanks.getJSONObject(index);
            int id = bank.getInt("id");
            bankIds.add(id);
            chunks.add(audioChunk(original, Tic80Cartridge.CHUNK_PATTERNS,
                    id, encodePatterns(bank)));
            chunks.add(audioChunk(original, Tic80Cartridge.CHUNK_MUSIC,
                    id, encodeTracks(bank)));
        }
        return Tic80Target.serialize(new Tic80Cartridge(chunks));
    }

    @Override public JSONObject previewProfile() throws JSONException {
        return new JSONObject().put("id", targetId()).put("banks", BANKS)
                .put("sfxCount", SFX_COUNT).put("sfxPerBank", SFX_COUNT)
                .put("tickCount", SFX_TICKS)
                .put("tickCounts", new JSONArray().put(SFX_TICKS))
                .put("volumeMin", 0).put("volumeMax", 15)
                .put("waveformMin", 0).put("waveformMax", 15)
                .put("waveformCount", WAVEFORMS)
                .put("lanes", new JSONArray(Arrays.asList(
                        "waveform", "volume", "chord", "finePitch")))
                .put("laneRanges", new JSONObject()
                        .put("waveform", new JSONArray().put(0).put(15))
                        .put("volume", new JSONArray().put(0).put(15))
                        .put("chord", new JSONArray().put(0).put(15))
                        .put("finePitch", new JSONArray().put(-8).put(7)))
                .put("independentLoops", true)
                .put("loopKinds", new JSONArray(Arrays.asList(
                        "waveform", "volume", "chord", "finePitch")))
                .put("musicSequences", TRACKS).put("musicTracks", TRACKS)
                .put("musicFrames", FRAMES).put("musicPatterns", PATTERNS)
                .put("musicRows", PATTERN_ROWS).put("musicChannels", 4)
                .put("musicSourceKind", "pattern")
                .put("musicSourceKinds", new JSONArray().put("pattern"))
                .put("commands", new JSONArray(Arrays.asList(COMMANDS)));
    }

    private static JSONObject decodeSound(int id, byte[] data, int offset)
            throws JSONException {
        JSONArray wave = new JSONArray();
        JSONArray volume = new JSONArray();
        JSONArray chord = new JSONArray();
        JSONArray pitch = new JSONArray();
        for (int tick = 0; tick < SFX_TICKS; tick++) {
            int first = data[offset + tick * 2] & 0xff;
            int second = data[offset + tick * 2 + 1] & 0xff;
            volume.put(15 - (first & 15));
            wave.put(first >>> 4);
            chord.put(second & 15);
            pitch.put(signedNibble(second >>> 4));
        }
        int flags = data[offset + 60] & 0xff;
        int noteStereo = data[offset + 61] & 0xff;
        JSONObject lanes = new JSONObject()
                .put("waveform", AudioResources.lane("waveform-index", wave,
                        decodeLoop(data[offset + 62] & 0xff)))
                .put("volume", AudioResources.lane("amplitude", volume,
                        decodeLoop(data[offset + 63] & 0xff)))
                .put("chord", AudioResources.lane("semitone-offset", chord,
                        decodeLoop(data[offset + 64] & 0xff)))
                .put("finePitch", AudioResources.lane("frequency-delta", pitch,
                        decodeLoop(data[offset + 65] & 0xff)));
        int speed = signedBits((flags >>> 4) & 7, 3);
        JSONObject ticExtension = new JSONObject()
                .put("nativeSpeed", speed).put("temp", noteStereo >>> 6);
        return new JSONObject().put("id", id).put("tickCount", SFX_TICKS)
                .put("stepRate", ticRate(speed))
                .put("baseNote", (flags & 7) * 12 + (noteStereo & 15))
                .put("stereo", new JSONObject()
                        .put("left", (noteStereo & 0x10) == 0)
                        .put("right", (noteStereo & 0x20) == 0))
                .put("reverseChord", (flags & 0x80) != 0)
                .put("pitchScale", (flags & 8) != 0 ? 16 : 1)
                .put("playbackLoop", JSONObject.NULL).put("lanes", lanes)
                .put("extensions", new JSONObject().put("tic80", ticExtension));
    }

    private static JSONObject decodePattern(int id, byte[] data, int offset)
            throws JSONException {
        JSONArray rows = new JSONArray();
        for (int rowIndex = 0; rowIndex < PATTERN_ROWS; rowIndex++) {
            int first = data[offset + rowIndex * 3] & 0xff;
            int second = data[offset + rowIndex * 3 + 1] & 0xff;
            int third = data[offset + rowIndex * 3 + 2] & 0xff;
            int rawNote = first & 15;
            Object note = JSONObject.NULL;
            if (rawNote == 1) note = "off";
            else if (rawNote >= 4) note = (third >>> 5) * 12 + rawNote - 4;
            JSONObject row = new JSONObject().put("note", note)
                    .put("sfx", ((second >>> 7) << 5) | (third & 31))
                    .put("command", COMMANDS[(second >>> 4) & 7])
                    .put("param1", first >>> 4).put("param2", second & 15);
            if (rawNote == 2 || rawNote == 3) {
                row.put("extensions", new JSONObject().put("tic80",
                        new JSONObject().put("rawNote", rawNote)));
            }
            rows.put(row);
        }
        return new JSONObject().put("id", id).put("rows", rows);
    }

    private static JSONObject decodeSequence(int id, byte[] data, int offset)
            throws JSONException {
        JSONArray frames = new JSONArray();
        for (int frame = 0; frame < FRAMES; frame++) {
            int packed = (data[offset + frame * 3] & 0xff)
                    | ((data[offset + frame * 3 + 1] & 0xff) << 8)
                    | ((data[offset + frame * 3 + 2] & 0xff) << 16);
            JSONArray channels = new JSONArray();
            for (int channel = 0; channel < 4; channel++) {
                int rawPattern = (packed >>> (channel * 6)) & 63;
                channels.put(rawPattern == 0 ? JSONObject.NULL
                        : new JSONObject().put("kind", "pattern")
                                .put("id", rawPattern - 1).put("enabled", true));
            }
            frames.put(new JSONObject().put("id", frame).put("channels", channels)
                    .put("flow", emptyFlow()));
        }
        int tempo = signedByte(data[offset + 48]) + 150;
        int rawRows = data[offset + 49] & 0xff;
        int speed = signedByte(data[offset + 50]) + 6;
        return new JSONObject().put("id", id)
                .put("tempo", clamp(tempo, 1, 255))
                .put("speed", clamp(speed, 1, 31))
                .put("rows", clamp(64 - rawRows, 1, 64)).put("frames", frames);
    }

    private static void validateSound(int bank, JSONObject sound, List<Diagnostic> result)
            throws JSONException {
        int id = sound.getInt("id");
        String path = "audio/sfx.json#bank/" + bank + "/sound/" + id;
        if (id < 0 || id >= SFX_COUNT || sound.getInt("tickCount") != SFX_TICKS) {
            result.add(AudioResources.error("tic80.sfx.shape",
                    "TIC-80 SFX ids are 0-63 and contain exactly 30 ticks.", path));
        }
        if (nativeSpeed(sound) == Integer.MIN_VALUE) {
            result.add(AudioResources.error("audio.rate.unrepresentable",
                    "SFX stepRate is not representable by TIC-80 speed -4..3.", path));
        }
        int baseNote = sound.optInt("baseNote", -1);
        if (baseNote < 0 || baseNote > 95) {
            result.add(AudioResources.error("tic80.sfx.base_note",
                    "TIC-80 baseNote must be between C0 and B7.", path));
        }
        JSONObject stereo = sound.optJSONObject("stereo");
        if (stereo == null || !stereo.has("left") || !stereo.has("right")) {
            result.add(AudioResources.error("tic80.sfx.stereo",
                    "TIC-80 SFX requires explicit left/right channel state.", path));
        }
        int pitchScale = sound.optInt("pitchScale", -1);
        if (pitchScale != 1 && pitchScale != 16) {
            result.add(AudioResources.error("tic80.sfx.pitch_scale",
                    "TIC-80 pitchScale must be 1 or 16.", path));
        }
        if (!sound.has("reverseChord")) {
            result.add(AudioResources.error("tic80.sfx.reverse_chord",
                    "TIC-80 SFX requires reverseChord state.", path));
        }
        JSONObject lanes = sound.getJSONObject("lanes");
        validateLane(lanes, "waveform", 0, 15, path, result);
        validateLane(lanes, "volume", 0, 15, path, result);
        validateLane(lanes, "chord", 0, 15, path, result);
        validateLane(lanes, "finePitch", -8, 7, path, result);
        JSONObject effects = lanes.optJSONObject("effect");
        if (effects != null) {
            JSONArray values = effects.getJSONArray("values");
            for (int index = 0; index < values.length(); index++) {
                if (values.getInt(index) != 0) {
                    result.add(AudioResources.error("tic80.sfx.effect.unrepresentable",
                            "TIC-80 cannot encode PICO-8 per-step SFX effects; clear effect at tick "
                                    + index + ".", path));
                    break;
                }
            }
        }
        JSONObject playbackLoop = AudioResources.optionalObject(sound, "playbackLoop");
        if (playbackLoop != null && (playbackLoop.getInt("start") > 15
                || playbackLoop.getInt("length") > 15)) {
            result.add(AudioResources.error("tic80.sfx.playback_loop.unrepresentable",
                    "TIC-80 lowering requires loop start and length to fit four-bit fields.",
                    path));
        }
    }

    private static void validateLane(JSONObject lanes, String name, int min, int max,
            String path, List<Diagnostic> result) throws JSONException {
        JSONObject lane = lanes.optJSONObject(name);
        if (lane == null || lane.getJSONArray("values").length() != SFX_TICKS) {
            result.add(AudioResources.error("audio.lane.length",
                    name + " lane must contain 30 values.", path));
            return;
        }
        JSONArray values = lane.getJSONArray("values");
        for (int index = 0; index < values.length(); index++) {
            int value = values.getInt(index);
            if (value < min || value > max) {
                result.add(AudioResources.error("audio.lane.range",
                        name + " value at tick " + index + " is out of range.", path));
                break;
            }
        }
        JSONObject loop = AudioResources.optionalObject(lane, "loop");
        if (loop != null && (loop.getInt("start") > 15 || loop.getInt("length") > 15
                || loop.getInt("start") + loop.getInt("length") > SFX_TICKS)) {
            result.add(AudioResources.error("tic80.sfx.loop.range",
                    name + " loop start/length must fit TIC-80's four-bit fields.", path));
        }
    }

    private static void validateMusic(JSONObject music, List<Diagnostic> result)
            throws JSONException {
        JSONArray banks = music.getJSONArray("banks");
        for (int bankIndex = 0; bankIndex < banks.length(); bankIndex++) {
            JSONObject bank = banks.getJSONObject(bankIndex);
            int bankId = bank.getInt("id");
            JSONArray patterns = bank.getJSONArray("patterns");
            JSONArray sequences = bank.getJSONArray("sequences");
            if (patterns.length() > PATTERNS || sequences.length() > TRACKS) {
                result.add(AudioResources.error("tic80.music.capacity",
                        "Each TIC-80 bank supports 60 patterns and 8 tracks.",
                        "audio/music.json#bank/" + bankId));
            }
            for (int index = 0; index < patterns.length(); index++) {
                JSONObject pattern = patterns.getJSONObject(index);
                if (pattern.getJSONArray("rows").length() != PATTERN_ROWS) {
                    result.add(AudioResources.error("tic80.pattern.rows",
                            "TIC-80 patterns contain exactly 64 rows.",
                            "audio/music.json#bank/" + bankId + "/pattern/"
                                    + pattern.optInt("id")));
                }
                if (!isAuthoringPattern(pattern)) {
                    result.add(new Diagnostic(Diagnostic.Severity.WARNING,
                            "tic80.music.import.projection",
                            "Imported TIC-80 tracker pattern " + pattern.optInt("id")
                                    + " is preserved, but the unified editor shows its first "
                                    + "playable SFX. Channel edits switch or allocate pattern "
                                    + "references without rewriting this native pattern.",
                            "audio/music.json#bank/" + bankId + "/pattern/"
                                    + pattern.optInt("id"), null, null));
                }
            }
            for (int index = 0; index < sequences.length(); index++) {
                JSONObject sequence = sequences.getJSONObject(index);
                JSONArray frames = sequence.getJSONArray("frames");
                if (sequence.getInt("id") < 0 || sequence.getInt("id") >= TRACKS
                        || frames.length() != FRAMES) {
                    result.add(AudioResources.error("tic80.track.shape",
                            "TIC-80 tracks contain exactly 16 frames.",
                            "audio/music.json#bank/" + bankId + "/sequence/"
                                    + sequence.optInt("id")));
                }
                for (int frameIndex = 0; frameIndex < frames.length(); frameIndex++) {
                    JSONObject frame = frames.getJSONObject(frameIndex);
                    JSONObject flow = frame.getJSONObject("flow");
                    if (flow.getBoolean("loopStart") || flow.getBoolean("loopEnd")
                            || flow.getBoolean("stop")) {
                        result.add(AudioResources.error("tic80.music.flow.unrepresentable",
                                "TIC-80 tracks cannot encode per-frame loop/start/stop flags.",
                                "audio/music.json#bank/" + bankId + "/sequence/"
                                        + sequence.optInt("id") + "/frame/" + frameIndex));
                    }
                    JSONArray channels = frame.getJSONArray("channels");
                    for (int channel = 0; channel < channels.length(); channel++) {
                        JSONObject source = channels.optJSONObject(channel);
                        if (source != null && (!"pattern".equals(source.optString("kind"))
                                || source.optInt("id", -1) < 0
                                || source.optInt("id", -1) >= PATTERNS)) {
                            result.add(AudioResources.error("tic80.pattern.reference",
                                    "Track frame references an invalid TIC-80 pattern.",
                                    "audio/music.json#bank/" + bankId));
                        }
                    }
                }
            }
        }
    }

    private static byte[] encodeWaveforms(JSONObject bank) throws JSONException {
        byte[] result = new byte[WAVEFORMS * WAVEFORM_SIZE];
        JSONArray waveforms = bank.getJSONArray("waveforms");
        for (int index = 0; index < waveforms.length(); index++) {
            JSONObject waveform = waveforms.getJSONObject(index);
            int id = waveform.getInt("id");
            JSONArray values = waveform.getJSONArray("samples");
            for (int sample = 0; sample < WAVEFORM_SAMPLES; sample++) {
                int offset = id * WAVEFORM_SIZE + sample / 2;
                int value = values.getInt(sample) & 15;
                if ((sample & 1) == 0) result[offset] = (byte)value;
                else result[offset] |= (byte)(value << 4);
            }
        }
        return result;
    }

    private static byte[] encodeSounds(JSONObject bank) throws JSONException {
        byte[] result = new byte[SFX_COUNT * SAMPLE_SIZE];
        JSONArray sounds = bank.getJSONArray("sounds");
        for (int index = 0; index < sounds.length(); index++) {
            JSONObject sound = sounds.getJSONObject(index);
            int offset = sound.getInt("id") * SAMPLE_SIZE;
            JSONObject lanes = sound.getJSONObject("lanes");
            JSONArray wave = lanes.getJSONObject("waveform").getJSONArray("values");
            JSONArray volume = lanes.getJSONObject("volume").getJSONArray("values");
            JSONArray chord = lanes.getJSONObject("chord").getJSONArray("values");
            JSONArray pitch = lanes.getJSONObject("finePitch").getJSONArray("values");
            for (int tick = 0; tick < SFX_TICKS; tick++) {
                result[offset + tick * 2] = (byte)(((wave.getInt(tick) & 15) << 4)
                        | ((15 - volume.getInt(tick)) & 15));
                result[offset + tick * 2 + 1] = (byte)(((pitch.getInt(tick) & 15) << 4)
                        | (chord.getInt(tick) & 15));
            }
            int baseNote = sound.getInt("baseNote");
            int speed = nativeSpeed(sound);
            int flags = (baseNote / 12) | (sound.getInt("pitchScale") == 16 ? 8 : 0)
                    | ((speed & 7) << 4)
                    | (sound.getBoolean("reverseChord") ? 0x80 : 0);
            JSONObject stereo = sound.getJSONObject("stereo");
            JSONObject extensions = sound.optJSONObject("extensions");
            JSONObject tic = extensions == null ? null : extensions.optJSONObject("tic80");
            int temp = tic == null ? 0 : tic.optInt("temp", 0);
            int noteStereo = baseNote % 12
                    | (stereo.getBoolean("left") ? 0 : 0x10)
                    | (stereo.getBoolean("right") ? 0 : 0x20)
                    | ((temp & 3) << 6);
            result[offset + 60] = (byte)flags;
            result[offset + 61] = (byte)noteStereo;
            result[offset + 62] = encodeLoop(lanes.getJSONObject("waveform"));
            result[offset + 63] = encodeLoop(lanes.getJSONObject("volume"));
            result[offset + 64] = encodeLoop(lanes.getJSONObject("chord"));
            result[offset + 65] = encodeLoop(lanes.getJSONObject("finePitch"));
        }
        return result;
    }

    private static byte[] encodePatterns(JSONObject bank) throws JSONException {
        byte[] result = new byte[PATTERNS * PATTERN_SIZE];
        JSONArray patterns = bank.getJSONArray("patterns");
        for (int index = 0; index < patterns.length(); index++) {
            JSONObject pattern = patterns.getJSONObject(index);
            int offset = pattern.getInt("id") * PATTERN_SIZE;
            JSONArray rows = pattern.getJSONArray("rows");
            for (int rowIndex = 0; rowIndex < PATTERN_ROWS; rowIndex++) {
                JSONObject row = rows.getJSONObject(rowIndex);
                Object noteValue = row.opt("note");
                int rawNote = 0;
                int octave = 0;
                if ("off".equals(noteValue)) rawNote = 1;
                else if (noteValue instanceof Number) {
                    int note = ((Number)noteValue).intValue();
                    rawNote = note % 12 + 4;
                    octave = note / 12;
                } else {
                    JSONObject extensions = row.optJSONObject("extensions");
                    JSONObject tic = extensions == null ? null : extensions.optJSONObject("tic80");
                    if (tic != null) rawNote = tic.optInt("rawNote", 0);
                }
                int sfx = row.getInt("sfx");
                int command = commandIndex(row.getString("command"));
                result[offset + rowIndex * 3] = (byte)((row.getInt("param1") << 4)
                        | (rawNote & 15));
                result[offset + rowIndex * 3 + 1] = (byte)(((sfx >>> 5) << 7)
                        | (command << 4) | (row.getInt("param2") & 15));
                result[offset + rowIndex * 3 + 2] = (byte)((octave << 5) | (sfx & 31));
            }
        }
        return result;
    }

    private static byte[] encodeTracks(JSONObject bank) throws JSONException {
        byte[] result = new byte[TRACKS * TRACK_SIZE];
        JSONArray sequences = bank.getJSONArray("sequences");
        for (int index = 0; index < sequences.length(); index++) {
            JSONObject sequence = sequences.getJSONObject(index);
            int offset = sequence.getInt("id") * TRACK_SIZE;
            JSONArray frames = sequence.getJSONArray("frames");
            for (int frame = 0; frame < FRAMES; frame++) {
                JSONArray channels = frames.getJSONObject(frame).getJSONArray("channels");
                int packed = 0;
                for (int channel = 0; channel < 4; channel++) {
                    JSONObject source = channels.optJSONObject(channel);
                    int pattern = source == null || !source.optBoolean("enabled", true)
                            ? 0 : source.getInt("id") + 1;
                    packed |= (pattern & 63) << (channel * 6);
                }
                result[offset + frame * 3] = (byte)packed;
                result[offset + frame * 3 + 1] = (byte)(packed >>> 8);
                result[offset + frame * 3 + 2] = (byte)(packed >>> 16);
            }
            result[offset + 48] = (byte)(sequence.getInt("tempo") - 150);
            result[offset + 49] = (byte)(64 - sequence.getInt("rows"));
            result[offset + 50] = (byte)(sequence.getInt("speed") - 6);
        }
        return result;
    }

    private static JSONObject ticRate(int speed) throws JSONException {
        return speed > 0 ? AudioResources.rate(60L * (1 + speed), 1)
                : AudioResources.rate(60, 1 - speed);
    }

    private static int nativeSpeed(JSONObject sound) throws JSONException {
        JSONObject rate = sound.getJSONObject("stepRate");
        long numerator = rate.getLong("numerator");
        long denominator = rate.getLong("denominator");
        for (int speed = -4; speed <= 3; speed++) {
            JSONObject candidate = ticRate(speed);
            if (sameFraction(numerator, denominator,
                    candidate.getLong("numerator"), candidate.getLong("denominator"))) {
                return speed;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static JSONObject decodeLoop(int value) throws JSONException {
        int start = value & 15;
        int length = value >>> 4;
        return length == 0 ? null : AudioResources.loop(start, length);
    }

    private static byte encodeLoop(JSONObject lane) throws JSONException {
        JSONObject loop = AudioResources.optionalObject(lane, "loop");
        if (loop == null) return 0;
        return (byte)((loop.getInt("length") << 4) | loop.getInt("start"));
    }

    private static JSONObject emptyFlow() throws JSONException {
        return new JSONObject().put("loopStart", false)
                .put("loopEnd", false).put("stop", false);
    }

    private static int commandIndex(String command) {
        for (int index = 0; index < COMMANDS.length; index++) {
            if (COMMANDS[index].equals(command)) return index;
        }
        return 0;
    }

    private static boolean hasAudio(Tic80Cartridge cartridge, int bank) {
        return hasChunk(cartridge, Tic80Cartridge.CHUNK_SAMPLES, bank)
                || hasChunk(cartridge, Tic80Cartridge.CHUNK_WAVEFORM, bank)
                || hasChunk(cartridge, Tic80Cartridge.CHUNK_MUSIC, bank)
                || hasChunk(cartridge, Tic80Cartridge.CHUNK_PATTERNS, bank);
    }

    private static boolean hasChunk(Tic80Cartridge cartridge, int type, int bank) {
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (chunk.type == type && chunk.bank == bank) return true;
        }
        return false;
    }

    private static byte[] chunkData(Tic80Cartridge cartridge, int type, int bank, int size) {
        byte[] result = new byte[size];
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (chunk.type == type && chunk.bank == bank) {
                System.arraycopy(chunk.data, 0, result, 0, Math.min(size, chunk.data.length));
                break;
            }
        }
        return result;
    }

    private static Tic80Cartridge.Chunk audioChunk(Tic80Cartridge carrier, int type,
            int bank, byte[] encoded) {
        int temp = 0;
        byte[] payload = encoded;
        for (Tic80Cartridge.Chunk chunk : carrier.chunks()) {
            if (chunk.type != type || chunk.bank != bank) continue;
            temp = chunk.temp;
            if (chunk.data.length > encoded.length) {
                payload = Arrays.copyOf(encoded, chunk.data.length);
                System.arraycopy(chunk.data, encoded.length, payload, encoded.length,
                        chunk.data.length - encoded.length);
            }
            break;
        }
        return new Tic80Cartridge.Chunk(type, bank, temp, payload);
    }

    private static boolean isAudioType(int type) {
        return type == Tic80Cartridge.CHUNK_SAMPLES
                || type == Tic80Cartridge.CHUNK_WAVEFORM
                || type == Tic80Cartridge.CHUNK_MUSIC
                || type == Tic80Cartridge.CHUNK_PATTERNS;
    }

    private static boolean isZero(byte[] bytes) {
        for (byte value : bytes) if (value != 0) return false;
        return true;
    }

    private static Diagnostic firstError(List<Diagnostic> diagnostics) {
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic.severity == Diagnostic.Severity.ERROR) return diagnostic;
        }
        return null;
    }

    private static boolean isAuthoringPattern(JSONObject pattern) throws JSONException {
        JSONObject extensions = pattern.optJSONObject("extensions");
        if (extensions != null && extensions.optJSONObject("pixtridge.authoring") != null) {
            return true;
        }
        JSONArray rows = pattern.getJSONArray("rows");
        int playable = 0;
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            boolean hasNote = row.opt("note") instanceof Number;
            boolean hasCommand = !"none".equals(row.optString("command", "none"));
            if (hasNote) playable++;
            if (hasCommand || (hasNote && index != 0) || playable > 1) return false;
        }
        return true;
    }

    private static int signedNibble(int value) {
        value &= 15;
        return value >= 8 ? value - 16 : value;
    }

    private static int signedBits(int value, int bits) {
        int sign = 1 << (bits - 1);
        int mask = (1 << bits) - 1;
        value &= mask;
        return (value & sign) == 0 ? value : value - (1 << bits);
    }

    private static int signedByte(byte value) { return value; }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean sameFraction(long leftNumerator, long leftDenominator,
            long rightNumerator, long rightDenominator) {
        return leftNumerator * rightDenominator == rightNumerator * leftDenominator;
    }
}

package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Typed boundary for the public Pixtridge Audio IR documents.
 *
 * The editor and directory store exchange JSON, but every document is parsed and
 * validated here before it can enter a Project or reach a target compiler.
 */
final class AudioResources {
    static final String SFX_SCHEMA = "urn:pixtridge:audio:sfx:1";
    static final String MUSIC_SCHEMA = "urn:pixtridge:audio:music:1";
    static final String SFX_FORMAT = "pixtridge.sfx";
    static final String MUSIC_FORMAT = "pixtridge.music";
    static final int VERSION = 1;
    private static final Pattern EXTENSION_NAMESPACE =
            Pattern.compile("^[a-z][a-z0-9.-]*$");

    final JSONObject sfx;
    final JSONObject music;

    AudioResources(JSONObject sfx, JSONObject music) throws JSONException {
        this.sfx = canonicalObject(sfx);
        this.music = canonicalObject(music);
        requireDocument(this.sfx, SFX_SCHEMA, SFX_FORMAT);
        requireDocument(this.music, MUSIC_SCHEMA, MUSIC_FORMAT);
        validateSfxSchema(this.sfx);
        validateMusicSchema(this.music);
        String sfxProfile = profileId(this.sfx);
        String musicProfile = profileId(this.music);
        if (!sfxProfile.equals(musicProfile)) {
            throw new JSONException("SFX and music profiles do not match");
        }
    }

    String profileId() throws JSONException { return profileId(sfx); }

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("sfx", deepCopy(sfx)).put("music", deepCopy(music));
    }

    static AudioResources fromEditorResources(JSONObject resources, AudioResources fallback)
            throws JSONException {
        JSONObject audio = resources == null ? null : resources.optJSONObject("audio");
        if (audio == null) {
            if (fallback == null) throw new JSONException("Project audio resources are missing");
            return fallback;
        }
        return new AudioResources(audio.getJSONObject("sfx"), audio.getJSONObject("music"));
    }

    static JSONObject profile(String id, String version) throws JSONException {
        return new JSONObject().put("id", id).put("version", version);
    }

    static JSONObject sfxDocument(String profileId, String profileVersion, JSONArray banks)
            throws JSONException {
        return new JSONObject().put("$schema", SFX_SCHEMA).put("format", SFX_FORMAT)
                .put("version", VERSION).put("profile", profile(profileId, profileVersion))
                .put("banks", banks);
    }

    static JSONObject musicDocument(String profileId, String profileVersion, JSONArray banks)
            throws JSONException {
        return new JSONObject().put("$schema", MUSIC_SCHEMA).put("format", MUSIC_FORMAT)
                .put("version", VERSION).put("profile", profile(profileId, profileVersion))
                .put("banks", banks);
    }

    static JSONObject lane(String unit, JSONArray values, JSONObject loop) throws JSONException {
        return new JSONObject().put("unit", unit).put("values", values)
                .put("loop", loop == null ? JSONObject.NULL : loop);
    }

    static JSONObject loop(int start, int length) throws JSONException {
        return new JSONObject().put("start", start).put("length", length);
    }

    static JSONObject rate(long numerator, long denominator) throws JSONException {
        long divisor = gcd(numerator, denominator);
        return new JSONObject().put("numerator", numerator / divisor)
                .put("denominator", denominator / divisor)
                .put("unit", "steps-per-second");
    }

    static JSONArray integers(int count, int value) {
        JSONArray result = new JSONArray();
        for (int index = 0; index < count; index++) result.put(value);
        return result;
    }

    static List<Diagnostic> validateForTarget(AudioResources audio, String targetId) {
        List<Diagnostic> result = new ArrayList<>();
        if (audio == null) {
            result.add(error("audio.required", "Project audio resources are missing.", "audio"));
            return result;
        }
        try {
            if (!targetId.equals(audio.profileId())) {
                result.add(error("audio.profile.mismatch",
                        "Audio profile " + audio.profileId() + " cannot compile for " + targetId + ".",
                        "audio"));
            }
            validateUniqueBanks(audio.sfx, "audio/sfx.json", result);
            validateUniqueBanks(audio.music, "audio/music.json", result);
        } catch (JSONException error) {
            result.add(error("audio.document.invalid", error.getMessage(), "audio"));
        }
        return result;
    }

    private static void validateUniqueBanks(JSONObject document, String file,
            List<Diagnostic> result) throws JSONException {
        JSONArray banks = document.getJSONArray("banks");
        Set<Integer> ids = new HashSet<>();
        for (int index = 0; index < banks.length(); index++) {
            JSONObject bank = banks.getJSONObject(index);
            int id = bank.getInt("id");
            if (id < 0 || id > 7) {
                result.add(error("audio.bank.range", "Bank id must be between 0 and 7.", file));
            } else if (!ids.add(id)) {
                result.add(error("audio.bank.duplicate", "Duplicate bank id " + id + ".", file));
            }
        }
    }

    static JSONObject deepCopy(JSONObject value) throws JSONException {
        if (value == null) throw new JSONException("Audio document is missing");
        return new JSONObject(value.toString());
    }

    static JSONArray deepCopy(JSONArray value) throws JSONException {
        return new JSONArray(value.toString());
    }

    private static JSONObject canonicalObject(JSONObject value) throws JSONException {
        if (value == null) throw new JSONException("Audio document is missing");
        List<String> keys = new ArrayList<>();
        Iterator<String> iterator = value.keys();
        while (iterator.hasNext()) keys.add(iterator.next());
        Collections.sort(keys);
        JSONObject result = new JSONObject();
        for (String key : keys) result.put(key, canonicalValue(value.get(key)));
        return result;
    }

    private static JSONArray canonicalArray(JSONArray value) throws JSONException {
        JSONArray result = new JSONArray();
        for (int index = 0; index < value.length(); index++) {
            result.put(canonicalValue(value.get(index)));
        }
        return result;
    }

    private static Object canonicalValue(Object value) throws JSONException {
        if (value instanceof JSONObject) return canonicalObject((JSONObject) value);
        if (value instanceof JSONArray) return canonicalArray((JSONArray) value);
        return value;
    }

    static JSONObject bank(JSONObject document, int bankId) throws JSONException {
        JSONArray banks = document.getJSONArray("banks");
        for (int index = 0; index < banks.length(); index++) {
            JSONObject bank = banks.getJSONObject(index);
            if (bank.getInt("id") == bankId) return bank;
        }
        return null;
    }

    static JSONObject item(JSONArray items, int id) throws JSONException {
        for (int index = 0; index < items.length(); index++) {
            JSONObject item = items.getJSONObject(index);
            if (item.getInt("id") == id) return item;
        }
        return null;
    }

    static int intAt(JSONArray values, int index, int fallback) {
        return index < values.length() ? values.optInt(index, fallback) : fallback;
    }

    static JSONObject optionalObject(JSONObject object, String name) {
        Object value = object.opt(name);
        return value instanceof JSONObject ? (JSONObject) value : null;
    }

    static List<String> rejectUnknownKeys(JSONObject object, String... allowed) {
        Set<String> names = new HashSet<>();
        Collections.addAll(names, allowed);
        List<String> unknown = new ArrayList<>();
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!names.contains(key)) unknown.add(key);
        }
        return unknown;
    }

    static Diagnostic error(String code, String message, String file) {
        return new Diagnostic(Diagnostic.Severity.ERROR, code, message, file, null, null);
    }

    private static void requireDocument(JSONObject document, String schema, String format)
            throws JSONException {
        if (!schema.equals(document.optString("$schema"))) {
            throw new JSONException("Expected schema " + schema);
        }
        if (!format.equals(document.optString("format"))) {
            throw new JSONException("Expected format " + format);
        }
        if (document.optInt("version", -1) != VERSION) {
            throw new JSONException("Unsupported " + format + " version");
        }
        document.getJSONObject("profile").getString("id");
        document.getJSONObject("profile").getString("version");
        document.getJSONArray("banks");
    }

    private static void validateSfxSchema(JSONObject document) throws JSONException {
        rejectUnknown(document, "audio/sfx.json", "$schema", "format", "version",
                "profile", "banks", "extensions");
        validateProfile(document.getJSONObject("profile"), "audio/sfx.json/profile");
        validateExtensions(document.optJSONObject("extensions"), "audio/sfx.json/extensions");
        JSONArray banks = document.getJSONArray("banks");
        requireMax(banks, 8, "audio/sfx.json/banks");
        for (int bankIndex = 0; bankIndex < banks.length(); bankIndex++) {
            JSONObject bank = banks.getJSONObject(bankIndex);
            String path = "audio/sfx.json/banks/" + bankIndex;
            rejectUnknown(bank, path, "id", "waveforms", "sounds", "extensions");
            requireInteger(bank, "id", 0, 7, path);
            validateExtensions(bank.optJSONObject("extensions"), path + "/extensions");
            JSONArray waveforms = bank.getJSONArray("waveforms");
            requireMax(waveforms, 16, path + "/waveforms");
            for (int waveformIndex = 0; waveformIndex < waveforms.length(); waveformIndex++) {
                JSONObject waveform = waveforms.getJSONObject(waveformIndex);
                String waveformPath = path + "/waveforms/" + waveformIndex;
                rejectUnknown(waveform, waveformPath, "id", "samples", "extensions");
                requireInteger(waveform, "id", 0, 15, waveformPath);
                JSONArray samples = waveform.getJSONArray("samples");
                if (samples.length() != 32) fail(waveformPath + "/samples",
                        "must contain exactly 32 values");
                validateIntegerArray(samples, 0, 15, waveformPath + "/samples");
                validateExtensions(waveform.optJSONObject("extensions"),
                        waveformPath + "/extensions");
            }
            JSONArray sounds = bank.getJSONArray("sounds");
            requireMax(sounds, 64, path + "/sounds");
            for (int soundIndex = 0; soundIndex < sounds.length(); soundIndex++) {
                validateSoundSchema(sounds.getJSONObject(soundIndex),
                        path + "/sounds/" + soundIndex);
            }
        }
    }

    private static void validateSoundSchema(JSONObject sound, String path)
            throws JSONException {
        rejectUnknown(sound, path, "id", "name", "tickCount", "stepRate", "baseNote",
                "stereo", "reverseChord", "pitchScale", "playbackLoop", "lanes",
                "extensions");
        requireInteger(sound, "id", 0, 63, path);
        int ticks = requireInteger(sound, "tickCount", 30, 32, path);
        if (ticks != 30 && ticks != 32) fail(path + "/tickCount", "must be 30 or 32");
        if (sound.has("name") && !(sound.get("name") instanceof String)) {
            fail(path + "/name", "must be a string");
        }
        Object baseNote = sound.opt("baseNote");
        if (baseNote != null && baseNote != JSONObject.NULL) {
            requireInteger(sound, "baseNote", 0, 95, path);
        }
        JSONObject rate = sound.getJSONObject("stepRate");
        rejectUnknown(rate, path + "/stepRate", "numerator", "denominator", "unit");
        requireInteger(rate, "numerator", 1, Integer.MAX_VALUE, path + "/stepRate");
        requireInteger(rate, "denominator", 1, Integer.MAX_VALUE, path + "/stepRate");
        if (!"steps-per-second".equals(rate.getString("unit"))) {
            fail(path + "/stepRate/unit", "must be steps-per-second");
        }
        JSONObject stereo = sound.optJSONObject("stereo");
        if (stereo != null) {
            rejectUnknown(stereo, path + "/stereo", "left", "right");
            requireBoolean(stereo, "left", path + "/stereo");
            requireBoolean(stereo, "right", path + "/stereo");
        } else if (sound.has("stereo")) {
            fail(path + "/stereo", "must be an object");
        }
        if (sound.has("reverseChord")) requireBoolean(sound, "reverseChord", path);
        if (sound.has("pitchScale")) {
            int pitchScale = requireInteger(sound, "pitchScale", 1, 16, path);
            if (pitchScale != 1 && pitchScale != 16) {
                fail(path + "/pitchScale", "must be 1 or 16");
            }
        }
        validateLoop(optionalObject(sound, "playbackLoop"), path + "/playbackLoop");
        JSONObject lanes = sound.getJSONObject("lanes");
        rejectUnknown(lanes, path + "/lanes", "note", "waveform", "volume", "effect",
                "chord", "finePitch");
        Iterator<String> laneNames = lanes.keys();
        while (laneNames.hasNext()) {
            String name = laneNames.next();
            JSONObject lane = lanes.getJSONObject(name);
            String lanePath = path + "/lanes/" + name;
            rejectUnknown(lane, lanePath, "unit", "values", "loop", "extensions");
            String unit = lane.getString("unit");
            if (!Arrays.asList("absolute-semitone", "waveform-index", "amplitude",
                    "effect-index", "semitone-offset", "frequency-delta").contains(unit)) {
                fail(lanePath + "/unit", "has an unsupported value");
            }
            JSONArray values = lane.getJSONArray("values");
            requireMax(values, 32, lanePath + "/values");
            validateIntegerArray(values, Integer.MIN_VALUE, Integer.MAX_VALUE,
                    lanePath + "/values");
            validateLoop(optionalObject(lane, "loop"), lanePath + "/loop");
            validateExtensions(lane.optJSONObject("extensions"), lanePath + "/extensions");
        }
        validateExtensions(sound.optJSONObject("extensions"), path + "/extensions");
    }

    private static void validateMusicSchema(JSONObject document) throws JSONException {
        rejectUnknown(document, "audio/music.json", "$schema", "format", "version",
                "profile", "banks", "extensions");
        validateProfile(document.getJSONObject("profile"), "audio/music.json/profile");
        validateExtensions(document.optJSONObject("extensions"), "audio/music.json/extensions");
        JSONArray banks = document.getJSONArray("banks");
        requireMax(banks, 8, "audio/music.json/banks");
        for (int bankIndex = 0; bankIndex < banks.length(); bankIndex++) {
            JSONObject bank = banks.getJSONObject(bankIndex);
            String path = "audio/music.json/banks/" + bankIndex;
            rejectUnknown(bank, path, "id", "patterns", "sequences", "extensions");
            requireInteger(bank, "id", 0, 7, path);
            validateExtensions(bank.optJSONObject("extensions"), path + "/extensions");
            JSONArray patterns = bank.getJSONArray("patterns");
            requireMax(patterns, 60, path + "/patterns");
            for (int patternIndex = 0; patternIndex < patterns.length(); patternIndex++) {
                validatePatternSchema(patterns.getJSONObject(patternIndex),
                        path + "/patterns/" + patternIndex);
            }
            JSONArray sequences = bank.getJSONArray("sequences");
            requireMax(sequences, 64, path + "/sequences");
            for (int sequenceIndex = 0; sequenceIndex < sequences.length(); sequenceIndex++) {
                validateSequenceSchema(sequences.getJSONObject(sequenceIndex),
                        path + "/sequences/" + sequenceIndex);
            }
        }
    }

    private static void validatePatternSchema(JSONObject pattern, String path)
            throws JSONException {
        rejectUnknown(pattern, path, "id", "rows", "extensions");
        requireInteger(pattern, "id", 0, 59, path);
        validateExtensions(pattern.optJSONObject("extensions"), path + "/extensions");
        JSONArray rows = pattern.getJSONArray("rows");
        requireMax(rows, 64, path + "/rows");
        for (int rowIndex = 0; rowIndex < rows.length(); rowIndex++) {
            JSONObject row = rows.getJSONObject(rowIndex);
            String rowPath = path + "/rows/" + rowIndex;
            rejectUnknown(row, rowPath, "note", "sfx", "command", "param1", "param2",
                    "extensions");
            Object note = row.get("note");
            if (note != JSONObject.NULL && !(note instanceof Number)
                    && !"off".equals(note)) {
                fail(rowPath + "/note", "must be empty, off, or an integer note");
            }
            if (note instanceof Number) requireInteger(row, "note", 0, 95, rowPath);
            requireInteger(row, "sfx", 0, 63, rowPath);
            String command = row.getString("command");
            if (!Arrays.asList("none", "volume", "chord", "jump", "slide", "pitch",
                    "vibrato", "delay").contains(command)) {
                fail(rowPath + "/command", "has an unsupported value");
            }
            requireInteger(row, "param1", 0, 15, rowPath);
            requireInteger(row, "param2", 0, 15, rowPath);
            validateExtensions(row.optJSONObject("extensions"), rowPath + "/extensions");
        }
    }

    private static void validateSequenceSchema(JSONObject sequence, String path)
            throws JSONException {
        rejectUnknown(sequence, path, "id", "tempo", "speed", "rows", "frames",
                "extensions");
        requireInteger(sequence, "id", 0, 63, path);
        requireInteger(sequence, "tempo", 1, 255, path);
        requireInteger(sequence, "speed", 1, 31, path);
        requireInteger(sequence, "rows", 1, 64, path);
        validateExtensions(sequence.optJSONObject("extensions"), path + "/extensions");
        JSONArray frames = sequence.getJSONArray("frames");
        requireMax(frames, 64, path + "/frames");
        for (int frameIndex = 0; frameIndex < frames.length(); frameIndex++) {
            JSONObject frame = frames.getJSONObject(frameIndex);
            String framePath = path + "/frames/" + frameIndex;
            rejectUnknown(frame, framePath, "id", "channels", "flow", "extensions");
            requireInteger(frame, "id", 0, 63, framePath);
            JSONArray channels = frame.getJSONArray("channels");
            if (channels.length() != 4) {
                fail(framePath + "/channels", "must contain exactly four sources");
            }
            for (int channel = 0; channel < channels.length(); channel++) {
                JSONObject source = channels.optJSONObject(channel);
                if (source == null) {
                    if (!channels.isNull(channel)) {
                        fail(framePath + "/channels/" + channel,
                                "must be a source object or null");
                    }
                    continue;
                }
                String sourcePath = framePath + "/channels/" + channel;
                rejectUnknown(source, sourcePath, "kind", "id", "enabled");
                String kind = source.getString("kind");
                if (!"sfx".equals(kind) && !"pattern".equals(kind)) {
                    fail(sourcePath + "/kind", "must be sfx or pattern");
                }
                requireInteger(source, "id", 0, 63, sourcePath);
                if (source.has("enabled")) requireBoolean(source, "enabled", sourcePath);
            }
            JSONObject flow = frame.getJSONObject("flow");
            rejectUnknown(flow, framePath + "/flow", "loopStart", "loopEnd", "stop");
            requireBoolean(flow, "loopStart", framePath + "/flow");
            requireBoolean(flow, "loopEnd", framePath + "/flow");
            requireBoolean(flow, "stop", framePath + "/flow");
            validateExtensions(frame.optJSONObject("extensions"), framePath + "/extensions");
        }
    }

    private static void validateProfile(JSONObject profile, String path)
            throws JSONException {
        rejectUnknown(profile, path, "id", "version");
        String id = profile.getString("id");
        if (!Pico8CompatibleTarget.ID.equals(id) && !Tic80Target.ID.equals(id)) {
            fail(path + "/id", "has an unsupported profile");
        }
        if (profile.getString("version").isEmpty()) fail(path + "/version", "must not be empty");
    }

    private static void validateLoop(JSONObject loop, String path) throws JSONException {
        if (loop == null) return;
        rejectUnknown(loop, path, "start", "length");
        requireInteger(loop, "start", 0, Integer.MAX_VALUE, path);
        requireInteger(loop, "length", 1, Integer.MAX_VALUE, path);
    }

    private static void validateExtensions(JSONObject extensions, String path)
            throws JSONException {
        if (extensions == null) return;
        Iterator<String> names = extensions.keys();
        while (names.hasNext()) {
            String name = names.next();
            if (!EXTENSION_NAMESPACE.matcher(name).matches()) {
                fail(path + "/" + name, "is not a valid extension namespace");
            }
        }
    }

    private static int requireInteger(JSONObject object, String name, int min, int max,
            String path) throws JSONException {
        Object value = object.get(name);
        if (!(value instanceof Number)) fail(path + "/" + name, "must be an integer");
        Number number = (Number) value;
        double decimal = number.doubleValue();
        long integer = number.longValue();
        if (!Double.isFinite(decimal) || decimal != integer || integer < min || integer > max) {
            fail(path + "/" + name, "must be an integer from " + min + " to " + max);
        }
        return (int) integer;
    }

    private static void requireBoolean(JSONObject object, String name, String path)
            throws JSONException {
        if (!(object.get(name) instanceof Boolean)) {
            fail(path + "/" + name, "must be a boolean");
        }
    }

    private static void validateIntegerArray(JSONArray values, int min, int max, String path)
            throws JSONException {
        for (int index = 0; index < values.length(); index++) {
            Object value = values.get(index);
            if (!(value instanceof Number)) fail(path + "/" + index, "must be an integer");
            Number number = (Number) value;
            double decimal = number.doubleValue();
            long integer = number.longValue();
            if (!Double.isFinite(decimal) || decimal != integer || integer < min
                    || integer > max) {
                fail(path + "/" + index, "is outside the supported integer range");
            }
        }
    }

    private static void requireMax(JSONArray values, int max, String path)
            throws JSONException {
        if (values.length() > max) fail(path, "contains more than " + max + " items");
    }

    private static void rejectUnknown(JSONObject object, String path, String... allowed)
            throws JSONException {
        List<String> unknown = rejectUnknownKeys(object, allowed);
        if (!unknown.isEmpty()) fail(path + "/" + unknown.get(0), "is not a known property");
    }

    private static void fail(String path, String message) throws JSONException {
        throw new JSONException(path + " " + message);
    }

    private static String profileId(JSONObject document) throws JSONException {
        return document.getJSONObject("profile").getString("id");
    }

    private static long gcd(long left, long right) {
        left = Math.abs(left);
        right = Math.abs(right);
        while (right != 0) {
            long next = left % right;
            left = right;
            right = next;
        }
        return left == 0 ? 1 : left;
    }
}

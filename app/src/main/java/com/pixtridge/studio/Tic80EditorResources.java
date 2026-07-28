package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Legacy v1/v2 migration decoder. Current projects and the editor use typed
 * AudioResources/VisualResources through target adapters.
 */
@Deprecated
final class Tic80EditorResources {
    private static final byte[] SWEETIE_16 = new byte[] {
            0x1a, 0x1c, 0x2c, 0x5d, 0x27, 0x5d, (byte) 0xb1, 0x3e, 0x53,
            (byte) 0xef, 0x7d, 0x57, (byte) 0xff, (byte) 0xcd, 0x75,
            (byte) 0xa7, (byte) 0xf0, 0x70, 0x38, (byte) 0xb7, 0x64, 0x25,
            0x71, 0x79, 0x29, 0x36, 0x6f, 0x3b, 0x5d, (byte) 0xc9, 0x41,
            (byte) 0xa6, (byte) 0xf6, 0x73, (byte) 0xef, (byte) 0xf7,
            (byte) 0xf4, (byte) 0xf4, (byte) 0xf4, (byte) 0x94, (byte) 0xb0,
            (byte) 0xc2, 0x56, 0x6c, (byte) 0x86, 0x33, 0x3c, 0x57
    };
    private static final Map<String, Integer> RESOURCE_TYPES = new HashMap<>();
    static {
        RESOURCE_TYPES.put("tiles", Tic80Cartridge.CHUNK_TILES);
        RESOURCE_TYPES.put("sprites", Tic80Cartridge.CHUNK_SPRITES);
        RESOURCE_TYPES.put("mapBanks", Tic80Cartridge.CHUNK_MAP);
        RESOURCE_TYPES.put("flags", Tic80Cartridge.CHUNK_FLAGS);
        RESOURCE_TYPES.put("samples", Tic80Cartridge.CHUNK_SAMPLES);
        RESOURCE_TYPES.put("waveforms", Tic80Cartridge.CHUNK_WAVEFORM);
        RESOURCE_TYPES.put("palette", Tic80Cartridge.CHUNK_PALETTE);
        RESOURCE_TYPES.put("music", Tic80Cartridge.CHUNK_MUSIC);
        RESOURCE_TYPES.put("patterns", Tic80Cartridge.CHUNK_PATTERNS);
    }

    private Tic80EditorResources() {}

    static JSONObject toJson(Tic80Cartridge cartridge) throws JSONException {
        JSONObject result = new JSONObject().put("formatVersion", 1).put("target", Tic80Target.ID);
        for (Map.Entry<String, Integer> resource : RESOURCE_TYPES.entrySet()) {
            JSONArray banks = new JSONArray();
            for (int bank = 0; bank < Tic80Cartridge.BANKS; bank++) {
                Tic80Cartridge.Chunk found = find(cartridge, resource.getValue(), bank);
                banks.put(found == null ? JSONObject.NULL
                        : Base64.getEncoder().encodeToString(found.data));
            }
            result.put(resource.getKey(), banks);
        }
        result.put("gfx", graphicsLines(data(cartridge, Tic80Cartridge.CHUNK_TILES, 0, 8192)));
        result.put("gff", byteLines(data(cartridge, Tic80Cartridge.CHUNK_FLAGS, 0, 512),
                128));
        result.put("map", byteLines(data(cartridge, Tic80Cartridge.CHUNK_MAP, 0,
                240 * 136), 240));
        byte[] colors = data(cartridge, Tic80Cartridge.CHUNK_PALETTE, 0, 48);
        if (allZero(colors) && find(cartridge, Tic80Cartridge.CHUNK_DEFAULT, 0) != null) {
            colors = SWEETIE_16.clone();
        }
        result.put("paletteColors", paletteColors(colors));
        JSONArray preserved = new JSONArray();
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (!chunk.known()) {
                preserved.put(new JSONObject().put("type", chunk.type).put("bank", chunk.bank)
                        .put("temp", chunk.temp)
                        .put("data", Base64.getEncoder().encodeToString(chunk.data)));
            }
        }
        return result.put("preservedUnknownChunks", preserved);
    }

    static Tic80Cartridge apply(Tic80Cartridge original, JSONObject resources)
            throws JSONException {
        if (resources == null || !Tic80Target.ID.equals(resources.optString("target"))) {
            return original;
        }
        Set<Integer> replacedTypes = new HashSet<>();
        List<Tic80Cartridge.Chunk> replacements = new ArrayList<>();
        for (Map.Entry<String, Integer> resource : RESOURCE_TYPES.entrySet()) {
            JSONArray banks = resources.optJSONArray(resource.getKey());
            if (banks == null) continue;
            replacedTypes.add(resource.getValue());
            int limit = Math.min(banks.length(), Tic80Cartridge.BANKS);
            for (int bank = 0; bank < limit; bank++) {
                if (banks.isNull(bank)) continue;
                byte[] data;
                try {
                    data = Base64.getDecoder().decode(banks.getString(bank));
                } catch (IllegalArgumentException error) {
                    throw new JSONException(resource.getKey() + " bank " + bank
                            + " is not valid Base64");
                }
                replacements.add(new Tic80Cartridge.Chunk(
                        resource.getValue(), bank, 0, data));
            }
        }
        List<Tic80Cartridge.Chunk> result = new ArrayList<>();
        for (Tic80Cartridge.Chunk chunk : original.chunks()) {
            if (!replacedTypes.contains(chunk.type)) result.add(chunk);
        }
        result.addAll(replacements);
        replaceEditorChunk(result, resources, "gfx", Tic80Cartridge.CHUNK_TILES,
                graphicsBytes(resources.optJSONArray("gfx")));
        replaceEditorChunk(result, resources, "gff", Tic80Cartridge.CHUNK_FLAGS,
                lineBytes(resources.optJSONArray("gff"), 128, 512));
        replaceEditorChunk(result, resources, "map", Tic80Cartridge.CHUNK_MAP,
                lineBytes(resources.optJSONArray("map"), 240, 240 * 136));
        return new Tic80Cartridge(result);
    }

    static JSONObject subset(JSONObject all, String... names) throws JSONException {
        JSONObject result = new JSONObject().put("formatVersion", 1).put("target", Tic80Target.ID);
        for (String name : names) if (all.has(name)) result.put(name, all.get(name));
        return result;
    }

    private static Tic80Cartridge.Chunk find(Tic80Cartridge cartridge, int type, int bank) {
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (chunk.type == type && chunk.bank == bank) return chunk;
        }
        return null;
    }

    private static byte[] data(Tic80Cartridge cartridge, int type, int bank, int size) {
        byte[] result = new byte[size];
        Tic80Cartridge.Chunk chunk = find(cartridge, type, bank);
        if (chunk != null) System.arraycopy(chunk.data, 0, result, 0,
                Math.min(result.length, chunk.data.length));
        return result;
    }

    private static JSONArray graphicsLines(byte[] packed) {
        JSONArray lines = new JSONArray();
        for (int y = 0; y < 128; y++) {
            StringBuilder row = new StringBuilder(128);
            for (int x = 0; x < 128; x++) {
                int pixel = y * 128 + x;
                int value = packed[pixel >> 1] & 0xff;
                row.append(Integer.toHexString((pixel & 1) == 0 ? value & 15 : value >> 4));
            }
            lines.put(row.toString());
        }
        return lines;
    }

    private static byte[] graphicsBytes(JSONArray lines) throws JSONException {
        if (lines == null) return null;
        byte[] result = new byte[8192];
        for (int y = 0; y < 128; y++) {
            String row = y < lines.length() ? lines.optString(y, "") : "";
            for (int x = 0; x < 128; x++) {
                int nibble = x < row.length() ? Character.digit(row.charAt(x), 16) : 0;
                if (nibble < 0) throw new JSONException("gfx contains a non-hex pixel");
                int pixel = y * 128 + x;
                if ((pixel & 1) == 0) result[pixel >> 1] = (byte) nibble;
                else result[pixel >> 1] |= (byte) (nibble << 4);
            }
        }
        return result;
    }

    private static JSONArray byteLines(byte[] bytes, int width) {
        JSONArray lines = new JSONArray();
        int rows = (bytes.length + width - 1) / width;
        for (int y = 0; y < rows; y++) {
            StringBuilder row = new StringBuilder(width * 2);
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int value = index < bytes.length ? bytes[index] & 0xff : 0;
                row.append(Character.forDigit(value >> 4, 16))
                        .append(Character.forDigit(value & 15, 16));
            }
            lines.put(row.toString());
        }
        return lines;
    }

    private static byte[] lineBytes(JSONArray lines, int width, int size)
            throws JSONException {
        if (lines == null) return null;
        byte[] result = new byte[size];
        int rows = (size + width - 1) / width;
        for (int y = 0; y < rows; y++) {
            String row = y < lines.length() ? lines.optString(y, "") : "";
            for (int x = 0; x < width && y * width + x < size; x++) {
                int offset = x * 2;
                if (offset + 2 > row.length()) continue;
                try {
                    result[y * width + x] = (byte) Integer.parseInt(
                            row.substring(offset, offset + 2), 16);
                } catch (NumberFormatException error) {
                    throw new JSONException("resource row contains a non-hex byte");
                }
            }
        }
        return result;
    }

    private static JSONArray paletteColors(byte[] rgb) {
        JSONArray result = new JSONArray();
        for (int index = 0; index < 16; index++) {
            int offset = index * 3;
            result.put(String.format("#%02x%02x%02x", rgb[offset] & 0xff,
                    rgb[offset + 1] & 0xff, rgb[offset + 2] & 0xff));
        }
        return result;
    }

    private static boolean allZero(byte[] bytes) {
        for (byte value : bytes) if (value != 0) return false;
        return true;
    }

    private static void replaceEditorChunk(List<Tic80Cartridge.Chunk> chunks,
            JSONObject resources, String key, int type, byte[] bytes) {
        if (!resources.has(key) || bytes == null) return;
        for (int index = chunks.size() - 1; index >= 0; index--) {
            Tic80Cartridge.Chunk chunk = chunks.get(index);
            if (chunk.type == type && chunk.bank == 0) chunks.remove(index);
        }
        chunks.add(new Tic80Cartridge.Chunk(type, 0, 0, bytes));
    }
}

package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Tic80VisualAdapter implements VisualTargetAdapter {
    private static final String PROFILE_VERSION = "1.1.2837";
    private static final int BANKS = 8;
    private static final int SHEET_SIZE = 128;
    private static final int PACKED_SHEET_SIZE = 8192;
    private static final int FLAGS = 512;
    private static final int MAP_WIDTH = 240;
    private static final int MAP_HEIGHT = 136;
    private static final int MAP_SIZE = MAP_WIDTH * MAP_HEIGHT;
    private static final int PALETTE_COLORS = 16;
    private static final int PALETTE_BYTES = 48;
    private static final int PALETTES_SIZE = 96;
    private static final byte[] SWEETIE_16 = {
            0x1a, 0x1c, 0x2c, 0x5d, 0x27, 0x5d, (byte) 0xb1, 0x3e, 0x53,
            (byte) 0xef, 0x7d, 0x57, (byte) 0xff, (byte) 0xcd, 0x75,
            (byte) 0xa7, (byte) 0xf0, 0x70, 0x38, (byte) 0xb7, 0x64, 0x25,
            0x71, 0x79, 0x29, 0x36, 0x6f, 0x3b, 0x5d, (byte) 0xc9, 0x41,
            (byte) 0xa6, (byte) 0xf6, 0x73, (byte) 0xef, (byte) 0xf7,
            (byte) 0xf4, (byte) 0xf4, (byte) 0xf4, (byte) 0x94, (byte) 0xb0,
            (byte) 0xc2, 0x56, 0x6c, (byte) 0x86, 0x33, 0x3c, 0x57
    };

    @Override public String targetId() { return Tic80Target.ID; }

    @Override public VisualResources createDefault() throws JSONException {
        return decode(Tic80Cartridge.defaultLua(""));
    }

    @Override public VisualResources importVisual(String carrier) throws JSONException {
        return decode(Tic80Target.deserialize(carrier));
    }

    private VisualResources decode(Tic80Cartridge cartridge) throws JSONException {
        JSONArray palettes = new JSONArray();
        JSONArray spriteBanks = new JSONArray();
        JSONArray mapBanks = new JSONArray();
        for (int bank = 0; bank < BANKS; bank++) {
            ChunkBytes tiles = chunk(cartridge, Tic80Cartridge.CHUNK_TILES,
                    bank, PACKED_SHEET_SIZE, null);
            ChunkBytes sprites = chunk(cartridge, Tic80Cartridge.CHUNK_SPRITES,
                    bank, PACKED_SHEET_SIZE, null);
            ChunkBytes flags = chunk(cartridge, Tic80Cartridge.CHUNK_FLAGS,
                    bank, FLAGS, null);
            ChunkBytes map = chunk(cartridge, Tic80Cartridge.CHUNK_MAP,
                    bank, MAP_SIZE, null);
            byte[] defaultPalette = new byte[PALETTES_SIZE];
            if (hasChunk(cartridge, Tic80Cartridge.CHUNK_DEFAULT, bank)) {
                System.arraycopy(SWEETIE_16, 0, defaultPalette, 0, PALETTE_BYTES);
            }
            ChunkBytes palette = chunk(cartridge, Tic80Cartridge.CHUNK_PALETTE,
                    bank, PALETTES_SIZE, defaultPalette);

            palettes.put(palette(bank, "vbank0", "display", palette.data, 0,
                    chunkExtension(palette)));
            palettes.put(palette(bank, "vbank1", "display", palette.data, PALETTE_BYTES,
                    new JSONObject()));

            JSONObject tilesSheet = sheet("tiles", "tiles", unpack4(tiles.data),
                    bank, chunkExtension(tiles));
            JSONObject spritesSheet = sheet("sprites", "sprites", unpack4(sprites.data),
                    bank, chunkExtension(sprites));
            JSONArray flagValues = new JSONArray();
            for (byte value : flags.data) flagValues.put(value & 255);
            JSONObject spriteBank = new JSONObject().put("id", bank)
                    .put("sheets", new JSONArray().put(tilesSheet).put(spritesSheet))
                    .put("flags", new JSONObject().put("bitCount", 8)
                            .put("values", flagValues)
                            .put("extensions", chunkExtension(flags)))
                    .put("extensions", new JSONObject());
            spriteBanks.put(spriteBank);

            JSONObject layer = new JSONObject().put("id", 0).put("name", "map")
                    .put("visible", true)
                    .put("cells", VisualResources.raster(MAP_WIDTH, MAP_HEIGHT, map.data))
                    .put("extensions", new JSONObject());
            JSONObject mapObject = new JSONObject().put("id", 0).put("name", "map")
                    .put("width", MAP_WIDTH).put("height", MAP_HEIGHT)
                    .put("tileset", new JSONObject().put("bank", bank).put("sheet", "tiles"))
                    .put("layers", new JSONArray().put(layer))
                    .put("extensions", chunkExtension(map));
            mapBanks.put(new JSONObject().put("id", bank)
                    .put("maps", new JSONArray().put(mapObject))
                    .put("extensions", new JSONObject()));
        }
        return new VisualResources(
                VisualResources.palettesDocument(targetId(), PROFILE_VERSION, palettes),
                VisualResources.spritesDocument(targetId(), PROFILE_VERSION, spriteBanks),
                VisualResources.tilemapsDocument(targetId(), PROFILE_VERSION, mapBanks),
                VisualResources.artworkDocument(targetId(), PROFILE_VERSION, new JSONArray()));
    }

    @Override public List<Diagnostic> validate(VisualResources visual) {
        List<Diagnostic> result = new ArrayList<>(
                VisualResources.validateForTarget(visual, targetId()));
        if (!result.isEmpty()) return result;
        try {
            if (visual.sprites.getJSONArray("banks").length() != BANKS
                    || visual.tilemaps.getJSONArray("banks").length() != BANKS
                    || visual.palettes.getJSONArray("palettes").length() != BANKS * 2
                    || visual.artwork.getJSONArray("items").length() != 0) {
                result.add(VisualResources.error("tic80.visual.capacity",
                        "TIC-80 Visual IR requires 8 banks, 2 palettes per bank, "
                                + "and no cartridge artwork.", "visual"));
                return result;
            }
            for (int bank = 0; bank < BANKS; bank++) {
                JSONObject spriteBank = VisualResources.bank(visual.sprites, bank);
                JSONObject mapBank = VisualResources.bank(visual.tilemaps, bank);
                if (spriteBank == null || mapBank == null) {
                    result.add(VisualResources.error("tic80.visual.bank",
                            "TIC-80 visual bank " + bank + " is missing.",
                            "visual#bank/" + bank));
                    continue;
                }
                validateSheet(spriteBank, bank, "tiles", result);
                validateSheet(spriteBank, bank, "sprites", result);
                JSONArray flags = spriteBank.getJSONObject("flags").getJSONArray("values");
                if (flags.length() != FLAGS) {
                    result.add(VisualResources.error("tic80.flags.shape",
                            "TIC-80 bank " + bank + " requires exactly 512 flags.",
                            "graphics/sprites.json#bank/" + bank + "/flags"));
                }
                JSONObject map = VisualResources.map(mapBank, 0);
                if (map == null || map.getInt("width") != MAP_WIDTH
                        || map.getInt("height") != MAP_HEIGHT
                        || map.getJSONArray("layers").length() != 1
                        || map.getJSONObject("tileset").getInt("bank") != bank
                        || !"tiles".equals(map.getJSONObject("tileset").getString("sheet"))) {
                    result.add(VisualResources.error("tic80.map.shape",
                            "TIC-80 bank " + bank + " requires one 240x136 map using tiles.",
                            "maps/maps.json#bank/" + bank));
                } else {
                    validateRaster(map.getJSONArray("layers").getJSONObject(0)
                                    .getJSONObject("cells"), MAP_WIDTH, MAP_HEIGHT, 255,
                            "maps/maps.json#bank/" + bank + "/map/0", result);
                }
                validatePalette(visual, bank, "vbank0", result);
                validatePalette(visual, bank, "vbank1", result);
            }
        } catch (JSONException error) {
            result.add(VisualResources.error("visual.document.invalid",
                    error.getMessage(), "visual"));
        }
        return result;
    }

    @Override public String compileIntoCarrier(String carrier, VisualResources visual)
            throws JSONException {
        List<Diagnostic> diagnostics = validate(visual);
        if (!diagnostics.isEmpty()) {
            throw new JSONException(diagnostics.get(0).code + ": " + diagnostics.get(0).message);
        }
        Tic80Cartridge original = Tic80Target.deserialize(carrier);
        List<Tic80Cartridge.Chunk> chunks = new ArrayList<>();
        for (Tic80Cartridge.Chunk chunk : original.chunks()) {
            if (!isVisualType(chunk.type)) chunks.add(chunk);
        }
        for (int bank = 0; bank < BANKS; bank++) {
            JSONObject spriteBank = VisualResources.bank(visual.sprites, bank);
            JSONObject tiles = VisualResources.sheet(spriteBank, "tiles");
            JSONObject sprites = VisualResources.sheet(spriteBank, "sprites");
            byte[] tileData = pack4(VisualResources.decodeRaster(
                    tiles.getJSONObject("raster"), sheetPath(bank, "tiles")));
            byte[] spriteData = pack4(VisualResources.decodeRaster(
                    sprites.getJSONObject("raster"), sheetPath(bank, "sprites")));
            JSONArray flagValues = spriteBank.getJSONObject("flags").getJSONArray("values");
            byte[] flagData = new byte[FLAGS];
            for (int index = 0; index < FLAGS; index++) {
                flagData[index] = (byte) flagValues.getInt(index);
            }
            JSONObject map = VisualResources.map(VisualResources.bank(visual.tilemaps, bank), 0);
            byte[] mapData = VisualResources.decodeRaster(
                    map.getJSONArray("layers").getJSONObject(0).getJSONObject("cells"),
                    "maps/maps.json#bank/" + bank + "/map/0");
            byte[] paletteData = encodePalettes(visual, bank);

            addChunk(chunks, Tic80Cartridge.CHUNK_TILES, bank, tileData,
                    tiles.optJSONObject("extensions"), false);
            addChunk(chunks, Tic80Cartridge.CHUNK_SPRITES, bank, spriteData,
                    sprites.optJSONObject("extensions"), false);
            addChunk(chunks, Tic80Cartridge.CHUNK_FLAGS, bank, flagData,
                    spriteBank.getJSONObject("flags").optJSONObject("extensions"), false);
            addChunk(chunks, Tic80Cartridge.CHUNK_MAP, bank, mapData,
                    map.optJSONObject("extensions"), false);
            JSONObject paletteExtensions = VisualResources.palette(
                    visual.palettes, bank, "vbank0").optJSONObject("extensions");
            byte[] implicitPalette = new byte[PALETTES_SIZE];
            System.arraycopy(SWEETIE_16, 0, implicitPalette, 0, PALETTE_BYTES);
            boolean implicitDefault = hasChunk(original, Tic80Cartridge.CHUNK_DEFAULT, bank)
                    && !chunkPresent(paletteExtensions)
                    && Arrays.equals(paletteData, implicitPalette);
            if (!implicitDefault) {
                addChunk(chunks, Tic80Cartridge.CHUNK_PALETTE, bank, paletteData,
                        paletteExtensions, false);
            }
        }
        return Tic80Target.serialize(new Tic80Cartridge(chunks));
    }

    @Override public JSONObject previewProfile() throws JSONException {
        return new JSONObject().put("id", targetId()).put("banks", BANKS)
                .put("palettes", new JSONObject().put("banks", BANKS)
                        .put("perBank", 2).put("colors", PALETTE_COLORS)
                        .put("editable", true))
                .put("sheets", new JSONArray()
                        .put(sheetCapability("tiles"))
                        .put(sheetCapability("sprites")))
                .put("flags", new JSONObject().put("banks", BANKS)
                        .put("count", FLAGS).put("bits", 8))
                .put("maps", new JSONObject().put("banks", BANKS)
                        .put("width", MAP_WIDTH).put("height", MAP_HEIGHT)
                        .put("layers", 1))
                .put("artwork", new JSONArray())
                .put("sharedProjection", JSONObject.NULL);
    }

    private static void validateSheet(JSONObject bank, int bankId, String id,
            List<Diagnostic> result) throws JSONException {
        JSONObject sheet = VisualResources.sheet(bank, id);
        if (sheet == null || sheet.getInt("tileWidth") != 8
                || sheet.getInt("tileHeight") != 8
                || sheet.getInt("columns") != 16 || sheet.getInt("rows") != 16) {
            result.add(VisualResources.error("tic80.sheet.shape",
                    "TIC-80 " + id + " sheet must contain 256 8x8 items.",
                    sheetPath(bankId, id)));
            return;
        }
        validateRaster(sheet.getJSONObject("raster"), SHEET_SIZE, SHEET_SIZE, 15,
                sheetPath(bankId, id), result);
        JSONObject palette = sheet.getJSONObject("palette");
        if (palette.getInt("bank") != bankId
                || !"vbank0".equals(palette.getString("id"))) {
            result.add(VisualResources.error("tic80.sheet.palette",
                    "TIC-80 sheets must reference their bank's vbank0 palette.",
                    sheetPath(bankId, id) + "/palette"));
        }
    }

    private static void validatePalette(VisualResources visual, int bank, String id,
            List<Diagnostic> result) throws JSONException {
        JSONObject palette = VisualResources.palette(visual.palettes, bank, id);
        if (palette == null || palette.getJSONArray("colors").length() != PALETTE_COLORS) {
            result.add(VisualResources.error("tic80.palette.shape",
                    "TIC-80 " + id + " in bank " + bank + " requires 16 colors.",
                    "graphics/palettes.json#bank/" + bank + "/" + id));
        }
    }

    private static void validateRaster(JSONObject raster, int width, int height, int max,
            String path, List<Diagnostic> result) throws JSONException {
        if (raster.getInt("width") != width || raster.getInt("height") != height) {
            result.add(VisualResources.error("visual.raster.shape",
                    "Expected " + width + "x" + height + " raster.", path));
            return;
        }
        byte[] values = VisualResources.decodeRaster(raster, path);
        for (int index = 0; index < values.length; index++) {
            if ((values[index] & 255) > max) {
                result.add(VisualResources.error("visual.raster.range",
                        "Value at index " + index + " exceeds " + max + ".", path));
                return;
            }
        }
    }

    private static JSONObject sheet(String id, String role, byte[] pixels, int bank,
            JSONObject extensions) throws JSONException {
        return new JSONObject().put("id", id).put("role", role)
                .put("tileWidth", 8).put("tileHeight", 8)
                .put("columns", 16).put("rows", 16)
                .put("raster", VisualResources.raster(SHEET_SIZE, SHEET_SIZE, pixels))
                .put("palette", new JSONObject().put("bank", bank).put("id", "vbank0"))
                .put("extensions", extensions);
    }

    private static JSONObject palette(int bank, String id, String role, byte[] data,
            int offset, JSONObject extensions) throws JSONException {
        JSONArray colors = new JSONArray();
        for (int index = 0; index < PALETTE_COLORS; index++) {
            int base = offset + index * 3;
            colors.put(String.format("#%02x%02x%02x", data[base] & 255,
                    data[base + 1] & 255, data[base + 2] & 255));
        }
        return new JSONObject().put("id", id).put("bank", bank).put("role", role)
                .put("colors", colors).put("transparentIndexes", new JSONArray().put(0))
                .put("extensions", extensions);
    }

    private static byte[] encodePalettes(VisualResources visual, int bank)
            throws JSONException {
        byte[] result = new byte[PALETTES_SIZE];
        for (int vbank = 0; vbank < 2; vbank++) {
            JSONArray colors = VisualResources.palette(
                    visual.palettes, bank, "vbank" + vbank).getJSONArray("colors");
            for (int index = 0; index < PALETTE_COLORS; index++) {
                String color = colors.getString(index);
                int value = Integer.parseInt(color.substring(1), 16);
                int offset = vbank * PALETTE_BYTES + index * 3;
                result[offset] = (byte) (value >>> 16);
                result[offset + 1] = (byte) (value >>> 8);
                result[offset + 2] = (byte) value;
            }
        }
        return result;
    }

    private static byte[] unpack4(byte[] packed) {
        byte[] result = new byte[packed.length * 2];
        for (int index = 0; index < packed.length; index++) {
            int value = packed[index] & 255;
            result[index * 2] = (byte) (value & 15);
            result[index * 2 + 1] = (byte) (value >>> 4);
        }
        return result;
    }

    private static byte[] pack4(byte[] unpacked) {
        byte[] result = new byte[unpacked.length / 2];
        for (int index = 0; index < result.length; index++) {
            result[index] = (byte) ((unpacked[index * 2] & 15)
                    | (unpacked[index * 2 + 1] & 15) << 4);
        }
        return result;
    }

    private static ChunkBytes chunk(Tic80Cartridge cartridge, int type, int bank,
            int size, byte[] defaults) {
        byte[] data = defaults == null ? new byte[size] : defaults.clone();
        Tic80Cartridge.Chunk found = null;
        for (Tic80Cartridge.Chunk item : cartridge.chunks()) {
            if (item.type == type && item.bank == bank) {
                found = item;
                break;
            }
        }
        if (found == null) return new ChunkBytes(data, 0, new byte[0], false);
        System.arraycopy(found.data, 0, data, 0, Math.min(size, found.data.length));
        byte[] suffix = found.data.length > size
                ? Arrays.copyOfRange(found.data, size, found.data.length) : new byte[0];
        return new ChunkBytes(data, found.temp, suffix, true);
    }

    private static JSONObject chunkExtension(ChunkBytes bytes) throws JSONException {
        JSONObject extension = new JSONObject().put("temp", bytes.temp)
                .put("present", bytes.present);
        if (bytes.suffix.length > 0) {
            extension.put("suffix", Base64.getEncoder().encodeToString(bytes.suffix));
        }
        return new JSONObject().put("tic80.chunk", extension);
    }

    private static void addChunk(List<Tic80Cartridge.Chunk> chunks, int type, int bank,
            byte[] semanticData, JSONObject extensions, boolean force)
            throws JSONException {
        JSONObject chunk = extensions == null ? null
                : extensions.optJSONObject("tic80.chunk");
        boolean present = chunk != null && chunk.optBoolean("present", false);
        if (!force && !present && isZero(semanticData)) return;
        int temp = chunk == null ? 0 : chunk.optInt("temp", 0);
        byte[] suffix = new byte[0];
        if (chunk != null && chunk.has("suffix")) {
            try {
                suffix = Base64.getDecoder().decode(chunk.getString("suffix"));
            } catch (IllegalArgumentException error) {
                throw new JSONException("tic80.chunk suffix is invalid Base64");
            }
        }
        byte[] data = Arrays.copyOf(semanticData, semanticData.length + suffix.length);
        System.arraycopy(suffix, 0, data, semanticData.length, suffix.length);
        chunks.add(new Tic80Cartridge.Chunk(type, bank, temp, data));
    }

    private static boolean chunkPresent(JSONObject extensions) {
        JSONObject chunk = extensions == null ? null
                : extensions.optJSONObject("tic80.chunk");
        return chunk != null && chunk.optBoolean("present", false);
    }

    private static boolean isVisualType(int type) {
        return type == Tic80Cartridge.CHUNK_TILES
                || type == Tic80Cartridge.CHUNK_SPRITES
                || type == Tic80Cartridge.CHUNK_MAP
                || type == Tic80Cartridge.CHUNK_FLAGS
                || type == Tic80Cartridge.CHUNK_PALETTE;
    }

    private static boolean hasChunk(Tic80Cartridge cartridge, int type, int bank) {
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (chunk.type == type && chunk.bank == bank) return true;
        }
        return false;
    }

    private static boolean isZero(byte[] values) {
        for (byte value : values) if (value != 0) return false;
        return true;
    }

    private static JSONObject sheetCapability(String id) throws JSONException {
        return new JSONObject().put("id", id).put("banks", BANKS).put("count", 256)
                .put("explicitCount", 256).put("derivedStart", JSONObject.NULL)
                .put("tileWidth", 8).put("tileHeight", 8);
    }

    private static String sheetPath(int bank, String id) {
        return "graphics/sprites.json#bank/" + bank + "/sheet/" + id;
    }

    private static final class ChunkBytes {
        final byte[] data;
        final int temp;
        final byte[] suffix;
        final boolean present;

        ChunkBytes(byte[] data, int temp, byte[] suffix, boolean present) {
            this.data = data;
            this.temp = temp;
            this.suffix = suffix;
            this.present = present;
        }
    }
}

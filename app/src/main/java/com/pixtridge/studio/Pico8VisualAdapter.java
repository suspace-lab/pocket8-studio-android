package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Pico8VisualAdapter implements VisualTargetAdapter {
    private static final String PROFILE_VERSION = "42";
    private static final int SHEET_WIDTH = 128;
    private static final int OWNED_SHEET_HEIGHT = 64;
    private static final int MAP_WIDTH = 128;
    private static final int MAP_HEIGHT = 64;
    private static final int LABEL_SIZE = 128;
    private static final String[] DISPLAY_PALETTE = {
            "#000000", "#1d2b53", "#7e2553", "#008751",
            "#ab5236", "#5f574f", "#c2c3c7", "#fff1e8",
            "#ff004d", "#ffa300", "#ffec27", "#00e436",
            "#29adff", "#83769c", "#ff77a8", "#ffccaa"
    };
    private static final String[] LABEL_PALETTE = {
            "#000000", "#1d2b53", "#7e2553", "#008751",
            "#ab5236", "#5f574f", "#c2c3c7", "#fff1e8",
            "#ff004d", "#ffa300", "#ffec27", "#00e436",
            "#29adff", "#83769c", "#ff77a8", "#ffccaa",
            "#291814", "#111d35", "#422136", "#125359",
            "#742f29", "#49333b", "#a28879", "#f3ef7d",
            "#be1250", "#ff6c24", "#a8e72e", "#00b543",
            "#065ab5", "#754665", "#ff6e59", "#ff9d81"
    };

    @Override public String targetId() { return Pico8CompatibleTarget.ID; }

    @Override public VisualResources createDefault() throws JSONException {
        return decode(P8ProjectCodec.parse(""));
    }

    @Override public VisualResources importVisual(String carrier) throws JSONException {
        return decode(P8ProjectCodec.parse(carrier));
    }

    private VisualResources decode(P8ProjectCodec.Document document) throws JSONException {
        String[] gfx = lines(document.section("gfx"), 128, 128);
        byte[] ownedPixels = new byte[SHEET_WIDTH * OWNED_SHEET_HEIGHT];
        for (int y = 0; y < OWNED_SHEET_HEIGHT; y++) {
            for (int x = 0; x < SHEET_WIDTH; x++) {
                ownedPixels[y * SHEET_WIDTH + x] = (byte) nibble(gfx[y].charAt(x));
            }
        }

        String[] mapLines = lines(document.section("map"), 32, 256);
        byte[] cells = new byte[MAP_WIDTH * MAP_HEIGHT];
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < MAP_WIDTH; x++) {
                cells[y * MAP_WIDTH + x] = (byte) byteHex(mapLines[y], x * 2);
            }
        }
        for (int y = 32; y < MAP_HEIGHT; y++) {
            int firstGfxRow = 64 + (y - 32) * 2;
            for (int x = 0; x < MAP_WIDTH; x++) {
                String row = gfx[firstGfxRow + x / 64];
                int offset = (x % 64) * 2;
                int low = nibble(row.charAt(offset));
                int high = nibble(row.charAt(offset + 1));
                cells[y * MAP_WIDTH + x] = (byte) (low | high << 4);
            }
        }

        String[] flagLines = lines(document.section("gff"), 2, 256);
        JSONArray flags = new JSONArray();
        for (int id = 0; id < 256; id++) {
            flags.put(byteHex(flagLines[id / 128], (id % 128) * 2));
        }

        String[] labelLines = lines(document.section("label"), LABEL_SIZE, LABEL_SIZE);
        byte[] label = new byte[LABEL_SIZE * LABEL_SIZE];
        for (int y = 0; y < LABEL_SIZE; y++) {
            for (int x = 0; x < LABEL_SIZE; x++) {
                char value = labelLines[y].charAt(x);
                label[y * LABEL_SIZE + x] = (byte) labelIndex(value);
            }
        }

        JSONArray palettes = new JSONArray()
                .put(palette("display", "display", DISPLAY_PALETTE))
                .put(palette("label", "label", LABEL_PALETTE));
        JSONObject sheet = new JSONObject().put("id", "shared").put("role", "shared")
                .put("tileWidth", 8).put("tileHeight", 8)
                .put("columns", 16).put("rows", 8)
                .put("raster", VisualResources.raster(
                        SHEET_WIDTH, OWNED_SHEET_HEIGHT, ownedPixels))
                .put("palette", ref(0, "display"))
                .put("extensions", new JSONObject());
        JSONObject spriteBank = new JSONObject().put("id", 0)
                .put("sheets", new JSONArray().put(sheet))
                .put("flags", new JSONObject().put("bitCount", 8).put("values", flags)
                        .put("extensions", new JSONObject()))
                .put("extensions", new JSONObject());
        JSONObject layer = new JSONObject().put("id", 0).put("name", "map")
                .put("visible", true)
                .put("cells", VisualResources.raster(MAP_WIDTH, MAP_HEIGHT, cells))
                .put("extensions", new JSONObject());
        JSONObject map = new JSONObject().put("id", 0).put("name", "map")
                .put("width", MAP_WIDTH).put("height", MAP_HEIGHT)
                .put("tileset", tileset(0, "shared"))
                .put("layers", new JSONArray().put(layer))
                .put("extensions", new JSONObject());
        JSONObject mapBank = new JSONObject().put("id", 0)
                .put("maps", new JSONArray().put(map))
                .put("extensions", new JSONObject());
        JSONObject artwork = new JSONObject().put("id", "cartridge-label")
                .put("role", "cartridge-label")
                .put("raster", VisualResources.raster(LABEL_SIZE, LABEL_SIZE, label))
                .put("palette", ref(0, "label"))
                .put("extensions", new JSONObject());
        return new VisualResources(
                VisualResources.palettesDocument(targetId(), PROFILE_VERSION, palettes),
                VisualResources.spritesDocument(targetId(), PROFILE_VERSION,
                        new JSONArray().put(spriteBank)),
                VisualResources.tilemapsDocument(targetId(), PROFILE_VERSION,
                        new JSONArray().put(mapBank)),
                VisualResources.artworkDocument(targetId(), PROFILE_VERSION,
                        new JSONArray().put(artwork)));
    }

    @Override public List<Diagnostic> validate(VisualResources visual) {
        List<Diagnostic> result = new ArrayList<>(
                VisualResources.validateForTarget(visual, targetId()));
        if (!result.isEmpty()) return result;
        try {
            JSONObject spriteBank = VisualResources.bank(visual.sprites, 0);
            JSONObject mapBank = VisualResources.bank(visual.tilemaps, 0);
            JSONObject sheet = spriteBank == null ? null
                    : VisualResources.sheet(spriteBank, "shared");
            JSONObject map = mapBank == null ? null : VisualResources.map(mapBank, 0);
            if (visual.sprites.getJSONArray("banks").length() != 1 || sheet == null
                    || visual.tilemaps.getJSONArray("banks").length() != 1 || map == null) {
                result.add(VisualResources.error("pico8.visual.shape",
                        "PICO-8 visual resources require bank 0, shared sheet, and map 0.",
                        "visual"));
                return result;
            }
            validateRaster(sheet.getJSONObject("raster"), SHEET_WIDTH, OWNED_SHEET_HEIGHT,
                    15, "graphics/sprites.json#bank/0/sheet/shared", result);
            JSONArray flags = spriteBank.getJSONObject("flags").getJSONArray("values");
            if (flags.length() != 256) {
                result.add(VisualResources.error("pico8.flags.shape",
                        "PICO-8 requires exactly 256 sprite flags.",
                        "graphics/sprites.json#bank/0/flags"));
            }
            if (map.getInt("width") != MAP_WIDTH || map.getInt("height") != MAP_HEIGHT
                    || map.getJSONArray("layers").length() != 1
                    || !"shared".equals(map.getJSONObject("tileset").getString("sheet"))) {
                result.add(VisualResources.error("pico8.map.shape",
                        "PICO-8 requires one 128x64 map using the shared sheet.",
                        "maps/maps.json#bank/0/map/0"));
            } else {
                validateRaster(map.getJSONArray("layers").getJSONObject(0)
                                .getJSONObject("cells"), MAP_WIDTH, MAP_HEIGHT, 255,
                        "maps/maps.json#bank/0/map/0/layer/0", result);
            }
            JSONArray items = visual.artwork.getJSONArray("items");
            if (items.length() != 1
                    || !"cartridge-label".equals(items.getJSONObject(0).getString("id"))) {
                result.add(VisualResources.error("pico8.label.shape",
                        "PICO-8 requires one cartridge-label artwork item.",
                        "artwork/artwork.json"));
            } else {
                validateRaster(items.getJSONObject(0).getJSONObject("raster"),
                        LABEL_SIZE, LABEL_SIZE, 31,
                        "artwork/artwork.json#cartridge-label", result);
            }
            validateFixedPalette(visual, "display", DISPLAY_PALETTE, result);
            validateFixedPalette(visual, "label", LABEL_PALETTE, result);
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
        JSONObject spriteBank = VisualResources.bank(visual.sprites, 0);
        byte[] owned = VisualResources.decodeRaster(
                VisualResources.sheet(spriteBank, "shared").getJSONObject("raster"),
                "graphics/sprites.json#bank/0/sheet/shared");
        JSONObject map = VisualResources.map(VisualResources.bank(visual.tilemaps, 0), 0);
        byte[] cells = VisualResources.decodeRaster(
                map.getJSONArray("layers").getJSONObject(0).getJSONObject("cells"),
                "maps/maps.json#bank/0/map/0/layer/0");

        JSONArray gfxLines = new JSONArray();
        for (int y = 0; y < OWNED_SHEET_HEIGHT; y++) {
            StringBuilder row = new StringBuilder(SHEET_WIDTH);
            for (int x = 0; x < SHEET_WIDTH; x++) {
                row.append(hex(owned[y * SHEET_WIDTH + x] & 15));
            }
            gfxLines.put(row.toString());
        }
        for (int y = 32; y < MAP_HEIGHT; y++) {
            for (int half = 0; half < 2; half++) {
                StringBuilder row = new StringBuilder(SHEET_WIDTH);
                for (int x = 0; x < 64; x++) {
                    int value = cells[y * MAP_WIDTH + half * 64 + x] & 255;
                    row.append(hex(value & 15)).append(hex(value >>> 4));
                }
                gfxLines.put(row.toString());
            }
        }

        JSONArray mapLines = new JSONArray();
        for (int y = 0; y < 32; y++) {
            StringBuilder row = new StringBuilder(MAP_WIDTH * 2);
            for (int x = 0; x < MAP_WIDTH; x++) {
                row.append(byteString(cells[y * MAP_WIDTH + x] & 255));
            }
            mapLines.put(row.toString());
        }

        JSONArray flagValues = spriteBank.getJSONObject("flags").getJSONArray("values");
        JSONArray flagLines = new JSONArray();
        for (int y = 0; y < 2; y++) {
            StringBuilder row = new StringBuilder(256);
            for (int x = 0; x < 128; x++) row.append(byteString(flagValues.getInt(y * 128 + x)));
            flagLines.put(row.toString());
        }

        byte[] label = VisualResources.decodeRaster(
                visual.artwork.getJSONArray("items").getJSONObject(0).getJSONObject("raster"),
                "artwork/artwork.json#cartridge-label");
        JSONArray labelLines = new JSONArray();
        for (int y = 0; y < LABEL_SIZE; y++) {
            StringBuilder row = new StringBuilder(LABEL_SIZE);
            for (int x = 0; x < LABEL_SIZE; x++) {
                int value = label[y * LABEL_SIZE + x] & 255;
                row.append(value < 16 ? hex(value) : (char) ('g' + value - 16));
            }
            labelLines.put(row.toString());
        }

        P8ProjectCodec.Document base = P8ProjectCodec.parse(carrier);
        JSONObject resources = new JSONObject();
        if (base.order.contains("gfx") || containsNonZero(owned)
                || containsNonZero(cells, 32 * MAP_WIDTH, cells.length)) {
            resources.put("gfx", preserveCompactRows(base.section("gfx"),
                    base.sections.containsKey("gfx"), gfxLines, '0'));
        }
        if (base.order.contains("map")
                || containsNonZero(cells, 0, 32 * MAP_WIDTH)) {
            resources.put("map", preserveCompactRows(base.section("map"),
                    base.sections.containsKey("map"), mapLines, '0'));
        }
        if (base.order.contains("gff") || containsNonZero(flagValues)) {
            resources.put("gff", preserveCompactRows(base.section("gff"),
                    base.sections.containsKey("gff"), flagLines, '0'));
        }
        if (base.order.contains("label") || containsNonZero(label)) {
            resources.put("label", preserveCompactRows(base.section("label"),
                    base.sections.containsKey("label"), labelLines, '0'));
        }
        return P8ProjectCodec.assemble(P8ProjectCodec.withResources(
                base, resources, base.section("lua")));
    }

    private static boolean containsNonZero(byte[] values) {
        return containsNonZero(values, 0, values.length);
    }

    private static boolean containsNonZero(byte[] values, int start, int end) {
        for (int index = start; index < end; index++) {
            if (values[index] != 0) return true;
        }
        return false;
    }

    private static boolean containsNonZero(JSONArray values) throws JSONException {
        for (int index = 0; index < values.length(); index++) {
            if (values.getInt(index) != 0) return true;
        }
        return false;
    }

    private static JSONArray preserveCompactRows(String original, boolean originalKnown,
            JSONArray generated, char zero) throws JSONException {
        if (!originalKnown) return generated;
        int originalRows = original == null || original.isEmpty()
                ? 0 : original.split("\\n", -1).length;
        int requiredRows = originalRows;
        for (int index = generated.length() - 1; index >= 0; index--) {
            String row = generated.getString(index);
            boolean nonZero = false;
            for (int column = 0; column < row.length(); column++) {
                if (row.charAt(column) != zero) {
                    nonZero = true;
                    break;
                }
            }
            if (nonZero) {
                requiredRows = Math.max(requiredRows, index + 1);
                break;
            }
        }
        JSONArray compact = new JSONArray();
        for (int index = 0; index < requiredRows; index++) {
            compact.put(generated.getString(index));
        }
        return compact;
    }

    @Override public JSONObject previewProfile() throws JSONException {
        return new JSONObject().put("id", targetId()).put("banks", 1)
                .put("palettes", new JSONObject().put("banks", 1).put("perBank", 2)
                        .put("colors", 16).put("editable", false))
                .put("sheets", new JSONArray().put(new JSONObject()
                        .put("id", "shared").put("banks", 1).put("count", 256)
                        .put("explicitCount", 128).put("derivedStart", 128)
                        .put("tileWidth", 8).put("tileHeight", 8)))
                .put("flags", new JSONObject().put("banks", 1)
                        .put("count", 256).put("bits", 8))
                .put("maps", new JSONObject().put("banks", 1)
                        .put("width", MAP_WIDTH).put("height", MAP_HEIGHT)
                        .put("layers", 1))
                .put("artwork", new JSONArray().put(new JSONObject()
                        .put("id", "cartridge-label").put("width", LABEL_SIZE)
                        .put("height", LABEL_SIZE).put("colors", 32)))
                .put("sharedProjection", new JSONObject()
                        .put("kind", "pico8-map-gfx")
                        .put("mapRowsStart", 32).put("derivedSpriteStart", 128));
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
                        "Value " + (values[index] & 255) + " at index " + index
                                + " exceeds " + max + ".", path));
                return;
            }
        }
    }

    private static void validateFixedPalette(VisualResources visual, String id,
            String[] expected, List<Diagnostic> result) throws JSONException {
        JSONObject palette = VisualResources.palette(visual.palettes, 0, id);
        if (palette == null || palette.getJSONArray("colors").length() != expected.length) {
            result.add(VisualResources.error("pico8.palette.shape",
                    "PICO-8 palette " + id + " is missing or has the wrong size.",
                    "graphics/palettes.json#" + id));
            return;
        }
        JSONArray colors = palette.getJSONArray("colors");
        for (int index = 0; index < expected.length; index++) {
            if (!expected[index].equals(colors.getString(index))) {
                result.add(VisualResources.error("pico8.palette.fixed",
                        "PICO-8 palette " + id + " is fixed.",
                        "graphics/palettes.json#" + id + "/colors/" + index));
                return;
            }
        }
    }

    private static JSONObject palette(String id, String role, String[] colors)
            throws JSONException {
        return new JSONObject().put("id", id).put("bank", 0).put("role", role)
                .put("colors", new JSONArray(Arrays.asList(colors)))
                .put("transparentIndexes", new JSONArray().put(0))
                .put("extensions", new JSONObject());
    }

    private static JSONObject ref(int bank, String id) throws JSONException {
        return new JSONObject().put("bank", bank).put("id", id);
    }

    private static JSONObject tileset(int bank, String sheet) throws JSONException {
        return new JSONObject().put("bank", bank).put("sheet", sheet);
    }

    private static String[] lines(String source, int count, int width) {
        String[] sourceLines = (source == null ? "" : source).split("\\n", -1);
        String[] result = new String[count];
        for (int index = 0; index < count; index++) {
            String value = index < sourceLines.length ? sourceLines[index].trim().toLowerCase() : "";
            StringBuilder row = new StringBuilder(value);
            while (row.length() < width) row.append('0');
            result[index] = row.substring(0, width);
        }
        return result;
    }

    private static int byteHex(String line, int offset) {
        return nibble(line.charAt(offset)) << 4 | nibble(line.charAt(offset + 1));
    }

    private static int nibble(char value) {
        int parsed = Character.digit(value, 16);
        return parsed < 0 ? 0 : parsed;
    }

    private static int labelIndex(char value) {
        if (value >= 'g' && value <= 'v') return value - 'g' + 16;
        return nibble(value);
    }

    private static char hex(int value) {
        return "0123456789abcdef".charAt(value & 15);
    }

    private static String byteString(int value) {
        return new String(new char[] {hex(value >>> 4), hex(value)});
    }
}

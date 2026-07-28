package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Typed boundary for public Pixtridge Visual IR v1 documents.
 *
 * Raster rows contain unpacked semantic u8 values encoded with ordinary Base64.
 * They are never target memory images, packed pixels, cartridge sections, or
 * TIC-80 chunks.
 */
final class VisualResources {
    static final String PALETTES_SCHEMA = "urn:pixtridge:visual:palettes:1";
    static final String SPRITES_SCHEMA = "urn:pixtridge:visual:sprites:1";
    static final String TILEMAPS_SCHEMA = "urn:pixtridge:visual:tilemaps:1";
    static final String ARTWORK_SCHEMA = "urn:pixtridge:visual:artwork:1";
    static final String PALETTES_FORMAT = "pixtridge.palettes";
    static final String SPRITES_FORMAT = "pixtridge.sprites";
    static final String TILEMAPS_FORMAT = "pixtridge.tilemaps";
    static final String ARTWORK_FORMAT = "pixtridge.artwork";
    static final String RASTER_ENCODING = "base64-u8-rows";
    static final int VERSION = 1;

    private static final Pattern EXTENSION_NAMESPACE =
            Pattern.compile("^[a-z][a-z0-9.-]*$");
    private static final Pattern COLOR = Pattern.compile("^#[0-9a-f]{6}$");

    final JSONObject palettes;
    final JSONObject sprites;
    final JSONObject tilemaps;
    final JSONObject artwork;

    VisualResources(JSONObject palettes, JSONObject sprites, JSONObject tilemaps,
            JSONObject artwork) throws JSONException {
        this.palettes = canonicalObject(palettes);
        this.sprites = canonicalObject(sprites);
        this.tilemaps = canonicalObject(tilemaps);
        this.artwork = canonicalObject(artwork);
        requireDocument(this.palettes, PALETTES_SCHEMA, PALETTES_FORMAT, "palettes");
        requireDocument(this.sprites, SPRITES_SCHEMA, SPRITES_FORMAT, "banks");
        requireDocument(this.tilemaps, TILEMAPS_SCHEMA, TILEMAPS_FORMAT, "banks");
        requireDocument(this.artwork, ARTWORK_SCHEMA, ARTWORK_FORMAT, "items");
        validatePalettes(this.palettes);
        validateSprites(this.sprites);
        validateTilemaps(this.tilemaps);
        validateArtwork(this.artwork);
        String profile = profileId(this.palettes);
        if (!profile.equals(profileId(this.sprites))
                || !profile.equals(profileId(this.tilemaps))
                || !profile.equals(profileId(this.artwork))) {
            throw new JSONException("Visual resource profiles do not match");
        }
    }

    String profileId() throws JSONException { return profileId(palettes); }

    JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("palettes", deepCopy(palettes))
                .put("sprites", deepCopy(sprites))
                .put("tilemaps", deepCopy(tilemaps))
                .put("artwork", deepCopy(artwork));
    }

    static VisualResources fromEditorResources(JSONObject resources, VisualResources fallback)
            throws JSONException {
        JSONObject visual = resources == null ? null : resources.optJSONObject("visual");
        if (visual == null) {
            if (fallback == null) throw new JSONException("Project visual resources are missing");
            return fallback;
        }
        rejectUnknown(visual, "visual", "palettes", "sprites", "tilemaps", "artwork");
        return new VisualResources(visual.getJSONObject("palettes"),
                visual.getJSONObject("sprites"), visual.getJSONObject("tilemaps"),
                visual.getJSONObject("artwork"));
    }

    static JSONObject profile(String id, String version) throws JSONException {
        return new JSONObject().put("id", id).put("version", version);
    }

    static JSONObject palettesDocument(String profileId, String profileVersion,
            JSONArray palettes) throws JSONException {
        return document(PALETTES_SCHEMA, PALETTES_FORMAT, profileId, profileVersion)
                .put("palettes", palettes);
    }

    static JSONObject spritesDocument(String profileId, String profileVersion,
            JSONArray banks) throws JSONException {
        return document(SPRITES_SCHEMA, SPRITES_FORMAT, profileId, profileVersion)
                .put("banks", banks);
    }

    static JSONObject tilemapsDocument(String profileId, String profileVersion,
            JSONArray banks) throws JSONException {
        return document(TILEMAPS_SCHEMA, TILEMAPS_FORMAT, profileId, profileVersion)
                .put("banks", banks);
    }

    static JSONObject artworkDocument(String profileId, String profileVersion,
            JSONArray items) throws JSONException {
        return document(ARTWORK_SCHEMA, ARTWORK_FORMAT, profileId, profileVersion)
                .put("items", items);
    }

    private static JSONObject document(String schema, String format, String profileId,
            String profileVersion) throws JSONException {
        return new JSONObject().put("$schema", schema).put("format", format)
                .put("version", VERSION).put("profile", profile(profileId, profileVersion))
                .put("extensions", new JSONObject());
    }

    static JSONObject raster(int width, int height, byte[] values) throws JSONException {
        if (width < 1 || height < 1 || values == null || values.length != width * height) {
            throw new JSONException("Raster dimensions do not match its values");
        }
        JSONArray rows = new JSONArray();
        Base64.Encoder encoder = Base64.getEncoder();
        for (int y = 0; y < height; y++) {
            byte[] row = new byte[width];
            System.arraycopy(values, y * width, row, 0, width);
            rows.put(encoder.encodeToString(row));
        }
        return new JSONObject().put("encoding", RASTER_ENCODING)
                .put("width", width).put("height", height).put("rows", rows);
    }

    static byte[] decodeRaster(JSONObject raster, String path) throws JSONException {
        int width = raster.getInt("width");
        int height = raster.getInt("height");
        JSONArray rows = raster.getJSONArray("rows");
        byte[] values = new byte[width * height];
        Base64.Decoder decoder = Base64.getDecoder();
        for (int y = 0; y < height; y++) {
            byte[] row;
            try {
                row = decoder.decode(rows.getString(y));
            } catch (IllegalArgumentException error) {
                throw new JSONException(path + "/rows/" + y + ": invalid Base64");
            }
            if (row.length != width) {
                throw new JSONException(path + "/rows/" + y + ": expected " + width
                        + " values, found " + row.length);
            }
            System.arraycopy(row, 0, values, y * width, width);
        }
        return values;
    }

    static JSONObject bank(JSONObject document, int bankId) throws JSONException {
        JSONArray banks = document.getJSONArray("banks");
        for (int index = 0; index < banks.length(); index++) {
            JSONObject bank = banks.getJSONObject(index);
            if (bank.getInt("id") == bankId) return bank;
        }
        return null;
    }

    static JSONObject sheet(JSONObject bank, String id) throws JSONException {
        JSONArray sheets = bank.getJSONArray("sheets");
        for (int index = 0; index < sheets.length(); index++) {
            JSONObject sheet = sheets.getJSONObject(index);
            if (id.equals(sheet.getString("id"))) return sheet;
        }
        return null;
    }

    static JSONObject map(JSONObject bank, int id) throws JSONException {
        JSONArray maps = bank.getJSONArray("maps");
        for (int index = 0; index < maps.length(); index++) {
            JSONObject map = maps.getJSONObject(index);
            if (map.getInt("id") == id) return map;
        }
        return null;
    }

    static JSONObject palette(JSONObject document, int bank, String id)
            throws JSONException {
        JSONArray palettes = document.getJSONArray("palettes");
        for (int index = 0; index < palettes.length(); index++) {
            JSONObject palette = palettes.getJSONObject(index);
            if (palette.getInt("bank") == bank && id.equals(palette.getString("id"))) {
                return palette;
            }
        }
        return null;
    }

    static List<Diagnostic> validateForTarget(VisualResources visual, String targetId) {
        List<Diagnostic> result = new ArrayList<>();
        if (visual == null) {
            result.add(error("visual.required", "Project visual resources are missing.", "visual"));
            return result;
        }
        try {
            if (!targetId.equals(visual.profileId())) {
                result.add(error("visual.profile.mismatch",
                        "Visual profile " + visual.profileId() + " cannot compile for "
                                + targetId + ".", "visual"));
            }
            uniqueBankIds(visual.sprites, "graphics/sprites.json", result);
            uniqueBankIds(visual.tilemaps, "maps/maps.json", result);
        } catch (JSONException error) {
            result.add(error("visual.document.invalid", error.getMessage(), "visual"));
        }
        return result;
    }

    static Diagnostic error(String code, String message, String file) {
        return new Diagnostic(Diagnostic.Severity.ERROR, code, message, file, null, null);
    }

    static JSONObject deepCopy(JSONObject value) throws JSONException {
        if (value == null) throw new JSONException("Visual document is missing");
        return new JSONObject(value.toString());
    }

    static JSONArray deepCopy(JSONArray value) throws JSONException {
        return new JSONArray(value.toString());
    }

    private static void validatePalettes(JSONObject document) throws JSONException {
        rejectUnknown(document, "graphics/palettes.json", "$schema", "format", "version",
                "profile", "palettes", "extensions");
        validateProfile(document.getJSONObject("profile"), "graphics/palettes.json/profile");
        validateExtensions(document.optJSONObject("extensions"),
                "graphics/palettes.json/extensions");
        JSONArray palettes = document.getJSONArray("palettes");
        Set<String> ids = new HashSet<>();
        for (int index = 0; index < palettes.length(); index++) {
            String path = "graphics/palettes.json/palettes/" + index;
            JSONObject palette = palettes.getJSONObject(index);
            rejectUnknown(palette, path, "id", "bank", "role", "colors",
                    "transparentIndexes", "extensions");
            String id = requireString(palette, "id", path);
            int bank = requireInteger(palette, "bank", 0, 7, path);
            requireString(palette, "role", path);
            if (!ids.add(bank + ":" + id)) fail(path, "duplicate palette id");
            JSONArray colors = palette.getJSONArray("colors");
            if (colors.length() < 1 || colors.length() > 256) {
                fail(path + "/colors", "must contain 1-256 colors");
            }
            for (int color = 0; color < colors.length(); color++) {
                String value = colors.getString(color);
                if (!COLOR.matcher(value).matches()) {
                    fail(path + "/colors/" + color, "must be lowercase #rrggbb");
                }
            }
            JSONArray transparent = palette.optJSONArray("transparentIndexes");
            if (transparent != null) {
                for (int item = 0; item < transparent.length(); item++) {
                    int value = transparent.getInt(item);
                    if (value < 0 || value >= colors.length()) {
                        fail(path + "/transparentIndexes/" + item, "is out of range");
                    }
                }
            }
            validateExtensions(palette.optJSONObject("extensions"), path + "/extensions");
        }
    }

    private static void validateSprites(JSONObject document) throws JSONException {
        rejectUnknown(document, "graphics/sprites.json", "$schema", "format", "version",
                "profile", "banks", "extensions");
        validateProfile(document.getJSONObject("profile"), "graphics/sprites.json/profile");
        validateExtensions(document.optJSONObject("extensions"),
                "graphics/sprites.json/extensions");
        JSONArray banks = document.getJSONArray("banks");
        if (banks.length() > 8) fail("graphics/sprites.json/banks", "supports at most 8 banks");
        for (int index = 0; index < banks.length(); index++) {
            String path = "graphics/sprites.json/banks/" + index;
            JSONObject bank = banks.getJSONObject(index);
            rejectUnknown(bank, path, "id", "sheets", "flags", "extensions");
            requireInteger(bank, "id", 0, 7, path);
            JSONArray sheets = bank.getJSONArray("sheets");
            Set<String> ids = new HashSet<>();
            for (int sheetIndex = 0; sheetIndex < sheets.length(); sheetIndex++) {
                String sheetPath = path + "/sheets/" + sheetIndex;
                JSONObject sheet = sheets.getJSONObject(sheetIndex);
                rejectUnknown(sheet, sheetPath, "id", "role", "tileWidth", "tileHeight",
                        "columns", "rows", "raster", "palette", "extensions");
                String id = requireString(sheet, "id", sheetPath);
                if (!ids.add(id)) fail(sheetPath, "duplicate sheet id");
                requireString(sheet, "role", sheetPath);
                int tileWidth = requireInteger(sheet, "tileWidth", 1, 256, sheetPath);
                int tileHeight = requireInteger(sheet, "tileHeight", 1, 256, sheetPath);
                int columns = requireInteger(sheet, "columns", 1, 256, sheetPath);
                int rows = requireInteger(sheet, "rows", 1, 256, sheetPath);
                JSONObject raster = sheet.getJSONObject("raster");
                validateRaster(raster, sheetPath + "/raster");
                if (raster.getInt("width") != tileWidth * columns
                        || raster.getInt("height") != tileHeight * rows) {
                    fail(sheetPath + "/raster", "dimensions do not match the tile layout");
                }
                validatePaletteRef(sheet.getJSONObject("palette"), sheetPath + "/palette");
                validateExtensions(sheet.optJSONObject("extensions"),
                        sheetPath + "/extensions");
            }
            JSONObject flags = bank.getJSONObject("flags");
            rejectUnknown(flags, path + "/flags", "bitCount", "values", "extensions");
            int bits = requireInteger(flags, "bitCount", 1, 8, path + "/flags");
            JSONArray values = flags.getJSONArray("values");
            if (values.length() > 65536) fail(path + "/flags/values", "is too large");
            int max = (1 << bits) - 1;
            for (int valueIndex = 0; valueIndex < values.length(); valueIndex++) {
                int value = values.getInt(valueIndex);
                if (value < 0 || value > max) {
                    fail(path + "/flags/values/" + valueIndex, "is out of range");
                }
            }
            validateExtensions(flags.optJSONObject("extensions"),
                    path + "/flags/extensions");
            validateExtensions(bank.optJSONObject("extensions"), path + "/extensions");
        }
    }

    private static void validateTilemaps(JSONObject document) throws JSONException {
        rejectUnknown(document, "maps/maps.json", "$schema", "format", "version",
                "profile", "banks", "extensions");
        validateProfile(document.getJSONObject("profile"), "maps/maps.json/profile");
        validateExtensions(document.optJSONObject("extensions"), "maps/maps.json/extensions");
        JSONArray banks = document.getJSONArray("banks");
        if (banks.length() > 8) fail("maps/maps.json/banks", "supports at most 8 banks");
        for (int index = 0; index < banks.length(); index++) {
            String path = "maps/maps.json/banks/" + index;
            JSONObject bank = banks.getJSONObject(index);
            rejectUnknown(bank, path, "id", "maps", "extensions");
            requireInteger(bank, "id", 0, 7, path);
            JSONArray maps = bank.getJSONArray("maps");
            Set<Integer> ids = new HashSet<>();
            for (int mapIndex = 0; mapIndex < maps.length(); mapIndex++) {
                String mapPath = path + "/maps/" + mapIndex;
                JSONObject map = maps.getJSONObject(mapIndex);
                rejectUnknown(map, mapPath, "id", "name", "width", "height",
                        "tileset", "layers", "extensions");
                int id = requireInteger(map, "id", 0, 65535, mapPath);
                if (!ids.add(id)) fail(mapPath, "duplicate map id");
                if (map.has("name")) requireString(map, "name", mapPath);
                int width = requireInteger(map, "width", 1, 4096, mapPath);
                int height = requireInteger(map, "height", 1, 4096, mapPath);
                validateTilesetRef(map.getJSONObject("tileset"), mapPath + "/tileset");
                JSONArray layers = map.getJSONArray("layers");
                if (layers.length() < 1 || layers.length() > 64) {
                    fail(mapPath + "/layers", "must contain 1-64 layers");
                }
                Set<Integer> layerIds = new HashSet<>();
                for (int layerIndex = 0; layerIndex < layers.length(); layerIndex++) {
                    String layerPath = mapPath + "/layers/" + layerIndex;
                    JSONObject layer = layers.getJSONObject(layerIndex);
                    rejectUnknown(layer, layerPath, "id", "name", "visible", "cells",
                            "extensions");
                    int layerId = requireInteger(layer, "id", 0, 65535, layerPath);
                    if (!layerIds.add(layerId)) fail(layerPath, "duplicate layer id");
                    requireString(layer, "name", layerPath);
                    if (!(layer.get("visible") instanceof Boolean)) {
                        fail(layerPath + "/visible", "must be boolean");
                    }
                    JSONObject cells = layer.getJSONObject("cells");
                    validateRaster(cells, layerPath + "/cells");
                    if (cells.getInt("width") != width || cells.getInt("height") != height) {
                        fail(layerPath + "/cells", "dimensions do not match the map");
                    }
                    validateExtensions(layer.optJSONObject("extensions"),
                            layerPath + "/extensions");
                }
                validateExtensions(map.optJSONObject("extensions"), mapPath + "/extensions");
            }
            validateExtensions(bank.optJSONObject("extensions"), path + "/extensions");
        }
    }

    private static void validateArtwork(JSONObject document) throws JSONException {
        rejectUnknown(document, "artwork/artwork.json", "$schema", "format", "version",
                "profile", "items", "extensions");
        validateProfile(document.getJSONObject("profile"), "artwork/artwork.json/profile");
        validateExtensions(document.optJSONObject("extensions"),
                "artwork/artwork.json/extensions");
        JSONArray items = document.getJSONArray("items");
        Set<String> ids = new HashSet<>();
        for (int index = 0; index < items.length(); index++) {
            String path = "artwork/artwork.json/items/" + index;
            JSONObject item = items.getJSONObject(index);
            rejectUnknown(item, path, "id", "role", "raster", "palette", "extensions");
            String id = requireString(item, "id", path);
            if (!ids.add(id)) fail(path, "duplicate artwork id");
            requireString(item, "role", path);
            validateRaster(item.getJSONObject("raster"), path + "/raster");
            validatePaletteRef(item.getJSONObject("palette"), path + "/palette");
            validateExtensions(item.optJSONObject("extensions"), path + "/extensions");
        }
    }

    private static void validateRaster(JSONObject raster, String path) throws JSONException {
        rejectUnknown(raster, path, "encoding", "width", "height", "rows");
        if (!RASTER_ENCODING.equals(raster.optString("encoding"))) {
            fail(path + "/encoding", "must be " + RASTER_ENCODING);
        }
        int width = requireInteger(raster, "width", 1, 4096, path);
        int height = requireInteger(raster, "height", 1, 4096, path);
        if ((long) width * height > 16L * 1024L * 1024L) {
            fail(path, "raster is too large");
        }
        JSONArray rows = raster.getJSONArray("rows");
        if (rows.length() != height) fail(path + "/rows", "must contain " + height + " rows");
        decodeRaster(raster, path);
    }

    private static void validatePaletteRef(JSONObject ref, String path) throws JSONException {
        rejectUnknown(ref, path, "bank", "id");
        requireInteger(ref, "bank", 0, 7, path);
        requireString(ref, "id", path);
    }

    private static void validateTilesetRef(JSONObject ref, String path) throws JSONException {
        rejectUnknown(ref, path, "bank", "sheet");
        requireInteger(ref, "bank", 0, 7, path);
        requireString(ref, "sheet", path);
    }

    private static void requireDocument(JSONObject document, String schema, String format,
            String collection) throws JSONException {
        if (document == null) throw new JSONException("Visual document is missing");
        if (!schema.equals(document.optString("$schema"))) {
            throw new JSONException("Expected schema " + schema);
        }
        if (!format.equals(document.optString("format"))) {
            throw new JSONException("Expected format " + format);
        }
        if (document.optInt("version", -1) != VERSION) {
            throw new JSONException("Unsupported " + format + " version");
        }
        document.getJSONObject("profile");
        document.getJSONArray(collection);
    }

    private static void validateProfile(JSONObject profile, String path) throws JSONException {
        rejectUnknown(profile, path, "id", "version");
        requireString(profile, "id", path);
        requireString(profile, "version", path);
    }

    private static String profileId(JSONObject document) throws JSONException {
        return document.getJSONObject("profile").getString("id");
    }

    private static void validateExtensions(JSONObject extensions, String path)
            throws JSONException {
        if (extensions == null) return;
        Iterator<String> keys = extensions.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!EXTENSION_NAMESPACE.matcher(key).matches()) {
                fail(path + "/" + key, "extension key must be namespaced");
            }
        }
    }

    private static void uniqueBankIds(JSONObject document, String file,
            List<Diagnostic> result) throws JSONException {
        Set<Integer> ids = new HashSet<>();
        JSONArray banks = document.getJSONArray("banks");
        for (int index = 0; index < banks.length(); index++) {
            int id = banks.getJSONObject(index).getInt("id");
            if (!ids.add(id)) result.add(error("visual.bank.duplicate",
                    "Duplicate bank id " + id + ".", file + "#bank/" + id));
        }
    }

    private static int requireInteger(JSONObject object, String key, int min, int max,
            String path) throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof Number)) fail(path + "/" + key, "must be an integer");
        long number = ((Number) value).longValue();
        if (((Number) value).doubleValue() != number || number < min || number > max) {
            fail(path + "/" + key, "must be an integer from " + min + " to " + max);
        }
        return (int) number;
    }

    private static String requireString(JSONObject object, String key, String path)
            throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof String) || ((String) value).isEmpty()) {
            fail(path + "/" + key, "must be a non-empty string");
        }
        return (String) value;
    }

    private static void rejectUnknown(JSONObject object, String path, String... allowed)
            throws JSONException {
        Set<String> names = new HashSet<>();
        Collections.addAll(names, allowed);
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!names.contains(key)) fail(path + "/" + key, "unknown field");
        }
    }

    private static JSONObject canonicalObject(JSONObject value) throws JSONException {
        if (value == null) throw new JSONException("Visual document is missing");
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

    private static void fail(String path, String message) throws JSONException {
        throw new JSONException(path + ": " + message);
    }
}

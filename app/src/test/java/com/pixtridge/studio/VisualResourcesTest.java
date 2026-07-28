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

public final class VisualResourcesTest {
    @Test public void picoCarrierPreservesUnknownAndDuplicateSectionMarkers() {
        String carrier = "pico-8 cartridge // http://www.pico-8.com\nversion 42\n"
                + "__lua__\na=1\n__future__\none\n__future__\ntwo\n"
                + "__gfx__\n0\n__gfx__\n1\n";
        String assembled = P8ProjectCodec.assemble(P8ProjectCodec.parse(carrier));
        assertEquals(2, occurrences(assembled, "__future__"));
        assertEquals(2, occurrences(assembled, "__gfx__"));
        assertTrue(assembled.contains("__future__\none\n__future__\ntwo\n"));
    }

    @Test public void strictDocumentsKeepNamespacedExtensionsAndRejectUnknownFields()
            throws Exception {
        VisualResources defaults = new Pico8VisualAdapter().createDefault();
        JSONObject palettes = VisualResources.deepCopy(defaults.palettes);
        palettes.put("extensions", new JSONObject().put("example.future",
                new JSONObject().put("value", 9)));
        VisualResources accepted = new VisualResources(palettes, defaults.sprites,
                defaults.tilemaps, defaults.artwork);
        assertEquals(9, accepted.palettes.getJSONObject("extensions")
                .getJSONObject("example.future").getInt("value"));
        assertEquals(accepted.toJson().toString(),
                new VisualResources(new JSONObject(palettes.toString()),
                        new JSONObject(defaults.sprites.toString()),
                        new JSONObject(defaults.tilemaps.toString()),
                        new JSONObject(defaults.artwork.toString())).toJson().toString());

        JSONObject sprites = VisualResources.deepCopy(defaults.sprites);
        VisualResources.bank(sprites, 0).put("rawHex", "00");
        try {
            new VisualResources(defaults.palettes, sprites,
                    defaults.tilemaps, defaults.artwork);
            fail("unknown visual fields must be rejected");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("rawHex"));
        }
    }

    @Test public void pico8SharedMapOwnsAllLowerSpriteBytesExactly() throws Exception {
        Pico8VisualAdapter adapter = new Pico8VisualAdapter();
        String carrier = "pico-8 cartridge // http://www.pico-8.com\nversion 42\n"
                + "__lua__\nfunction _draw() end\n";
        VisualResources defaults = adapter.importVisual(carrier);
        JSONObject tilemaps = VisualResources.deepCopy(defaults.tilemaps);
        JSONObject map = VisualResources.map(VisualResources.bank(tilemaps, 0), 0);
        byte[] cells = VisualResources.decodeRaster(
                map.getJSONArray("layers").getJSONObject(0).getJSONObject("cells"), "map");
        for (int y = 32; y < 64; y++) {
            for (int x = 0; x < 128; x++) {
                cells[y * 128 + x] = (byte) ((x * 37 + y * 11) & 255);
            }
        }
        map.getJSONArray("layers").getJSONObject(0)
                .put("cells", VisualResources.raster(128, 64, cells));
        VisualResources edited = new VisualResources(defaults.palettes, defaults.sprites,
                tilemaps, defaults.artwork);
        String before = edited.toJson().toString();

        String first = adapter.compileIntoCarrier(carrier, edited);
        String second = adapter.compileIntoCarrier(carrier, edited);
        assertEquals(first, second);
        assertEquals(before, edited.toJson().toString());

        P8ProjectCodec.Document compiled = P8ProjectCodec.parse(first);
        List<String> gfx = compiled.lines("gfx");
        assertEquals(128, gfx.size());
        for (int y = 32; y < 64; y++) {
            for (int x = 0; x < 128; x++) {
                String row = gfx.get(64 + (y - 32) * 2 + x / 64);
                int offset = (x % 64) * 2;
                int packed = Character.digit(row.charAt(offset), 16)
                        | Character.digit(row.charAt(offset + 1), 16) << 4;
                assertEquals("cell " + x + "," + y,
                        cells[y * 128 + x] & 255, packed);
            }
        }
        VisualResources decoded = adapter.importVisual(first);
        byte[] decodedCells = VisualResources.decodeRaster(
                VisualResources.map(VisualResources.bank(decoded.tilemaps, 0), 0)
                        .getJSONArray("layers").getJSONObject(0).getJSONObject("cells"),
                "decoded map");
        assertTrue(java.util.Arrays.equals(cells, decodedCells));
    }

    @Test public void tic80RoundTripCoversAllBanksSheetsFlagsMapsPalettesAndChunkMetadata()
            throws Exception {
        Tic80Cartridge base = Tic80Cartridge.defaultLua("function TIC() end");
        byte[] packedTiles = new byte[8192 + 3];
        packedTiles[8192] = 11;
        packedTiles[8193] = 22;
        packedTiles[8194] = 33;
        List<Tic80Cartridge.Chunk> chunks = new ArrayList<>(base.chunks());
        chunks.add(new Tic80Cartridge.Chunk(
                Tic80Cartridge.CHUNK_TILES, 7, 73, packedTiles));
        String carrier = Tic80Target.serialize(new Tic80Cartridge(chunks));
        Tic80VisualAdapter adapter = new Tic80VisualAdapter();
        VisualResources imported = adapter.importVisual(carrier);

        JSONObject sprites = VisualResources.deepCopy(imported.sprites);
        JSONObject tilemaps = VisualResources.deepCopy(imported.tilemaps);
        JSONObject palettes = VisualResources.deepCopy(imported.palettes);
        JSONObject bank7 = VisualResources.bank(sprites, 7);
        JSONObject foreground = VisualResources.sheet(bank7, "sprites");
        byte[] pixels = VisualResources.decodeRaster(
                foreground.getJSONObject("raster"), "foreground");
        pixels[pixels.length - 1] = 15;
        foreground.put("raster", VisualResources.raster(128, 128, pixels));
        bank7.getJSONObject("flags").getJSONArray("values").put(511, 0xa5);

        JSONObject map7 = VisualResources.map(VisualResources.bank(tilemaps, 7), 0);
        byte[] cells = VisualResources.decodeRaster(
                map7.getJSONArray("layers").getJSONObject(0).getJSONObject("cells"), "map7");
        cells[cells.length - 1] = (byte) 255;
        map7.getJSONArray("layers").getJSONObject(0)
                .put("cells", VisualResources.raster(240, 136, cells));
        VisualResources.palette(palettes, 7, "vbank0")
                .getJSONArray("colors").put(15, "#123456");
        VisualResources.palette(palettes, 7, "vbank1")
                .getJSONArray("colors").put(15, "#abcdef");
        VisualResources edited = new VisualResources(
                palettes, sprites, tilemaps, imported.artwork);
        String before = edited.toJson().toString();

        String first = adapter.compileIntoCarrier(carrier, edited);
        String second = adapter.compileIntoCarrier(carrier, edited);
        assertEquals(first, second);
        assertEquals(before, edited.toJson().toString());
        VisualResources decoded = adapter.importVisual(first);
        assertEquals(15, VisualResources.decodeRaster(
                VisualResources.sheet(VisualResources.bank(decoded.sprites, 7), "sprites")
                        .getJSONObject("raster"), "decoded foreground")[128 * 128 - 1] & 255);
        assertEquals(0xa5, VisualResources.bank(decoded.sprites, 7)
                .getJSONObject("flags").getJSONArray("values").getInt(511));
        assertEquals(255, VisualResources.decodeRaster(
                VisualResources.map(VisualResources.bank(decoded.tilemaps, 7), 0)
                        .getJSONArray("layers").getJSONObject(0).getJSONObject("cells"),
                "decoded map7")[240 * 136 - 1] & 255);
        assertEquals("#123456", VisualResources.palette(decoded.palettes, 7, "vbank0")
                .getJSONArray("colors").getString(15));
        assertEquals("#abcdef", VisualResources.palette(decoded.palettes, 7, "vbank1")
                .getJSONArray("colors").getString(15));

        Tic80Cartridge.Chunk tiles = findChunk(
                Tic80Target.deserialize(first), Tic80Cartridge.CHUNK_TILES, 7);
        assertEquals(73, tiles.temp);
        assertEquals(11, tiles.data[8192]);
        assertEquals(22, tiles.data[8193]);
        assertEquals(33, tiles.data[8194]);
    }

    @Test public void targetValidationReportsExactRasterPathWithoutClamping()
            throws Exception {
        VisualResources defaults = new Tic80VisualAdapter().createDefault();
        JSONObject sprites = VisualResources.deepCopy(defaults.sprites);
        JSONObject sheet = VisualResources.sheet(VisualResources.bank(sprites, 3), "tiles");
        byte[] pixels = VisualResources.decodeRaster(sheet.getJSONObject("raster"), "tiles");
        pixels[71] = 16;
        sheet.put("raster", VisualResources.raster(128, 128, pixels));
        VisualResources invalid = new VisualResources(defaults.palettes, sprites,
                defaults.tilemaps, defaults.artwork);
        List<Diagnostic> diagnostics = new Tic80VisualAdapter().validate(invalid);
        assertFalse(diagnostics.isEmpty());
        assertTrue(diagnostics.toString(), diagnostics.stream().anyMatch(item ->
                "visual.raster.range".equals(item.code)
                        && item.file.contains("bank/3/sheet/tiles")));
    }

    private static Tic80Cartridge.Chunk findChunk(Tic80Cartridge cartridge, int type,
            int bank) {
        for (Tic80Cartridge.Chunk chunk : cartridge.chunks()) {
            if (chunk.type == type && chunk.bank == bank) return chunk;
        }
        throw new AssertionError("missing chunk " + type + "/" + bank);
    }

    private static int occurrences(String value, String needle) {
        int count = 0;
        for (int offset = 0; (offset = value.indexOf(needle, offset)) >= 0;
                offset += needle.length()) count++;
        return count;
    }
}

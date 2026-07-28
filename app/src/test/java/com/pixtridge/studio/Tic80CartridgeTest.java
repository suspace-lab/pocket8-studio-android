package com.pixtridge.studio;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class Tic80CartridgeTest {
    @Test public void minimalLuaCartridgeEncodesAndParses() {
        String code = "function TIC()\n cls(0)\nend\n";
        byte[] encoded = Tic80Cartridge.defaultLua(code).encode();
        Tic80Cartridge parsed = Tic80Cartridge.parse(encoded);

        assertEquals(code, parsed.code());
        assertArrayEquals(encoded, parsed.encode());
        assertEquals(0, parsed.languageId());
    }

    @Test public void unknownChunkIsPreservedByteForByte() {
        List<Tic80Cartridge.Chunk> chunks = new ArrayList<>();
        chunks.add(new Tic80Cartridge.Chunk(31, 7, 99, new byte[]{1, 2, 3, 4}));
        chunks.add(new Tic80Cartridge.Chunk(Tic80Cartridge.CHUNK_CODE, 0, 0,
                "function TIC() end".getBytes(StandardCharsets.UTF_8)));
        byte[] encoded = new Tic80Cartridge(chunks).encode();

        Tic80Target.Imported imported = Tic80Target.importCartridge(encoded);
        ProjectStore.Project project = new ProjectStore.Project(
                "id", "unknown", imported.source, 1L, 1L, false, null,
                imported.files, Tic80Target.ID, "src/main.lua");
        CompileResult compiled = new Tic80Target().compile(project);

        assertTrue(compiled.diagnostics.toString(), compiled.succeeded());
        Tic80Cartridge roundTrip = Tic80Cartridge.parse(compiled.cartridge);
        assertEquals(31, roundTrip.chunks().get(0).type);
        assertEquals(7, roundTrip.chunks().get(0).bank);
        assertEquals(99, roundTrip.chunks().get(0).temp);
        assertArrayEquals(new byte[]{1, 2, 3, 4}, roundTrip.chunks().get(0).data);
        assertFalse(imported.diagnostics.isEmpty());
    }

    @Test public void codeAcrossBanksUsesOfficialReverseBankAssembly() {
        byte[] bytes = new byte[Tic80Cartridge.BANK_SIZE + 23];
        Arrays.fill(bytes, (byte)'a');
        bytes[bytes.length - 1] = 'z';
        String code = new String(bytes, StandardCharsets.UTF_8);

        Tic80Cartridge cartridge = Tic80Cartridge.defaultLua("").withCode(code);
        assertEquals(code, Tic80Cartridge.parse(cartridge.encode()).code());
        List<Tic80Cartridge.Chunk> chunks = cartridge.chunks();
        assertEquals(1, chunks.get(chunks.size() - 2).bank);
        assertEquals(0, chunks.get(chunks.size() - 1).bank);
    }

    @Test public void truncatedHeaderAndPayloadAreRejected() {
        assertFormatError("tic80.truncated_header", new byte[]{1, 2, 3});
        assertFormatError("tic80.truncated_chunk", new byte[]{5, 10, 0, 0, 1});
    }

    @Test public void oversizedInputIsRejectedBeforeAllocation() {
        assertFormatError("tic80.too_large",
                new byte[Tic80Cartridge.MAX_CARTRIDGE_BYTES + 1]);
    }

    @Test public void explicitNonLuaLanguageIsRejected() {
        List<Tic80Cartridge.Chunk> chunks = Arrays.asList(
                new Tic80Cartridge.Chunk(Tic80Cartridge.CHUNK_CODE, 0, 0,
                        "function TIC() end".getBytes(StandardCharsets.UTF_8)),
                new Tic80Cartridge.Chunk(Tic80Cartridge.CHUNK_LANG, 0, 0,
                        new byte[]{12}));
        try {
            Tic80Target.importCartridge(new Tic80Cartridge(chunks).encode());
            fail("Expected non-Lua cartridge rejection");
        } catch (Tic80Cartridge.FormatException expected) {
            assertEquals("tic80.language.unsupported", expected.code);
        }
    }

    private static void assertFormatError(String code, byte[] bytes) {
        try {
            Tic80Cartridge.parse(bytes);
            fail("Expected " + code);
        } catch (Tic80Cartridge.FormatException expected) {
            assertEquals(code, expected.code);
        }
    }
}

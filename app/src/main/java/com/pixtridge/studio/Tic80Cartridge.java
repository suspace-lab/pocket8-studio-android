package com.pixtridge.studio;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

final class Tic80Cartridge {
    static final int MAX_CARTRIDGE_BYTES = 4 * 1024 * 1024;
    static final int BANK_SIZE = 65536;
    static final int BANKS = 8;
    static final int LUA_LANGUAGE_ID = 10;

    static final int CHUNK_TILES = 1;
    static final int CHUNK_SPRITES = 2;
    static final int CHUNK_MAP = 4;
    static final int CHUNK_CODE = 5;
    static final int CHUNK_FLAGS = 6;
    static final int CHUNK_SAMPLES = 9;
    static final int CHUNK_WAVEFORM = 10;
    static final int CHUNK_PALETTE = 12;
    static final int CHUNK_MUSIC = 14;
    static final int CHUNK_PATTERNS = 15;
    static final int CHUNK_CODE_ZIP = 16;
    static final int CHUNK_DEFAULT = 17;
    static final int CHUNK_SCREEN = 18;
    static final int CHUNK_BINARY = 19;
    static final int CHUNK_LANG = 20;

    static final class FormatException extends IllegalArgumentException {
        final String code;

        FormatException(String code, String message) {
            super(message);
            this.code = code;
        }

        FormatException(String code, String message, Throwable cause) {
            super(message, cause);
            this.code = code;
        }
    }

    static final class Chunk {
        final int type;
        final int bank;
        final int temp;
        final byte[] data;

        Chunk(int type, int bank, int temp, byte[] data) {
            if (type < 0 || type > 31) throw new IllegalArgumentException("chunk type");
            if (bank < 0 || bank >= BANKS) throw new IllegalArgumentException("chunk bank");
            if (temp < 0 || temp > 255) throw new IllegalArgumentException("chunk temp");
            if (data == null || data.length > BANK_SIZE) throw new IllegalArgumentException("chunk data");
            this.type = type;
            this.bank = bank;
            this.temp = temp;
            this.data = data.clone();
        }

        boolean known() {
            switch (type) {
                case CHUNK_TILES:
                case CHUNK_SPRITES:
                case CHUNK_MAP:
                case CHUNK_CODE:
                case CHUNK_FLAGS:
                case CHUNK_SAMPLES:
                case CHUNK_WAVEFORM:
                case CHUNK_PALETTE:
                case CHUNK_MUSIC:
                case CHUNK_PATTERNS:
                case CHUNK_CODE_ZIP:
                case CHUNK_DEFAULT:
                case CHUNK_SCREEN:
                case CHUNK_BINARY:
                case CHUNK_LANG:
                    return true;
                default:
                    return false;
            }
        }
    }

    private final List<Chunk> chunks;

    Tic80Cartridge(List<Chunk> chunks) {
        this.chunks = Collections.unmodifiableList(new ArrayList<>(chunks));
    }

    List<Chunk> chunks() { return chunks; }

    static Tic80Cartridge parse(byte[] bytes) {
        if (bytes == null) throw new FormatException("tic80.empty", "Cartridge data is missing.");
        if (bytes.length > MAX_CARTRIDGE_BYTES) {
            throw new FormatException("tic80.too_large", "TIC-80 cartridge exceeds the 4 MB safety limit.");
        }
        List<Chunk> chunks = new ArrayList<>();
        int offset = 0;
        while (offset < bytes.length) {
            if (bytes.length - offset < 4) {
                throw new FormatException("tic80.truncated_header",
                        "TIC-80 cartridge ends inside a chunk header at byte " + offset + ".");
            }
            int typeAndBank = bytes[offset] & 0xff;
            int type = typeAndBank & 0x1f;
            int bank = (typeAndBank >>> 5) & 0x07;
            int encodedSize = (bytes[offset + 1] & 0xff) | ((bytes[offset + 2] & 0xff) << 8);
            int temp = bytes[offset + 3] & 0xff;
            int size = encodedSize == 0 && (type == CHUNK_CODE || type == CHUNK_BINARY)
                    ? BANK_SIZE : encodedSize;
            offset += 4;
            if (size > bytes.length - offset) {
                throw new FormatException("tic80.truncated_chunk",
                        "TIC-80 chunk type " + type + " bank " + bank + " declares "
                                + size + " bytes but only " + (bytes.length - offset) + " remain.");
            }
            chunks.add(new Chunk(type, bank, temp, Arrays.copyOfRange(bytes, offset, offset + size)));
            offset += size;
        }
        return new Tic80Cartridge(chunks);
    }

    byte[] encode() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (Chunk chunk : chunks) {
            int size = chunk.data.length;
            if (size == BANK_SIZE && chunk.type != CHUNK_CODE && chunk.type != CHUNK_BINARY) {
                throw new FormatException("tic80.chunk_too_large",
                        "Only code and binary chunks may use the 64 KB sentinel size.");
            }
            output.write((chunk.bank << 5) | chunk.type);
            int encodedSize = size == BANK_SIZE ? 0 : size;
            output.write(encodedSize & 0xff);
            output.write((encodedSize >>> 8) & 0xff);
            output.write(chunk.temp);
            output.write(chunk.data, 0, chunk.data.length);
            if (output.size() > MAX_CARTRIDGE_BYTES) {
                throw new FormatException("tic80.too_large", "Encoded TIC-80 cartridge exceeds 4 MB.");
            }
        }
        return output.toByteArray();
    }

    int languageId() {
        for (Chunk chunk : chunks) {
            if (chunk.type == CHUNK_LANG && chunk.data.length > 0) return chunk.data[0] & 0xff;
        }
        String code = code();
        String marker = "script:";
        for (String line : code.split("\\r?\\n", 24)) {
            String trimmed = line.trim().toLowerCase();
            int markerIndex = trimmed.indexOf(marker);
            if (trimmed.startsWith("--") && markerIndex >= 0) {
                String language = trimmed.substring(markerIndex + marker.length()).trim();
                return language.startsWith("lua") ? LUA_LANGUAGE_ID : -1;
            }
        }
        return 0;
    }

    String code() {
        for (Chunk chunk : chunks) {
            if (chunk.type == CHUNK_CODE_ZIP) return inflateCode(chunk.data);
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (int bank = BANKS - 1; bank >= 0; bank--) {
            for (Chunk chunk : chunks) {
                if (chunk.type == CHUNK_CODE && chunk.bank == bank) {
                    output.write(chunk.data, 0, chunk.data.length);
                }
            }
        }
        byte[] bytes = output.toByteArray();
        int length = bytes.length;
        while (length > 0 && bytes[length - 1] == 0) length--;
        return new String(bytes, 0, length, StandardCharsets.UTF_8);
    }

    Tic80Cartridge withCode(String source) {
        byte[] code = (source == null ? "" : source).getBytes(StandardCharsets.UTF_8);
        if (code.length > BANK_SIZE * BANKS - 1) {
            throw new FormatException("tic80.code_too_large", "Lua code exceeds TIC-80's 512 KB limit.");
        }
        List<Chunk> result = new ArrayList<>();
        for (Chunk chunk : chunks) {
            if (chunk.type != CHUNK_CODE && chunk.type != CHUNK_CODE_ZIP
                    && chunk.type != CHUNK_LANG) result.add(chunk);
        }
        int count = Math.max(1, (code.length + BANK_SIZE - 1) / BANK_SIZE);
        int offset = 0;
        for (int bank = count - 1; bank >= 0; bank--) {
            int size = Math.min(BANK_SIZE, code.length - offset);
            result.add(new Chunk(CHUNK_CODE, bank, 0,
                    Arrays.copyOfRange(code, offset, offset + Math.max(size, 0))));
            offset += Math.max(size, 0);
        }
        return new Tic80Cartridge(result);
    }

    static Tic80Cartridge defaultLua(String code) {
        List<Chunk> chunks = new ArrayList<>();
        chunks.add(new Chunk(CHUNK_DEFAULT, 0, 0, new byte[0]));
        return new Tic80Cartridge(chunks).withCode(code);
    }

    private static String inflateCode(byte[] compressed) {
        Inflater inflater = new Inflater();
        inflater.setInput(compressed);
        byte[] buffer = new byte[8192];
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count > 0) {
                    if (output.size() + count > BANK_SIZE * BANKS) {
                        throw new FormatException("tic80.code_too_large",
                                "Compressed TIC-80 code expands beyond 512 KB.");
                    }
                    output.write(buffer, 0, count);
                } else if (inflater.needsDictionary() || inflater.needsInput()) {
                    throw new FormatException("tic80.code_zip_invalid",
                            "Compressed TIC-80 code chunk is incomplete.");
                }
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (DataFormatException error) {
            throw new FormatException("tic80.code_zip_invalid",
                    "Compressed TIC-80 code chunk is invalid.", error);
        } finally {
            inflater.end();
        }
    }
}

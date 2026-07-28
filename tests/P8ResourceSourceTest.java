package com.pixtridge.studio;

public final class P8ResourceSourceTest {
    public static void main(String[] args) {
        byte[] memory = new byte[0x4300];
        memory[0] = 0x21;
        memory[0x2000] = (byte) 0xab;
        memory[0x3000] = (byte) 0xcd;

        // Music: fnext on channel 0, fstop on channel 2.
        memory[0x3100] = (byte) 0x81;
        memory[0x3101] = 0x02;
        memory[0x3102] = (byte) 0x83;
        memory[0x3103] = 0x04;

        // SFX 0: filters/speed/loop bytes and one packed note.
        int sfx = 0x3200;
        int packedNote = 42 | (5 << 6) | (6 << 9) | (3 << 12) | (1 << 15);
        memory[sfx] = (byte) packedNote;
        memory[sfx + 1] = (byte) (packedNote >> 8);
        memory[sfx + 64] = 0x01;
        memory[sfx + 65] = 0x10;
        memory[sfx + 66] = 0x02;
        memory[sfx + 67] = 0x08;

        String source = P8ResourceSource.fromMemory(memory, "print(\"recovered lua\")");
        require(sectionLine(source, "__lua__", 0).equals("print(\"recovered lua\")"),
                "recovered Lua");
        require(sectionLine(source, "__gfx__", 0).startsWith("12"), "sprite nibble order");
        require(sectionLine(source, "__map__", 0).startsWith("ab"), "map bytes");
        require(sectionLine(source, "__gff__", 0).startsWith("cd"), "sprite flags");
        require(sectionLine(source, "__sfx__", 0).startsWith("011002082a" + "d63"), "SFX metadata and packed note");
        require(sectionLine(source, "__music__", 0).equals("05 01020304"), "music flags and channels");
        require(countLines(source, "__gfx__", "__map__") == 128, "gfx row count");
        require(countLines(source, "__map__", "__gff__") == 32, "map row count");
        require(countLines(source, "__gff__", "__sfx__") == 2, "gff row count");
        require(countLines(source, "__sfx__", "__music__") == 64, "sfx row count");
        require(source.substring(source.indexOf("__music__\n") + 10).split("\n").length == 64, "music row count");
        System.out.println("P8ResourceSourceTest: all assertions passed");
    }

    private static String sectionLine(String source, String section, int offset) {
        int start = source.indexOf(section + "\n") + section.length() + 1;
        for (int i = 0; i < offset; i++) start = source.indexOf('\n', start) + 1;
        return source.substring(start, source.indexOf('\n', start));
    }

    private static int countLines(String source, String startSection, String endSection) {
        int start = source.indexOf(startSection + "\n") + startSection.length() + 1;
        int end = source.indexOf(endSection + "\n", start);
        return source.substring(start, end).split("\n").length;
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}

package com.pocket8.studio;

final class P8ResourceSource {
    private P8ResourceSource() {}
    static String fromMemory(byte[] data, String originalName) {
        if (data == null || data.length != 0x4300) throw new IllegalArgumentException("Resource image must be 0x4300 bytes");
        StringBuilder out = new StringBuilder(45000);
        out.append("pico-8 cartridge // http://www.pico-8.com\nversion 42\n__lua__\n")
                .append("-- resource-only import from ").append(originalName.replace('\n',' ')).append("\n")
                .append("-- original lua is not recoverable from this .p8.png\n")
                .append("function _draw()\n cls(1)\n print(\"resource-only png import\",14,60,7)\nend\n");
        out.append("__gfx__\n");
        for (int y=0;y<128;y++) { for(int x=0;x<64;x++){int v=u(data[y*64+x]);out.append(hex(v&15)).append(hex(v>>4));} out.append('\n'); }
        out.append("__map__\n");
        for(int y=0;y<32;y++){for(int x=0;x<128;x++)out.append(byteHex(data[0x2000+y*128+x]));out.append('\n');}
        out.append("__gff__\n");
        for(int row=0;row<2;row++){for(int x=0;x<128;x++)out.append(byteHex(data[0x3000+row*128+x]));out.append('\n');}
        out.append("__sfx__\n");
        for(int s=0;s<64;s++){
            int base=0x3200+s*68;
            for(int i=64;i<68;i++)out.append(byteHex(data[base+i]));
            for(int n=0;n<32;n++){
                int value=u(data[base+n*2])|(u(data[base+n*2+1])<<8);
                out.append(hex((value>>4)&3)).append(hex(value&15)).append(hex(((value>>6)&7)|((value>>12)&8))).append(hex((value>>9)&7)).append(hex((value>>12)&7));
            }
            out.append('\n');
        }
        out.append("__music__\n");
        for(int p=0;p<64;p++){
            int base=0x3100+p*4,flags=0;
            for(int c=0;c<4;c++)flags|=((u(data[base+c])>>7)&1)<<c;
            out.append(byteHex((byte)flags)).append(' ');
            for(int c=0;c<4;c++)out.append(byteHex((byte)(u(data[base+c])&127)));
            out.append('\n');
        }
        return out.toString();
    }
    private static int u(byte value){return value&255;}
    private static char hex(int value){return "0123456789abcdef".charAt(value&15);}
    private static String byteHex(byte value){int v=u(value);return new String(new char[]{hex(v>>4),hex(v)});}
}

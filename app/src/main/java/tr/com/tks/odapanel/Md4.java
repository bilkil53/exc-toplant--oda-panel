package tr.com.tks.odapanel;

/** RFC 1320 MD4 (Android'de yerleşik MD4 yok; NTLM için gerekli). */
final class Md4 {
    static byte[] digest(byte[] msg) {
        int n = ((msg.length + 8) / 64 + 1) * 64;
        byte[] p = new byte[n];
        System.arraycopy(msg, 0, p, 0, msg.length);
        p[msg.length] = (byte) 0x80;
        long bits = (long) msg.length * 8;
        for (int i = 0; i < 8; i++) p[n - 8 + i] = (byte) (bits >>> (8 * i));
        int a = 0x67452301, b = 0xefcdab89, c = 0x98badcfe, d = 0x10325476;
        int[] x = new int[16];
        for (int blk = 0; blk < n; blk += 64) {
            for (int i = 0; i < 16; i++)
                x[i] = (p[blk + 4 * i] & 0xff) | (p[blk + 4 * i + 1] & 0xff) << 8
                        | (p[blk + 4 * i + 2] & 0xff) << 16 | (p[blk + 4 * i + 3] & 0xff) << 24;
            int aa = a, bb = b, cc = c, dd = d;
            int[] r1 = {3, 7, 11, 19};
            for (int i = 0; i < 16; i++) {
                int t = a + ((b & c) | (~b & d)) + x[i];
                a = d; d = c; c = b; b = Integer.rotateLeft(t, r1[i % 4]);
            }
            int[] o2 = {0, 4, 8, 12, 1, 5, 9, 13, 2, 6, 10, 14, 3, 7, 11, 15}, r2 = {3, 5, 9, 13};
            for (int i = 0; i < 16; i++) {
                int t = a + ((b & c) | (b & d) | (c & d)) + x[o2[i]] + 0x5a827999;
                a = d; d = c; c = b; b = Integer.rotateLeft(t, r2[i % 4]);
            }
            int[] o3 = {0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15}, r3 = {3, 9, 11, 15};
            for (int i = 0; i < 16; i++) {
                int t = a + (b ^ c ^ d) + x[o3[i]] + 0x6ed9eba1;
                a = d; d = c; c = b; b = Integer.rotateLeft(t, r3[i % 4]);
            }
            a += aa; b += bb; c += cc; d += dd;
        }
        byte[] out = new byte[16];
        int[] h = {a, b, c, d};
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++) out[4 * i + j] = (byte) (h[i] >>> (8 * j));
        return out;
    }
}

package tv.c3s.guide.home;

import java.nio.charset.StandardCharsets;

/**
 * Minimal QR Code Model 2 encoder for short URLs: byte mode, error correction
 * level L, versions 1-6 (up to 134 bytes). Self-contained; no third-party
 * dependency and no network access. Only the module matrix is produced here;
 * QrView paints it.
 */
final class QrCode {
    // Indexed by version (0 is unused).
    private static final int[] RAW_CODEWORDS = {-1, 26, 44, 70, 100, 134, 172};
    private static final int[] ECC_PER_BLOCK = {-1, 7, 10, 15, 20, 26, 18};
    private static final int[] BLOCKS = {-1, 1, 1, 1, 1, 1, 2};
    private static final int MAX_VERSION = 6;
    // Error correction level L uses format bits 01.
    private static final int ECC_L_FORMAT_BITS = 1;

    final int version;
    final int size;
    private final boolean[][] modules; // modules[y][x], true = dark

    private QrCode(int version, boolean[][] modules) {
        this.version = version;
        this.size = modules.length;
        this.modules = modules;
    }

    boolean dark(int x, int y) {
        return modules[y][x];
    }

    static QrCode encode(String text) {
        if (text == null) throw new IllegalArgumentException("text is null");
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        int version = 0;
        for (int v = 1; v <= MAX_VERSION; v++) {
            if (4 + 8 + data.length * 8 <= dataCodewords(v) * 8) { version = v; break; }
        }
        if (version == 0) throw new IllegalArgumentException("QR text too long: " + data.length + " bytes");

        int capacity = dataCodewords(version) * 8;
        BitBuffer bits = new BitBuffer();
        bits.append(0x4, 4);                 // byte mode indicator
        bits.append(data.length, 8);         // versions 1-9 use an 8 bit count
        for (byte b : data) bits.append(b & 0xFF, 8);
        bits.append(0, Math.min(4, capacity - bits.length));
        bits.append(0, (8 - bits.length % 8) % 8);
        for (int pad = 0xEC; bits.length < capacity; pad ^= 0xEC ^ 0x11) bits.append(pad, 8);
        byte[] codewords = bits.toBytes();
        if (codewords.length != dataCodewords(version))
            throw new IllegalStateException("codeword count " + codewords.length);

        byte[] all = interleave(version, codewords);
        if (all.length != RAW_CODEWORDS[version])
            throw new IllegalStateException("raw codeword count " + all.length);

        int size = version * 4 + 17;
        boolean[][] m = new boolean[size][size];
        boolean[][] fn = new boolean[size][size];
        drawFunctionPatterns(m, fn, version);
        drawCodewords(m, fn, all);
        int bestMask = 0, bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(m, fn, mask);
            drawFormatBits(m, fn, size, mask);
            int penalty = penalty(m);
            if (penalty < bestPenalty) { bestPenalty = penalty; bestMask = mask; }
            applyMask(m, fn, mask); // undo; function modules were only rewritten in place
        }
        applyMask(m, fn, bestMask);
        drawFormatBits(m, fn, size, bestMask);
        return new QrCode(version, m);
    }

    private static int dataCodewords(int version) {
        return RAW_CODEWORDS[version] - ECC_PER_BLOCK[version] * BLOCKS[version];
    }

    private static final class BitBuffer {
        private byte[] bytes = new byte[64];
        int length;

        void append(int value, int count) {
            for (int i = count - 1; i >= 0; i--) {
                int at = length >> 3;
                if (at >= bytes.length) bytes = java.util.Arrays.copyOf(bytes, bytes.length * 2);
                if (((value >>> i) & 1) != 0) bytes[at] |= (byte) (0x80 >>> (length & 7));
                length++;
            }
        }

        byte[] toBytes() {
            return java.util.Arrays.copyOf(bytes, (length + 7) / 8);
        }
    }

    private static byte[] interleave(int version, byte[] data) {
        int blocks = BLOCKS[version], eccLen = ECC_PER_BLOCK[version];
        int per = data.length / blocks;
        if (per * blocks != data.length) throw new IllegalStateException("uneven blocks");
        byte[][] ecc = new byte[blocks][];
        byte[] divisor = reedSolomonDivisor(eccLen);
        for (int b = 0; b < blocks; b++) {
            byte[] block = java.util.Arrays.copyOfRange(data, b * per, (b + 1) * per);
            ecc[b] = reedSolomonRemainder(block, divisor);
        }
        byte[] out = new byte[RAW_CODEWORDS[version]];
        int at = 0;
        for (int i = 0; i < per; i++) for (int b = 0; b < blocks; b++) out[at++] = data[b * per + i];
        for (int i = 0; i < eccLen; i++) for (int b = 0; b < blocks; b++) out[at++] = ecc[b][i];
        return out;
    }

    private static byte[] reedSolomonDivisor(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                result[j] = (byte) reedSolomonMultiply(result[j] & 0xFF, root);
                if (j + 1 < degree) result[j] ^= result[j + 1];
            }
            root = reedSolomonMultiply(root, 0x02);
        }
        return result;
    }

    private static byte[] reedSolomonRemainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++)
                result[i] ^= (byte) reedSolomonMultiply(divisor[i] & 0xFF, factor);
        }
        return result;
    }

    private static int reedSolomonMultiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z & 0xFF;
    }

    private static boolean bit(int value, int i) {
        return ((value >>> i) & 1) != 0;
    }

    private static void set(boolean[][] m, boolean[][] fn, int x, int y, boolean dark) {
        m[y][x] = dark;
        fn[y][x] = true;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] fn, int version) {
        int size = m.length;
        // Timing patterns. Finders are painted afterwards and overwrite their crossings.
        for (int i = 0; i < size; i++) {
            set(m, fn, 6, i, i % 2 == 0);
            set(m, fn, i, 6, i % 2 == 0);
        }
        drawFinder(m, fn, 3, 3);
        drawFinder(m, fn, size - 4, 3);
        drawFinder(m, fn, 3, size - 4);
        int[] align = alignmentPositions(version);
        for (int i = 0; i < align.length; i++) {
            for (int j = 0; j < align.length; j++) {
                boolean corner = (i == 0 && j == 0) || (i == 0 && j == align.length - 1)
                    || (i == align.length - 1 && j == 0);
                if (!corner) drawAlignment(m, fn, align[i], align[j]);
            }
        }
        // Reserve the format information modules; the real bits are written per mask.
        drawFormatBits(m, fn, size, 0);
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int cx, int cy) {
        int size = m.length;
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx, y = cy + dy;
                if (x < 0 || y < 0 || x >= size || y >= size) continue;
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                set(m, fn, x, y, dist != 2 && dist != 4);
            }
        }
    }

    private static void drawAlignment(boolean[][] m, boolean[][] fn, int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                set(m, fn, cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private static int[] alignmentPositions(int version) {
        if (version == 1) return new int[0];
        int count = version / 7 + 2;
        int step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] result = new int[count];
        result[0] = 6;
        for (int i = count - 1, pos = version * 4 + 10; i >= 1; i--, pos -= step) result[i] = pos;
        return result;
    }

    private static void drawCodewords(boolean[][] m, boolean[][] fn, byte[] data) {
        int size = m.length;
        int bit = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5; // skip the vertical timing column
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!fn[y][x] && bit < data.length * 8) {
                        m[y][x] = bit(data[bit >>> 3], 7 - (bit & 7));
                        bit++;
                    }
                }
            }
        }
    }

    private static void drawFormatBits(boolean[][] m, boolean[][] fn, int size, int mask) {
        int data = (ECC_L_FORMAT_BITS << 3) | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) set(m, fn, 8, i, bit(bits, i));
        set(m, fn, 8, 7, bit(bits, 6));
        set(m, fn, 8, 8, bit(bits, 7));
        set(m, fn, 7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) set(m, fn, 14 - i, 8, bit(bits, i));
        for (int i = 0; i < 8; i++) set(m, fn, size - 1 - i, 8, bit(bits, i));
        for (int i = 8; i < 15; i++) set(m, fn, 8, size - 15 + i, bit(bits, i));
        set(m, fn, 8, size - 8, true); // fixed dark module
    }

    private static boolean maskBit(int mask, int x, int y) {
        switch (mask) {
            case 0: return (x + y) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (x + y) % 3 == 0;
            case 4: return (x / 3 + y / 2) % 2 == 0;
            case 5: return x * y % 2 + x * y % 3 == 0;
            case 6: return (x * y % 2 + x * y % 3) % 2 == 0;
            default: return ((x + y) % 2 + x * y % 3) % 2 == 0;
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] fn, int mask) {
        for (int y = 0; y < m.length; y++)
            for (int x = 0; x < m.length; x++)
                if (!fn[y][x] && maskBit(mask, x, y)) m[y][x] = !m[y][x];
    }

    /** ISO/IEC 18004 penalty score; used only to pick the least noisy mask. */
    private static int penalty(boolean[][] m) {
        int size = m.length, score = 0;
        StringBuilder line = new StringBuilder(size);
        for (int y = 0; y < size; y++) {
            int run = 1;
            line.setLength(0);
            for (int x = 0; x < size; x++) {
                line.append(m[y][x] ? '1' : '0');
                if (x > 0) {
                    if (m[y][x] == m[y][x - 1]) {
                        run++;
                        if (run == 5) score += 3;
                        else if (run > 5) score++;
                    } else run = 1;
                }
            }
            score += finderLike(line);
        }
        for (int x = 0; x < size; x++) {
            int run = 1;
            line.setLength(0);
            for (int y = 0; y < size; y++) {
                line.append(m[y][x] ? '1' : '0');
                if (y > 0) {
                    if (m[y][x] == m[y - 1][x]) {
                        run++;
                        if (run == 5) score += 3;
                        else if (run > 5) score++;
                    } else run = 1;
                }
            }
            score += finderLike(line);
        }
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = m[y][x];
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) score += 3;
            }
        }
        int dark = 0;
        for (boolean[] row : m) for (boolean d : row) if (d) dark++;
        int total = size * size;
        score += Math.abs(dark * 20 - total * 10) / (total * 5) * 10;
        return score;
    }

    private static int finderLike(CharSequence line) {
        int hits = 0;
        String s = line.toString();
        for (String pattern : new String[]{"10111010000", "00001011101"}) {
            int at = 0;
            while ((at = s.indexOf(pattern, at)) >= 0) { hits += 40; at++; }
        }
        return hits;
    }
}

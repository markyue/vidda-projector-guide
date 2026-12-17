package tv.c3s.guide.home;

import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

/** The hand-written encoder is checked by reading its matrix back as a QR scanner would. */
public class QrCodeTest {
    private static final int[] RAW = {-1, 26, 44, 70, 100, 134, 172};
    private static final int[] ECC = {-1, 7, 10, 15, 20, 26, 18};
    private static final int[] BLOCKS = {-1, 1, 1, 1, 1, 1, 2};

    @Test public void urlEncodesAsVersion2WithFinderTimingAndDarkModule(){
        String url = "http://192.168.1.23:8898";
        QrCode q = QrCode.encode(url);
        assertEquals(2, q.version);
        assertEquals(25, q.size);
        for (int[] c : new int[][]{{3, 3}, {q.size - 4, 3}, {3, q.size - 4}}) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dx = -4; dx <= 4; dx++) {
                    int x = c[0] + dx, y = c[1] + dy;
                    if (x < 0 || y < 0 || x >= q.size || y >= q.size) continue;
                    int dist = Math.max(Math.abs(dx), Math.abs(dy));
                    assertEquals("finder " + x + "," + y, dist != 2 && dist != 4, q.dark(x, y));
                }
            }
        }
        for (int i = 8; i < q.size - 8; i++) {
            assertEquals("row timing " + i, i % 2 == 0, q.dark(i, 6));
            assertEquals("column timing " + i, i % 2 == 0, q.dark(6, i));
        }
        assertTrue("fixed dark module", q.dark(8, q.size - 8));
        assertEquals(url, decode(q));
    }

    @Test public void allSupportedVersionsRoundTripIncludingMultiBlockVersion6(){
        String[] texts = {
            "a",                                      // version 1
            "http://192.168.1.23:8898",              // version 2
            "http://192.168.123.123:8898/upload-page", // version 3
            "0123456789".repeat(6),                   // version 4 (60 bytes)
            "0123456789".repeat(10),                  // version 5 (100 bytes)
            "ABCDEFGHIJ".repeat(12)                   // version 6 (120 bytes, two RS blocks)
        };
        int[] expectedVersions = {1, 2, 3, 4, 5, 6};
        for (int i = 0; i < texts.length; i++) {
            QrCode q = QrCode.encode(texts[i]);
            assertEquals("version for text " + i, expectedVersions[i], q.version);
            assertEquals(q.version * 4 + 17, q.size);
            assertEquals("payload " + i, texts[i], decode(q));
        }
    }

    @Test public void longerTextGrowsPastVersion6InsteadOfCorruptingOutput(){
        try {
            QrCode.encode("x".repeat(200));
            fail("version 6 max is 134 bytes");
        } catch (IllegalArgumentException expected) { }
    }

    // ---- Independent reader: format BCH, mask, zig-zag bits, interleave, payload ----

    private static String decode(QrCode q) {
        int size = q.size;
        boolean[][] fn = functionMap(q.version);
        int format = 0;
        for (int i = 0; i <= 5; i++) if (q.dark(8, i)) format |= 1 << i;
        if (q.dark(8, 7)) format |= 1 << 6;
        if (q.dark(8, 8)) format |= 1 << 7;
        if (q.dark(7, 8)) format |= 1 << 8;
        for (int i = 9; i < 15; i++) if (q.dark(14 - i, 8)) format |= 1 << i;
        int copy = 0;
        for (int i = 0; i < 8; i++) if (q.dark(size - 1 - i, 8)) copy |= 1 << i;
        for (int i = 8; i < 15; i++) if (q.dark(8, size - 15 + i)) copy |= 1 << i;
        assertEquals("both format copies agree", format, copy);
        int raw = format ^ 0x5412;
        int data = raw >>> 10, rem = raw & 0x3FF;
        int check = data;
        for (int i = 0; i < 10; i++) check = (check << 1) ^ ((check >>> 9) * 0x537);
        assertEquals("format BCH", rem, check & 0x3FF);
        assertEquals("ECC level L", 1, data >>> 3);
        int mask = data & 7;

        boolean[][] m = new boolean[size][size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                m[y][x] = q.dark(x, y) ^ (!fn[y][x] && maskBit(mask, x, y));

        int total = RAW[q.version];
        int[] bits = new int[total * 8];
        int n = 0;
        scan:
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (fn[y][x]) continue;
                    bits[n++] = m[y][x] ? 1 : 0;
                    if (n == bits.length) break scan;
                }
            }
        }
        assertEquals("filled the raw codeword area", bits.length, n);
        byte[] rawCodewords = new byte[total];
        for (int i = 0; i < total; i++) {
            int v = 0;
            for (int j = 0; j < 8; j++) v = (v << 1) | bits[i * 8 + j];
            rawCodewords[i] = (byte) v;
        }
        int dataLen = total - ECC[q.version] * BLOCKS[q.version];
        int blocks = BLOCKS[q.version], per = dataLen / blocks;
        byte[] codewords = new byte[dataLen];
        for (int i = 0; i < per; i++)
            for (int b = 0; b < blocks; b++) codewords[b * per + i] = rawCodewords[i * blocks + b];

        int at = 0;
        assertEquals("byte mode", 4, read(codewords, at, 4)); at += 4;
        int length = read(codewords, at, 8); at += 8;
        byte[] out = new byte[length];
        for (int i = 0; i < length; i++) { out[i] = (byte) read(codewords, at, 8); at += 8; }
        return new String(out, StandardCharsets.UTF_8);
    }

    private static int read(byte[] bytes, int at, int count) {
        int v = 0;
        for (int i = 0; i < count; i++) {
            int bit = at + i;
            v = (v << 1) | ((bytes[bit >>> 3] >>> (7 - (bit & 7))) & 1);
        }
        return v;
    }

    private static boolean[][] functionMap(int version) {
        int size = version * 4 + 17;
        boolean[][] fn = new boolean[size][size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                fn[y][x] = (x <= 8 && y <= 8) || (x >= size - 8 && y <= 8) || (x <= 8 && y >= size - 8)
                    || x == 6 || y == 6;
        if (version > 1) {
            int[] pos = alignmentPositions(version);
            for (int i = 0; i < pos.length; i++) {
                for (int j = 0; j < pos.length; j++) {
                    if ((i == 0 && j == 0) || (i == 0 && j == pos.length - 1) || (i == pos.length - 1 && j == 0))
                        continue;
                    for (int dy = -2; dy <= 2; dy++)
                        for (int dx = -2; dx <= 2; dx++) fn[pos[j] + dy][pos[i] + dx] = true;
                }
            }
        }
        return fn;
    }

    private static int[] alignmentPositions(int version) {
        int count = version / 7 + 2;
        int step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] result = new int[count];
        result[0] = 6;
        for (int i = count - 1, pos = version * 4 + 10; i >= 1; i--, pos -= step) result[i] = pos;
        return result;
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
}

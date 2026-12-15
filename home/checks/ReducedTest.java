package tv.c3s.guide.home;

import java.util.Arrays;
import java.util.Random;

/** Reduced-size prompt tests. Every pixel here comes from a synthetic fixture. */
public final class ReducedTest {
    private static int accepted, rejected;
    private static int gray(int v) { return 0xff000000 | v * 0x010101; }

    private final int area, w, h, xMax, yMax;
    private final boolean colored;
    private final int[] glyphs, pixels;
    private ReducedTest(int area, boolean alternate) {
        this.area = area;
        colored = (area == Match.BOTTOM) != alternate;
        glyphs = colored ? Glyphs.BOTTOM : Glyphs.TOP;
        w = Match.w(area);
        h = Match.h(area);
        pixels = new int[w * h];
        xMax = area == Match.TOP ? (alternate ? 70 : 96) : (alternate ? 32 : 24);
        yMax = area == Match.TOP ? (alternate ? 31 : 32) : (alternate ? 20 : 22);
    }

    private int at(int group, int edge, int dx, int dy) {
        int i = group * 400 + edge * 4;
        int x = w / 2 + glyphs[i] - (colored ? 160 : 210) + dx;
        int y = h / 2 + glyphs[i + 1] - (colored ? 42 : 52) + dy;
        if (x < 0 || x >= w || y < 0 || y >= h) throw new AssertionError("bad datum");
        return y * w + x;
    }

    private void mark(int group, int dx, int dy, int samples, int color) {
        for (int i = 0; i < samples; i++) pixels[at(group, i, dx, dy)] = color;
    }

    private void both(int dx, int dy, int fg, int bg) {
        Arrays.fill(pixels, bg);
        mark(0, dx, dy, 100, fg);
        mark(1, dx, dy, 100, fg);
    }

    private static void expect(int value, int expected, String reason) {
        if (value != expected) throw new AssertionError(reason + " expected " + expected + " got " + value);
        if (expected == 0) rejected++;
        else accepted++;
    }

    private void reduced(int value, String reason) {
        int before = Arrays.hashCode(pixels);
        expect(CommandLayout.reduced(pixels, area), value, reason);
        if (before != Arrays.hashCode(pixels)) throw new AssertionError("input modified");
    }

    private void frame(int width, int height, int expected) {
        expect(Match.score(pixels, area, width, height), expected, "window " + width + "x" + height);
    }

    private void bounds() {
        // Red=135 and contrast=42 cannot qualify under the large-window path.
        int fg = gray(135), bg = gray(93);
        for (int sign : new int[]{-1, 1}) {
            for (int x : new int[]{-xMax, -1, 0, 1, xMax}) {
                both(x, sign * yMax, fg, bg);
                reduced(100, "valid edge displacement");
                frame(960, 540, 100);
            }
            both(sign * (xMax + 1), 0, fg, bg);
            reduced(0, "x exceeds bound");
            both(0, sign * (yMax + 1), fg, bg);
            reduced(0, "y exceeds bound");
            for (int shift : new int[]{1, 2, 5, 13}) {
                Arrays.fill(pixels, bg);
                mark(0, 0, 0, 100, fg);
                mark(1, sign * shift, 0, 100, fg);
                reduced(0, "different horizontal offsets");
                Arrays.fill(pixels, bg);
                mark(0, 0, 0, 100, fg);
                mark(1, 0, sign * shift, 100, fg);
                reduced(0, "different vertical offsets");
            }
        }
        both(0, 0, fg, bg);
        expect(CommandLayout.score(pixels, area), 0, "standard path remains strict");
        for (int[] size : new int[][]{{480,240}, {960,240}, {960,540}, {1279,720}, {1280,719}}) {
            frame(size[0], size[1], 100);
        }
        for (int[] size : new int[][]{{1280,720}, {1920,1080}, {3840,2160}, {4096,2304}}) {
            frame(size[0], size[1], 0);
        }
    }

    private void thresholds() {
        for (int group = 0; group < 2; group++) {
            for (int n : new int[]{0, 1, 38, 67, 68, 72, 73, 74, 98, 100}) {
                Arrays.fill(pixels, gray(80));
                mark(1-group, 0, 0, 100, gray(138));
                mark(group, 0, 0, n, gray(138));
                reduced(n < 73 ? 0 : n, "per-half votes");
            }
            both(0, 0, gray(135), gray(93));
            reduced(100, "signed contrast 4200");
            pixels[at(group, 0, 0, 0)] = gray(134);
            reduced(0, "signed contrast 4199");
            for (int n : new int[]{38, 39}) {
                both(0, 0, gray(135), gray(70));
                mark(group, 0, 0, 100, gray(134));
                mark(group, 0, 0, n, gray(135));
                reduced(n == 38 ? 0 : 100, "bright votes");
            }
            both(0, 0, gray(152), gray(80));
            for (int i = 75; i < 100; i++) pixels[at(group, i, 0, 0)] = gray(56);
            reduced(75, "positive = 9 times negative");
            pixels[at(group, 99, 0, 0)] = gray(55);
            reduced(0, "negative share beyond threshold");
            both(0, 0, gray(135), gray(75));
            for (int i = 72; i < 100; i++) pixels[at(group, i, 0, 0)] = gray(86);
            reduced(0, "72 votes despite signed contrast");
            pixels[at(group, 72, 0, 0)] = gray(87);
            reduced(73, "73rd vote exactly 12");
        }
        for (int c : new int[]{0xff877369, 0xff877269, 0xff877368}) {
            both(0, 0, c, gray(70));
            reduced(colored && c != 0xff877369 ? 0 : 100, "color follows template");
        }
        both(0, 0, gray(93), gray(135));
        reduced(0, "inverted edge");
        both(0, 0, gray(134), gray(0));
        reduced(0, "dim foreground");
    }

    private void distractions() {
        for (int i : new int[]{0, 1, 100, 134, 135, 157, 158, 255}) {
            Arrays.fill(pixels, gray(i));
            reduced(0, "solid");
        }
        Random random = new Random(9481);
        for (int trial = 0; trial < 12; trial++) {
            for (int i = 0; i < pixels.length; i++) {
                int x = i % w, y = i / w;
                switch (trial % 4) {
                    case 0: pixels[i] = random.nextInt(); break;
                    case 1: pixels[i] = gray(random.nextBoolean() ? 255 : 0); break;
                    case 2: pixels[i] = gray(((x + y) / (trial + 1) % 2) * 255); break;
                    default: pixels[i] = gray(115 + random.nextInt(42));
                }
            }
            reduced(0, "unrelated texture");
            mark(trial & 1, 0, 0, 100, gray(150));
            reduced(0, "texture and a single half");
        }
        Arrays.fill(pixels, gray(0));
        frame(960, 540, 0);
    }

    private void invalid() {
        for (int bad : new int[]{-1, 0, 3, 4, 3 - area, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            expect(CommandLayout.reduced(pixels, bad), 0, "wrong area");
        }
        for (int[] bad : new int[][]{null, new int[0], new int[pixels.length-1], new int[pixels.length+1]}) {
            expect(CommandLayout.reduced(bad, area), 0, "wrong pixel buffer");
            expect(Match.score(bad, area, 960, 540), 0, "bad frame buffer");
        }
        for (int red : new int[]{135, 255}) {
            both(0, 0, gray(red), gray(55));
            for (int[] size : new int[][]{{0,0}, {479,240}, {480,239}, {961,240}, {480,481},
                    {4097,2048}, {4096,2305}, {Integer.MAX_VALUE,1}, {1,Integer.MIN_VALUE}}) {
                frame(size[0], size[1], 0);
            }
        }
    }

    public static void main(String[] args) {
        for (int area : new int[]{Match.TOP, Match.BOTTOM}) {
            for (boolean alternate : new boolean[]{false, true}) {
                ReducedTest test = new ReducedTest(area, alternate);
                test.bounds();
                test.thresholds();
                test.distractions();
                test.invalid();
            }
        }
        System.out.println("Reduced checks passed. Positive " + accepted + ", negative " + rejected);
    }
}

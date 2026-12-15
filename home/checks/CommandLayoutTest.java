package tv.c3s.guide.home;

import java.util.Arrays;
import java.util.Random;

/** Offline fixtures only. No screenshot, app or Android runtime is used. */
public final class CommandLayoutTest {
    private static final int WHITE = 0xffffffff, DARK = 0xff000000;
    private static int positives, negatives;
    private final int area, width, limit, spacing;
    private final int[] ref, pixels;

    private CommandLayoutTest(int area) {
        this.area = area;
        width = area == 1 ? 420 : 320;
        pixels = new int[width * (area == 1 ? 104 : 84)];
        limit = area == 1 ? 28 : 6;
        spacing = area == 1 ? 8 : 12;
        ref = area == 1 ? Glyphs.TOP : Glyphs.BOTTOM;
    }

    private void draw(int group, int dx, int dy, int hits, int fg) {
        int start = group * 400;
        for (int i = start; i < start + 4 * hits; i += 4) {
            int x = ref[i] + dx, y = ref[i + 1] + dy;
            if (x >= 0 && x < width && y >= 0 && y < pixels.length / width)
                pixels[y * width + x] = fg;
        }
    }

    private void fixture(int dx, int dy, int gap, int a, int b) {
        Arrays.fill(pixels, DARK);
        draw(0, dx, dy, a, WHITE);
        draw(1, dx + gap, dy, b, WHITE);
    }

    private void expect(int expected, String label) {
        int actual = CommandLayout.score(pixels, area);
        if (actual != expected) throw new AssertionError("area " + area + " " + label +
                " expected " + expected + ", got " + actual);
        if (expected == 0) negatives++;
        else positives++;
    }

    private void translations() {
        for (int y = -5; y <= 5; y++) {
            for (int x = -limit; x <= limit; x++) {
                for (int gap = -spacing; gap <= spacing; gap++) {
                    fixture(x, y, gap, 100, 100);
                    expect(100, "valid layout");
                }
            }
        }
    }

    private void extendedTranslations() {
        int maxX = area == 1 ? 96 : 24, maxY = area == 1 ? 32 : 22;
        for (int sign : new int[]{-1, 1}) {
            for (int x = -maxX; x <= maxX; x++) {
                fixture(x, sign * maxY, sign * spacing, 100, 100);
                expect(100, "whole line at vertical edge");
            }
            for (int y = -maxY; y <= maxY; y++) {
                fixture(sign * maxX, y, -sign * spacing, 100, 100);
                expect(100, "whole line at horizontal edge");
            }
            fixture(sign * (limit + 1), 0, 0, 100, 100);
            expect(100, "previous horizontal boundary");
            fixture(0, sign * 6, 0, 100, 100);
            expect(100, "previous vertical boundary");
        }
        Random random = new Random(21283);
        for (int t = 0; t < 96; t++) {
            int x = random.nextInt(maxX * 2 + 1) - maxX;
            int y = random.nextInt(maxY * 2 + 1) - maxY;
            int gap = random.nextInt(2 * spacing + 1) - spacing;
            int hits = 66 + t % 6;
            fixture(x, y, gap, hits, 100);
            expect(hits < 68 ? 0 : hits, "moving anchor threshold");
            fixture(x, y, gap, 100, hits);
            expect(hits < 68 ? 0 : hits, "moving command threshold");
        }
    }

    private void scale(int percent, int dx, int dy, int gap, int mask) {
        Arrays.fill(pixels, DARK);
        int cx = width / 2, cy = pixels.length / width / 2;
        for (int i = 0; i < ref.length; i += 4) {
            int group = i / 400;
            if ((mask & (1 << group)) == 0) continue;
            int x = (int) Math.round(cx + (ref[i] - cx) * percent / 100.0);
            int y = (int) Math.round(cy + (ref[i + 1] - cy) * percent / 100.0);
            pixels[(y + dy) * width + x + dx + group * gap] = WHITE;
        }
    }

    private void reducedThresholds() {
        int cx = width / 2, cy = pixels.length / width / 2;
        for (int percent : new int[]{92, 96}) {
            for (int weak = 0; weak < 2; weak++) {
                scale(percent, 0, 0, 0, 1 << (1 - weak));
                int count = 0;
                for (int i = 400 * weak; i < 400 * weak + 400 && count < 67; i += 4) {
                    int x = (int) Math.round(cx + (ref[i] - cx) * percent / 100.0);
                    int y = (int) Math.round(cy + (ref[i + 1] - cy) * percent / 100.0);
                    if (pixels[y * width + x] == WHITE) continue;
                    pixels[y * width + x] = WHITE;
                    count++;
                }
                if (count != 67) throw new AssertionError("fixture");
                expect(0, "repeated pixels cannot turn 67 distinct votes into 68");
            }
        }
    }

    private void scaled() {
        int max = area == 1 ? 48 : 16;
        for (int percent : new int[]{92, 96, 104, 108}) {
            for (int dx : new int[]{-max, 0, max}) {
                for (int dy : new int[]{-15, 0, 15}) {
                    for (int gap : new int[]{-spacing, 0, spacing}) {
                        scale(percent, dx, dy, gap, 3);
                        // Some small resampled edges can merge, so a perfect
                        // fixture need not score exactly 100.
                        if (CommandLayout.score(pixels, area) < 68)
                            throw new AssertionError("missed valid scale " + percent + " in " + area);
                        positives++;
                        for (int mask : new int[]{1, 2}) {
                            scale(percent, dx, dy, gap, mask);
                            expect(0, "scaled single part");
                        }
                    }
                }
            }
        }
    }

    private void thresholds() {
        for (int gap : new int[]{-spacing, 0, spacing}) {
            for (int hits : new int[]{0, 1, 33, 50, 66, 67, 68, 69, 78, 93, 94, 100}) {
                for (int weaker = 0; weaker < 2; weaker++) {
                    fixture(-2, 3, gap, weaker == 0 ? hits : 100, weaker == 1 ? hits : 100);
                    expect(hits >= 68 ? hits : 0, "per-group threshold");
                }
            }
            fixture(0, 0, gap, 68, 68);
            expect(68, "two exact threshold groups");
            fixture(0, 0, gap, 82, 90);
            expect(82, "weaker group only");
        }
        // R=158, G=138, B=131 with red-channel contrast exactly 38.
        final int edge = 0xff9e8a83, bg = 0xff78ffff;
        for (int fg : new int[]{edge, 0xff9dffff, 0xff9e8983, 0xff9e8a82, 0xff9e0000}) {
            Arrays.fill(pixels, fg == 0xff9dffff ? DARK : bg);
            draw(0, 1, 2, 100, fg);
            draw(1, 2, 2, 100, fg);
            expect(fg == 0xff9dffff || area == 2 && fg != edge ? 0 : 100, "RGB boundary");
        }
        Arrays.fill(pixels, 0xff790000);
        draw(0, 0, 0, 100, edge);
        draw(1, 0, 0, 100, edge);
        expect(0, "37 red contrast");
        Arrays.fill(pixels, WHITE);
        draw(0, 0, 0, 100, DARK);
        draw(1, 0, 0, 100, DARK);
        expect(0, "inverted polarity");
    }

    private void malformed() {
        for (int sign : new int[]{-1, 1}) {
            fixture(0, 0, sign * (spacing + 1), 100, 100);
            expect(0, "gap outside bound by one");
            fixture(sign * ((area == 1 ? 96 : 24) + 1), 0, 0, 100, 100);
            expect(0, "horizontal displacement outside bound");
            fixture(0, sign * ((area == 1 ? 32 : 22) + 1), 0, 100, 100);
            expect(0, "vertical displacement outside bound");
            for (int separation : new int[]{1, 2, 5, 9, 14}) {
                Arrays.fill(pixels, DARK);
                draw(0, 0, 0, 100, WHITE);
                draw(1, 1, sign * separation, 100, WHITE);
                expect(0, "different rows");
            }
        }
        Arrays.fill(pixels, DARK);
        draw(0, 133, 0, 100, WHITE);
        draw(1, area == 1 ? -106 : -125, 0, 100, WHITE);
        expect(0, "reversed groups");
        for (int group = 0; group <= 1; group++) {
            Arrays.fill(pixels, DARK);
            draw(group, 0, 0, 100, WHITE);
            draw(group, group == 0 ? 113 : -110, 0, 100, WHITE);
            expect(0, "duplicate instead of complementary group");
        }
        fixture(0, 0, -80, 100, 100);
        expect(0, "overlapping groups");
        fixture(0, 0, 45, 100, 100);
        expect(0, "independently best distant groups");
        Arrays.fill(pixels, DARK);
        draw(0, 0, -3, 100, WHITE);
        draw(1, 0, 4, 100, WHITE);
        draw(0, 0, 4, 40, WHITE);
        draw(1, 0, -3, 40, WHITE);
        expect(0, "both rows individually incomplete");
        // Mutating or retaining the caller's image would affect these probes.
        fixture(0, 0, spacing, 100, 100);
        int[] copy = pixels.clone();
        expect(100, "before wipe");
        if (!Arrays.equals(copy, pixels)) throw new AssertionError("input modified");
        Arrays.fill(pixels, DARK);
        expect(0, "after wipe");
    }

    private void distractors() {
        Random random = new Random(0x2144aL);
        for (int solid : new int[]{0, DARK, WHITE, 0xff777777, 0xffff0000, 0xff00ffff}) {
            Arrays.fill(pixels, solid);
            expect(0, "uniform color");
        }
        for (int step = 1; step <= 20; step++) {
            for (int direction = 0; direction <= 3; direction++) {
                for (int p = 0; p < pixels.length; p++) {
                    int x = p % width, y = p / width;
                    int stripe = direction == 0 ? x : direction == 1 ? y : direction == 2 ? x+y : x-y;
                    pixels[p] = ((stripe / step) & 1) == 0 ? DARK : WHITE;
                }
                expect(0, "stripes and ruled lines");
            }
        }
        for (int n = 0; n < 160; n++) {
            for (int p = 0; p < pixels.length; p++)
                pixels[p] = (n & 1) == 0 ? random.nextInt() : random.nextBoolean() ? WHITE : DARK;
            if ((n % 3) == 0) draw(0, 0, 0, 100, WHITE);
            expect(0, "noise, optionally with only anchor");
        }
    }

    public static void main(String[] args) {
        for (int area = 1; area <= 2; area++) {
            CommandLayoutTest test = new CommandLayoutTest(area);
            test.translations();
            test.extendedTranslations();
            test.scaled();
            test.reducedThresholds();
            test.thresholds();
            test.malformed();
            test.distractors();
            for (int other : new int[]{-1, 0, 3, 4, 3 - area}) {
                if (CommandLayout.score(test.pixels, other) != 0)
                    throw new AssertionError("invalid area");
                negatives++;
            }
            for (int[] bad : new int[][]{null, new int[0], new int[test.pixels.length - 1],
                                         new int[test.pixels.length + 1]}) {
                if (CommandLayout.score(bad, area) != 0)
                    throw new AssertionError("invalid buffer");
                negatives++;
            }
        }
        System.out.println("Synthetic checks passed. Positive " + positives + ", negative " + negatives);
    }
}

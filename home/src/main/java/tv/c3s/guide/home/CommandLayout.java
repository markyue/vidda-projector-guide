package tv.c3s.guide.home;

import java.util.Arrays;

/** Match the two parts of a D-pad instruction within the original corner crop. */
final class CommandLayout {
    private CommandLayout() { }

    private static final int POINTS = 100, REQUIRED = 68, EARLY_MATCH = 94;
    private static final Layout[] TOP = layouts(Glyphs.TOP, 420, 104, false);
    private static final Layout[] BOTTOM = layouts(Glyphs.BOTTOM, 320, 84, true);
    // A client may draw either command in either approved prompt region.
    private static final Layout[] ALT_TOP = layouts(Glyphs.BOTTOM, 420, 104, true);
    private static final Layout[] ALT_BOTTOM = layouts(Glyphs.TOP, 320, 84, false);

    // The two halves always use one scale and one vertical displacement.
    private static Layout[] layouts(int[] glyphs, int w, int h, boolean bottom) {
        Layout[] all = new Layout[5];
        int[] percentages = {100, 96, 104, 92, 108};
        for (int i = 0; i < all.length; i++) {
            all[i] = new Layout(glyphs, w, h, percentages[i], bottom);
        }
        return all;
    }

    private static final class Layout {
        final int width, size, horizontal, vertical, spacing;
        final boolean color, valid;
        final int[] anchor = new int[2 * POINTS], command = new int[2 * POINTS];

        Layout(int[] glyphs, int w, int h, int percent, boolean bottom) {
            width = w;
            size = w * h;
            color = bottom;
            boolean cross=bottom!=(w==320);
            if(cross){
                horizontal=w==420 ? (percent==100?70:53) : (percent==100?32:20);
                vertical=w==420?31:20;
            } else {
                horizontal = percent == 100 ? (bottom ? 24 : 96) : (bottom ? 16 : 48);
                vertical = percent == 100 ? (bottom ? 22 : 32) : 15;
            }
            spacing = bottom ? 12 : 8;
            valid = prepare(glyphs, h, percent);
        }

        private boolean prepare(int[] g, int height, int percent) {
            if (g == null || g.length != 8 * POINTS) return false;
            int leftEnd = -1, rightStart = width;
            for (int i = 0; i < g.length; i += 2) {
                int originW=color?320:420,originH=color?84:104;
                int x=rescale(g[i],originW,percent)+(width-originW)/2;
                int y=rescale(g[i+1],originH,percent)+(height-originH)/2;
                boolean first = i < 4 * POINTS;
                int margin = horizontal + (first ? 0 : spacing);
                // Validate both endpoints, including the background samples.
                if (x < margin || x >= width - margin || y < vertical || y >= height - vertical)
                    return false;
                int offset = y * width + x;
                if (first) {
                    anchor[i / 2] = offset;
                    leftEnd = Math.max(leftEnd, x);
                } else {
                    command[i / 2 - 2 * POINTS] = offset;
                    rightStart = Math.min(rightStart, x);
                }
            }
            if (percent < 100) {
                deduplicate(anchor);
                deduplicate(command);
            }
            return leftEnd < rightStart - spacing;
        }

        // Rounding a reduced font can merge distinct strokes. Give a repeated
        // foreground point an impossible zero-contrast pair so it never votes twice.
        private static void deduplicate(int[] edges) {
            for (int i = 2; i < edges.length; i += 2) {
                for (int j = 0; j < i; j += 2) {
                    if (edges[i] != edges[j]) continue;
                    edges[i + 1] = edges[i];
                    break;
                }
            }
        }

        private static int rescale(int x, int size, int percent) {
            return (x * percent + (size / 2) * (100 - percent) + 50) / 100;
        }
    }

    private static int delta(int i) {
        return (i & 1) == 0 ? -(i >> 1) : (i + 1) >> 1;
    }

    private static int part(int[] pixels, int[] edges, int shift, boolean color, int required) {
        int misses = 0, allowed = POINTS - required;
        for (int i = 0; i < 2 * POINTS; i += 2) {
            int fg = pixels[edges[i] + shift];
            int red = (fg >>> 16) & 255;
            if (red >= 158 && (!color || ((fg >>> 8) & 255) > 137 && (fg & 255) > 130)
                    && red - ((pixels[edges[i + 1] + shift] >>> 16) & 255) >= 38) continue;
            if (++misses > allowed) return 0;
        }
        return POINTS - misses;
    }

    private static int probe(int[] pixels, Layout l, int shift, int best) {
        int required = Math.max(REQUIRED, best + 1);
        int left = part(pixels, l.anchor, shift, l.color, required);
        if (left == 0) return best;
        for (int is = 0; is <= 2 * l.spacing; is++) {
            int right = part(pixels, l.command, shift + delta(is), l.color, required);
            if (right == 0) continue;
            best = Math.min(left, right);
            if (best >= EARLY_MATCH || best == left) break;
            required = best + 1;
        }
        return best;
    }

    // One bit per possible foreground sample. A true edge must have a red value
    // of at least 158, and its background must be at most 255 - 38. This is a
    // permissive upper bound only. probe() still verifies each exact edge.
    private static boolean index(int[] pixels, boolean color, long[] masks, int stride) {
        int brightest = 0, darkest = 255;
        for (int i = 0; i < pixels.length; i++) {
            int fg = pixels[i], red = (fg >>> 16) & 255;
            int word = i >>> 6;
            if (red >= 158 && (!color || ((fg >>> 8) & 255) > 137 && (fg & 255) > 130)) {
                masks[word] |= 1L << (i & 63);
                brightest = Math.max(brightest, red);
            }
            if (red <= 217) {
                masks[word + stride] |= 1L << (i & 63);
                darkest = Math.min(darkest, red);
            }
        }
        return brightest - darkest >= 38;
    }

    // Align 64 horizontally adjacent translations. Each plane has a zero guard word.
    private static long bits(long[] masks, int plane, int at) {
        int word = plane + (at >>> 6), bit = at & 63;
        long low = masks[word] >>> bit;
        return bit == 0 ? low : low | (masks[word + 1] << (64 - bit));
    }

    // Parallel binary addition counts the possible anchor edges at 64 positions.
    // With at most 100 edges, >=68 is exactly bit 64 plus any bit from 4 to 32.
    private static long candidates(long[] masks, int stride, int[] edges, int shift) {
        long a = 0, b = 0, c = 0, d = 0, e = 0, f = 0, g = 0;
        for (int i = 0; i < 2 * POINTS; i += 2) {
            long x = bits(masks, 0, edges[i] + shift);
            if (x == 0) continue;
            x &= bits(masks, stride, edges[i + 1] + shift);
            long y = a & x; a ^= x;
            x = b & y; b ^= y;
            y = c & x; c ^= x;
            x = d & y; d ^= y;
            y = e & x; e ^= x;
            x = f & y; f ^= y;
            g ^= x;
        }
        return g & (f | e | d | c);
    }

    // In small TV windows, antialiasing averages a stroke with its background.
    // Require a consistent signed contrast in both halves at the SAME offset.
    // The two templates still describe the key and its close instruction only.
    private static final class Reduced {
        private static int edges(int[] pixels,int[] samples,int offset,boolean color) {
            int positive=0,negative=0,votes=0,bright=0;
            for(int i=0;i<POINTS*2;i+=2) {
                int fg=pixels[samples[i]+offset],red=(fg>>>16)&255;
                int bg=(pixels[samples[i+1]+offset]>>>16)&255;
                int delta=red-bg;
                if(delta>0)positive+=delta;else negative-=delta;
                if(delta>=12)votes++;
                if(red>=135 && (!color || ((fg>>>8)&255)>=115 && (fg&255)>=105))bright++;
                if(votes+POINTS-1-(i>>1)<73)return 0;
            }
            if(bright<39 || positive-negative<4200 || 9*negative>positive)return 0;
            return votes;
        }
        static int aligned(int[] pixels,Layout l) {
            if(!l.valid)return 0;
            for(int iy=0;iy<=2*l.vertical;iy++) {
                int row=delta(iy)*l.width;
                for(int ix=0;ix<=2*l.horizontal;ix++) {
                    int offset=row+delta(ix);
                    int a=edges(pixels,l.anchor,offset,l.color);
                    if(a==0)continue;
                    int b=edges(pixels,l.command,offset,l.color);
                    if(b>0)return Math.min(a,b);
                }
            }
            return 0;
        }
    }
    static int reduced(int[] pixels,int area) {
        if(pixels==null || area!=1&&area!=2 || pixels.length!=Match.w(area)*Match.h(area) || !contrast(pixels,135,42))return 0;
        int result=Reduced.aligned(pixels,area==1?ALT_TOP[0]:BOTTOM[0]);
        if(result>0)return result;
        return Reduced.aligned(pixels,area==1?TOP[0]:ALT_BOTTOM[0]);
    }

    // The maximum possible red-channel contrast never exceeds OR minus AND.
    private static boolean contrast(int[] pixels,int level,int diff){
        int any=0,all=-1;
        for(int i=0;i<pixels.length;i++){
            any|=pixels[i];all&=pixels[i];
            if((i&63)==63 && (any&0xff0000)>=(level<<16) && ((any^all)&0xff0000)>=(diff<<16))return true;
        }
        return (any&0xff0000)>=(level<<16) && ((any^all)&0xff0000)>=(diff<<16);
    }

    /** Returns the weaker qualifying half's score, or zero for a rejected hint. */
    static int score(int[] pixels, int area) {
        Layout[] variants = area == 1 ? TOP : area == 2 ? BOTTOM : null;
        if (variants == null || !variants[0].valid || pixels == null ||
                pixels.length != variants[0].size || !contrast(pixels,158,38)) return 0;
        int best=search(pixels,variants,true);
        if(best>=REQUIRED)return best;
        return search(pixels,area==1?ALT_TOP:ALT_BOTTOM,false);
    }
    private static int search(int[] pixels,Layout[] variants,boolean standard){
        Layout stock = variants[0];
        int best = 0;
        // Preserve the original fast path for the usual position and scale.
        int limit = stock.color ? 6 : 28;
        for (int iy = 0; standard && iy <= 10; iy++) {
            int row = delta(iy) * stock.width;
            for (int ix = 0; ix <= 2 * limit; ix++) {
                best = probe(pixels, stock, row + delta(ix), best);
                if (best >= EARLY_MATCH) return best;
            }
        }
        if (best >= REQUIRED) return best;

        int stride = ((pixels.length + 63) >>> 6) + 1;
        long[] masks = new long[2 * stride];
        try {
            if (!index(pixels, stock.color, masks, stride)) return 0;
            for (Layout l : variants) {
                if (!l.valid) continue;
                for (int iy = 0; iy <= 2 * l.vertical; iy++) {
                    int dy = delta(iy);
                    for (int x = -l.horizontal; x <= l.horizontal; x += 64) {
                        int shift = dy * l.width + x;
                        long hits = candidates(masks, stride, l.anchor, shift);
                        int count = l.horizontal - x + 1;
                        if (count < 64) hits &= (1L << count) - 1;
                        while (hits != 0) {
                            int dx = x + Long.numberOfTrailingZeros(hits);
                            hits &= hits - 1;
                            if (standard && l == stock && Math.abs(dy) <= 5 && Math.abs(dx) <= limit) continue;
                            best = probe(pixels, l, dy * l.width + dx, best);
                            if (best >= EARLY_MATCH) return best;
                        }
                    }
                }
                if (best >= REQUIRED) return best;
            }
            return 0;
        } finally {
            Arrays.fill(masks, 0L);
        }
    }
}

package tv.c3s.guide.display;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.HardwareRenderer;
import android.graphics.PixelFormat;
import android.graphics.RecordingCanvas;
import android.graphics.RenderNode;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Optional 4K desktop graphics plane for a 4K panel whose Android display is
 * still capped at 1920 x 1080 (Vidda C3S: display mode 1920 x 1080, panel
 * 3840 x 2160 via vendor.display-size). The window, layout and input stay at
 * 1920 x 1080; the existing view tree is recorded once into a RenderNode and
 * drawn by its own HardwareRenderer into a SurfaceView whose buffer is fixed
 * at twice the window size. This is the same idea as Aerial's optional
 * UhdCanvas; it never changes display size/density or system modes.
 *
 * The plane is explicitly optional. With a 4K window it stays off because
 * the launcher's own scale (2x) already draws the UI at 4K. With a 1080p
 * window it turns on only when a 4K panel is reported (or when forced with
 * the {@code uhd_canvas} intent extra / preference).
 *
 * The 4K SurfaceView is a media overlay above the regular SurfaceView used
 * by the silent aerial video. SurfaceView children are left out of the
 * recording: they own their own layers.
 */
@android.annotation.TargetApi(29)
public final class UhdStage extends FrameLayout implements SurfaceHolder.Callback {
    public static final String EXTRA = "uhd_canvas";
    private static final String PREFS = "uhd_canvas";
    private static final String KEY = "on";

    private final SurfaceView screen;
    private final int factor;
    private final String why;
    private final long startedAt = SystemClock.uptimeMillis();
    private RenderNode node;
    private HardwareRenderer renderer;
    private boolean ready, drawing, released;
    private int surfaceWidth, surfaceHeight;
    private long frames;
    private long firstMs = -1, lastDrawMs = -1;

    public UhdStage(Context context) {
        super(context);
        factor = factorFor(context);
        why = reason(context);
        screen = new SurfaceView(context);
        if (factor > 1) {
            screen.setFocusable(false);
            screen.setClickable(false);
            screen.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            screen.setZOrderMediaOverlay(true);
            screen.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            screen.getHolder().addCallback(this);
            addView(screen, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            node = new RenderNode("c3s-uhd");
            renderer = new HardwareRenderer();
            renderer.setContentRoot(node);
            renderer.setOpaque(false);
            renderer.setLightSourceAlpha(0.039f, 0.19f);
        }
    }

    public boolean active() {
        return factor > 1;
    }

    /** Whether the 4K plane has a correctly sized buffer and is drawing through it. */
    public boolean ready() {
        return ready;
    }

    /** One line of state for the HIDE/dumpsys diagnostics. */
    public String state() {
        return "factor=" + factor + " ready=" + (ready ? 1 : 0) + " window=" + getWidth() + "x" + getHeight() +
            " buffer=" + surfaceWidth + "x" + surfaceHeight + " frames=" + frames + " firstMs=" + firstMs +
            " drawMs=" + lastDrawMs + " " + why;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (factor > 1 && w > 0 && h > 0) screen.getHolder().setFixedSize(w * factor, h * factor);
    }

    @Override public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        // The window's own display list only knows this view; anything drawn
        // below needs a fresh recording and one renderer request.
        if (ready && !drawing) invalidate();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (changed && ready) invalidate();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (!ready || renderer == null || !canvas.isHardwareAccelerated()) {
            super.dispatchDraw(canvas);
            return;
        }
        if (drawing) return;
        long time = getDrawingTime();
        // Keep SurfaceView children in the window pass only. Their RenderNodes
        // punch the hole and, more importantly, the render thread's position
        // listener is what shows a hardware-accelerated SurfaceView layer.
        // They must not enter the 4K recording: a punch hole there would clear
        // the desktop itself.
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof SurfaceView && child.getVisibility() == VISIBLE) drawChild(canvas, child, time);
        }
        drawing = true;
        long begin = System.nanoTime();
        try {
            RecordingCanvas rc = node.beginRecording();
            rc.scale(surfaceWidth / (float) getWidth(), surfaceHeight / (float) getHeight());
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof SurfaceView || child.getVisibility() != VISIBLE) continue;
                drawChild(rc, child, time);
            }
            node.endRecording();
        } finally {
            drawing = false;
        }
        renderer.createRenderRequest().setVsyncTime(begin).syncAndDraw();
        lastDrawMs = Math.max(0, (System.nanoTime() - begin) / 1000000L);
        if (firstMs < 0) firstMs = SystemClock.uptimeMillis() - startedAt;
        frames++;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        if (renderer != null) renderer.setSurface(holder.getSurface());
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        if (renderer == null) return;
        surfaceWidth = w;
        surfaceHeight = h;
        if (w < getWidth() * factor || h < getHeight() * factor) {
            // The window-sized callback that can arrive before setFixedSize.
            if (ready) { ready = false; invalidate(); }
            return;
        }
        node.setPosition(0, 0, w, h);
        float px = getResources().getDisplayMetrics().density * w / Math.max(1, getWidth());
        renderer.setLightSourceGeometry(w / 2f, 0f, 600 * px, 800 * px);
        ready = true;
        invalidate();
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        ready = false;
        if (renderer != null) renderer.setSurface(null);
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        released = true;
        ready = false;
        if (renderer != null) {
            renderer.setSurface(null);
            renderer.destroy();
        }
        super.onDetachedFromWindow();
    }

    // ---- choice and panel detection (also covered by host tests) ----

    public static void choose(Context c, Boolean on) {
        SharedPreferences.Editor e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (on == null) e.remove(KEY); else e.putBoolean(KEY, on);
        e.apply();
    }

    private static Boolean forced(Context c) {
        try {
            SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return p.contains(KEY) ? p.getBoolean(KEY, false) : null;
        } catch (RuntimeException locked) {
            // Direct Boot: credential-encrypted prefs are unavailable before unlock.
            // The locked screen still gets the auto 4K plane from the panel size.
            return null;
        }
    }

    /**
     * 2 means "draw the desktop through the fixed 4K plane", 1 means the normal
     * 1920 x 1080 window path. A forced choice wins over automatic detection.
     */
    public static int factorFor(Context c) {
        int window = c.getResources().getDisplayMetrics().widthPixels;
        Boolean forced = forced(c);
        if (forced != null) return forced ? 2 : 1;
        int panel = panelWidth(c);
        return window > 0 && panel >= window * 2 ? 2 : 1;
    }

    public static String reason(Context c) {
        int window = c.getResources().getDisplayMetrics().widthPixels;
        Boolean forced = forced(c);
        if (forced != null) return forced ? "forced on" : "forced off";
        return "auto: panel " + panelWidth(c) + " for " + window + " window";
    }

    /** Width in pixels from a "3840x2160" string. */
    public static int parseWidth(String value) {
        if (value == null) return 0;
        String s = value.trim().toLowerCase(java.util.Locale.ROOT);
        int x = s.indexOf('x');
        if (x < 1) x = s.indexOf('*');
        if (x < 1) return 0;
        try {
            int w = Integer.parseInt(s.substring(0, x).trim());
            int h = Integer.parseInt(s.substring(x + 1).trim());
            return w > 0 && h > 0 ? w : 0;
        } catch (NumberFormatException n) {
            return 0;
        }
    }

    /** Best-effort panel width; the Android display mode is capped on TV firmware. */
    public static int panelWidth(Context c) {
        int w = parseWidth(property("vendor.display-size"));
        if (w <= 0) w = positive(property("ro.surface_flinger.max_graphics_width"));
        if (w <= 0) {
            try {
                DisplayManager dm = c.getSystemService(DisplayManager.class);
                Display d = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
                if (d != null) {
                    Display.Mode m = d.getMode();
                    if (m != null) w = m.getPhysicalWidth();
                    for (Display.Mode mode : d.getSupportedModes()) w = Math.max(w, mode.getPhysicalWidth());
                }
            } catch (RuntimeException ignored) {}
        }
        return w;
    }

    private static int positive(String value) {
        try {
            int n = Integer.parseInt(value == null ? "" : value.trim());
            return n > 0 ? n : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String property(String key) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Object v = c.getMethod("get", String.class).invoke(null, key);
            return v == null ? "" : String.valueOf(v);
        } catch (Throwable ignored) {
            return "";
        }
    }
}

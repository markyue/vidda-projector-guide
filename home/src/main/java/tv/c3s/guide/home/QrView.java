package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Paints a QrCode with an opaque white card and the mandatory 4-module quiet zone. */
final class QrView extends View {
    private static final int QUIET = 4;
    private final Paint paint = new Paint();
    private final RectF card = new RectF();
    private QrCode code;
    private String address;

    QrView(Context context) {
        super(context);
        paint.setAntiAlias(false);
        paint.setStyle(Paint.Style.FILL);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("上传地址二维码");
    }

    /** Encode the exact LAN upload URL shown above; null clears the code. */
    void setAddress(String address) {
        this.address = address;
        try {
            code = address == null ? null : QrCode.encode(address);
        } catch (IllegalArgumentException tooLong) {
            code = null;
        }
        setContentDescription(code == null ? "上传地址二维码不可用" : "上传地址二维码");
        invalidate();
    }

    boolean hasCode() {
        return code != null;
    }

    String address() {
        return address;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        paint.setColor(0xffffffff);
        paint.setStyle(Paint.Style.FILL);
        card.set(0, 0, w, h);
        c.drawRoundRect(card, w * .035f, w * .035f, paint);
        if (code == null) return;
        // Integer module size keeps modules crisp, which phones read more reliably.
        int modules = code.size + 2 * QUIET;
        int cell = Math.min(w, h) / modules;
        if (cell <= 0) return;
        int side = cell * modules;
        int left = (w - side) / 2, top = (h - side) / 2;
        paint.setColor(0xff08131c);
        int x0 = left + QUIET * cell, y0 = top + QUIET * cell;
        for (int y = 0; y < code.size; y++) {
            for (int x = 0; x < code.size; x++) {
                if (code.dark(x, y)) {
                    int px = x0 + x * cell, py = y0 + y * cell;
                    c.drawRect(px, py, px + cell, py + cell, paint);
                }
            }
        }
    }
}

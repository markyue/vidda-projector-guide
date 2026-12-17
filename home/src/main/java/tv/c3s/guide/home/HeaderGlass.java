package tv.c3s.guide.home;

import android.content.Context;
import android.widget.FrameLayout;

/** Scale the entire live group about its safe top left, without a backplate. */
final class HeaderGlass extends FrameLayout {
    private float factor=1f;
    private boolean focused;
    HeaderGlass(Context c){
        super(c);setClipChildren(false);setClipToPadding(false);
        setPivotX(0);setPivotY(0);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void size(int index){
        factor=TvTheme.pointSize(index);
        animate().cancel();float value=factor*(focused?TvTheme.SCALE:1);
        setScaleX(value);setScaleY(value);
    }
    void focus(boolean active){
        focused=active;
        TvTheme.scale(this,factor*(active?TvTheme.SCALE:1));
    }
}

package tv.c3s.guide.home;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

final class GuardView {
    private GuardView() {}
    static AccessibilityNodeInfo find(AccessibilityNodeInfo root, String pkg, int windowId, int kind, long deadlineUptimeMs) {
        if (root==null || kind==0 || GuardRule.kind(pkg)!=kind || expired(deadlineUptimeMs) || !safe(root,pkg,windowId))return null;
        AccessibilityNodeInfo exit = findOne(root, GuardRule.viewId(pkg, GuardRule.shortId(kind, true)), deadlineUptimeMs);
        if (exit == null || expired(deadlineUptimeMs)) return null;
        AccessibilityNodeInfo cancel = findOne(root, GuardRule.viewId(pkg, GuardRule.shortId(kind, false)), deadlineUptimeMs);
        if (cancel == null || expired(deadlineUptimeMs) || exit.equals(cancel)) return null;
        Rect er = bounds(exit), cr = bounds(cancel), rr = new Rect();
        root.getBoundsInScreen(rr);
        if (expired(deadlineUptimeMs) || er == null || cr == null || rr.isEmpty()
                || !contains(rr, er) || !contains(rr, cr) || Rect.intersects(er, cr)) return null;
        AccessibilityNodeInfo ep = parent(exit, pkg, windowId, deadlineUptimeMs);
        AccessibilityNodeInfo cp = parent(cancel, pkg, windowId, deadlineUptimeMs);
        if (ep == null || cp == null || !ep.equals(cp) || expired(deadlineUptimeMs)) return null;
        // With Android's default compressed tree the common parent is the
        // dialog root. Verify the named heading and the two direct buttons;
        // do not traverse the recommendations, which change independently.
        if(ep.equals(root)){
            if(kind==1){
                AccessibilityNodeInfo title=findOne(root,pkg+":id/dialog_title",deadlineUptimeMs);
                if(!safe(title,pkg,windowId) || title.isClickable() || !isTextView(title))return null;
            }else if(ep.getChildCount()<2 || ep.getChildCount()>4)return null;
        }else if(ep.getChildCount()!=2 || (kind==1 &&
                !GuardRule.viewId(pkg,GuardRule.parentShortId(kind)).equals(ep.getViewIdResourceName())))return null;
        if (!check(exit, pkg, windowId, kind, true, deadlineUptimeMs)
                || !check(cancel, pkg, windowId, kind, false, deadlineUptimeMs)
                || expired(deadlineUptimeMs)) return null;
        return exit;
    }
    private static AccessibilityNodeInfo findOne(AccessibilityNodeInfo root, String id, long deadline) {
        if (id == null || expired(deadline)) return null;
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(id);
        if (expired(deadline) || found == null || found.size() != 1) return null;
        AccessibilityNodeInfo n = found.get(0);
        return n != null && !expired(deadline) ? n : null;
    }
    private static boolean safe(AccessibilityNodeInfo n,String pkg,int windowId){
        return n!=null && pkg.contentEquals(String.valueOf(n.getPackageName())) && windowId>=0 &&
            n.getWindowId()==windowId && n.isVisibleToUser() && n.isEnabled() &&
            !n.isPassword() && !n.isEditable() && !n.isCheckable() && !n.isChecked() &&
            !ExitPolicy.unsafeId(n.getViewIdResourceName()) && !ExitPolicy.unsafeId(String.valueOf(n.getClassName()));
    }
    private static AccessibilityNodeInfo parent(AccessibilityNodeInfo n, String pkg, int windowId, long deadline) {
        if (expired(deadline)) return null;
        AccessibilityNodeInfo p = n.getParent(0);
        if (p == null || expired(deadline)) return null;
        return safe(p,pkg,windowId) && !p.isClickable() && !expired(deadline) ? p : null;
    }
    private static boolean check(AccessibilityNodeInfo n, String pkg,
            int windowId, int kind, boolean exit, long deadline) {
        if (expired(deadline)) return false;
        String label = GuardRule.text(kind, exit);
        String id = n.getViewIdResourceName();
        boolean base = safe(n,pkg,windowId) && n.isClickable() && descOk(n,label) && actionsOk(n,true);
        if (!base) return false;
        return kind == 1 && GuardRule.matches(kind, pkg, exit, id, n.getText())
                && n.getChildCount() == 0 && isTextView(n) && !expired(deadline);
    }
    private static Rect bounds(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return r.isEmpty() ? null : r;
    }
    private static boolean contains(Rect outer, Rect inner) {
        return inner.left >= outer.left && inner.top >= outer.top && inner.right <= outer.right && inner.bottom <= outer.bottom;
    }
    private static boolean descOk(AccessibilityNodeInfo n, String label) {
        CharSequence d = n.getContentDescription();
        return d == null || d.length() == 0 || label.equals(d.toString());
    }
    private static boolean isTextView(AccessibilityNodeInfo n) {
        CharSequence c = n.getClassName();
        return "android.widget.TextView".contentEquals(String.valueOf(c));
    }
    // Selection, scrolling into view and cursor navigation are standard TextView
    // actions. Reject any additional control that can activate or edit content.
    private static boolean actionsOk(AccessibilityNodeInfo n,boolean button){
        if(n.isLongClickable() || n.isContextClickable())return false;
        boolean click=false;
        for(AccessibilityNodeInfo.AccessibilityAction a:n.getActionList()){
            int id=a.getId();
            if(id==AccessibilityNodeInfo.ACTION_CLICK)click=true;
            if(id==AccessibilityNodeInfo.ACTION_LONG_CLICK || id==AccessibilityNodeInfo.ACTION_SET_TEXT ||
                id==AccessibilityNodeInfo.ACTION_PASTE || id==AccessibilityNodeInfo.ACTION_DISMISS ||
                id==AccessibilityNodeInfo.AccessibilityAction.ACTION_CONTEXT_CLICK.getId())return false;
        }
        return button==click;
    }
    private static boolean expired(long deadline) {
        return SystemClock.uptimeMillis() >= deadline;
    }
}

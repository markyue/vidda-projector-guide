package tv.c3s.guide.home;

import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

/** The vendor routes both actions to one screen. Move focus to an explicit
 * sidebar tab only. Never inspect, open, add or remove a collection item. */
final class FavoriteTab {
    private static final String LABEL="com.ju.juui.Plugin_Component_Member:id/sidebar_item_label";
    private FavoriteTab(){}
    private static boolean same(AccessibilityNodeInfo n,int win){
        return n!=null && win>=0 && n.getWindowId()==win && Library.STOCK.contentEquals(String.valueOf(n.getPackageName()))
            && n.isVisibleToUser() && n.isEnabled() && !n.isEditable() && !n.isPassword() && !n.isCheckable();
    }
    private static boolean id(AccessibilityNodeInfo n,String target){
        String v=n.getViewIdResourceName();
        return v!=null && v.endsWith(":id/"+target);
    }
    private static AccessibilityNodeInfo item(AccessibilityNodeInfo label,int win,long end){
        if(!same(label,win) || !LABEL.equals(label.getViewIdResourceName()) || SystemClock.uptimeMillis()>=end)return null;
        AccessibilityNodeInfo p=label.getParent(0);
        if(!same(p,win) || SystemClock.uptimeMillis()>=end)return null;
        // Android normally folds this decorative background into its parent.
        if(id(p,"sidebar_item_bg_container"))p=p.getParent(0);
        if(!same(p,win) || !p.isFocusable() || !p.isClickable() ||
           !"android.widget.RelativeLayout".equals(String.valueOf(p.getClassName())))return null;
        return p;
    }
    static AccessibilityNodeInfo find(AccessibilityNodeInfo root,long end){
        if(root==null || !same(root,root.getWindowId()) || SystemClock.uptimeMillis()>=end)return null;
        int win=root.getWindowId();
        List<AccessibilityNodeInfo> tabs=root.findAccessibilityNodeInfosByViewId(LABEL);
        if(tabs==null || tabs.size()<2 || tabs.size()>12 || SystemClock.uptimeMillis()>=end)return null;
        AccessibilityNodeInfo old=null,target=null;
        for(AccessibilityNodeInfo n:tabs){
            if(!same(n,win))continue;
            String text=String.valueOf(n.getText());
            if("我的收藏".equals(text)){
                if(target!=null)return null;
                target=item(n,win,end);
            }else if("观看历史".equals(text)){
                if(old!=null)return null;
                old=item(n,win,end);
            }
        }
        if(old==null || target==null || old.equals(target) || SystemClock.uptimeMillis()>=end)return null;
        AccessibilityNodeInfo list=target.getParent(0);
        if(!same(list,win) || !id(list,"browse_leftbar") || SystemClock.uptimeMillis()>=end || !list.equals(old.getParent(0)))return null;
        if(SystemClock.uptimeMillis()>=end)return null;
        if(target.isFocused() || target.isSelected())return target;
        // Do not pull focus away from content or another tab selected by the user.
        return old.isFocused() && old.isSelected()?target:null;
    }
}

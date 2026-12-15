package tv.c3s.guide.home;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

/** Ask for only the named controls in the two known launch layouts. */
final class OverlayReader {
    private OverlayReader(){}
    private static final class Span {
        final Rect box;
        final String text;
        Span(Rect r,String t){box=r;text=t;}
    }
    private static Span read(AccessibilityNodeInfo root,int id,String name,long deadline){
        if(SystemClock.elapsedRealtime()>deadline || root==null || id<0 ||
           root.getWindowId()!=id || !Overlay.MANGO.contentEquals(String.valueOf(root.getPackageName())))return null;
        String full=Overlay.MANGO+":id/"+name;
        List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(full);
        if(nodes==null || nodes.size()!=1 || SystemClock.elapsedRealtime()>deadline)return null;
        AccessibilityNodeInfo n=nodes.get(0);
        if(!full.equals(n.getViewIdResourceName()) || n.getWindowId()!=id ||
           !Overlay.MANGO.contentEquals(String.valueOf(n.getPackageName())) || !n.isVisibleToUser() ||
           n.isPassword() || n.isEditable() || !n.isEnabled())return null;
        Rect r=new Rect();n.getBoundsInScreen(r);
        Rect frame=new Rect();root.getBoundsInScreen(frame);
        if(r.isEmpty() || !frame.contains(r))return null;
        String s=Rules.normalize(n.getText());
        if(s.isEmpty())s=Rules.normalize(n.getContentDescription());
        return s.isEmpty()?null:new Span(r,s);
    }
    private static boolean adjacent(Span a,Span b){
        return a!=null && b!=null && Overlay.sameLine(a.box.centerY(),a.box.height(),
            b.box.centerY(),b.box.height(),b.box.left-a.box.right);
    }
    static int notice(AccessibilityNodeInfo root,int id,long deadline){
        for(String name:Overlay.NOTICE_IDS){
            Span s=read(root,id,name,deadline);
            if(s!=null && Overlay.prompt(Overlay.MANGO,true,true,name,s.text,null,null)==Rules.RETURN)
                return Rules.RETURN;
        }
        return 0;
    }
    static int launch(AccessibilityNodeInfo root,int id,long deadline){
        Span x=read(root,id,Overlay.FLOAT,deadline);
        if(x!=null){
            Span pre=read(root,id,Overlay.FLOAT_START,deadline);
            return Overlay.prompt(Overlay.MANGO,true,false,Overlay.FLOAT,x.text,adjacent(pre,x)?pre.text:null,null);
        }
        Span b=read(root,id,Overlay.BACK,deadline);
        if(b!=null)return Overlay.prompt(Overlay.MANGO,true,false,Overlay.BACK,b.text,null,null);
        Span ok=read(root,id,Overlay.OK,deadline);
        if(ok==null)return 0;
        Span pre=read(root,id,Overlay.OK_START,deadline);
        Span time=read(root,id,Overlay.TIMER,deadline);
        if(time==null || !adjacent(pre,ok))return 0;
        int gap=Math.max(time.box.left-ok.box.right,pre.box.left-time.box.right);
        if(!Overlay.timerNear(ok.box.centerY(),ok.box.height(),time.box.centerY(),time.box.height(),gap))return 0;
        return Overlay.prompt(Overlay.MANGO,true,false,Overlay.OK,ok.text,pre.text,time.text);
    }
}

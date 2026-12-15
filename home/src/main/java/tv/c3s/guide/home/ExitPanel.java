package tv.c3s.guide.home;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/** Reads only one currently active window, only for a live BACK request. */
final class ExitPanel {
    static final int MAX_NODES=94,MAX_DEPTH=15,MAX_CHILDREN=45,MAX_ACTIONS=18;
    static final class Match {
        final AccessibilityNodeInfo button;
        final int fingerprint,slot;
        final Rect bounds;
        final String id;
        Match(AccessibilityNodeInfo node,int hash,int i,Rect box){
            button=node;fingerprint=hash;slot=i;bounds=box;id=node.getViewIdResourceName();
        }
        boolean agrees(Match b){
            return b!=null && fingerprint==b.fingerprint && slot==b.slot && bounds.equals(b.bounds) &&
                java.util.Objects.equals(id,b.id) && button.equals(b.button);
        }
    }
    private final ExitGate.Request req;
    private final ExitPolicy.Panel panel;
    private final long deadline;
    private int count;
    private final String areaId;
    private boolean sawArea;
    private int a=-1,b=-1;
    private String aText,bText;
    private final ArrayList<AccessibilityNodeInfo> actions=new ArrayList<>(4);
    // Bound the work even when the remote application exposes a huge page.
    private ExitPanel(ExitGate.Request request,long until){
        req=request;deadline=until;areaId=ExitPair.area(req.pkg);
        panel=new ExitPolicy.Panel(req.pkg,req.dialog,req.named);
    }
    private static boolean same(AccessibilityNodeInfo n,ExitGate.Request r){
        return n!=null && n.getWindowId()==r.window && r.pkg.contentEquals(String.valueOf(n.getPackageName()));
    }
    private static boolean actionable(AccessibilityNodeInfo n){
        return n.isClickable() || n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
    }
    private static boolean dangerous(AccessibilityNodeInfo n){
        return n.isPassword() || n.isEditable() || n.isCheckable() || ExitPolicy.unsafeId(n.getViewIdResourceName()) ||
            ExitPolicy.unsafeId(String.valueOf(n.getClassName()));
    }
    private boolean expired(){return SystemClock.uptimeMillis()>deadline;}
    private static boolean container(String id){
        if(id==null)return false;
        String name=id.substring(id.lastIndexOf('/')+1).toLowerCase(java.util.Locale.ROOT);
        return ExitPolicy.exitSurface(name)&&(name.contains("dialog")||name.contains("panel")||
            name.contains("popup")||name.contains("container")||name.contains("layout")||name.contains("root"));
    }
    /**
     * In-line sheets often share the main activity's window with a very large
     * recommendation grid. Scope to a labelled modal parent when possible.
     */
    private AccessibilityNodeInfo scope(AccessibilityNodeInfo root){
        if(req.dialog)return root;
        List<AccessibilityNodeInfo> hits=root.findAccessibilityNodeInfosByText("退出");
        if(expired())return null;
        if(hits==null||hits.isEmpty()){
            if(req.pkg.equals("org.smarttube.stable")){
                hits=root.findAccessibilityNodeInfosByText("exit");
                if(!expired() && (hits==null||hits.isEmpty()))hits=root.findAccessibilityNodeInfosByText("quit");
            }else hits=root.findAccessibilityNodeInfosByText("离开");
        }
        if(expired()||hits==null||hits.isEmpty()||hits.size()>8)return null;
        AccessibilityNodeInfo node=hits.get(0);
        for(int i=0;i<9 && node!=null && !expired();i++){
            if(!same(node,req)||dangerous(node))return null;
            String key=node.getViewIdResourceName(),cls=String.valueOf(node.getClassName());
            boolean named=container(key) || (ExitPolicy.dialog(cls)&&ExitPolicy.exitSurface(cls));
            if(named && !actionable(node)&&node.getChildCount()>=2){
                panel.flagModal(true);
                return node;
            }
            if(root.equals(node))break;
            node=node.getParent(0);
        }
        return root;
    }
    private boolean visit(AccessibilityNodeInfo node,int depth,int parent,int distance,boolean direct){
        if(expired() || ++count>MAX_NODES || depth>MAX_DEPTH || !same(node,req))return false;
        if(!node.isVisibleToUser())return true;
        if(dangerous(node))return false;
        String id=node.getViewIdResourceName(),cls=String.valueOf(node.getClassName());
        if(container(id) || ExitPolicy.dialog(cls))panel.flagModal(container(id)||ExitPolicy.exitSurface(cls));
        boolean isAction=actionable(node);
        boolean area=areaId!=null && areaId.equals(id);
        if(area){
            if(sawArea || isAction || !node.isEnabled())return false;
            sawArea=true;
        }
        if(isAction){
            if(actions.size()>=MAX_ACTIONS)return false;
            parent=actions.size();actions.add(node);distance=0;
        }
        boolean label=parent>=0 && distance<=2 && node.isEnabled() && actions.get(parent).isEnabled();
        CharSequence text=node.getText(),desc=node.getContentDescription();
        if(label && text!=null && text.length()!=0 && desc!=null && desc.length()!=0 &&
            !ExitPolicy.normal(text).equals(ExitPolicy.normal(desc)))return false;
        if(direct && isAction){
            // Only leaf buttons directly under the verified layout. Never infer a
            // role from the current focus or search inside an ad or start switch.
            if(!label || node.getChildCount()!=0 || b>=0)return false;
            CharSequence value=(text==null || text.length()==0)?desc:text;
            if(value==null || value.length()>24 || value.length()==0 ||
                (desc!=null && desc.length()!=0 && !value.toString().contentEquals(desc)))return false;
            if(a<0){a=parent;aText=value.toString();}
            else{b=parent;bText=value.toString();}
            return true;
        }
        panel.add(text,label?parent:-1);
        if(desc!=null && desc.length()>0 && (text==null || !desc.toString().contentEquals(text)))
            panel.add(desc,label?parent:-1);
        if(panel.rejected())return false;
        int n=node.getChildCount();
        if(n>MAX_CHILDREN)return false;
        for(int i=0;i<n;i++){
            if(expired() || !visit(node.getChild(i,0),depth+1,parent,distance+1,area))return false;
        }
        return !expired();
    }
    private int choose(){
        if(!sawArea)return panel.choice();
        if(panel.rejected() || panel.hasChoice() || a<0 || b<0 || a==b)return -1;
        AccessibilityNodeInfo x=actions.get(a),y=actions.get(b);
        if(x.equals(y))return -1;
        int answer=ExitPair.pick(req.pkg,areaId,x.getViewIdResourceName(),aText,y.getViewIdResourceName(),bText);
        return answer==0?a:answer==1?b:-1;
    }
    private int fingerprint(){
        int fp=panel.fingerprint();
        if(sawArea)fp=31*(31*(31*fp+areaId.hashCode())+aText.hashCode())+bText.hashCode();
        return fp;
    }
    static Match find(AccessibilityNodeInfo root,ExitGate.Request req,long until,int width,int height){
        if(!same(root,req) || !root.isVisibleToUser() || dangerous(root))return null;
        ExitPanel reader=new ExitPanel(req,until);
        AccessibilityNodeInfo scope=reader.scope(root);
        if(scope==null || !reader.visit(scope,0,-1,0,false))return null;
        int pick=reader.choose();
        if(pick<0 || pick>=reader.actions.size())return null;
        AccessibilityNodeInfo button=reader.actions.get(pick);
        Rect b=new Rect();button.getBoundsInScreen(b);
        if(!button.isEnabled() || b.isEmpty() || b.left<0 || b.top<0 || b.right>width || b.bottom>height ||
            b.width()>(long)width*9/10 || b.height()>(long)height*2/5 || reader.expired())return null;
        return new Match(button,reader.fingerprint(),pick,b);
    }
    static boolean ready(AccessibilityNodeInfo root,ExitGate.Request req,Match answer){
        if(!same(root,req) || !root.isVisibleToUser() || dangerous(root))return false;
        AccessibilityNodeInfo b=answer.button;
        Rect box=new Rect();b.getBoundsInScreen(box);
        return same(b,req) && !dangerous(b) && actionable(b) && b.isVisibleToUser() && b.isEnabled() &&
            answer.bounds.equals(box) && java.util.Objects.equals(answer.id,b.getViewIdResourceName());
    }
}

package tv.c3s.guide.home;

import java.util.List;

/** Reconstruct a short visible command even if accessibility order is reversed.
 * Inputs are prefiltered by package, window, corner, visibility and dimensions.
 * Neither the list nor its labels are retained. */
final class HintRows {
    private HintRows() { }

    static class Part {
        final String text;
        final int left, right, centerY, height;
        Part(String text,int left,int right,int centerY,int height){
            this.text=text;this.left=left;this.right=right;
            this.centerY=centerY;this.height=height;
        }
    }
    private static boolean adjacent(Part anchor,Part prev,Part next,int width){
        if(next.left<=prev.left || next.right<=prev.right)return false;
        int extent=Math.min(anchor.height,next.height);
        int gap=next.left-prev.right;
        return Math.abs(anchor.centerY-next.centerY)<=extent/2 &&
            gap>=-extent/4 && gap<=Math.min(width/16,extent*2);
    }

    // Token compatible with Repeat. Upper bits are the stage, low bits the key.
    // All fragments in a run must fit. Never accept a matching prefix followed
    // by another label, e.g. a reference to ad details or a paid action.
    static int token(String pkg,List<? extends Part> parts,int w,int h,int stage,
                     long now,long started,long pressed){
        if(parts==null || parts.size()>30 || w<=0 || h<=0 || Rules.remoteType(pkg)==0)return 0;
        int result=0,n=parts.size();
        for(int i=0;i<n;i++){
            Part p=parts.get(i);
            if(p==null || p.text==null || p.text.isEmpty() || p.text.length()>36 ||
               p.left<0 || p.left>=p.right || p.right>w || p.height<=0 ||
               p.centerY<0 || p.centerY>=h)return 0;
        }
        start:for(int i=0;i<n;i++){
            Part head=parts.get(i);
            int zone=Rules.accepts(pkg)?(head.centerY<h/2?1:2):4;
            if((zone&stage)!=0)continue;
            for(int k=0;k<n;k++){
                Part prefix=parts.get(k);
                if(adjacent(prefix,prefix,head,w))continue start;
            }
            Part prev=head;
            String label=head.text;
            for(int j=1;;j++){
                Part next=null;
                for(int k=0;k<n;k++){
                    Part p=parts.get(k);
                    if(!adjacent(head,prev,p,w))continue;
                    if(next==null || p.left<next.left)next=p;
                    else if(p.left==next.left && !p.text.equals(next.text))continue start;
                }
                if(next==null)break;
                if(j>=6 || label.length()+next.text.length()>36)continue start;
                label+=next.text;
                prev=next;
            }
            int action=Rules.remote(pkg,label,now,started,pressed);
            if(action==0)continue;
            int candidate=zone*8+action;
            if(result!=0 && result!=candidate)return 0;
            result=candidate;
        }
        return result;
    }
}

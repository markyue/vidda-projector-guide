package tv.c3s.guide.home;

import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.hardware.SyncFence;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Only the two small prompt regions are copied into CPU-readable memory.
 * The parent buffer belongs to the system, and is closed as soon as the GPU
 * has taken its reference. All handles are scoped to one request. */
final class HintCrop {
    private static final int WIDTH=430;
    private final int kind;
    private final PromptFrame sourceFrame;
    private final Consumer<Bitmap> output;
    private final RenderNode node=new RenderNode("Hint");
    private HardwareBuffer target;
    private HardwareBufferRenderer renderer;
    private Bitmap source;

    HintCrop(int kind,PromptFrame frame,Consumer<Bitmap> output){
        this.kind=kind;this.sourceFrame=frame;this.output=output;
    }
    private void region(Canvas c,int area,int y){
        int w=Match.w(area),h=Match.h(area);
        Rect crop=new Rect(sourceFrame.left(area),sourceFrame.top(area),
            sourceFrame.right(area),sourceFrame.bottom(area));
        c.drawBitmap(source,crop,new Rect(0,y,w,y+h),null);
    }
    void draw(Bitmap hw,Executor executor){
        source=hw;
        int h=kind==1?Match.h(1)+Match.h(2):Match.h(3);
        try {
            long usage=HardwareBuffer.USAGE_GPU_COLOR_OUTPUT|HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE;
            target=HardwareBuffer.create(WIDTH,h,HardwareBuffer.RGBA_8888,1,usage);
            node.setPosition(0,0,WIDTH,h);
            Canvas c=node.beginRecording();
            try {
                c.drawColor(Color.BLACK,PorterDuff.Mode.SRC);
                if(kind==1){region(c,1,0);region(c,2,Match.h(1));}
                else region(c,3,0);
            }finally{node.endRecording();}
            renderer=new HardwareBufferRenderer(target);
            renderer.setContentRoot(node);
            renderer.obtainRenderRequest().draw(executor,this::ready);
        }catch(RuntimeException ex){cleanup();output.accept(null);}
    }
    private void ready(HardwareBufferRenderer.RenderResult result){
        Bitmap hw=null,pixels=null;
        try(SyncFence fence=result.getFence()){
            if(result.getStatus()==HardwareBufferRenderer.RenderResult.SUCCESS &&
                (!fence.isValid() || fence.await(Duration.ofMillis(40)))){
                hw=Bitmap.wrapHardwareBuffer(target,ColorSpace.get(ColorSpace.Named.SRGB));
                if(hw!=null)pixels=hw.copy(Bitmap.Config.ARGB_8888,false);
            }
        }catch(RuntimeException ignored){
        }finally{
            if(hw!=null)hw.recycle();
            cleanup();
        }
        try{output.accept(pixels);}finally{if(pixels!=null)pixels.recycle();}
    }
    private void cleanup(){
        if(renderer!=null)renderer.close();
        node.discardDisplayList();
        if(target!=null)target.close();
        if(source!=null)source.recycle();
    }
}

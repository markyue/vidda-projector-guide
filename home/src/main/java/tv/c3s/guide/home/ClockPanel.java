package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

/** Drawn only while editing. The launcher retains both focus and key dispatch. */
final class ClockPanel extends View {
    private static final String FILE="clock_style", KEY="weight";
    private static final String[] LABELS={"细体","常规","中等","半粗","粗体"};
    private static final int DEFAULT=2;
    private static final float LEFT=1156, TOP=294, WIDTH=664, HEIGHT=354;
    private static final float PAD=33, STEP=122, TILE=110;
    private static final int WHITE=0xfff7faff, MUTED=0xffc1cfe0;
    private final TextView clock;
    private final Runnable onClose;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG|Paint.DITHER_FLAG);
    private final Typeface[] faces=new Typeface[LABELS.length];
    private final Shader glass=new LinearGradient(0,0,WIDTH,HEIGHT,
        new int[]{0xe045576e,0xe61b2a40,0xe5111a2b},null,Shader.TileMode.CLAMP);
    private final Shader edge=new LinearGradient(0,0,0,HEIGHT,0x96ffffff,0x32d0e4f8,Shader.TileMode.CLAMP);
    private Typeface original;
    private int saved,selected;
    private boolean open;
    private float scale=1,originX,originY;

    private static int weight(int i){return 300+i*100;}
    private static int read(Context c){
        int w;
        try{w=c.getSharedPreferences(FILE,Context.MODE_PRIVATE).getInt(KEY,weight(DEFAULT));}
        catch(ClassCastException invalid){return DEFAULT;}
        return w>=300 && w<=700 && w%100==0 ? w/100-3:DEFAULT;
    }
    private static Typeface face(int i){return Typeface.create(Typeface.SANS_SERIF,weight(i),false);}
    static void applySaved(TextView clock){
        clock.setTypeface(face(read(clock.getContext())));
    }
    ClockPanel(Context c,TextView clock,Runnable onClose){
        super(c);
        this.clock=clock;this.onClose=onClose;
        setVisibility(GONE);setFocusable(false);setFocusableInTouchMode(false);
        setFilterTouchesWhenObscured(true);
        for(int i=0;i<faces.length;i++)faces[i]=face(i);
    }
    boolean isOpen(){return open;}
    void show(){
        if(open)return;
        original=clock.getTypeface();saved=read(getContext());open=true;
        setVisibility(VISIBLE);preview(saved);
    }
    private void preview(int i){
        selected=i;
        clock.setTypeface(faces[i]);
        setContentDescription("时钟字体，"+LABELS[i]+"，左右选择，确定保存，返回取消");
        invalidate();
    }
    void cancel(){
        if(open){clock.setTypeface(original);close();}
    }
    private void save(){
        if(!open)return;
        getContext().getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putInt(KEY,weight(selected)).apply();
        close();
    }
    private void close(){
        open=false;original=null;setVisibility(GONE);
        if(onClose!=null)onClose.run();
    }
    boolean key(KeyEvent e){
        if(!open)return false;
        int code=e.getKeyCode();
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                int next=selected+(code==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
                if(down && next>=0 && next<faces.length)preview(next);
                return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_MENU:
                if(down && e.getRepeatCount()==0)cancel();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if(down && e.getRepeatCount()==0)save();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_REFRESH:
                return true;
            default:
                return false; // Leave system controls such as volume alone.
        }
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        scale=Math.min(w/1920f,h/1080f);
        originX=(w-1920*scale)*.5f+LEFT*scale;
        originY=(h-1080*scale)*.5f+TOP*scale;
    }
    private void text(Canvas c,String label,float x,float y,float size,Typeface face,int color,Paint.Align align){
        paint.setColor(color);paint.setTextAlign(align);paint.setTypeface(face);paint.setTextSize(size);
        c.drawText(label,x,y,paint);
    }
    @Override protected void onDraw(Canvas c){
        if(!open)return;
        c.save();c.translate(originX,originY);c.scale(scale,scale);
        paint.setColor(0x32030a14);
        c.drawRoundRect(-2,7,WIDTH+2,HEIGHT+9,46,46,paint);
        paint.setColor(WHITE);paint.setShader(glass);
        c.drawRoundRect(0,0,WIDTH,HEIGHT,44,44,paint);
        paint.setShader(edge);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);
        c.drawRoundRect(1,1,WIDTH-1,HEIGHT-1,43,43,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        text(c,"时钟字体",PAD+6,70,38,faces[3],WHITE,Paint.Align.LEFT);
        text(c,saved==selected?"已保存":"预览中",WIDTH-PAD-6,66,24,faces[1],MUTED,Paint.Align.RIGHT);
        for(int i=0;i<faces.length;i++){
            float x=PAD+STEP*i;
            boolean active=i==selected;
            paint.setColor(active?WHITE:0x1effffff);
            c.drawRoundRect(x,105,x+TILE,246,24,24,paint);
            text(c,"12",x+TILE/2,177,56,faces[i],active?0xff142238:WHITE,Paint.Align.CENTER);
            text(c,LABELS[i],x+TILE/2,220,24,faces[2],active?0xff213855:MUTED,Paint.Align.CENTER);
        }
        text(c,"左右选择",PAD+6,309,23,faces[1],MUTED,Paint.Align.LEFT);
        text(c,"返回取消",405,309,23,faces[1],MUTED,Paint.Align.CENTER);
        paint.setColor(0x26ffffff);
        c.drawRoundRect(484,273,WIDTH-PAD,327,27,27,paint);
        text(c,"确定保存",556,309,24,faces[2],WHITE,Paint.Align.CENTER);
        c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!open || scale<=0)return false;
        if(e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
        float x=(e.getX()-originX)/scale,y=(e.getY()-originY)/scale;
        if(x<0 || y<0 || x>WIDTH || y>HEIGHT){cancel();return true;}
        if(y>=105 && y<=246 && x>=PAD){
            int i=(int)((x-PAD)/STEP);
            if(i<faces.length && x<=PAD+i*STEP+TILE)preview(i);
        }else if(y>=273 && y<=327){
            if(x>=484 && x<=WIDTH-PAD)save();
            else if(x>=336 && x<475)cancel();
        }
        return true;
    }
}

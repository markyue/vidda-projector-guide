package tv.c3s.guide.home;

import android.content.Context;
import android.graphics.*;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

/** A local preview transaction. Only OK persists both values. */
final class ClockPanel extends View {
    private static final String FILE="clock_style", KEY="weight", SIZE="size";
    private static final String[] WEIGHTS={"细体","常规","中等","半粗","粗体"};
    private static final String[] SIZES={"小","适中","大","特大","超大"};
    private static final int DEFAULT=2, LEFT=1110, TOP=208, WIDTH=666, HEIGHT=418, PAD=38;
    private static final float STEP=124, TILE=94;
    private final TextView clock;
    private final Runnable onClose;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG|Paint.DITHER_FLAG);
    private final Typeface[] faces=new Typeface[5];
    private final Shader glass=new LinearGradient(0,0,WIDTH,HEIGHT,0xebffffff,0xddf4f9ff,Shader.TileMode.CLAMP);
    private Typeface original;
    private int selected,size,row,initialSize;
    private boolean open;
    private float scale=1,originX,originY;
    private static int weight(int i){return 300+i*100;}
    private static int read(Context c,String key,int fallback){
        try{return c.getSharedPreferences(FILE,0).getInt(key,fallback);}catch(ClassCastException e){return fallback;}
    }
    private static int read(Context c){
        int w=read(c,KEY,500);
        return w>=300 && w<=700 && w%100==0?w/100-3:DEFAULT;
    }
    static int size(Context c){
        int n=read(c,SIZE,DEFAULT);return n>=0 && n<=4?n:DEFAULT;
    }
    private static Typeface face(int i){return Typeface.create(Typeface.SANS_SERIF,weight(i),false);}
    static void applySaved(TextView v){v.setTypeface(face(read(v.getContext())));}
    ClockPanel(Context c,TextView v,Runnable callback){
        super(c);clock=v;onClose=callback;
        setVisibility(GONE);setFilterTouchesWhenObscured(true);
        setOnClickListener(view->save());
        setFocusable(false);
        for(int i=0;i<5;i++)faces[i]=face(i);
    }
    boolean isOpen(){return open;}
    void show(){
        if(open)return;
        original=clock.getTypeface();row=0;selected=read(getContext());initialSize=size=size(getContext());
        open=true;setVisibility(VISIBLE);preview();
    }
    private void resize(int n){
        if(clock.getParent() instanceof HeaderGlass)((HeaderGlass)clock.getParent()).size(n);
    }
    private void preview(){
        clock.setTypeface(faces[selected]);resize(size);
        setContentDescription("时钟与天气，"+WEIGHTS[selected]+"，"+SIZES[size]);invalidate();
    }
    void cancel(){if(open){clock.setTypeface(original);resize(initialSize);close();}}
    private void save(){
        if(!open)return;
        getContext().getSharedPreferences(FILE,0).edit().putInt(KEY,weight(selected)).putInt(SIZE,size).apply();
        close();
    }
    private void close(){open=false;original=null;setVisibility(GONE);if(onClose!=null)onClose.run();}
    boolean key(KeyEvent e){
        if(!open)return false;
        int code=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if(down){
                    int v=Math.max(0,Math.min(4,(row==0?selected:size)+(code==21?-1:1)));
                    if(row==0)selected=v;else size=v;
                    preview();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if(down){row=code==19?0:1;invalidate();}return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_MENU:
                if(down && e.getRepeatCount()==0)cancel();return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if(down && e.getRepeatCount()==0)performClick();return true;
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_REFRESH:return true;
            default:return false;
        }
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        scale=Math.min(w/1920f,h/1080f);
        originX=(w-1920*scale)*.5f+LEFT*scale;originY=(h-1080*scale)*.5f+TOP*scale;
    }
    private void text(Canvas c,String label,float x,float y,float n,Typeface face,int color,Paint.Align align){
        paint.setColor(color);paint.setTextAlign(align);paint.setTypeface(face);paint.setTextSize(n);c.drawText(label,x,y,paint);
    }
    @Override protected void onDraw(Canvas c){
        if(!open)return;
        c.save();c.translate(originX,originY);c.scale(scale,scale);
        TvTheme.shadow(c,paint,WIDTH,HEIGHT,30,false);
        paint.setColor(Color.WHITE);paint.setShader(glass);
        c.drawRoundRect(0,0,WIDTH,HEIGHT,30,30,paint);paint.setShader(null);
        for(int r=0;r<2;r++){
            int top=106+r*184;
            text(c,r==0?"字重":"字号",PAD,top-38,34,faces[4],0xff202734,Paint.Align.LEFT);
            for(int i=0;i<5;i++){
                float x=PAD+STEP*i;
                boolean active=i==(r==0?selected:size),here=active && row==r;
                if(here){
                    paint.setColor(0x14344c60);c.drawRoundRect(x-5,top-2,x+TILE+5,top+90,21,21,paint);
                }
                paint.setColor(here?0xffffffff:active?0x252e4263:0x0e344c60);
                c.drawRoundRect(x,top,x+TILE,top+82,16,16,paint);
                text(c,r==0?WEIGHTS[i]:SIZES[i],x+TILE/2,top+51,30,r==0?faces[i]:faces[2],
                    here?0xff10203a:active?0xff263a58:0xff525c6a,Paint.Align.CENTER);
            }
        }
        c.restore();
    }
    @Override public boolean performClick(){
        return open && super.performClick();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!open || scale<=0)return false;
        if(e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
        float x=(e.getX()-originX)/scale,y=(e.getY()-originY)/scale;
        if(x<0 || y<0 || x>WIDTH || y>HEIGHT){cancel();return true;}
        int r=y>=290 && y<=372?1:y>=106 && y<=188?0:-1, i=(int)((x-PAD)/STEP);
        if(r>=0 && x>=PAD && i<5 && x<=PAD+i*STEP+TILE){
            if(row==r && i==(r==0?selected:size)){performClick();return true;}
            row=r;if(r==0)selected=i;else size=i;preview();
        }
        return true;
    }
}

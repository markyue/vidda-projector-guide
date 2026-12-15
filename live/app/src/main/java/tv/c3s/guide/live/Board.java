package tv.c3s.guide.live;

import android.graphics.*;
import android.view.View;

/** The overlay is invisible during steady playback. No timer, animation or bitmap download. */
@android.annotation.SuppressLint("ViewConstructor") // Built only by Main, with its session.
final class Board extends View {
    private static final int WHITE=0xfff9fcff, HOLD=0xffa9bacb, MINT=0xff7befc2, INK=0xff12283b, DIM=0xff839bae;
    private final Main a;
    private final Shader library=new LinearGradient(80,72,1140,1008,0xfc142635,0xfc0d1826,Shader.TileMode.CLAMP);
    private final Shader veil=new LinearGradient(0,0,1620,0,0xb808121e,0x00071122,Shader.TileMode.CLAMP);
    private static final String[] INFO_LABELS={"画面","帧率","码率","音轨","缓冲","直播延迟","播放表现"};
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private final Path star=new Path();
    private final Shader sky=new RadialGradient(500,965,1530,new int[]{0xff12434c,0xff102434,0xff08101d},
            new float[]{0,.53f,1},Shader.TileMode.CLAMP);
    private final Shader shade=new LinearGradient(0,0,1030,0,
            new int[]{0xc7000812,0x88010813,0x00010813},new float[]{0,.54f,1},Shader.TileMode.CLAMP);
    private final Shader panel=new LinearGradient(78,72,680,1000,0xfb142839,0xf9111926,Shader.TileMode.CLAMP);
    Board(Main app){
        super(app);a=app;
        for(int i=0;i<10;i++){
            float r=(i&1)==0?14:6.8f;
            double angle=Math.PI*(i/5.0-0.5);
            float x=(float)Math.cos(angle)*r,y=(float)Math.sin(angle)*r;
            if(i==0)star.moveTo(x,y);else star.lineTo(x,y);
        }
        star.close();
    }
    private void ink(int color){
        p.setColor(color);p.setShader(null);p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.LEFT);
    }
    private void rect(Canvas c,float x,float y,float w,float h,float r,int color){
        ink(color);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private void font(float size,int color,boolean bold){
        ink(color);p.setTextSize(size);p.setTypeface(bold?medium:Typeface.DEFAULT);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        font(size,color,bold);c.drawText(s,x,y,p);
    }
    private void fit(Canvas c,String s,float x,float y,float width,float size,int color){
        font(size,color,true);
        if(p.measureText(s)>width){
            int n=p.breakText(s,true,width-p.measureText("…"),null);
            if(n>0 && n<s.length() && Character.isHighSurrogate(s.charAt(n-1)))n--;
            s=s.substring(0,n)+"…";
        }
        c.drawText(s,x,y,p);
    }
    private void signal(Canvas c,float x,float y,int color){
        rect(c,x,y-8,5,16,2.5f,color);rect(c,x+10,y-15,5,30,2.5f,color);
        rect(c,x+20,y-11,5,22,2.5f,color);rect(c,x+30,y-6,5,12,2.5f,color);
    }
    private void dot(Canvas c,float x,float y,int color){ink(color);c.drawCircle(x,y,7,p);}
    private void arrow(Canvas c,float x,float y,float direction){
        ink(HOLD);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.4f);p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x-6*direction,y-10,x+4*direction,y,p);c.drawLine(x+4*direction,y,x-6*direction,y+10,p);
    }
    private void brand(Canvas c,float x,float y){
        signal(c,x,y-9,MINT);text(c,"轻直播",x+50,y,27,WHITE,true);
    }
    private void backdrop(Canvas c,Catalog.Channel channel,boolean failed){
        ink(WHITE);p.setShader(sky);c.drawRect(0,0,1920,1080,p);
        if(a.mode!=Main.WATCH)return;
        brand(c,132,124);
        if(channel!=null){
            text(c,channel.num,130,491,48,MINT,true);
            fit(c,channel.name+(channel.ultra?"  4K":""),128,600,1620,90,WHITE);
        }
        String caption=failed?"当前网络暂时无法播放这个频道，请稍后重试或选择其他频道。":
                a.loading?"正在整理频道":a.engine!=null && a.engine.status==StreamEngine.RETRY?
                        "正在连接直播":"正在连接直播";
        text(c,caption,134,688,32,failed?0xffffd5ab:HOLD,false);
        text(c,failed?"上下换台     ·     确定重试     ·     左键打开频道表":"上下换台     ·     确定选台     ·     返回退出",134,970,27,DIM,false);
    }
    private void nav(Canvas c,int count){
        ink(WHITE);p.setShader(shade);c.drawRect(0,0,1030,1080,p);
        ink(WHITE);p.setShader(panel);c.drawRoundRect(74,60,710,1020,42,42,p);
        brand(c,122,137);
        font(26,HOLD,false);p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(count+" 个频道",658,137,p);
    }
    private void drawer(Canvas c){
        Catalog.Shelf s=a.shelf;
        int count=s.items.size();
        ink(WHITE);p.setShader(veil);c.drawRect(0,0,1620,1080,p);
        ink(WHITE);p.setShader(library);c.drawRoundRect(62,52,1184,1028,44,44,p);
        brand(c,114,137);
        fit(c,s.label,444,144,500,48,WHITE);
        font(28,HOLD,false);p.setTextAlign(Paint.Align.RIGHT);
        c.drawText((a.cursor+1)+"  /  "+count,1116,140,p);
        rect(c,111,183,1027,1,0,0x36a8c1d3);
        rect(c,384,222,1,675,0,0x36a8c1d3);
        int index=a.catalog.shelves.indexOf(s),n=a.catalog.shelves.size();
        int top=Math.max(0,Math.min(n-9,index-4));
        for(int i=top;i<Math.min(n,top+9);i++){
            float y=253+(i-top)*76;
            boolean selected=i==index;
            if(selected)rect(c,94,y-36,258,70,18,0xff234355);
            fit(c,a.catalog.shelves.get(i).label,122,y+11,211,32,selected?MINT:HOLD);
        }
        int visible=9,start=Math.max(0,Math.min(count-visible,a.cursor-4));
        for(int i=start;i<Math.min(start+visible,count);i++){
            Catalog.Channel item=s.items.get(i);
            float y=253+(i-start)*76;
            boolean focus=i==a.cursor,active=item==a.current;
            if(focus)rect(c,411,y-36,706,70,19,WHITE);
            int muted=focus?0xff53657b:DIM;
            text(c,item.num,442,y+11,28,muted,true);
            fit(c,item.name,524,y+12,413,36,focus?INK:active?MINT:WHITE);
            if(item.ultra){
                rect(c,931,y-20,67,40,11,focus?0xffdfebe9:0xff254655);
                text(c,"4K",949,y+9,24,focus?0xff11574a:MINT,true);
            }
            if(active)signal(c,1050,y,focus?0xff047e71:MINT);
            if(a.catalog.stars.contains(item.key)){
                ink(focus?0xffb47916:0xffffd68a);c.save();c.translate(active?1020:1064,y);c.drawPath(star,p);c.restore();
            }
        }
        if(count>visible)rect(c,1135,216+683f*start/count,4,683f*visible/count,2,0x89c3d4de);
        rect(c,111,923,1027,1,0,0x36a8c1d3);
        text(c,"左右切换分组",119,979,26,MINT,true);
        text(c,"上下浏览      确定播放      长按收藏      返回收起",442,979,26,HOLD,false);
    }
    private void info(Canvas c){
        String[] values=a.engine==null?null:a.engine.info();
        ink(WHITE);p.setShader(shade);c.drawRect(0,0,1030,1080,p);
        ink(WHITE);p.setShader(library);c.drawRoundRect(74,80,905,1000,40,40,p);
        brand(c,127,160);
        text(c,"播放信息",735,160,28,HOLD,false);
        String title=a.current.name+(a.current.ultra?"  4K":"");
        fit(c,title,122,259,730,54,WHITE);
        rect(c,124,299,727,1,0,0x36a8c1d3);
        for(int i=0;i<INFO_LABELS.length;i++){
            int y=371+i*78;
            text(c,INFO_LABELS[i],126,y,30,HOLD,false);
            fit(c,values==null?"—":values[i],310,y,550,32,i==2?MINT:WHITE);
        }
        rect(c,124,889,727,1,0,0x36a8c1d3);
        text(c,"确定进入频道管理     ·     返回收起",127,955,27,HOLD,false);
    }
    private void settings(Canvas c){
        nav(c,a.catalog.all.items.size());boolean remove=a.mode==Main.CONFIRM;
        text(c,remove?"清除自选频道？":"频道管理",120,234,46,WHITE,true);
        String pace=a.near?"播放模式    贴近直播":"播放模式    稳定优先";
        String[] items=remove?new String[]{"取消","确认清除"}:
                a.subscribed()?new String[]{"从文件更换清单",pace,"读取电脑传入的清单","清除频道和订阅","立即更新订阅","返回播放"}:
                new String[]{"从文件更换清单",pace,"读取电脑传入的清单","清除频道和收藏","返回播放"};
        for(int i=0;i<items.length;i++){
            int y=310+80*i;boolean focus=i==a.setting;
            if(focus)rect(c,101,y-40,582,76,23,WHITE);
            text(c,items[i],134,y+9,33,focus?INK:WHITE,true);
        }
        if(remove){
            text(c,"频道和收藏将从本机移除",125,654,28,HOLD,false);
            text(c,"原始清单文件不受影响",125,706,28,HOLD,false);
        }else{
            fit(c,a.updating()?"正在检查订阅":a.subscribed()?"已订阅    ·    打开时按需更新":"使用本机清单    ·    同名线路自动择优",123,808,535,26,MINT);
            if(a.setting==1){
                text(c,a.near?"离直播更近，网络波动时可能卡顿":"多留一段缓冲，优先保证连续播放",123,859,26,HOLD,false);
            }else if(a.setting==4 && a.subscribed()){
                text(c,"自动更新不中断正在播放的频道",123,859,26,HOLD,false);
            }else if(a.setting>=2){
                text(c,"M3U ／ TXT    ·    UTF-8    ·    1 MB 以内",123,859,26,HOLD,false);
            }else text(c,"导入失败时保留原有频道",123,859,26,HOLD,false);
            text(c,"返回收起     ·     上下选择     ·     确定操作",123,961,25,HOLD,false);
        }
    }
    private void strip(Canvas c,Catalog.Channel item,int state){
        if(item==null)return;
        rect(c,87,826,735,174,34,0xee0c1927);
        if(state==StreamEngine.LIVE && a.pending==null)signal(c,128,883,MINT);
        else dot(c,144,882,0xffffce83);
        text(c,item.num,191,898,44,MINT,true);
        fit(c,item.name,278,898,398,45,WHITE);
        String quality=a.engine==null?"":a.engine.quality;
        if(a.pending==null && !quality.isEmpty()){
            font(28,HOLD,true);p.setTextAlign(Paint.Align.RIGHT);c.drawText(quality,778,893,p);
        }
        String label=a.pending!=null||a.cover.visible?"正在换台":state==StreamEngine.BUFFER?"正在缓冲":state==StreamEngine.PAUSED?"已暂停    按确定继续":
                "上下换台    ·    确定选台    ·    左键看信息";
        text(c,label,130,958,27,HOLD,false);
    }
    private void confirmSubscription(Canvas c){
        ink(WHITE);p.setShader(sky);c.drawRect(0,0,1920,1080,p);
        brand(c,146,137);
        text(c,"订阅这份频道清单？",146,316,67,WHITE,true);
        fit(c,a.offeredHost(),150,410,1380,38,MINT);
        text(c,"确认后会连接此服务并替换本机清单。对方可以看到你的网络出口。",150,491,32,HOLD,false);
        text(c,"仅在打开时检查更新，通常每天一次。清除频道即可停止订阅。",150,545,32,HOLD,false);
        for(int i=0;i<2;i++){
            int y=633+i*114;boolean focus=a.setting==i;
            rect(c,148,y,600,94,26,focus?WHITE:0x20ffffff);
            text(c,i==0?"取消":"订阅并导入",193,y+61,34,focus?INK:WHITE,true);
        }
        text(c,"仅连接你信任的服务     ·     返回取消",152,954,26,DIM,false);
    }
    private void welcome(Canvas c){
        ink(WHITE);p.setShader(sky);c.drawRect(0,0,1920,1080,p);
        brand(c,146,137);
        text(c,"添加频道",144,351,82,WHITE,true);
        text(c,"用自己的直播清单开始观看。",151,426,35,HOLD,false);
        if(a.loading||a.updating()){
            text(c,a.updating()?"正在检查订阅…":"正在读取本机清单…",153,581,32,MINT,true);
        }else{
            for(int i=0;i<2;i++){
                int y=505+i*121;boolean focus=a.setting==i;
                rect(c,148,y,600,100,26,focus?WHITE:0x20ffffff);
                text(c,i==0?"从文件导入":"读取电脑传入的清单",193,y+63,34,focus?INK:WHITE,true);
                arrow(c,692,y+50,1);
            }
            text(c,a.setting==0?"M3U 或 TXT   ·   UTF-8   ·   不超过 1 MiB":"请先用配套部署工具传送文件，再按确定。",152,798,28,HOLD,false);
        }
        text(c,"上下选择     ·     确定导入     ·     返回退出",152,954,26,DIM,false);
        rect(c,1130,317,558,355,48,0x0d92c3dd);
        rect(c,1098,353,620,368,46,0x1983d8de);
        rect(c,1063,395,688,385,44,0xff1a394c);
        for(int i=0;i<3;i++){
            float y=484+i*103;
            rect(c,1110,y-39,592,79,23,i==0?0xff294e5f:0xff173548);
            if(i==0)signal(c,1154,y,MINT);else dot(c,1172,y,DIM);
            rect(c,1231,y-7,239-43*i,14,7,i==0?MINT:0x6185a3af);
            rect(c,1586,y-6,66,12,6,0x6085a3af);
        }
    }
    @Override protected void onDraw(Canvas c){
        c.save();c.scale(getWidth()/1920f,getHeight()/1080f);
        int state=a.engine==null?StreamEngine.START:a.engine.status;
        Catalog.Channel channel=a.pending==null?a.current:a.pending;
        boolean waiting=state==StreamEngine.FAIL || state==StreamEngine.START || state==StreamEngine.RETRY;
        if(a.mode==Main.SUBSCRIBE){confirmSubscription(c);c.restore();return;}
        if(channel==null)welcome(c);
        else if(a.cover.visible)a.cover.draw(c);
        else if(waiting)backdrop(c,channel,state==StreamEngine.FAIL && a.pending==null);
        if(channel!=null && a.mode==Main.LIST && a.shelf!=null)drawer(c);
        else if(a.mode==Main.INFO && a.current!=null)info(c);
        else if(channel!=null && (a.mode==Main.SETTINGS||a.mode==Main.CONFIRM))settings(c);
        else if(!waiting || a.cover.visible)strip(c,channel,state);
        if(!a.notice.isEmpty()){
            font(29,WHITE,true);
            float w=Math.min(1010,p.measureText(a.notice)+84);
            rect(c,1828-w,73,w,84,26,0xf313293a);fit(c,a.notice,1870-w,125,w-76,29,WHITE);
        }
        c.restore();
    }
}

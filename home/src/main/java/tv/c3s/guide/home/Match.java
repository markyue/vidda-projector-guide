package tv.c3s.guide.home;

final class Match {
    static final int TOP=1,BOTTOM=2,OTHER=3;
    static int instruction(int[] pix,int kind){
        if(kind==2)return PromptLayout.score(pix,Directions.MANGO);
        if(kind==3)return PromptLayout.score(pix,Directions.YOUKU);
        return 0;
    }
    static int x(int area){return area==OTHER?1460:area==BOTTOM ? 70 : 1390;}
    static int y(int area){return area==OTHER?14:area==BOTTOM ? 956 : 75;}
    static int w(int area){return area==OTHER?430:area==BOTTOM ? 320 : 420;}
    static int h(int area){return area==OTHER?120:area==BOTTOM ? 84 : 104;}
    static int score(int[] pixels,int area){return CommandLayout.score(pixels,area);}
    static int score(int[] pixels,int area,int width,int height){
        if(!PromptFrame.valid(width,height))return 0;
        int value=score(pixels,area);
        if(value!=0 || width>=1280 && height>=720)return value;
        return CommandLayout.reduced(pixels,area);
    }
    static boolean valid(int score){return score>=68;}
}

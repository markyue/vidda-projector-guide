package tv.c3s.guide.home;
public final class PaceTest {
    private static int checks;
    private static void check(boolean value){if(!value)throw new AssertionError("check "+checks);checks++;}
    public static void main(String[] argv) {
        CapturePace p=new CapturePace();
        check(p.waitMs(10)==0);
        p.sent(1030);p.sent(1100);
        check(p.waitMs(1100)==490);
        check(p.waitMs(1445)==145);
        check(p.waitMs(1589)==1);
        check(p.waitMs(1590)==0);
        check(p.next(1460,1430)==325);
        check(p.next(1590,1070)==25);
        p.limited(1600);p.sent(1610);
        check(p.waitMs(1601)==659);
        check(p.waitMs(2260)==0);
        Repeat a=new Repeat();
        check(!a.waiting(-1,0));
        check(!a.confirm(10,4,2000));
        check(!a.waiting(10,1900));check(a.waiting(10,2490));
        check(!a.waiting(11,2490));check(!a.waiting(10,3700));
        check(a.confirm(10,4,2490));check(!a.waiting(10,2491));
        long last=0;
        for(long t=3000;t<90000;t+=37) {
            if(p.waitMs(t)==0){
                check(t-last>=490);p.sent(t);last=t;
                if(t%9==0)p.limited(t+34);
            }
        }
        System.out.println("Timing checks passed: "+checks);
    }
}

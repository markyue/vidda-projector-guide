package tv.c3s.guide.forecast;

public final class SkyTest {
    private static int checked;
    private static void test(boolean ok){
        checked++;
        if(!ok)throw new AssertionError("Weather case "+checked);
    }
    public static void main(String[] args){
        long at=1797292800000L;
        int[] lo={-2,3,1},hi={2,9,4},code={1,65,85};
        Sky s=Sky.of("云海市",at,28800,1,1,1,lo,hi,code);
        test(s!=null && s.usable(at));test(s.usable(at+Sky.KEEP-1));
        test(!s.usable(at+Sky.KEEP));test(!s.usable(at-6*Sky.MIN));
        test("08:00".equals(s.localTime()));
        test(s.encode().equals(Sky.read(s.encode(),at).encode()));
        test(Sky.read("broken",at)==null);test(Sky.read(s.encode()+"|",at)==null);
        test(Sky.read(s.encode().replace("云海市","https://example.com/"),at)==null);
        test(Sky.read(s.encode().replace("云海市","A\nB"),at)==null);
        test(Sky.read(s.encode().replace("|28800|","|99999|"),at)==null);
        test(Sky.read(s.encode().replace("|65|","|91|"),at)==null);
        test(Sky.read(s.encode().replace("|65|","|9223372036854775808|"),at)==null);
        test(Sky.read(s.encode(),at+Sky.KEEP)==null);
        test(Sky.nameAllowed("São Luís"));test(Sky.nameAllowed("St. John's"));
        test(!Sky.nameAllowed(" a"));test(!Sky.nameAllowed("city|x"));test(!Sky.nameAllowed("a\u202eBC"));
        test(Sky.of("云海市",at,0,1,1,1,hi,lo,code)==null);
        long late=at+15*3600_000L+59*Sky.MIN;
        Sky beforeMidnight=Sky.of("云海市",late,28800,1,1,0,lo,hi,code);
        test(beforeMidnight.usable(late));test(!beforeMidnight.usable(late+Sky.MIN));
        test(Sky.until(at+Sky.MIN,at,0,s,false)==44*Sky.MIN);
        test(Sky.until(at+Sky.MIN,at,0,s,true)==44*Sky.MIN);
        test(Sky.until(at+Sky.REFRESH,at,0,s,false)==0);
        test(Sky.until(at+Sky.MIN,0,at,null,true)==0);
        test(Sky.until(at+Sky.MIN,0,at,null,false)==9*Sky.MIN);
        test(Sky.until(at,0,at+2000,null,false)==0);
        for(int c:new int[]{0,1,2,3,45,48,51,53,55,56,57,61,63,65,66,67,71,73,75,77,80,81,82,85,86,95,96,99}){
            test(Sky.word(c)!=null);
            test(Sky.of("云海市",at,0,-5,c,0,lo,hi,code)!=null);
        }
        for(int c:new int[]{-1,4,60,70,87,94,97,98,100})test(!Sky.supported(c));
        System.out.println("Weather "+checked+" checks passed");
    }
}

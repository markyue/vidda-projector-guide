package tv.c3s.guide.forecast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class CityTest {
    static int n=0;
    static void yes(boolean ok){if(!ok)throw new AssertionError("at "+n);n++;}
    public static void main(String[] args)throws Exception {
        CityBook c=CityBook.read(new FileInputStream(args[0]));
        yes(c.areas.size()==34 && c.cities.size()==34 && c.size()>=330);
        yes(!CityBook.enabled(0) && !CityBook.enabled(-2) && !CityBook.enabled(-3) && CityBook.enabled(-1));
        HashSet<Integer> keys=new HashSet<>();
        for(int i=0;i<c.cities.size();i++){
            yes(!c.cities.get(i).isEmpty());
            for(CityBook.City city:c.cities.get(i)){
                yes(city.area.equals(c.areas.get(i)));
                yes(city.key>0 && keys.add(city.key));
                yes(city==c.get(city.key) && CityBook.enabled(city.key));
                yes(city.latitude>0 && city.longitude>0);
            }
        }
        for(String bad:new String[]{"","aa\tbb","A\tB\t-999\t7","A\tB\t123\t0E6","A\tB\t23\t1999","A\tB\t4\t7\nA\tB\t4\t7","A\tB\t1\t9\textra"}){
            try{CityBook.read(new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8)));yes(false);}
            catch(IOException ok){yes(true);}
        }
        System.out.println("City tests "+n+", cities "+c.size());
    }
}

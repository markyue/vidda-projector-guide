package tv.c3s.guide.forecast;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Public, bundled city centres. Identifiers are independent of the table order. */
public final class CityBook {
    public static final int ASK=0, NETWORK=-1, OFF=-2;
    public static boolean enabled(int key){return key>0 || key==NETWORK;}
    public static final class City {
        public final int key,latitude,longitude;
        public final String area,name;
        City(String a,String s,int lat,int lon){
            area=a;name=s;latitude=lat;longitude=lon;
            key=(area+"|"+name).hashCode() & 0x7fffffff;
        }
    }
    public final ArrayList<String> areas=new ArrayList<>();
    public final ArrayList<ArrayList<City>> cities=new ArrayList<>();
    private final Map<Integer,City> byKey=new HashMap<>();
    public City get(int key){return byKey.get(key);}
    public int size(){return byKey.size();}
    private CityBook(){}
    public static CityBook read(InputStream raw)throws IOException{
        CityBook book=new CityBook();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(raw,StandardCharsets.UTF_8))){
            for(String line;(line=r.readLine())!=null;){
                String[] p=line.split("\\t",-1);
                if(p.length!=4 || line.length()>96 || !Sky.nameAllowed(p[0]) || !Sky.nameAllowed(p[1]))
                    throw new IOException("Malformed city entry");
                City city=new City(p[0],p[1],Integer.parseInt(p[2]),Integer.parseInt(p[3]));
                if(city.key==ASK || city.latitude < -900 || city.latitude>900 ||
                   city.longitude < -1800 || city.longitude>1800 || book.byKey.put(city.key,city)!=null)
                    throw new IOException("Invalid city entry");
                int row=book.areas.indexOf(city.area);
                if(row<0){
                    row=book.areas.size();
                    book.areas.add(city.area);book.cities.add(new ArrayList<>());
                }
                book.cities.get(row).add(city);
            }
        }catch(NumberFormatException e){throw new IOException("Invalid city centre");}
        if(book.size()==0)throw new IOException("Empty city list");
        return book;
    }
}

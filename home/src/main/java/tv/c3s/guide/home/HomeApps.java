package tv.c3s.guide.home;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

// User-chosen apps on the main row. Pure Java, no Android types, so the
// rules run in the plain JVM tests. Storage is one short comma-separated string
// of package names in SharedPreferences; no database, no icon cache on disk.
// null means "never customized": the launcher keeps its built-in default row.
final class HomeApps {
    static final int MAX=6;
    static final String FILE="home_apps", KEY="pins";
    private HomeApps(){}

    static boolean valid(String p){
        if(p==null || p.isEmpty() || p.length()>200 || p.indexOf('.')<0)return false;
        boolean start=true;
        for(int i=0;i<p.length();i++){
            char c=p.charAt(i);
            if(c=='.'){if(start)return false;start=true;continue;}
            boolean letter=(c>='a'&&c<='z')||(c>='A'&&c<='Z');
            if(start && !letter)return false;
            if(!letter && c!='_' && !(c>='0'&&c<='9'))return false;
            start=false;
        }
        return !start;
    }
    // Unknown or damaged values are ignored entry by entry; never throws.
    static List<String> decode(String s){
        if(s==null)return null;
        List<String> out=new ArrayList<>(MAX);
        for(String p:s.split(",")){
            p=p.trim();
            if(out.size()<MAX && valid(p) && !out.contains(p))out.add(p);
        }
        return out;
    }
    static String encode(List<String> pins){
        List<String> unique=new ArrayList<>(MAX);
        if(pins!=null)for(String p:pins) {
            if(unique.size()==MAX)break;
            if(valid(p) && !unique.contains(p))unique.add(p);
        }
        return String.join(",",unique);
    }
    // Reorders items in place: installed pinned apps first, in pin order, then the
    // rest in their natural order. Returns how many lead the list, or -1 when the
    // user never customized (items untouched). O(pins x items), at most 6 x ~100.
    static <T> int arrange(List<T> items,Function<T,String> key,List<String> pins){
        if(pins==null)return -1;
        List<T> lead=new ArrayList<>(MAX);
        for(String p:pins){
            if(lead.size()>=MAX)break;
            for(int i=0;i<items.size();i++){
                T t=items.get(i);
                if(p.equals(key.apply(t))){lead.add(items.remove(i));break;}
            }
        }
        items.addAll(0,lead);
        return lead.size();
    }
    static boolean add(List<String> pins,String p){
        if(!valid(p) || pins.contains(p) || pins.size()>=MAX)return false;
        pins.add(p);return true;
    }
    static boolean remove(List<String> pins,String p){return pins.remove(p);}
    // Swap with a neighbour. Returns the new index, or the old one at an edge.
    static int move(List<String> pins,int from,int delta){
        int to=from+delta;
        if(from<0 || from>=pins.size() || to<0 || to>=pins.size())return from;
        String p=pins.get(from);pins.set(from,pins.get(to));pins.set(to,p);
        return to;
    }
}

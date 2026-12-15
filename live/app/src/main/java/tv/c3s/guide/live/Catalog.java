package tv.c3s.guide.live;

import java.util.*;

/** Multiple URLs for the same group and station are local failover choices. */
final class Catalog {
    static final class Channel {
        final String group, name, key, num;
        final int index;
        final ArrayList<String> urls = new ArrayList<>(1);
        final boolean ultra;
        Channel(Playlist.Item i, String key, int index) {
            this.group=i.group; this.name=i.name; this.index=index; this.key=key;
            ultra=isUltra(i);
            num=index<9?"0"+(index+1):Integer.toString(index+1);
        }
    }
    static final class Shelf {
        final String label;
        final ArrayList<Channel> items = new ArrayList<>();
        Shelf(String label) {
            switch(label){
                case "高清卫视":this.label="卫视";break;
                case "超高清卫视":this.label="4K 专区";break;
                default:this.label=label;
            }
        }
        int find(Channel c) { return Math.max(0,items.indexOf(c)); }
    }
    final Shelf all=new Shelf("全部频道"), liked=new Shelf("我的收藏");
    final ArrayList<Shelf> shelves=new ArrayList<>();
    final Map<String,Channel> byKey=new LinkedHashMap<>();
    final Set<String> stars=new HashSet<>();
    final int customCount;
    private static boolean isUltra(Playlist.Item item) {
        String text=(item.group+" "+item.name).toUpperCase(Locale.ROOT);
        return text.contains("4K")||text.contains("UHD")||text.contains("2160P")||text.contains("超高清");
    }
    Catalog(List<Playlist.Item> items, Set<String> likes) {
        shelves.add(all);
        Map<String,Shelf> groups=new LinkedHashMap<>();
        // Stable partition. The supplied order of alternatives is preserved for every station.
        for(int pass=0;pass<2;pass++)for(Playlist.Item i:items) {
            if(isUltra(i)!=(pass==1))continue;
            String key=i.group+"\n"+i.name;
            Channel c=byKey.get(key);
            if(c==null){
                c=new Channel(i,key,all.items.size());
                all.items.add(c);byKey.put(key,c);
                // Keep navigation bounded even for poorly grouped private files.
                String g=groups.size()>=23&&!groups.containsKey(i.group)?"其他":i.group;
                groups.computeIfAbsent(g,Shelf::new).items.add(c);
            }
            if(c.urls.size()<6 && !c.urls.contains(i.url)) c.urls.add(i.url);
        }
        shelves.addAll(groups.values());
        customCount=all.items.size();
        for(Channel c:all.items) if(likes.contains(c.key)) stars.add(c.key);
        rebuildLikes();
    }
    void toggle(Channel c) {
        if(!stars.add(c.key))stars.remove(c.key);
        rebuildLikes();
    }
    private void rebuildLikes(){
        liked.items.clear();
        for(Channel c:all.items) if(stars.contains(c.key))liked.items.add(c);
        shelves.remove(liked);
        if(!liked.items.isEmpty())shelves.add(1,liked);
    }
    Channel remembered(String key) {
        Channel c=byKey.get(key);
        return c!=null || all.items.isEmpty()?c:all.items.get(0);
    }
    Channel step(Channel c,int delta) {
        return all.items.get(Math.floorMod(c.index+delta,all.items.size()));
    }
}

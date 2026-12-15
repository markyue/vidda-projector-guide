package tv.c3s.guide.live;

import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** All I/O lives on the single catalogue worker. No storage permission, logs or external service. */
final class StationStore {
    static final int LIMIT=1<<20;
    private static final int FORMAT=0x43535331;
    static final class Offer extends IOException {
        final String address;
        Offer(String address){this.address=address;}
    }
    // Written on the catalogue worker. No URL or local path is written to preferences.
    volatile String endpoint="";
    volatile long updated;
    private final Context app;
    private final AtomicFile book;
    StationStore(Context c){
        app=c.getApplicationContext();
        book=new AtomicFile(new File(app.getNoBackupFilesDir(),"local.list"));
    }
    static byte[] read(InputStream input) throws IOException {
        if(input==null)throw new FileNotFoundException();
        try(InputStream in=input; ByteArrayOutputStream out=new ByteArrayOutputStream(4096)){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){
                if(n==0 || out.size()+n>LIMIT)throw new IOException();
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    private static String decode(byte[] raw)throws IOException{
        if(raw.length>LIMIT)throw new IOException();
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();
    }
    Catalog load(Set<String> stars) throws IOException {
        try(DataInputStream input=new DataInputStream(book.openRead())){
            if(input.readInt()!=FORMAT)throw new IOException();
            String address=input.readUTF();
            if(!address.isEmpty() && !Subscription.accepted(address))throw new IOException();
            long time=input.readLong();
            List<Playlist.Item> entries=Playlist.parse(decode(read(input)));
            if(entries.isEmpty())throw new IOException();
            updated=time;endpoint=address;
            return new Catalog(entries,stars);
        }catch(FileNotFoundException missing){
            if(book.getBaseFile().exists())throw missing;
            updated=0;endpoint="";
            return new Catalog(Collections.emptyList(),stars);
        }
    }
    Catalog replace(Uri uri, Set<String> stars) throws IOException {
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException();
        return save(read(app.getContentResolver().openInputStream(uri)),stars,"");
    }
    private File incoming() throws IOException {
        File root=app.getExternalFilesDir(null);
        if(root==null)throw new FileNotFoundException();
        File f=new File(root,"incoming.m3u");
        if(!f.getCanonicalFile().getParentFile().equals(root.getCanonicalFile()) ||
                !f.getCanonicalFile().getName().equals(f.getName()))throw new IOException();
        return f;
    }
    // Called only after selecting the second import button with the remote.
    Catalog importStaged(Set<String> stars) throws IOException {
        File f=incoming();
        if(!f.isFile())throw new FileNotFoundException();
        byte[] bytes=read(new FileInputStream(f));
        if(!f.delete())throw new IOException();
        return save(bytes,stars,"");
    }
    Catalog downloaded(byte[] bytes,Set<String> stars,String address)throws IOException{
        if(!Subscription.accepted(address))throw new IOException();
        return save(bytes,stars,address);
    }
    private Catalog save(byte[] bytes,Set<String> stars,String address) throws IOException {
        String text=decode(bytes);
        String offer=Subscription.offer(text);
        if(offer!=null){
            if(address.isEmpty())throw new Offer(offer);
            throw new IOException(); // A subscription cannot redirect or enroll another one.
        }
        List<Playlist.Item> entries=Playlist.parse(text);
        if(entries.isEmpty()) throw new IOException();
        Catalog next=new Catalog(entries,stars);
        FileOutputStream dest=book.startWrite();
        long time=address.isEmpty()?0:System.currentTimeMillis();
        try{
            DataOutputStream data=new DataOutputStream(dest);
            data.writeInt(FORMAT);data.writeUTF(address);data.writeLong(time);data.write(bytes);
            data.flush();dest.getFD().sync();book.finishWrite(dest);
        }
        catch(IOException|RuntimeException e){book.failWrite(dest);throw e;}
        updated=time;endpoint=address;
        return next;
    }
    Catalog clear() throws IOException {
        book.delete();
        if(book.getBaseFile().exists())throw new IOException();
        return load(Collections.emptySet());
    }
}

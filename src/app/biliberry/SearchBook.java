package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStore;

/** Only submitted searches are retained. Suggestions never trigger network I/O. */
final class SearchBook {
    private static final String NAME="BiliBerryQueries";
    private static final String[] recent=new String[10];
    private static int size;
    private static boolean loaded;
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    private static void load(){
        if(loaded)return;
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(NAME,true);
            if(store.getNumRecords()>0){
                DataInputStream in=new DataInputStream(new ByteArrayInputStream(store.getRecord(1)));
                int n=in.readUnsignedByte();
                if(n>recent.length)throw new IOException();
                for(int i=0;i<n;i++){
                    String q=in.readUTF();
                    if(q.length()>0 && q.length()<=48)recent[size++]=q;
                }
            }
        }catch(Exception e){LogBook.note("SEARCH history unavailable");}
        finally{loaded=true;close(store);}
    }
    private static boolean save(){
        RecordStore store=null;
        try{
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(b);
            out.writeByte(size);
            for(int i=0;i<size;i++)out.writeUTF(recent[i]);
            byte[] bytes=b.toByteArray();
            store=RecordStore.openRecordStore(NAME,true);
            if(store.getNumRecords()==0)store.addRecord(bytes,0,bytes.length);
            else store.setRecord(1,bytes,0,bytes.length);
            return true;
        }catch(Exception e){LogBook.note("SEARCH history write failed");return false;}
        finally{close(store);}
    }
    static void remember(String word){
        word=word.trim();
        if(word.length()==0 || word.length()>48 || VideoInfo.normalize(word)!=null)return;
        load();
        int i=0;
        while(i<size && !word.equalsIgnoreCase(recent[i]))i++;
        if(i==0 && size>0 && word.equals(recent[0]))return;
        if(i==size && size<recent.length)size++;
        for(int j=Math.min(i,recent.length-1);j>0;j--)recent[j]=recent[j-1];
        recent[0]=word;save();
    }
    static boolean clear(){
        loaded=true;
        while(size>0)recent[--size]=null;
        return save();
    }
    static int count(){load();return size;}
    private static int add(String[] out,int n,String word,String q){
        if(n==out.length || word.length()==0 || word.length()>48 || word.toLowerCase().indexOf(q)<0)return n;
        for(int i=0;i<n;i++)if(word.equalsIgnoreCase(out[i]))return n;
        out[n]=word;return n+1;
    }
    static int suggest(String text,Catalog page,String[] out){
        load();
        for(int i=0;i<out.length;i++)out[i]=null;
        String q=text.trim().toLowerCase();int n=0;
        for(int i=0;i<size;i++)n=add(out,n,recent[i],q);
        if(q.length()==0 && n>0)return n;
        if(page!=null && page.mode!=Catalog.COMMENTS)
            for(int i=0;i<page.count && n<out.length;i++){
                Item item=page.items[i];
                n=add(out,n,item.owner,q);
                if(q.length()>0)n=add(out,n,item.title,q);
            }
        String[] topics={"黑莓手机","摄影","数码","科技","游戏","BlackBerry"};
        for(int i=0;i<topics.length && n<out.length;i++)n=add(out,n,topics[i],q);
        return n;
    }
}

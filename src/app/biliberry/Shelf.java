package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStore;

/** Device-only bookmarks. No cookies, media URLs or history. */
final class Shelf {
    private static final Item[] saved=new Item[30];
    private static int count;
    private static boolean loaded;
    private static synchronized void load(){
        if(loaded)return;
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore("BiliBerryFav",true);
            if(store.getNumRecords()>0){
                DataInputStream in=new DataInputStream(new ByteArrayInputStream(store.getRecord(1)));
                int n=in.readUnsignedByte();
                if(n>saved.length)throw new IOException("favorites");
                for(int i=0;i<n;i++){
                    Item item=new Item();
                    item.bv=in.readUTF();item.title=in.readUTF();item.owner=in.readUTF();item.time=in.readUTF();
                    if(!item.bv.equals(VideoInfo.normalize(item.bv)))throw new IOException("favorites");
                    saved[i]=item;
                }
                count=n;
            }
            loaded=true;
        }catch(Throwable e){LogBook.note("FAV read failed");}
        finally{if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}}
    }
    static synchronized int index(String bv){
        load();
        for(int i=0;i<count;i++)if(saved[i].bv.equals(bv))return i;
        return -1;
    }
    static synchronized void page(Catalog page){
        load();int from=10*(page.page-1);
        for(int i=from;i<count && i<from+10;i++)page.items[page.count++]=saved[i];
        page.more=count>from+10;
    }
    static synchronized String toggle(VideoInfo v){
        int at=index(v.id);
        if(!loaded)return "本机存储不可用";
        if(at<0 && count==saved.length)return "本机收藏已满，请先取消一条";
        Item[] next=new Item[saved.length];
        int n=0;
        if(at<0){
            Item item=new Item();item.bv=v.id;item.owner=v.owner;item.title=v.title;item.time=v.duration();
            next[n++]=item;
        }
        for(int i=0;i<count;i++)if(i!=at)next[n++]=saved[i];
        RecordStore store=null;
        try{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            DataOutputStream data=new DataOutputStream(out);data.writeByte(n);
            for(int i=0;i<n;i++){
                data.writeUTF(next[i].bv);data.writeUTF(next[i].title);data.writeUTF(next[i].owner);data.writeUTF(next[i].time);
            }
            byte[] bytes=out.toByteArray();
            store=RecordStore.openRecordStore("BiliBerryFav",true);
            if(store.getNumRecords()==0)store.addRecord(bytes,0,bytes.length);
            else store.setRecord(1,bytes,0,bytes.length);
            System.arraycopy(next,0,saved,0,saved.length);count=n;
            return at<0?"已收藏到本机":"已从本机收藏移除";
        }catch(Throwable e){return "收藏保存失败，请检查本机存储";}
        finally{if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}}
    }
}

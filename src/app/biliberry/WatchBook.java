package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStore;

/** Device history only. Keyed by video and content id, never by a temporary URL. */
final class WatchBook {
    private static final String NAME="BiliBerryWatch";
    private static final Entry[] rows=new Entry[30];
    private static int count;
    private static boolean loaded;
    private static final class Entry {
        String bv,cid,title,owner,image;
        int duration,position;
        boolean done;
        Entry(VideoInfo video){
            bv=video.id;cid=video.cid;
            String prefix=video.multipart?"P"+(video.index+1)+"  "+video.partTitle()+" · ":"";
            title=limit(prefix+video.title,144);
            owner=limit(video.owner,48);image=Item.validPicture(video.picture)?video.picture:"";
            duration=Integer.parseInt(video.seconds);
        }
        Entry(DataInputStream in)throws IOException{
            bv=in.readUTF();cid=in.readUTF();title=in.readUTF();owner=in.readUTF();image=in.readUTF();
            duration=in.readInt();position=in.readInt();done=in.readBoolean();
            if(!bv.equals(VideoInfo.normalize(bv)) || cid.length()>20 || !VideoInfo.digits(cid)
                || title.length()>144 || owner.length()>48 || duration<0 || duration>99999999
                || position<0 || position>duration)throw new IOException("history");
            if(!Item.validPicture(image))image="";
        }
        void write(DataOutputStream out)throws IOException{
            out.writeUTF(bv);out.writeUTF(cid);out.writeUTF(title);out.writeUTF(owner);out.writeUTF(image);
            out.writeInt(duration);out.writeInt(position);out.writeBoolean(done);
        }
        Item item(){
            Item row=new Item();
            row.bv=bv;row.watchCid=cid;row.title=title;row.owner=owner;row.picture=image;
            row.time=VideoInfo.clock(duration);
            row.stat=done?"已看完":resume(position,duration)>0?"续播 "+VideoInfo.clock(position):"从头播放";
            return row;
        }
    }
    private static String limit(String value,int n){
        if(value.length()<=n)return value;
        if(value.charAt(n-1)>=0xd800 && value.charAt(n-1)<=0xdbff)n--;
        return value.substring(0,n);
    }
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    private static void load(){
        if(loaded)return;
        loaded=true;
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(NAME,true);
            if(store.getNumRecords()==0)return;
            byte[] data=store.getRecord(1);
            if(data==null || data.length>32768)throw new IOException();
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
            int n=in.readUnsignedByte();
            if(n>rows.length)throw new IOException();
            for(int i=0;i<n;i++)rows[i]=new Entry(in);
            count=n;
        }catch(Exception e){
            for(int i=0;i<rows.length;i++)rows[i]=null;
            LogBook.note("WATCH read failed");
        }finally{close(store);}
    }
    private static boolean save(){
        RecordStore store=null;
        try{
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(b);
            out.writeByte(count);
            for(int i=0;i<count;i++)rows[i].write(out);
            byte[] data=b.toByteArray();
            if(data.length>32768)throw new IOException();
            store=RecordStore.openRecordStore(NAME,true);
            if(store.getNumRecords()==0)store.addRecord(data,0,data.length);
            else store.setRecord(1,data,0,data.length);
            return true;
        }catch(Exception e){LogBook.note("WATCH save failed");return false;}
        finally{close(store);}
    }
    private static int resume(int pos,int duration){return pos>=5 && pos<duration-5?pos:0;}
    static synchronized String latest(String id){
        load();
        for(int i=0;i<count;i++)if(rows[i].bv.equals(id))return rows[i].cid;
        return "";
    }
    static synchronized int position(VideoInfo v){
        load();
        for(int i=0;i<count;i++){
            Entry row=rows[i];
            if(row.bv.equals(v.id) && row.cid.equals(v.cid))
                return row.done?0:resume(row.position,Integer.parseInt(v.seconds));
        }
        return 0;
    }
    static synchronized void record(VideoInfo v,int seconds,boolean done){
        if(!v.id.equals(VideoInfo.normalize(v.id)) || !VideoInfo.digits(v.cid))return;
        load();
        int at=0;
        while(at<count && !(rows[at].bv.equals(v.id) && rows[at].cid.equals(v.cid)))at++;
        Entry entry=at<count?rows[at]:new Entry(v);
        int duration=Integer.parseInt(v.seconds);
        int pos=Math.max(0,Math.min(seconds,duration));
        if(at==0 && count>0 && entry.duration==duration && entry.position==pos && entry.done==done)return;
        if(at==count && count<rows.length)count++;
        for(int i=Math.min(at,rows.length-1);i>0;i--)rows[i]=rows[i-1];
        rows[0]=entry;entry.duration=duration;entry.position=pos;entry.done=done;
        save();
    }
    static synchronized void page(Catalog target){
        load();
        int from=(target.page-1)*Catalog.LIMIT;
        for(int i=from;i<count && target.count<target.items.length;i++)target.items[target.count++]=rows[i].item();
        target.more=count>from+target.count;
    }
    static synchronized boolean clear(){
        load();
        int previous=count;count=0;
        if(!save()){count=previous;return false;}
        while(previous>0)rows[--previous]=null;
        return true;
    }
}

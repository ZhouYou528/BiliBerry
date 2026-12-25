package app.biliberry;

import java.io.*;

/** One six-minute segment. Sample ordinary text only, without retaining the protobuf or sender IDs. */
final class Danmaku {
    private final InputStream stream;
    private final byte[] text=new byte[256];
    private final Item[] slots;
    private int pos,end=1024*1024;
    private final LiveSamples live;
    private Danmaku(InputStream in,Catalog page){
        stream=in;live=page.live;
        slots=live==null?new Item[page.items.length]:live.slots;
    }
    private int next()throws IOException{
        if(pos>=end)throw new IOException("segment boundary");
        int value=stream.read();
        if(value<0)throw new IOException("segment truncated");
        pos++;return value;
    }
    private int number(int first)throws IOException{return varint(first,7);}
    private int varint(int first,int highLimit)throws IOException{
        int b=first,n=b&127;
        for(int shift=7;(b&128)!=0;shift+=7){
            if(shift>28)throw new IOException("segment overflow");
            b=next();
            if(shift==28 && b>highLimit)throw new IOException("segment overflow");
            n|=(b&127)<<shift;
        }
        return n;
    }
    private int length()throws IOException{
        int n=number(next());
        if(n>end-pos)throw new IOException("segment length");
        return n;
    }
    private void skip(int tag)throws IOException{
        if(tag<8)throw new IOException("segment field");
        int wire=tag&7;
        if(wire==0){
            for(int i=0;i<10;i++)if(next()<128)return;
            throw new IOException("segment varint");
        }
        int n=wire==1?8:wire==2?length():wire==5?4:-1;
        if(n<0)throw new IOException("segment type");
        while(n-->0)next();
    }
    private void element(int start)throws IOException{
        int n=length(),outer=end;end=pos+n;
        int ms=0,mode=1,size=0,color=0xFFFFFF;
        while(pos<end){
            int tag=number(next());
            if(tag==16)ms=number(next());
            else if(tag==24)mode=number(next());
            else if(tag==40){
                // Protobuf field 5 is uint32. Invalid RGB must not discard the segment.
                int rgb=varint(next(),15);
                color=(rgb&0xFF000000)==0?rgb:0xFFFFFF;
            }
            else if(tag==58){
                int count=length();
                size=count<=text.length?count:0;
                for(int i=0;i<count;i++){
                    int b=next();
                    if(i<size)text[i]=(byte)b;
                }
            }else skip(tag);
        }
        end=outer;
        int seconds=ms/1000;
        if(seconds<start || seconds>=start+360 || mode<1 || mode>5 || size==0)return;
        int slot=(seconds-start)*slots.length/360;
        int fixed=Preferences.get(Preferences.FIXED);
        if(fixed==1 && mode>=4 || fixed==2 && mode<4 || slots[slot]!=null)return;
        String content=Item.plain(new String(text,0,size,"UTF-8"));
        if(content.length()==0 || Preferences.blocked(content))return;
        if(Preferences.get(Preferences.MERGE)!=0){
            int reach=1+slots.length/30;
            for(int i=Math.max(0,slot-reach);i<Math.min(slots.length,slot+reach+1);i++){
                Item prior=slots[i];
                if(prior!=null && Math.abs(prior.second-seconds)<=12 && prior.title.equals(content))return;
            }
        }
        Item item=new Item();item.second=seconds;if(slots.length==36)item.owner=VideoInfo.clock(seconds);item.title=content;
        item.color=color;item.dmMode=fixed==3?1:mode;
        if(live==null)slots[slot]=item;
        else live.publish(slot,item);
    }
    static Catalog playerPage(VideoInfo video,int n){
        Catalog page=new Catalog(Catalog.DANMAKU,video.cid+"/"+video.seconds,n,60*(1+Preferences.get(Preferences.DENSITY)));
        page.live=new LiveSamples(page.items.length);
        return page;
    }
    static void read(InputStream in,Catalog page)throws IOException{
        Danmaku decoder=new Danmaku(in,page);
        int b;
        while((b=in.read())>=0){
            if(++decoder.pos>decoder.end)throw new IOException("segment size");
            int tag=decoder.number(b);
            if(tag==10)decoder.element((page.page-1)*360);
            else decoder.skip(tag);
        }
        for(int i=0;i<decoder.slots.length;i++)if(decoder.slots[i]!=null)page.items[page.count++]=decoder.slots[i];
    }
}

/** Single network writer. Publish only complete, filtered items. The UI copies
 * sorted references at player ticks, never while a socket read holds a lock. */
final class LiveSamples {
    final Item[] slots;
    volatile boolean complete;
    private int received,copied;
    LiveSamples(int size){slots=new Item[size];}
    synchronized void publish(int slot,Item item){slots[slot]=item;received++;}
    synchronized boolean copyTo(Catalog target){
        if(copied==received || received<target.count)return false;
        target.count=0;
        for(int i=0;i<slots.length;i++)if(slots[i]!=null)target.items[target.count++]=slots[i];
        copied=received;
        return true;
    }
}

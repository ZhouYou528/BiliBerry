package app.biliberry;
import java.io.*;
import java.net.*;
import bbl21.bc.crypto.tls.BBClient;
public final class LiveCatalogTest {
    private static void ok(boolean b){if(!b)throw new AssertionError();}
    static void cross(Catalog a,Catalog b){
        Catalog joined=FeedPages.join(a,b);
        ok(a.more && joined.count>a.count);
        for(int n=0;n<4;n++){
            int size=FeedLayout.size(n),start=FeedPages.start(a.count,size);
            ok(joined.count>=start+size && FeedPages.top(joined,start,size)==start);
            for(int i=start;i<start+size;i++){
                if(i<a.count)ok(joined.items[i]==a.items[i]);
                for(int j=start;j<i;j++)ok(!joined.items[j].bv.equals(joined.items[i].bv));
            }
        }
        System.out.println("PASS / joined "+joined.count+" videos across API batches, 4 layouts");
    }
    static Catalog load(int type,String arg,int page)throws Exception{
        FeedWire w=new FeedWire(false);
        try{
            w.start();Catalog c=new Catalog(type,arg,page);w.read(c);
            System.out.println("Catalog "+type+" page "+page+" items "+c.count+" more "+c.more);
            return c;
        }finally{w.cancel();}
    }
    static void covers(Catalog page,int limit)throws Exception{
        FeedWire w=new FeedWire(true);w.start();
        try{
            int images=0;
            for(int i=0;i<page.count && images<limit;i++)if(page.items[i].picture.length()>0){
                byte[] data=w.cover(page.items[i].picture);
                ok(FeedWire.thumbnail(data));images++;
            }
            ok(images>0);System.out.println("Catalog "+page.mode+" pinned JPEG previews "+images);
        }finally{w.cancel();}
    }
    public static void main(String[] args)throws Exception{
        Catalog hot=load(0,"",1),second=load(0,"",2);
        ok(hot.count==10 && second.count>0);cross(hot,second);
        ok(!hot.items[0].bv.equals(second.items[0].bv));
        covers(hot,3);
        VideoInfo video;
        try(Socket s=new Socket()){
            s.connect(new InetSocketAddress(ApiTLS.HOST,443),12000);s.setSoTimeout(15000);
            BBClient c=new ApiTLS().connect(s.getInputStream(),s.getOutputStream(),ApiTLS.entropy());
            video=VideoInfo.request(c.getInputStream(),c.getOutputStream(),hot.items[0].bv);
        }
        ok(VideoInfo.digits(video.aid));
        Catalog comments=load(3,video.aid,1);
        if(comments.count>0)ok(comments.items[0].title.length()>0);
        System.out.println("PASS / public lists, small covers, detail and public replies");
        // Search can be refused independently of the catalog and cover CDN.
        Catalog zh=load(1,"黑莓",1);
        ok(zh.count>0 && zh.more);
        covers(zh,1);
        Catalog next=load(1,"黑莓",2);
        ok(next.count>0 && !next.items[0].bv.equals(zh.items[0].bv));cross(zh,next);
        ok(load(1,"BlackBerry",1).count>0);
        System.out.println("PASS / Chinese, English and page 2");
    }
}

package app.biliberry;

import java.util.regex.*;

/** Anonymous GETs only. No QR confirmation, private feeds, or mutations. */
public final class LiveSocialTest {
    static void check(boolean ok,String issue){if(!ok)throw new AssertionError(issue);}
    static Catalog load(int mode,String arg,int page)throws Exception{
        FeedWire wire=new FeedWire(false);wire.start();
        try{
            Catalog c=new Catalog(mode,arg,page);wire.read(c);
            System.out.println("Catalog "+mode+" page "+page+" items "+c.count);
            return c;
        }finally{wire.cancel();}
    }
    public static void main(String[] args)throws Exception{
        String id="BV1xx411c7mD";
        FeedSocket api=new FeedSocket(ApiTLS.HOST,false);api.start();
        String json;
        try{json=new String(api.get("/x/web-interface/view?bvid="+id),"UTF-8");}finally{api.cancel();}
        VideoInfo v=VideoInfo.parse(json,id);
        check(v.likes.length()>0 && v.views.length()>0,"metadata");
        Matcher face=Pattern.compile("\"face\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        check(face.find(),"account face path");
        String path=Item.face(face.group(1));
        FeedWire photo=new FeedWire(true);photo.start();
        try{
            byte[] data=photo.cover(path);
            check(FeedWire.validJpeg(data,false,true),"40px jpeg");
        }finally{photo.cancel();}
        check(load(Catalog.RELATED,id,1).count>0,"related");
        Catalog base=load(Catalog.COMMENTS,v.aid,1);
        String root="";
        for(int i=0;i<base.count;i++)if(base.items[i].time.length()>0){root=base.items[i].rpid;break;}
        check(root.length()>0 && load(Catalog.THREAD,v.aid+"/"+root,1).count>0,"thread");
        String segment=v.cid+"/"+v.seconds;
        Catalog one=load(Catalog.DANMAKU,segment,1),two=load(Catalog.DANMAKU,segment,2);
        check(one.more && one.count>0 && one.count<=36 && two.count>0 && two.count<=36,"timeline");
        FeedWire overlay=new FeedWire(false);overlay.start();
        try{
            Catalog live=new Catalog(Catalog.DANMAKU,segment,1,120);
            overlay.read(live);
            check(live.count>0 && live.count<=120,"overlay");
            for(int i=1;i<live.count;i++)check(live.items[i].second>live.items[i-1].second,"sorted");
            System.out.println("PASS / rolling overlay ordered entries "+live.count);
        }finally{overlay.cancel();}
        System.out.println("PASS / pinned avatar, stats, related, nested replies and timed text");
    }
}

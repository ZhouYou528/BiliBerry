package app.biliberry;

import java.util.concurrent.TimeUnit;

/** Optional public read-only smoke test. Never requests a session or submits an action. */
public final class LiveCommunityTest {
    public static void main(String[] args)throws Exception{
        FeedSocket check=new FeedSocket(ApiTLS.HOST,false);
        AuthData nav=new AuthData();nav.logged=true;nav.mid="99";
        Account sample=new Account(nav,"mock","0123456789abcdef0123456789abcdef");
        try{
            check.start();check.prepareVisitor(sample);
            if(!AuthData.validVisitor(sample.visitor()))throw new AssertionError("visitor");
            System.out.println("PASS / GET only, pinned site issued a scoped visitor cookie");
        }finally{check.cancel();sample.clear();}
        NetScreen detail=new NetScreen();
        Inquiry metadata=new Inquiry(detail,false,"BV1ZfUDzyEtU");
        Catalog replies;
        try{
            metadata.begin();
            if(!detail.ready.await(42,TimeUnit.SECONDS) || detail.info==null)throw new AssertionError("detail");
            replies=new Catalog(Catalog.COMMENTS,detail.info.aid,1);
        }finally{metadata.cancel();}
        FeedWire api=new FeedWire(false);
        try{api.start();api.read(replies);}finally{api.cancel();}
        int pins=0,avatars=0,locations=0;
        Photos images=null;
        for(int i=0;i<replies.count;i++){
            Item row=replies.items[i];
            if(row.pinned)pins++;
            if(row.location.length()>0)locations++;
            if(Item.avatar(row.picture))avatars++;
            if(row.photos!=null)images=row.photos;
        }
        System.out.println("Public comments "+replies.count+", pinned "+pins+", avatars "+avatars+", locations "+locations);
        if(replies.count==0 || avatars==0)throw new AssertionError("no sample");
        if(images==null){System.out.println("INFO / no photo in sample");return;}
        for(String path:new String[]{images.large(0),images.thumb()}){
            FeedWire image=new FeedWire(true);
            try{
                image.start();
                byte[] data=image.cover(path,path.endsWith(Photos.SIZE));
                System.out.println("PASS / "+image.host()+" "+(path.endsWith(Photos.SIZE)?"gallery":"thumbnail")+" "+data.length+" bytes");
            }finally{image.cancel();}
        }
    }
}

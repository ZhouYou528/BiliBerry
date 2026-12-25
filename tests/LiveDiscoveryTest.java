package app.biliberry;

/** Anonymous GETs only, on the same socket and streaming parser as the device. */
public final class LiveDiscoveryTest {
    static int failed;
    static boolean limited;
    static void check(int mode,String query,int page,int sort){
        if(limited && mode==Catalog.PUBLIC_VIDEOS){
            System.out.println("SKIP / uploads after service rejection");return;
        }
        Catalog c=new Catalog(mode,query,page);
        if(mode==Catalog.PUBLIC_POSTS)c.author="163637592";
        c.sort=sort;
        FeedWire wire=new FeedWire(false);
        String key="discovery "+mode+" p"+page+" sort"+sort;
        try{
            Thread.sleep(1100);
            wire.start();wire.read(c);
            if(c.creator==null && c.count==0)throw new AssertionError("empty");
            if(c.creator!=null && !c.creator.mid.equals(query))throw new AssertionError("uid");
            System.out.println("PASS / "+key+" rows "+c.count+" more "+c.more);
        }catch(Throwable t){
            if(mode==Catalog.PUBLIC_VIDEOS)limited=true;
            failed++;System.out.println("FAILED / "+key+" "+t);
        }finally{wire.cancel();}
    }
    public static void main(String[] args)throws Exception{
        check(Catalog.REGION,"188",1,0);
        check(Catalog.REGION,"188",2,0);
        check(Catalog.RANK,"",1,0);
        check(Catalog.TRENDS,"",1,0);
        check(Catalog.USERS,"影视飓风",1,0);
        check(Catalog.SEARCH,"黑莓",1,1);
        check(Catalog.CARD,"163637592",1,0);
        check(Catalog.LIBRARY,"163637592",1,0);
        check(Catalog.SEASON,"163637592/7065504",1,0);
        check(Catalog.SERIES,"546195/4684427",1,0);
        check(Catalog.PUBLIC_POSTS,"",1,0);
        check(Catalog.PUBLIC_VIDEOS,"163637592",1,0);
        // Avoid sending adjacent requests to the rate-limited upload endpoint.
        if(!limited)Thread.sleep(12000);
        check(Catalog.PUBLIC_VIDEOS,"163637592",1,1);
        if(!limited)Thread.sleep(12000);
        check(Catalog.PUBLIC_VIDEOS,"163637592",1,2);
        if(failed!=0)throw new AssertionError(failed+" discovery request(s) failed");
    }
}

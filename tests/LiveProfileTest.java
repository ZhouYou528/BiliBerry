package app.biliberry;

import java.io.IOException;

/** Read-only. Use the shipped TLS and streaming parser, without a login cookie. */
public final class LiveProfileTest {
    private static void load(Catalog page,String path)throws Exception{
        FeedSocket api=new FeedSocket(ApiTLS.HOST,false);
        try{api.start();api.page(page,path,null);}
        finally{api.cancel();}
    }
    public static void main(String[] args)throws Exception{
        String path="/x/polymer/web-dynamic/v1/feed/space?host_mid=2&timezone_offset=-480";
        Catalog first=new Catalog(Catalog.POSTS,"",1);
        load(first,path);
        if(first.count==0 || first.count>20 || !first.more)throw new AssertionError("first");
        Catalog next=new Catalog(Catalog.POSTS,first.offset,2);
        load(next,path+"&offset="+first.offset);
        if(next.count==0 || FeedPages.join(first,next).count<=first.count)throw new AssertionError("second");
        System.out.println("PASS / two public space timeline pages "+first.count+" + "+next.count);
        try{
            load(new Catalog(Catalog.RELATION,"170001",1),"/x/web-interface/archive/relation?aid=170001");
            throw new AssertionError("unexpected anonymous relation");
        }catch(IOException e){if(!"API -101".equals(e.getMessage()))throw e;}
        System.out.println("PASS / anonymous relation rejected before showing any actions");
    }
}

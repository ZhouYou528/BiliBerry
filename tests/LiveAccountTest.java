package app.biliberry;

import java.io.*;

/** No user session. Check Bilibili endpoints using production TLS. Do not print any QR values. */
public final class LiveAccountTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static AuthData login(String path)throws Exception{
        FeedSocket socket=new FeedSocket(ApiTLS.PASSPORT,false);
        try{socket.start();return socket.login(path,null);}finally{socket.cancel();}
    }
    static String get(String path)throws Exception{
        FeedSocket socket=new FeedSocket(ApiTLS.HOST,false);
        try{socket.start();return new String(socket.get(path),"UTF-8");}finally{socket.cancel();}
    }
    public static void main(String[] args)throws Exception{
        AuthData qr=login(AuthData.QR+"generate");qr.checkQR();
        AuthData waiting=login(AuthData.QR+"poll?qrcode_key="+qr.key);
        ok(waiting.state.equals("86101") && waiting.credential().length()==0);
        System.out.println("PASS / new QR and unscanned state, no credentials");
        AuthData nav=new AuthData();
        new Fields(new ByteArrayInputStream(get(AuthData.NAV).getBytes("UTF-8")),nav).decode();
        ok("-101".equals(nav.code) && !nav.logged && nav.mid.length()==0);
        String mix=AuthData.mix(nav.image,nav.sub);
        ok(mix.length()==32);
        Catalog rec=new Catalog(Catalog.RECOMMEND,"",1);
        rec.parse(get(Account.recommendation(0,System.currentTimeMillis()/1000L,mix)));
        ok(rec.count>0 && rec.items[0].bv.length()==12);
        System.out.println("PASS / signed recommendation request, "+rec.count+" guest videos");
        Catalog videos=new Catalog(Catalog.FAVORITES,"1052622027",1);
        videos.parse(get("/x/v3/fav/resource/list?media_id=1052622027&pn=1&ps=10&order=mtime&platform=web"));
        ok(videos.count>0 && videos.more && videos.items[0].owner.length()>0);
        System.out.println("PASS / public favorites, "+videos.count+" playable entries");
        try{
            new Catalog(Catalog.DYNAMIC,"",1).parse(get("/x/polymer/web-dynamic/v1/feed/all?type=video&offset="));
            throw new AssertionError();
        }catch(IOException e){ok("API -101".equals(e.getMessage()));}
        System.out.println("PASS / anonymous access to account dynamics rejected");
        Catalog history=new Catalog(Catalog.HISTORY,"",1);
        try{
            history.parse(get(CloudHistory.path(history)));
            throw new AssertionError();
        }catch(IOException e){ok("API -101".equals(e.getMessage()));}
        System.out.println("PASS / account video history requires sign-in");
    }
}

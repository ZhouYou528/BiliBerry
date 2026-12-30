package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** Each pinned host gets its own watchdog. User cancellation stops both attempts. */
final class FeedWire {
    private final boolean image;
    private boolean switched;
    private static long slowMain,slowAlt;
    // Only timeouts count. A missing image or certificate error is not a
    // throughput measurement. Probe a timed-out mirror again after 30 s.
    private static synchronized void stalled(String host,long now){
        if(ApiTLS.IMAGES.equals(host))slowMain=now;else slowAlt=now;
    }
    private static synchronized boolean cooling(String host,long now){
        long last=ApiTLS.IMAGES.equals(host)?slowMain:slowAlt;
        return last!=0 && now>=last && now-last<30000L;
    }
    private volatile boolean stopped;
    private volatile FeedSocket current;
    FeedWire(boolean image){this.image=image;}
    void start(){
        long now=System.currentTimeMillis();
        use(!image?ApiTLS.HOST:cooling(ApiTLS.IMAGES,now) && !cooling(ApiTLS.IMAGE_ALT,now)?
            ApiTLS.IMAGE_ALT:ApiTLS.IMAGES);
    }
    private void use(String host){
        FeedSocket next=new FeedSocket(host,image);
        current=next;
        if(stopped)next.cancel();
        else next.start();
    }
    void cancel(){stopped=true;FeedSocket s=current;if(s!=null)s.cancel();}
    private static String guest;
    private static long issued;
    private String visitor()throws IOException{
        // All catalog requests run on the single list lane. Never save this to RMS.
        long age=System.currentTimeMillis()-issued;
        if(guest!=null && age>=0 && age<1200000L)return guest;
        current.cancel();use(ApiTLS.SITE);
        String value=current.visitor();
        current.cancel();
        if(stopped)throw new IOException("stopped");
        guest=value;issued=System.currentTimeMillis();
        use(ApiTLS.HOST);
        return value;
    }
    void read(Catalog page,Account account)throws IOException{
        if(!page.personal()){read(page);return;}
        if(account==null)throw new IOException("API -101");
        if(image)throw new IOException("host");
        current.accountPage(account,page);
        if(page.mode==Catalog.STATS){
            try{
                AuthData nav=current.login(AuthData.NAV,account.credential());
                if(!nav.logged || !account.mid.equals(nav.mid))throw new IOException("API -101");
                page.balance=nav.coins;
            }catch(IOException error){
                if("API -101".equals(error.getMessage()))throw error;
                // Keep the stats if only the optional balance refresh was unavailable.
            }
        }
    }
    void read(Catalog page)throws IOException{
        if(image)throw new IOException("host");
        String path=page.path();
        String token=page.mode==Catalog.SEARCH || page.mode==Catalog.USERS?visitor():null;
        current.page(page,path,token);
    }
    String host(){return current==null?"-":current.host;}
    byte[] cover(String path)throws IOException{return cover(path,false);}
    byte[] cover(String path,boolean large)throws IOException{
        boolean face=!large && Item.avatar(path);
        boolean photo=large && path.endsWith(Photos.SIZE);
        boolean allowed=Item.validPicture(path) || face || (path.endsWith(Photos.SIZE)==large && Photos.valid(path));
        if(!image || !allowed)throw new IOException("image path");
        if(large && !photo)path=path.substring(0,path.indexOf('@'))+"@288w_162h_1c.jpg";
        for(;;){
            try{
                byte[] bytes=current.get(path);
                if(!validJpeg(bytes,large,face,photo))throw new IOException("thumbnail");
                current.imageReceived();
                return bytes;
            }catch(IOException e){
                String why=reason(e);
                current.drop();
                if(stopped || why.startsWith("CERT"))throw e;
                long now=System.currentTimeMillis();
                if(current.timeout)stalled(host(),now);
                String next=ApiTLS.IMAGES.equals(host())?ApiTLS.IMAGE_ALT:ApiTLS.IMAGES;
                if(switched || cooling(next,now))throw e;
                switched=true;
                LogBook.note("COVER "+host()+" "+why+" > "+next);
                current.cancel();
                use(next);
            }
        }
    }
    static boolean thumbnail(byte[] data){return validJpeg(data,false);}
    static boolean validJpeg(byte[] data,boolean large){return validJpeg(data,large,false);}
    static boolean validJpeg(byte[] data,boolean large,boolean face){
        return validJpeg(data,large,face,false);
    }
    static boolean validJpeg(byte[] data,boolean large,boolean face,boolean photo){
        if(face && data.length>8192)return false;
        if(data.length<12 || data.length>(photo?131072:large?65536:32768) || data[0]!=-1 || (data[1]&255)!=216)return false;
        int i=2;
        while(i+4<data.length){
            if(data[i++]!=-1)return false;
            int marker=data[i++]&255;
            int length=(data[i]&255)*256+(data[i+1]&255);
            if(length<2 || i+length>data.length)return false;
            if((marker==192 || marker==194) && length>=8 && photo){
                int height=((data[i+3]&255)<<8)+(data[i+4]&255);
                int width=((data[i+5]&255)<<8)+(data[i+6]&255);
                return width>0 && width<=544 && height>0 && height<=344;
            }
            if(marker==192 || marker==194)return length>=8 &&
                ((data[i+3]&255)*256+(data[i+4]&255))==(face?40:large?162:72) &&
                ((data[i+5]&255)*256+(data[i+6]&255))==(face?40:large?288:128);
            if(marker==218 || marker==217)return false;
            i+=length;
        }
        return false;
    }
    String reason(Throwable error){
        FeedSocket s=current;
        if(s!=null && s.timeout)return "TIMEOUT";
        if(s!=null && s.peer!=null && s.peer.certificateIssue!=null)return s.peer.certificateIssue;
        String m=error.getMessage();
        if(error instanceof IOException && m!=null && (m.startsWith("API ")||m.startsWith("HTTP ")||
            m.startsWith("JSON ")||m.equals("thumbnail")||m.equals("image path")||m.equals("dial busy")))return m;
        String name=error.getClass().getName();
        return name.substring(name.lastIndexOf('.')+1);
    }
}

final class FeedSocket implements Runnable {
    final String host;
    private final boolean image;
    private long deadline;
    private volatile FeedSocket web;
    volatile boolean done,timeout;
    private StreamConnection socket;
    private InputStream input;
    private OutputStream output;
    ApiTLS peer;
    private BBClient client;
    private static SecureRandom generator;
    private static synchronized SecureRandom source(){
        if(generator==null)generator=ApiTLS.entropy();
        return generator;
    }
    static void randomBytes(byte[] bytes){source().nextBytes(bytes);}
    FeedSocket(String host,boolean image){
        this.host=host;this.image=image;
        deadline=System.currentTimeMillis()+(image?10000L:40000L);
    }
    void start(){new Thread(this).start();}
    // Keep the stall timeout per image when the grid loads more than three covers.
    synchronized void imageReceived(){
        if(image && !done)deadline=System.currentTimeMillis()+10000L;
    }
    synchronized void cancel(){
        done=true;notifyAll();
        FeedSocket site=web;if(site!=null)site.cancel();
    }
    public void run(){
        synchronized(this){
            while(!done){
                long left=deadline-System.currentTimeMillis();
                if(left<=0){timeout=true;done=true;break;}
                try{wait(left);}catch(InterruptedException ex){done=true;}
            }
            notifyAll();
        }
        close();
    }
    private void close(){
        StreamConnection s;InputStream in;OutputStream out;
        synchronized(this){s=socket;in=input;out=output;socket=null;input=null;output=null;}
        try{if(s!=null)s.close();}catch(Throwable ignored){}
        try{if(in!=null)in.close();}catch(Throwable ignored){}
        try{if(out!=null)out.close();}catch(Throwable ignored){}
    }
    void drop(){client=null;close();}
    private void check()throws IOException{if(done)throw new IOException("stopped");}
    private void open()throws IOException{
        SecureRandom random=source();check();
        peer=new ApiTLS(host);
        StreamConnection s=image?new CoverDial(this).connect():dial();
        synchronized(this){if(!done)socket=s;}
        if(done){s.close();check();}
        InputStream in=s.openInputStream();
        synchronized(this){if(!done)input=in;}
        if(done){in.close();check();}
        OutputStream out=s.openOutputStream();
        synchronized(this){if(!done)output=out;}
        if(done){out.close();check();}
        client=peer.connect(in,out,random);
    }
    StreamConnection dial()throws IOException{
        return (StreamConnection)Connector.open("socket://"+host+":443;deviceside=true;interface=wifi",Connector.READ_WRITE,true);
    }
    // Never reuse a signed-in connection for an image, media, search, or ticket request.
    private InputStream accountRequest(String path,String session)throws IOException{
        check();
        if(image || !AuthData.printable(path) || (session!=null &&
            (!ApiTLS.HOST.equals(host) || !AuthData.cookie(session))))throw new IOException("route");
        open();
        String header="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            "\r\nAccept: application/json\r\nReferer: https://www.bilibili.com/\r\nAccept-Encoding: identity"+
            (session==null?"":"\r\nCookie: SESSDATA="+session)+"\r\nConnection: close\r\n\r\n";
        OutputStream out=client.getOutputStream();
        out.write(header.getBytes("UTF-8"));out.flush();
        return client.getInputStream();
    }
    void subtitles(CaptionTrack track,VideoInfo video,Account account)throws IOException{
        boolean list=video!=null;
        if(image || (list?!ApiTLS.HOST.equals(host):!CaptionTrack.HOST.equals(host) ||
            account!=null || track.path().length()==0))throw new IOException("route");
        try{
            String target=list?CaptionTrack.route(video):track.path();
            track.read(accountRequest(target,list && account!=null?account.credential():null),list);
        }finally{drop();}
    }
    AuthData login(String path,String session)throws IOException{
        boolean exchange=path.startsWith(AuthData.CROSS);
        if(exchange){
            if(session!=null || !host.equals(AuthData.exchangeHost("https://"+host+path)))throw new IOException("route");
        }else if(AuthData.NAV.equals(path)){
            if(!ApiTLS.HOST.equals(host))throw new IOException("route");
        }else if(!ApiTLS.PASSPORT.equals(host) || session!=null ||
            !(path.equals(AuthData.QR+"generate") || path.startsWith(AuthData.QR+"poll?qrcode_key=")))
            throw new IOException("route");
        try{
            AuthData data=AuthData.read(accountRequest(path,session),exchange);
            check();return data;
        }finally{drop();}
    }
    // Fetch only the web origin's scoped visitor cookie before any spending POST.
    // This GET is anonymous, separate from search and cancelled with the dialog.
    void prepareVisitor(Account account)throws IOException{
        if(image || !ApiTLS.HOST.equals(host))throw new IOException("route");
        if(account.visitor()!=null)return;
        FeedSocket site=new FeedSocket(ApiTLS.SITE,false);
        web=site;
        try{
            check();site.start();
            String value;
            try{value=site.visitor();}
            catch(IOException error){
                String cause=site.timeout?"timeout":site.peer!=null && site.peer.certificateIssue!=null?
                    site.peer.certificateIssue:"HTTP visitor".equals(error.getMessage())?"cookie missing":"connection";
                LogBook.note("ACTION site "+cause+" / no POST");
                throw new IOException("LOGIN visitor");
            }
            check();account.rememberVisitor(value);
        }finally{web=null;site.cancel();}
    }
    // A confirmed form is sent once, on a fresh API-only connection. Never follow redirects.
    void beginChange(Account account,Change change)throws IOException{
        if(image || !ApiTLS.HOST.equals(host))throw new IOException("route");
        synchronized(this){check();deadline=System.currentTimeMillis()+40000L;}
        start();
        try{
            account.token();
            if(change.spends())prepareVisitor(account);
            check();open();check();
            OutputStream out=client.getOutputStream();
            byte[] request=change.request(account);
            check();out.write(request);out.flush();
            Change.response(client.getInputStream(),change);
        }finally{drop();}
    }
    void reportHistory(Account account,String aid,String cid,int second)throws IOException{
        if(image || !ApiTLS.HOST.equals(host))throw new IOException("route");
        synchronized(this){check();deadline=System.currentTimeMillis()+15000L;}
        start();
        try{
            account.token();open();check();
            OutputStream out=client.getOutputStream();
            byte[] request=Change.history(account,aid,cid,second);
            check();out.write(request);out.flush();
            Change.response(client.getInputStream());
        }finally{drop();}
    }
    void accountPage(Account account,Catalog page)throws IOException{
        if(!ApiTLS.HOST.equals(host))throw new IOException("route");
        String path=account.path(page);
        try{
            Reply response=new Reply(accountRequest(path,account.credential()),page.mode==Catalog.LATER?2*1024*1024:1024*1024);
            response.openBody();
            new Fields(response,page).decode();
            check();page.finish();
            if(page.viewer.length()>0 && !account.mid.equals(page.viewer))throw new IOException("API -101");
        }finally{drop();}
    }
    String visitor()throws IOException{
        check();
        if(!ApiTLS.SITE.equals(host))throw new IOException("host");
        open();
        try{
            OutputStream out=client.getOutputStream();
            String header="GET / HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
                "\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
            out.write(header.getBytes("UTF-8"));out.flush();
            return new Reply(client.getInputStream()).visitor();
        }finally{drop();}
    }
    // Updates have their own pinned origin. No account, visitor cookie or Referer.
    byte[] updateFile(Ota update,int index)throws IOException{
        return updateFile(update,index,false);
    }
    byte[] updateFile(Ota update,int index,boolean test)throws IOException{
        if(!ApiTLS.UPDATES.equals(host) || image || (update!=null && update.beta!=test))throw new IOException("route");
        String path=Ota.ROOT+Ota.route(update,index,test);
        int limit=(update==null?4096:update.size[index])+(test?BetaAccess.OVERHEAD:0);
        return updateRequest(path,limit);
    }
    byte[] publicNotes(Ota update)throws IOException{
        if(!ApiTLS.UPDATES.equals(host) || image || update.beta)throw new IOException("route");
        // This is the last request on a version check. Do not let optional text
        // hold up the update or a second card for the whole socket timeout.
        synchronized(this){
            deadline=Math.min(deadline,System.currentTimeMillis()+3000L);
            notifyAll();
        }
        return updateRequest(Ota.ROOT+update.notePath(),192);
    }
    private byte[] updateRequest(String path,int limit)throws IOException{
        check();
        if(client==null)open();
        String request="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            "\r\nAccept-Encoding: identity\r\nConnection: keep-alive\r\n\r\n";
        OutputStream out=client.getOutputStream();
        out.write(request.getBytes("UTF-8"));out.flush();
        Reply response=new Reply(client.getInputStream(),limit);
        byte[] bytes=response.body();
        if(!response.reusable())drop();
        check();return bytes;
    }
    void page(Catalog page,String path,String token)throws IOException{
        try{
            Reply response=openPage(path,token,page.mode==Catalog.DANMAKU || page.mode==Catalog.RANK || page.mode==Catalog.PUBLIC_POSTS?1024*1024:512*1024);
            response.openBody();
            if(page.mode==Catalog.DANMAKU)Danmaku.read(response,page);
            else{new Fields(response,page).decode();page.finish();}
            check();
        }finally{drop();}
    }
    private Reply openPage(String path,String token,int limit)throws IOException{
        check();
        if(client==null)open();
        if(token!=null && (!ApiTLS.HOST.equals(host)||!path.startsWith("/x/web-interface/search/type?")))
            throw new IOException("host");
        String request="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            (token==null?"":"\r\nAccept: application/json\r\nCookie: buvid3="+token)+
            "\r\nReferer: https://www.bilibili.com/\r\nAccept-Encoding: identity\r\nConnection: "+
            (image?"keep-alive":"close")+"\r\n\r\n";
        OutputStream out=client.getOutputStream();
        out.write(request.getBytes("UTF-8"));out.flush();
        return new Reply(client.getInputStream(),limit);
    }
    byte[] get(String path)throws IOException{
        Reply response=openPage(path,null,image?(path.endsWith(Photos.SIZE)?131072:path.endsWith("@288w_162h_1c.jpg")?65536:path.startsWith("/bfs/face/")?8192:32768):256*1024);
        byte[] data=response.body();
        if(!image || !response.reusable())drop();
        check();return data;
    }
}

/** Connector.open may outlive its caller before a socket exists to close.
 * Limit outstanding native opens to one per host. Never hold a screen here. */
final class CoverDial implements Runnable {
    private static final boolean[] busy=new boolean[2];
    private final int slot;
    private final FeedSocket owner;
    private boolean complete,abandoned;
    private StreamConnection result;
    private Throwable failure;
    CoverDial(FeedSocket owner){this.owner=owner;slot=ApiTLS.IMAGES.equals(owner.host)?0:1;}
    StreamConnection connect()throws IOException{
        synchronized(busy){
            if(busy[slot])throw new IOException("dial busy");
            new Thread(this).start();
            busy[slot]=true;
        }
        synchronized(owner){
            while(!complete && !owner.done){
                try{owner.wait();}catch(InterruptedException e){break;}
            }
            if(!complete){abandoned=true;throw new IOException("stopped");}
            if(failure instanceof IOException)throw (IOException)failure;
            if(failure instanceof RuntimeException)throw (RuntimeException)failure;
            if(failure instanceof Error)throw (Error)failure;
            if(result==null)throw new IOException("socket");
            return result;
        }
    }
    public void run(){
        StreamConnection s=null;
        try{if(!owner.done)s=owner.dial();}
        catch(Throwable e){failure=e;}
        finally{
            synchronized(busy){busy[slot]=false;}
            synchronized(owner){
                if(!abandoned){result=s;s=null;}
                complete=true;owner.notifyAll();
            }
            if(s!=null)try{s.close();}catch(Throwable ignored){}
        }
    }
}

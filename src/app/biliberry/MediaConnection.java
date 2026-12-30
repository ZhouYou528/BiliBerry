package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** One playback session, one active socket. The watchdog never touches the UI.
 * The request path is never used as a player locator or written to logs. */
final class MediaConnection extends MediaPipe implements Runnable {
    private final VideoInfo video;
    private volatile Playback view;
    private volatile boolean provisional;
    private RemoteSource staged;
    private long expires,firstRequest;
    private PlayInfo info;
    private static final CdnPreference history=new CdnPreference();
    private MediaUrl selected,alternate;
    private String etag;
    private boolean ranged;
    long firstTLS;
    private volatile boolean cancelled,timeout;
    private volatile boolean expired;
    private boolean retryable;
    private MediaDial dialing;
    private long deadline;
    private StreamConnection socket;
    private InputStream input;
    private OutputStream output;
    private SecureRandom random;
    private ApiTLS tls;
    MediaConnection(VideoInfo v,Playback view){video=v;this.view=view;}
    private synchronized void arm(int ms)throws IOException{
        if(cancelled || expired)throw new IOException(timeout || expired?"TIMEOUT":"stopped");
        retryable=false;
        deadline=ms==0?0:System.currentTimeMillis()+ms;
        notifyAll();
    }
    void reading(boolean active)throws IOException{arm(active?15000:0);}
    void progress(int filled,int target){
        if(filled==target && firstRequest!=0 && !cancelled){
            long now=System.currentTimeMillis();
            if(now>=firstRequest)history.record(selected.host,now-firstRequest,now);
            LogBook.note("MEDIA prefix "+filled+" B / "+(now-firstRequest)+"ms");
            firstRequest=0;
        }
        if(view!=null)view.buffering(filled,target);
    }
    // The existing watchdog doubles as the detail-page scheduler. Do not
    // consume the URL until the foreground player takes ownership.
    void prefetch(){
        provisional=true;
        new Thread(this).start();
    }
    private synchronized boolean delay(long ms){
        long until=System.currentTimeMillis()+ms,left=ms;
        while(!cancelled && left>0 && left<=ms){
            try{wait(left);}catch(InterruptedException e){return false;}
            left=until-System.currentTimeMillis();
        }
        return !cancelled;
    }
    private boolean prepare()throws IOException{
        if(!delay(600))return false;
        while(video.waiting())if(!delay(150))return false;
        PlayInfo link=video.peek();
        if(link==null || video.random==null || cancelled || Runtime.getRuntime().freeMemory()<4L*1024*1024)return false;
        random=video.random;
        select(link);
        RemoteSource candidate=new RemoteSource(this,link.bytes);
        synchronized(this){
            if(cancelled || video.peek()!=link)return false;
            expires=System.currentTimeMillis()+10000L;
            staged=candidate;
            candidate.stream.preload();
            return true;
        }
    }
    synchronized RemoteSource adopt(VideoInfo selection,Playback player){
        if(!provisional || cancelled || video!=selection || staged==null ||
           expires<=System.currentTimeMillis() || staged.stream.error()!=null || !video.claim(info))return null;
        RemoteSource result=staged;
        staged=null;provisional=false;view=player;notifyAll();
        return result;
    }
    public void run(){
        try{
            if(!provisional || prepare())watch();
        }catch(Throwable e){
            LogBook.failure("MEDIA warm",e);
        }finally{
            RemoteSource unused;
            synchronized(this){cancelled=true;unused=staged;staged=null;notifyAll();}
            if(unused!=null)unused.disconnect();
            release();
        }
    }
    private void watch(){
        for(;;){
            synchronized(this){
                if(cancelled)return;
                long until=deadline;
                if(provisional && (until==0 || expires<until))until=expires;
                long now=System.currentTimeMillis(),left=until-now;
                if(until==0 || left>0){
                    try{wait(until==0?0:left);}catch(InterruptedException e){cancelled=true;}
                    continue;
                }
                if(!retryable || provisional && now>=expires){timeout=cancelled=true;return;}
                // Abort only the first attempt. The producer owns failover.
                expired=true;retryable=false;deadline=0;
            }
            release(true);
        }
    }
    boolean stoppedByUser(){return cancelled && !timeout;}
    synchronized void cancel(){cancelled=true;notifyAll();if(!provisional)video.forget();}
    void release(){release(false);}
    private void release(boolean firstOnly){
        StreamConnection sc;InputStream in;OutputStream out;
        synchronized(this){
            if(firstOnly && !expired)return; // the producer has already moved on
            if(dialing!=null){dialing.abort();dialing=null;}
            sc=socket;socket=null;in=input;input=null;out=output;output=null;
        }
        if(sc!=null)try{sc.close();}catch(Throwable ignored){}
        if(in!=null)try{in.close();}catch(Throwable ignored){}
        if(out!=null)try{out.close();}catch(Throwable ignored){}
    }
    private BBClient connect(String host)throws IOException{
        boolean initial=!opened && !ApiTLS.HOST.equals(host) && (view!=null || provisional);
        MediaDial dial=initial?new MediaDial(host):null;
        synchronized(this){
            expired=false;
            arm(initial?(alternate!=null?8000:15000):40000);
            retryable=initial && alternate!=null;
            dialing=dial;
        }
        long begin=System.currentTimeMillis();
        tls=new ApiTLS(host);
        StreamConnection sc=dial==null?MediaDial.open(host):dial.connect();
        synchronized(this){
            dialing=null;
            if(cancelled || expired){sc.close();throw new IOException("stopped");}
            socket=sc;
        }
        InputStream in=sc.openInputStream();
        synchronized(this){if(cancelled || expired){in.close();throw new IOException("stopped");}input=in;}
        OutputStream out=sc.openOutputStream();
        synchronized(this){if(cancelled || expired){out.close();throw new IOException("stopped");}output=out;}
        long handshake=System.currentTimeMillis();
        BBClient client=tls.connect(in,out,random);
        if(!ApiTLS.HOST.equals(host) && !opened)firstTLS=System.currentTimeMillis()-handshake;
        LogBook.note((ApiTLS.HOST.equals(host)?"PLAYURL":"CDN")+" TCP "+(handshake-begin)
            +"ms TLS "+(System.currentTimeMillis()-handshake)+"ms");
        return client;
    }
    private IOException issue(IOException e){
        if(tls!=null && tls.certificateIssue!=null)return new IOException(tls.certificateIssue);
        String why=e.getMessage();
        if(why!=null && (why.startsWith("CDN 4") || why.startsWith("CERT")))return e;
        if(timeout || expired)return new IOException("TIMEOUT");
        if(cancelled)return new IOException("stopped");
        if(why!=null && (why.startsWith("CDN ")||why.startsWith("MP4 ")||why.startsWith("API ")||
            why.startsWith("HTTP ")||why.startsWith("JSON ")||why.equals("RANGE")||why.equals("DASH")||
            why.equals("PREVIEW")||why.equals("FORMAT")))return e;
        return new IOException("Wi-Fi / "+(tls==null?"socket":tls.at()));
    }
    int resolve()throws IOException{
        new Thread(this).start();
        if(view!=null)view.loading(0,"正在获取播放信息");
        try{
            random=video.random==null?ApiTLS.entropy():video.random;
            if(cancelled)throw new IOException("stopped");
            info=video.take();
            if(info==null){
                BBClient session=connect(ApiTLS.HOST);
                if(view==null){
                    VideoInfo detail=VideoInfo.request(session.getInputStream(),session.getOutputStream(),video.id);
                    if(!detail.downloadable || !detail.preferred(video.cid).cid.equals(video.cid))throw new IOException("API download");
                    if(!detail.reusable){release();session=connect(ApiTLS.HOST);}
                }
                info=PlayInfo.request(session.getInputStream(),session.getOutputStream(),video);
            }else LogBook.note("MEDIA API reused");
            select(info);
            arm(0);
            return info.bytes;
        }catch(IOException e){throw issue(e);}
        finally{release();}
    }
    private void select(PlayInfo link){
        info=link;
        boolean fast=info.backup!=null && history.preferBackup(info.primary.host,info.backup.host,System.currentTimeMillis());
        selected=fast?info.backup:info.primary;
        alternate=fast?info.primary:info.backup;
        if(fast)LogBook.note("MEDIA adaptive backup first");
        LogBook.note("MEDIA API 360p / "+info.bytes+" B / backup "+(info.backup!=null));
    }
    String validator(){return etag;}
    void expect(String tag){etag=tag;}
    boolean ranges(){return ranged;}
    InputStream open(int offset)throws IOException{
        for(;;){
            boolean backup=selected==info.backup;
            if(view!=null && offset==0)view.loading(1,backup?"正在连接备用视频服务器":"正在连接视频服务器");
            long begin=System.currentTimeMillis();
            try{
                BBClient c=connect(selected.host);
                selected.request(c.getOutputStream(),video.id,offset);
                MediaReply body=new MediaReply(c.getInputStream(),offset,info.bytes,etag);
                long headers=System.currentTimeMillis();
                if(!opened && offset==0 && (view!=null || provisional))body.awaitBody();
                arm(0);
                if(etag==null)etag=body.etag();
                if(!opened && !cancelled && offset==0){
                    long now=System.currentTimeMillis();
                    firstRequest=begin;
                    LogBook.note("MEDIA headers "+(headers-begin)+"ms body +"+(now-headers)+"ms");
                }else firstRequest=0;
                ranged=body.ranges();opened=true;alternate=null;
                LogBook.note("MEDIA "+(backup?"backup":"primary")+" / HTTP "+(ranged?"206":"200")+" / offset "+offset);
                return body;
            }catch(IOException e){
                IOException problem=issue(e);
                LogBook.failure("MEDIA "+(backup?"backup":"primary")+" / "+(tls==null?"open":tls.at()),problem);
                release();
                // Switch only before consuming any bytes. Never mix different CDNs.
                if(offset!=0 || opened || problem.getMessage().startsWith("CERT") ||
                    problem.getMessage().startsWith("CDN 4"))throw problem;
                if(!cancelled || timeout)history.record(selected.host,-1,System.currentTimeMillis());
                if(cancelled || alternate==null)throw problem;
                selected=alternate;alternate=null;
            }
        }
    }
    private boolean opened;
}

// A native open may remain blocked before there is a socket to close.
// Keep at most two unresolved opens, never a screen, path or TLS session.
final class MediaDial implements Runnable {
    private static final Object lock=new Object();
    private static int active;
    private final String host;
    private boolean done,abandoned;
    private StreamConnection result;
    private Throwable failure;
    MediaDial(String host){this.host=host;}
    static StreamConnection open(String host)throws IOException{
        return (StreamConnection)Connector.open("socket://"+host+
            ":443;deviceside=true;interface=wifi",Connector.READ_WRITE,true);
    }
    synchronized void abort(){abandoned=true;notifyAll();}
    synchronized StreamConnection connect()throws IOException{
        if(abandoned)throw new IOException("stopped");
        synchronized(lock){
            if(active>=2)throw new IOException("dial busy");
            new Thread(this).start();active++;
        }
        while(!done && !abandoned){
            try{wait();}catch(InterruptedException e){abort();}
        }
        if(!done)throw new IOException("stopped");
        if(result!=null)return result;
        if(failure instanceof IOException)throw (IOException)failure;
        if(failure instanceof RuntimeException)throw (RuntimeException)failure;
        if(failure instanceof Error)throw (Error)failure;
        throw new IOException("stopped");
    }
    public void run(){
        StreamConnection sc=null;
        try{sc=open(host);}catch(Throwable e){failure=e;}
        finally{
            synchronized(lock){active--;}
            synchronized(this){
                if(!abandoned){result=sc;sc=null;}
                done=true;notifyAll();
            }
            if(sc!=null)try{sc.close();}catch(Throwable ignored){}
        }
    }
}

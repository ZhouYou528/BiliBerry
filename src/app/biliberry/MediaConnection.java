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
    private final Playback view;
    private PlayInfo info;
    private static final CdnPreference history=new CdnPreference();
    private MediaUrl selected,alternate;
    private String etag;
    private boolean ranged;
    long firstTLS;
    private volatile boolean cancelled,timeout;
    private long deadline;
    private StreamConnection socket;
    private InputStream input;
    private OutputStream output;
    private SecureRandom random;
    private ApiTLS tls;
    MediaConnection(VideoInfo v,Playback view){video=v;this.view=view;}
    private synchronized void arm(int ms)throws IOException{
        if(cancelled)throw new IOException(timeout?"TIMEOUT":"stopped");
        deadline=ms==0?0:System.currentTimeMillis()+ms;
        notifyAll();
    }
    void reading(boolean active)throws IOException{arm(active?15000:0);}
    void progress(int filled,int target){if(view!=null)view.buffering(filled,target);}
    public void run(){
        synchronized(this){
            while(!cancelled){
                long left=deadline-System.currentTimeMillis();
                if(deadline!=0 && left<=0){timeout=cancelled=true;break;}
                try{wait(deadline==0?0:left);}catch(InterruptedException e){cancelled=true;}
            }
        }
        release();
    }
    boolean stoppedByUser(){return cancelled && !timeout;}
    synchronized void cancel(){cancelled=true;notifyAll();video.forget();}
    void release(){
        StreamConnection sc;InputStream in;OutputStream out;
        synchronized(this){
            sc=socket;socket=null;in=input;input=null;out=output;output=null;
        }
        if(sc!=null)try{sc.close();}catch(Throwable ignored){}
        if(in!=null)try{in.close();}catch(Throwable ignored){}
        if(out!=null)try{out.close();}catch(Throwable ignored){}
    }
    private BBClient connect(String host)throws IOException{
        arm(40000);
        long begin=System.currentTimeMillis();
        tls=new ApiTLS(host);
        StreamConnection sc=(StreamConnection)Connector.open("socket://"+host+
            ":443;deviceside=true;interface=wifi",Connector.READ_WRITE,true);
        synchronized(this){
            if(cancelled){sc.close();throw new IOException(timeout?"TIMEOUT":"stopped");}
            socket=sc;
        }
        InputStream in=sc.openInputStream();
        synchronized(this){if(cancelled){in.close();throw new IOException("stopped");}input=in;}
        OutputStream out=sc.openOutputStream();
        synchronized(this){if(cancelled){out.close();throw new IOException("stopped");}output=out;}
        long handshake=System.currentTimeMillis();
        BBClient client=tls.connect(in,out,random);
        if(!ApiTLS.HOST.equals(host) && !opened)firstTLS=System.currentTimeMillis()-handshake;
        LogBook.note((ApiTLS.HOST.equals(host)?"PLAYURL":"CDN")+" TCP "+(handshake-begin)
            +"ms TLS "+(System.currentTimeMillis()-handshake)+"ms");
        return client;
    }
    private IOException issue(IOException e){
        if(timeout)return new IOException("TIMEOUT");
        if(cancelled)return new IOException("stopped");
        if(tls!=null && tls.certificateIssue!=null)return new IOException(tls.certificateIssue);
        String why=e.getMessage();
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
            boolean fast=info.backup!=null && history.preferBackup(info.primary.host,info.backup.host,System.currentTimeMillis());
            selected=fast?info.backup:info.primary;
            alternate=fast?info.primary:info.backup;
            if(fast)LogBook.note("MEDIA adaptive backup first");
            LogBook.note("MEDIA API 360p / "+info.bytes+" B / backup "+(info.backup!=null));
            arm(0);
            return info.bytes;
        }catch(IOException e){throw issue(e);}
        finally{release();}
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
                if(etag==null)etag=body.etag();
                if(!opened && !cancelled && offset==0){
                    long now=System.currentTimeMillis();
                    if(now>=begin)history.record(selected.host,now-begin,now);
                    LogBook.note("MEDIA headers "+(now-begin)+"ms");
                }
                ranged=body.ranges();opened=true;alternate=null;
                arm(0);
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

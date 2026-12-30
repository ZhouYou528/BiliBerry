package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import bbl21.me.security.SecureRandom;
import bbl21.bc.crypto.tls.BBClient;

/** Wi-Fi only. One verified API connection for detail and optional playback metadata. */
final class Inquiry implements Runnable {
    static final int LOCAL_PASS=4;
    private final NetScreen view;
    private final boolean offline;
    private final String videoId;
    private String preferred="";
    private final long started=System.currentTimeMillis();
    private long deadline=started+40000L;
    private VideoInfo warming;
    private volatile int textSecond=-1;
    private boolean readingText;
    void prepareText(int position){textSecond=Math.max(0,position);}
    synchronized void stopText(){
        textSecond=-1;
        // Never abort a pending play URL when the user presses Play.
        if(readingText)cancel();
    }
    private volatile boolean finished;
    private boolean cancelled;
    // A native Wi-Fi open cannot be interrupted until it returns a handle.
    // Bound abandoned detail workers even if a user repeatedly opens and exits.
    private static int workers;
    private boolean reserved;
    private static synchronized boolean reserve(){
        if(workers>=2)return false;
        workers++;return true;
    }
    private synchronized void finishedWorker(){
        if(reserved){reserved=false;releaseSlot();}
    }
    private static synchronized void releaseSlot(){workers--;}
    private volatile int stage;
    private volatile ApiTLS tls;
    private volatile LocalChecks checks;
    volatile String probes="??????????", probeAt="", probeFailure="", links="类复查未完成";
    private StreamConnection socket;
    private InputStream input;
    private OutputStream output;
    Inquiry(NetScreen view,boolean offline){this(view,offline,VideoInfo.ID);}
    Inquiry(NetScreen view,boolean offline,String id){this.view=view;this.offline=offline;videoId=id;}
    Inquiry(NetScreen view,boolean offline,String id,String cid){
        this(view,offline,id);preferred=cid;
    }
    void begin(){
        Thread worker=new Thread(this);
        Thread timer=new Thread(new Runnable(){
            public void run(){
                synchronized(Inquiry.this){
                    while(!finished || warming!=null){
                        long left=deadline-System.currentTimeMillis();
                        if(left<=0)break;
                        try{Inquiry.this.wait(left);}catch(InterruptedException e){break;}
                    }
                    if(warming!=null)endWarm(null);
                    else if(finished && !cancelled)return;
                    else if(!finished)finish(null,"TIMEOUT",null);
                }
                release();
            }
        });
        if(!reserve()){finish(null,"Wi-Fi busy",null);return;}
        reserved=true;
        boolean startedWorker=false;
        try{
            timer.start();worker.start();startedWorker=true;
        }finally{
            if(!startedWorker){cancel();finishedWorker();}
        }
    }
    synchronized void cancel(){
        if(finished && warming==null)return;
        cancelled=true;endWarm(null);
        finished=true;notifyAll();
        if(readingText)LogBook.note("DANMAKU detail interrupted");
        else LogBook.note((offline?"LOCAL":"NET")+" cancel / "+where());
        // The existing watchdog is responsible for interrupting I/O.
    }
    private synchronized void endWarm(PlayInfo link){
        if(warming!=null){
            warming.complete(link);warming=null;notifyAll();
        }
    }
    private void detail(BBClient session,VideoInfo video)throws IOException{
        synchronized(this){
            if(finished)return;
            if(video.reusable){
                warming=video;deadline=video.preparing();
            }
            finish(video,null,null);
            if(warming==null)return;
        }
        long start=System.currentTimeMillis();
        PlayInfo link=null;
        try{
            link=PlayInfo.request(session.getInputStream(),session.getOutputStream(),video,textSecond>=0);
        }catch(IOException ignored){
            // A server may close an idle HTTP/1.1 connection. Play retries normally.
        }
        LogBook.note("API reuse "+(link==null?"miss":"ok")+" / "+(System.currentTimeMillis()-start)+"ms");
        Catalog text;
        synchronized(this){
            if(warming==null || link==null || !link.reusable || textSecond<0){
                endWarm(link);return;
            }
            // Publish playurl first. Keep the same watchdog and socket only
            // until the detail screen is hidden or its original deadline expires.
            video.complete(link);
            int resume=CloudHistory.resume(preferred,textSecond,video);
            text=Danmaku.playerPage(video,1+resume/360);
            video.preview(text);readingText=true;
        }
        long before=System.currentTimeMillis();
        try{
            String request="GET "+text.path()+" HTTP/1.1\r\nHost: "+ApiTLS.HOST+PlayInfo.headers(video.id);
            OutputStream out=session.getOutputStream();
            out.write(request.getBytes("UTF-8"));out.flush();
            Reply response=new Reply(session.getInputStream(),1024*1024);
            response.openBody();Danmaku.read(response,text);
            text.live.complete=true;
            LogBook.note("DANMAKU detail "+text.count+" items / "+(System.currentTimeMillis()-before)+"ms");
        }catch(IOException ignored){
            // Optional. A partial segment is still usable and will be refilled in play.
        }finally{
            endWarm(null);
        }
    }
    boolean done(){return finished;}
    void progress(int i){if(!finished)view.update(this,10+i,null,null,0);}
    private String where(){
        if(offline)return "LOCAL "+(probeAt.length()>0?probeAt:(checks==null?"start":checks.where()));
        if(stage==0)return "INIT random";
        if(stage==1)return "Wi-Fi socket";
        if(stage==2)return "TLS "+(tls==null?"T01 client":tls.at());
        return "API request";
    }
    private synchronized void finish(VideoInfo data,String error,Throwable cause){
        if(finished)return;
        finished=true;notifyAll();
        long ms=System.currentTimeMillis()-started;
        String point=where();
        if(tls!=null)LogBook.note("TLS "+tls.trace());
        if(cause!=null)LogBook.failure(point+" "+ms+"ms",cause);
        else if(error!=null){
            if(offline && error.startsWith("D"))
                LogBook.note("LOCAL completed / "+ms+"ms / "+error);
            else LogBook.note("ERROR "+point+" "+ms+"ms "+error);
        }
        else if(offline){stage=LOCAL_PASS;LogBook.note("LOCAL PASS 12/12 / T08 + ClientHello / "+ms+"ms");}
        else LogBook.note("NET HTTP 200 / "+data.responseBytes+" B / "+ms+"ms");
        if(error!=null && offline && (cause!=null || error.equals("TIMEOUT")))error+="  ["+point+"]";
        if(error!=null && stage==2 && !offline){
            String at=tls==null?"T01 client":tls.at();
            error=error+"  ["+at+"]";
        }
        if(offline)LogBook.note("LOCAL REPORT "+BiliBerry.VERSION+" / C "+probes.substring(0,4)+
            " S "+probes.substring(4)+" / LINK "+links+" / "+probeFailure);
        if(data==null)LogBook.save();
        view.update(this,stage,data,error,ms);
    }
    private void step(int n)throws IOException{
        if(finished)throw new IOException("cancelled");
        stage=n;
        LogBook.note((offline?"":"NET ")+where()+" / "+(System.currentTimeMillis()-started)+"ms");
        view.update(this,n,null,null,0);
    }
    private void release(){
        StreamConnection sc;InputStream in;OutputStream out;
        synchronized(this){
            sc=socket;socket=null;in=input;input=null;out=output;output=null;
        }
        if(sc!=null)try{sc.close();}catch(Throwable e){LogBook.failure("NET socket close",e);}
        if(out!=null)try{out.close();}catch(Throwable e){LogBook.failure("NET output close",e);}
        if(in!=null)try{in.close();}catch(Throwable e){LogBook.failure("NET input close",e);}
    }
    public void run(){
        try{
            if(finished)return;
            if(offline){
                LogBook.note("LOCAL BiliBerry "+BiliBerry.VERSION+" / self-test");
                step(2);
                checks=new LocalChecks(this);
                checks.run();
                finish(null,checks.result(),null);
                return;
            }
            LogBook.note("NET BiliBerry "+BiliBerry.VERSION+" / Wi-Fi / TLS 1.2 / start");
            SecureRandom random=ApiTLS.entropy();
            step(1);
            StreamConnection sc=(StreamConnection)Connector.open("socket://"+ApiTLS.HOST+
                ":443;deviceside=true;interface=wifi",Connector.READ_WRITE,true);
            synchronized(this){socket=sc;}
            if(finished)return;
            InputStream in=sc.openInputStream();synchronized(this){input=in;}
            if(finished)return;
            OutputStream out=sc.openOutputStream();synchronized(this){output=out;}
            step(2);
            long open=System.currentTimeMillis();
            tls=new ApiTLS();
            BBClient session=tls.connect(in,out,random);
            step(3);
            long sent=System.currentTimeMillis();
            VideoInfo result=VideoInfo.request(session.getInputStream(),session.getOutputStream(),videoId);
            VideoInfo selection=result.preferred(preferred);
            selection.reusable=result.reusable;
            result=selection;
            result.detailTLS=sent-open;
            LogBook.note("DETAIL setup "+(open-started)+"ms TLS "+(sent-open)
                +"ms JSON "+(System.currentTimeMillis()-sent)+"ms");
            result.random=random;
            detail(session,result);
            try{session.close();}catch(Throwable e){if(!readingText)LogBook.failure("NET TLS close",e);}
        }catch(SecurityException e){
            finish(null,offline?"PERMISSION / LOCAL":"PERMISSION / Wi-Fi",e);
        }catch(Throwable e){
            String msg=(tls==null || e instanceof Error)?null:tls.certificateIssue;
            if(msg==null)msg=Codes.reason(e);
            String why=e.getMessage();
            if(stage==3 && why!=null && (why.startsWith("HTTP ")||why.startsWith("API ")||why.startsWith("JSON "))) msg=why;
            finish(null,msg,e);
        }finally{
            endWarm(null);release();tls=null;checks=null;finishedWorker();
            // Keep RMS writes out of the detail -> play URL critical path.
            if(!offline)LogBook.save();
        }
    }
}

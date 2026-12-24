package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** Each pinned host gets its own watchdog. User cancellation stops both attempts. */
final class FeedWire {
    private final boolean image;
    private volatile boolean stopped;
    private volatile FeedSocket current;
    FeedWire(boolean image){this.image=image;}
    void start(){use(image?ApiTLS.IMAGES:ApiTLS.HOST);}
    private void use(String host){
        FeedSocket next=new FeedSocket(host,image);
        current=next;
        if(stopped)next.cancel();
        else next.start();
    }
    void cancel(){stopped=true;FeedSocket s=current;if(s!=null)s.cancel();}
    void read(Catalog page)throws IOException{
        if(image)throw new IOException("host");
        page.parse(new String(current.get(page.path()),"UTF-8"));
    }
    String host(){return current==null?"-":current.host;}
    byte[] cover(String path)throws IOException{
        if(!image || !Item.validPicture(path))throw new IOException("image path");
        for(;;){
            try{
                byte[] bytes=current.get(path);
                if(!thumbnail(bytes))throw new IOException("thumbnail");
                return bytes;
            }catch(IOException e){
                String why=reason(e);
                current.drop();
                if(stopped || host().equals(ApiTLS.IMAGE_ALT) || why.startsWith("CERT"))throw e;
                LogBook.note("COVER "+host()+" "+why+" > "+ApiTLS.IMAGE_ALT);
                current.cancel();
                use(ApiTLS.IMAGE_ALT);
            }
        }
    }
    static boolean thumbnail(byte[] data){
        if(data.length<12 || data.length>32768 || data[0]!=-1 || (data[1]&255)!=216)return false;
        int i=2;
        while(i+4<data.length){
            if(data[i++]!=-1)return false;
            int marker=data[i++]&255;
            int length=(data[i]&255)*256+(data[i+1]&255);
            if(length<2 || i+length>data.length)return false;
            if(marker==192 || marker==194)return length>=8 && data[i+3]==0 && data[i+4]==72 && data[i+5]==0 && (data[i+6]&255)==128;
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
    FeedSocket(String host,boolean image){
        this.host=host;this.image=image;
        deadline=System.currentTimeMillis()+(image?10000L:40000L);
    }
    void start(){new Thread(this).start();}
    synchronized void cancel(){done=true;notifyAll();}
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
    byte[] get(String path)throws IOException{
        check();
        if(client==null)open();
        String request="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            "\r\nReferer: https://www.bilibili.com/\r\nAccept-Encoding: identity\r\nConnection: "+
            (image?"keep-alive":"close")+"\r\n\r\n";
        OutputStream out=client.getOutputStream();
        out.write(request.getBytes("UTF-8"));out.flush();
        Reply response=new Reply(client.getInputStream(),image?32768:256*1024);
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

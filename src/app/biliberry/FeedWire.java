package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** Worker-owned connection with a single deadline and asynchronous cancellation. */
final class FeedWire implements Runnable {
    private final boolean image;
    private final long deadline;
    private volatile boolean done,timeout;
    private boolean alternate;
    private StreamConnection socket;
    private InputStream input;
    private OutputStream output;
    private ApiTLS peer;
    private BBClient client;
    private static SecureRandom generator;
    private static synchronized SecureRandom source(){
        if(generator==null)generator=ApiTLS.entropy();
        return generator;
    }
    FeedWire(boolean image){
        this.image=image;
        deadline=System.currentTimeMillis()+(image?23000L:40000L);
    }
    void start(){new Thread(this).start();}
    synchronized void cancel(){done=true;notifyAll();}
    public void run(){
        synchronized(this){
            while(!done){
                long left=deadline-System.currentTimeMillis();
                if(left<=0){done=timeout=true;break;}
                try{wait(left);}catch(InterruptedException ex){done=true;}
            }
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
    private void check()throws IOException{if(done)throw new IOException("stopped");}
    private void open(String host)throws IOException{
        SecureRandom random=source();check();
        peer=new ApiTLS(host);
        StreamConnection s=(StreamConnection)Connector.open("socket://"+host+":443;deviceside=true;interface=wifi",Connector.READ_WRITE,true);
        synchronized(this){if(done){s.close();check();}socket=s;}
        InputStream in=s.openInputStream();
        synchronized(this){if(done){in.close();check();}input=in;}
        OutputStream out=s.openOutputStream();
        synchronized(this){if(done){out.close();check();}output=out;}
        client=peer.connect(in,out,random);
    }
    private byte[] get(String path)throws IOException{
        String host=image?(alternate?ApiTLS.IMAGE_ALT:ApiTLS.IMAGES):ApiTLS.HOST;
        check();
        if(client==null)open(host);
        String request="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            "\r\nReferer: https://www.bilibili.com/\r\nAccept-Encoding: identity\r\nConnection: "+
            (image?"keep-alive":"close")+"\r\n\r\n";
        OutputStream out=client.getOutputStream();
        out.write(request.getBytes("UTF-8"));out.flush();
        Reply response=new Reply(client.getInputStream(),image?32768:256*1024);
        byte[] data=response.body();
        if(!image || !response.reusable()){client=null;close();}
        check();return data;
    }
    void read(Catalog page)throws IOException{
        if(image)throw new IOException("host");
        page.parse(new String(get(page.path()),"UTF-8"));
    }
    byte[] cover(String path)throws IOException{
        if(!image || !path.endsWith("@128w_72h_1c.jpg") ||
            !path.equals(Item.picture("https://"+ApiTLS.IMAGES+path.substring(0,path.indexOf('@')))))
            throw new IOException("image path");
        for(;;){
            try{
                byte[] bytes=get(path);
                if(!thumbnail(bytes))throw new IOException("thumbnail");
                return bytes;
            }catch(IOException e){
                client=null;close();
                String problem=reason(e);
                if(done || alternate || problem.startsWith("CERT") || problem.startsWith("HTTP ")
                        || "thumbnail".equals(e.getMessage()))throw e;
                alternate=true;
                LogBook.note("COVER alternate");
            }
        }
    }
    // Check pixel dimensions before handing any remote bytes to the OS decoder.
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
        if(timeout)return "TIMEOUT";
        if(peer!=null && peer.certificateIssue!=null)return peer.certificateIssue;
        String m=error.getMessage();
        if(error instanceof IOException && m!=null && (m.startsWith("API ")||m.startsWith("HTTP ")||m.startsWith("JSON ")))return m;
        String name=error.getClass().getName();
        return name.substring(name.lastIndexOf('.')+1);
    }
}

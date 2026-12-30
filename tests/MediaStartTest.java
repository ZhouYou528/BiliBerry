package app.biliberry;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import javax.microedition.io.StreamConnection;
import bbl21.me.security.SecureRandom;

/** Shipped connection, watchdog and buffer. Only the network and device APIs are fixtures. */
public final class MediaStartTest {
    private static final int SIZE=1200000;
    private static volatile int opens,closes;
    private static volatile String mode="",last="";
    private static CountDownLatch entered,release;
    private static void ok(boolean b){if(!b)throw new AssertionError(mode+" / "+opens+" opens");}
    private static void until(BooleanSupplier condition)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
        while(!condition.getAsBoolean()){ok(System.nanoTime()<end);Thread.sleep(5);}
    }
    private static Field field(String name)throws Exception{
        Field f=MediaConnection.class.getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static void expire(MediaConnection media,String key)throws Exception{
        synchronized(media){field(key).setLong(media,1);media.notifyAll();}
    }
    private static VideoInfo video(String test)throws Exception{
        mode=test;opens=closes=0;
        entered=new CountDownLatch(1);release=new CountDownLatch(1);
        VideoInfo v=new VideoInfo();v.random=new SecureRandom();v.id=VideoInfo.ID;v.cid="1";
        PlayInfo link=new PlayInfo();link.bytes=SIZE;
        String host="upos-"+test+".bilivideo.com";
        link.primary=MediaUrl.parse("https://"+host+"/a.mp4?sig=secret");
        link.backup=MediaUrl.parse("https://upos-other.bilivideo.com/a.mp4?sig=secret");
        v.preparing();v.complete(link);return v;
    }
    public static StreamConnection dial(String name)throws IOException{
        final String test=mode;
        final boolean first=++opens==1;
        last=name;
        if(first && test.equals("dial")){
            entered.countDown();
            try{release.await();}catch(InterruptedException e){throw new IOException();}
        }
        final ByteBuffer bytes=ByteBuffer.allocate(SIZE);
        bytes.putInt(32).putInt(0x66747970).position(32);
        bytes.putInt(304636).putInt(0x6d6f6f76);bytes.put(304668,(byte)91);
        String header=test.equals("deny")?"HTTP/1.1 403 Forbidden\r\n\r\n":
            "HTTP/1.1 206 OK\r\nContent-Length: "+SIZE+"\r\nContent-Range: bytes 0-"+(SIZE-1)+"/"+SIZE+"\r\n\r\n";
        final InputStream input=new SequenceInputStream(new ByteArrayInputStream(header.getBytes("UTF-8")),
            new ByteArrayInputStream(bytes.array()));
        return new StreamConnection(){
            boolean closed;
            public synchronized void close(){if(!closed){closed=true;closes++;notifyAll();}}
            public InputStream openInputStream(){
                if(!first || !(test.equals("headers") || test.equals("body")))return input;
                InputStream stall=new InputStream(){
                    public int read()throws IOException{
                        synchronized(thisSocket()){
                            entered.countDown();
                            while(!closed)try{thisSocket().wait();}catch(InterruptedException e){break;}
                        }
                        throw new IOException("closed");
                    }
                };
                return test.equals("body")?new SequenceInputStream(new ByteArrayInputStream(header.getBytes()),stall):stall;
            }
            private Object thisSocket(){return this;}
            public OutputStream openOutputStream(){return new ByteArrayOutputStream();}
        };
    }
    private static void fallback(String phase)throws Exception{
        MediaConnection m=new MediaConnection(video(phase),new Playback());
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try{
            m.resolve();
            Future<InputStream> task=executor.submit(()->m.open(0));
            ok(entered.await(3,TimeUnit.SECONDS));
            expire(m,"deadline");
            ok(task.get(3,TimeUnit.SECONDS).read()==0);
            ok(opens==2 && last.startsWith("socket://upos-other.") && m.ranges());
            release.countDown();until(()->closes==1);
            // Once data has been accepted, never switch origins on a seek.
            m.release();m.open(0);
            ok(opens==3 && last.startsWith("socket://upos-other."));
        }finally{release.countDown();m.cancel();m.release();executor.shutdownNow();}
    }
    private static void warm(String phase)throws Exception{
        VideoInfo v=video(phase);MediaConnection m=new MediaConnection(v,null);
        RemoteSource active=null;
        try{
            m.prefetch();
            if(phase.equals("early")){
                m.cancel();ok(v.take()!=null && opens==0);return;
            }
            until(()->opens==1);
            RemoteSource staged;
            synchronized(m){staged=(RemoteSource)field("staged").get(m);}
            until(()->staged.stream.downloaded()==304668+8192);
            ok(m.adopt(new VideoInfo(),new Playback())==null);
            if(phase.equals("expire") || phase.equals("cancel")){
                if(phase.equals("expire"))expire(m,"expires");else m.cancel();
                until(()->closes==1);
                ok(v.take()!=null && m.adopt(v,new Playback())==null);return;
            }
            active=m.adopt(v,new Playback());
            ok(active==staged && v.take()==null && m.adopt(v,new Playback())==null);
            active.connect();active.connect();
            active.stream.seek(304668);byte[] one=new byte[1];
            ok(active.stream.read(one,0,1)==1 && one[0]==91);
            active.stream.seek(340000);ok(active.stream.read(one,0,1)==1);
            active.stream.seek(4);ok(active.stream.read(one,0,1)==1 && one[0]=='f' && opens==1);
        }finally{if(active!=null)active.disconnect();m.cancel();m.release();}
    }
    public static void main(String[] args)throws Exception{
        warm("early");warm("expire");warm("cancel");warm("adopt");
        fallback("dial");fallback("headers");fallback("body");
        for(String phase:new String[]{"deny","cert"}){
            MediaConnection m=new MediaConnection(video(phase),new Playback());
            try{
                m.resolve();
                try{m.open(0);throw new AssertionError();}
                catch(IOException expected){ok(expected.getMessage().startsWith(phase.equals("deny")?"CDN 403":"CERT"));}
                ok(opens==1);
            }finally{m.cancel();m.release();}
        }
        ok(!LogBook.read().contains("sig=secret"));
        System.out.println("PASS / one GET for detail + playback, expiry, cancel, part isolation, late dial, header/body timeouts, 403 and certificate guards");
    }
}

final class ApiTLS {
    final String host;
    String certificateIssue;
    ApiTLS(String host){this.host=host;}
    String at(){return "fixture";}
    static SecureRandom entropy(){return new SecureRandom();}
    bbl21.bc.crypto.tls.BBClient connect(InputStream in,OutputStream out,SecureRandom random)throws IOException{
        if(host.startsWith("upos-cert.")){certificateIssue="CERT fixture";throw new IOException();}
        return new bbl21.bc.crypto.tls.BBClient(in,out);
    }
}

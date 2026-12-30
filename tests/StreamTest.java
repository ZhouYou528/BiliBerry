package app.biliberry;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.microedition.media.protocol.SourceStream;

public final class StreamTest {
    private static int count;
    private static void ok(boolean b){if(!b)throw new AssertionError("media #"+count);count++;}
    private static final String link="https://upos-a.bilivideo.com/path/test.mp4?tag=1&v=1";
    private static final String data="{\"code\":0,\"data\":{\"quality\":16,\"format\":\"mp4\",\"video_codecid\":7,"+
        "\"durl\":[{\"url\":\""+link+"\",\"size\":9876543,\"backup_url\":[\"https://upos-hz-mirrorakam.akamaized.net/t.mp4\"]}]}}";
    private static void rejected(String s)throws Exception{
        try{PlayInfo.parse(s);throw new AssertionError("accepted bad video");}catch(IOException expected){count++;}
    }
    static void metadata(Path root)throws Exception{
        String bv="BV1abcde23Fk";
        ok(bv.equals(VideoInfo.normalize("bv1abcde23Fk ")));
        ok(VideoInfo.normalize("BV1abcde23F?")==null && VideoInfo.normalize("BV1abcde23F\nFoo")==null);
        VideoInfo v=VideoInfo.parse("{\"code\":0,\"data\":{\"title\":\"sample\",\"bvid\":\""+bv+"\",\"cid\":2,\"duration\":35,"+
                "\"pages\":[{\"cid\":1000000000001,\"duration\":15},{\"cid\":22,\"duration\":20,\"part\":\"第二节\"}]}}",bv);
        ok(v.multipart && "1000000000001".equals(v.cid) && "0:15".equals(v.duration()));
        ByteArrayOutputStream request=new ByteArrayOutputStream();
        PlayInfo p=PlayInfo.request(new ByteArrayInputStream(("HTTP/1.1 200 OK\r\nContent-Length: "+data.length()+"\r\n\r\n"+data).getBytes("UTF-8")),request,v);
        ok(request.toString("UTF-8").contains("bvid="+bv+"&cid=1000000000001&qn=16&fnval=1"));
        ok(!p.reusable && request.toString("UTF-8").contains("Connection: close"));
        request.reset();
        String http="HTTP/1.1 200 OK\r\nConnection: keep-alive\r\nContent-Length: "+data.length()+"\r\n\r\n"+data;
        PlayInfo warm=PlayInfo.request(new ByteArrayInputStream(http.getBytes("UTF-8")),request,v,true);
        ok(warm.reusable && request.toString("UTF-8").contains("Connection: keep-alive"));
        ok(!PlayInfo.request(new ByteArrayInputStream(http.replace("keep-alive","close").getBytes("UTF-8")),request,v,true).reusable);
        v.preparing();v.complete(p);
        Catalog first=Danmaku.playerPage(v,1);v.preview(first);
        VideoInfo next=v.select(1);
        ok(next.take()==null && v.take()==p && v.index==0 && v.partCount==2 && next.multipart);
        ok(next.takeText(1)==null && v.takeText(1)==first.live && v.takeText(1)==null);
        v.preview(first);ok(v.takeText(2)==null);
        v.preview(Danmaku.playerPage(next,1));ok(v.takeText(1)==null);
        v.preview(first);v.forget();ok(v.takeText(1)==null);
        ok(next.cid.equals("22") && next.duration().equals("0:20") && next.partTitle().equals("第二节"));
        ok(v.preferred("22").index==1 && v.preferred("missing")==v && next.select(0).cid.equals(v.cid));
        request.reset();
        PlayInfo.request(new ByteArrayInputStream(("HTTP/1.1 200 OK\r\nContent-Length: "+data.length()+"\r\n\r\n"+data).getBytes("UTF-8")),request,next);
        ok(request.toString("UTF-8").contains("bvid="+bv+"&cid=22&qn=16&fnval=1"));
        StringBuilder many=new StringBuilder("{\"code\":0,\"data\":{\"bvid\":\""+bv+"\",\"title\":\"test\",\"pages\":[");
        for(int i=1;i<=257;i++)many.append(i==1?"":",").append("{\"duration\":18,\"cid\":"+i+"}");
        VideoInfo longList=VideoInfo.parse(many.append("]}}").toString(),bv);
        ok(longList.limited && longList.partCount==256 && longList.select(255).cid.equals("256"));
        try{longList.select(256);throw new AssertionError();}catch(IllegalArgumentException expected){count++;}
        try{VideoInfo.parse(many.toString().replace("\"cid\":2}","\"cid\":-1}"),bv);throw new AssertionError();}
        catch(IOException expected){count++;}
        ok(p.bytes==9876543 && p.primary.path.endsWith("?tag=1&v=1") && p.backup!=null);
        ok(PlayInfo.parse(data.replace(link,"http://x.invalid/a.mp4")).primary.host.equals(MediaUrl.AKAM));
        rejected(data.replace("\"mp4\"","\"flv\""));
        rejected(data.replace(":16,",":32,"));
        rejected(data.replace(":7,",":12,"));
        rejected(data.replace("9876543","9876543210"));
        rejected(data.replace("\"quality\"","\"is_preview\":1,\"quality\""));
        rejected(data.replace("\"durl\":[","\"durl\":[{},"));
        rejected("{\"code\":-404}");rejected("{\"code\":0,\"data\":{\"dash\":{}}}");
        for(String u:new String[]{"http://upos-a.bilivideo.com/a.mp4","https://upos-a.bilivideo.com.attacker.net/a.mp4",
                "https://upos-a.bilivideo.com:80/a.mp4","https://upos-a.bilivideo.com@other.net/a.mp4",
                "https://upos-a.b.bilivideo.com/a.mp4","https://other.akamaized.net/a.mp4",link+"\r\nCookie:x",link+"#frag",link.replace("mp4","m4s")})
            ok(MediaUrl.parse(u)==null);
        byte[] a=Files.readAllBytes(root.resolve("video-checked.der")),b=Files.readAllBytes(root.resolve("backup-checked.der"));
        ok(ApiTLS.trusted(p.primary.host,a) && ApiTLS.trusted(p.backup.host,b));
        ok(!ApiTLS.trusted(p.primary.host,b) && !ApiTLS.trusted(p.backup.host,a) && !ApiTLS.trusted(ApiTLS.HOST,a));
        request.reset();p.primary.request(request,bv,71);
        String h=request.toString("UTF-8");
        ok(h.contains("Range: bytes=71-\r\n") && h.contains("Referer: https://www.bilibili.com/video/"+bv+"/") && !h.contains("Cookie:"));
    }
    static MediaReply reply(String header,int offset,String tag)throws Exception{
        byte[] b=(header+"\r\nABCDEFGHIJ").getBytes("UTF-8");
        return new MediaReply(new ByteArrayInputStream(b),offset,10,tag);
    }
    static void framing()throws Exception{
        String h="HTTP/1.1 206 Partial Content\r\nContent-Length: 10\r\nContent-Range: bytes 0-9/10\r\nETag: abc\r\n";
        String seq="HTTP/1.1 200 OK\r\nContent-Length: 10\r\n";
        MediaReply one=reply(h,0,"abc");byte[] out=new byte[16];
        ok(one.ranges() && one.read()=='A' && one.read(out,1,15)==9 && out[9]=='J' && one.read()==-1);
        ok(!reply(seq,0,null).ranges());
        for(String bad:new String[]{h.replace("0-9","1-9"),h.replace("/10","/12"),h.replace("206","403"),
                h.replace("206","302"),h+"Content-Length: 10\r\n",h+"Transfer-Encoding: chunked\r\n",
                h.replace("abc","def"),h.replace(": 10",": 11"),h+"Content-Encoding: gzip\r\n"}){
            try{reply(bad,0,"abc");throw new AssertionError();}catch(IOException e){count++;}
        }
        try{reply(seq,1,null);throw new AssertionError();}catch(IOException e){count++;}
    }
    static class Memory extends MediaPipe {
        byte[] data;
        boolean ranges=true,failOnce;
        volatile boolean stopped;
        volatile int opens,transferred;
        Memory(byte[] bytes){data=bytes;}
        InputStream open(final int pos)throws IOException{
            opens++;
            return new InputStream(){
                private int index=pos;
                public int read(){throw new AssertionError();}
                public int read(byte[] buf,int off,int len)throws IOException{
                    if(failOnce && index>=6000){failOnce=false;throw new IOException("dropped");}
                    int n=Math.min(Math.min(data.length-index,len),587);
                    System.arraycopy(data,index,buf,off,n);index+=n;transferred+=n;
                    return n;
                }
            };
        }
        void cancel(){stopped=true;}
        boolean ranges(){return ranges;}
        void release(){}
    }
    static void textPace(){
        TextPace pace=new TextPace();
        // Decoder absorbs every block. Even 50s with an empty app-side
        // window must not starve the text job while both streams advance.
        for(int t=0;t<=50000;t+=500)
            ok(pace.steady(t/1000*1000,t,16384*(1+t/500),0)==(t>=1500));
        ok(!pace.steady(51000,51500,1654784,0)); // GET stalled
        ok(!pace.steady(51000,52000,1700000,1)); // new range
        ok(!pace.steady(51000,53500,1800000,1)); // clock stalled
        ok(!pace.steady(6000,54000,2000000,1)); // backward seek
        ok(!pace.steady(7000,54500,2100000,1));
        ok(!pace.steady(60000,55000,2200000,1)); // forward seek
        pace.reset();
        for(int t=0;t<5000;t+=500)ok(!pace.steady(t,t,4096,1));
        pace.reset();
        for(int t=0;t<5000;t+=500)ok(!pace.steady(6000,t,t*128,1));
        System.out.println("PASS / 50s draining decoder, first text budget at 1500ms, blocked on stalled reads, clock or seek");
    }
    static void exercise()throws Exception{
        byte[] bytes=new byte[2100007];new Random(42).nextBytes(bytes);
        System.arraycopy("ftyp".getBytes("UTF-8"),0,bytes,4,4);
        MediaBuffer priority=MediaBuffer.online(new Memory(bytes),bytes.length);
        ok(!priority.spare(false));
        priority.prime();
        for(int i=0;i<100 && priority.ahead()<448;i++)Thread.sleep(10);
        synchronized(priority){
            ok(priority.ahead()==448 && priority.spare(false));
            priority.seek(100*1024);ok(!priority.spare(false) && priority.spare(true));
            priority.seek(220*1024);ok(!priority.spare(true));
            priority.seek(320*1024); // 128 KiB, below the history threshold
            ok(!priority.spare(false) && priority.textBudget(100)==MediaBuffer.START);
            ok(priority.textBudget(20)==MediaBuffer.KEEP);
            priority.seek(390*1024); // 58 KiB: preserve a running job, don't start another
            ok(priority.textBudget(100)==MediaBuffer.KEEP && priority.textBudget(20)==MediaBuffer.WAIT);
            priority.seek(430*1024);ok(priority.textBudget(100)==MediaBuffer.WAIT);
            priority.seek(1200*1024);ok(!priority.spare(true) && priority.textBudget(100)==MediaBuffer.WAIT);
        }
        priority.shutdown();ok(!priority.spare(true) && priority.textBudget(100)==MediaBuffer.WAIT);
        Memory p=new Memory(bytes);p.failOnce=true;
        MediaBuffer b=new MediaBuffer(p,bytes.length,8192);
        try{
            b.prime();b.prime();Thread.sleep(100);
            ok(p.transferred>=4096 && p.transferred<=7168);
            ok(b.buffered()>0 && b.buffered()<10 && b.ahead()>=4);
            ok(b.getSeekType()==SourceStream.RANDOM_ACCESSIBLE);
            byte[] dest=new byte[5937];
            ok(b.seek(bytes.length)==bytes.length && b.read(dest,0,1)==-1);
            ok(b.buffered()==0 && b.ahead()==0);
            ok(b.seek(0)==0);
            int off=0;
            while(off<bytes.length){
                int n=b.read(dest,0,dest.length);
                ok(n>0 && Arrays.equals(Arrays.copyOfRange(bytes,off,off+n),Arrays.copyOf(dest,n)));
                off+=n;
            }
            ok(b.read(dest,0,1)==-1 && b.tell()==bytes.length && p.opens==2);
            ok(b.buffered()==1000 && b.ahead()==0 && b.spare(false) && b.textBudget(1)==MediaBuffer.START);
            Random r=new Random(333);
            for(int i=0;i<400;i++){
                int x=r.nextInt(bytes.length-2000);
                ok(b.seek(x)==x);
                int n=b.read(dest,5,2000);
                ok(n>0 && Arrays.equals(Arrays.copyOfRange(bytes,x,x+n),Arrays.copyOfRange(dest,5,5+n)));
            }
            ok(b.seek(-1)==0 && b.seek(Long.MAX_VALUE)==bytes.length && b.read(dest,0,1)==-1);
        }finally{b.shutdown();}
        ok(p.stopped);
        Memory seq=new Memory(bytes);seq.ranges=false;
        b=new MediaBuffer(seq,bytes.length,8192);
        try{
            b.prime();ok(b.getSeekType()==SourceStream.NOT_SEEKABLE);
            try{b.seek(30000);throw new AssertionError();}catch(IOException e){count++;}
        }finally{b.shutdown();}
        b=new MediaBuffer(new Memory(new byte[32]),32,256);
        try{b.prime();throw new AssertionError();}catch(IOException e){ok("MP4 HEADER".equals(e.getMessage()));}
        finally{b.shutdown();}
    }
    static void indexProbe()throws Exception{
        // Simulate an MP4 with a 304636-byte moov box at byte 32. The player
        // skips outside the initial prefetch, checks the index again, then
        // probes the tail without reading it. All data should use one GET.
        byte[] bytes=new byte[1600000];new Random(9).nextBytes(bytes);
        System.arraycopy("ftyp".getBytes("UTF-8"),0,bytes,4,4);
        final CountDownLatch stalled=new CountDownLatch(1),allow=new CountDownLatch(1);
        Memory p=new Memory(bytes){
            InputStream open(int offset){
                opens++;
                return new ByteArrayInputStream(data,offset,data.length-offset){
                    public int read(byte[] out,int off,int len){
                        if(pos==32768){
                            stalled.countDown();
                            try{allow.await();}catch(InterruptedException e){throw new AssertionError();}
                        }
                        return super.read(out,off,len);
                    }
                };
            }
        };
        MediaBuffer b=MediaBuffer.online(p,bytes.length);
        ExecutorService exec=Executors.newSingleThreadExecutor();
        try{
            Future<?> ready=exec.submit(()->{b.prime();return null;});
            ok(stalled.await(2,TimeUnit.SECONDS));ready.get(2,TimeUnit.SECONDS);
            byte[] dest=new byte[1];
            b.seek(304668);allow.countDown();
            ok(b.read(dest,0,1)==1 && dest[0]==bytes[304668]);
            b.seek(40);ok(b.read(dest,0,1)==1 && dest[0]==bytes[40]);
            b.seek(bytes.length-16);ok(b.tell()==bytes.length-16);
            b.seek(304669);ok(b.read(dest,0,1)==1 && dest[0]==bytes[304669]);
            ok(p.opens==1);
        }finally{allow.countDown();b.shutdown();exec.shutdownNow();}
    }
    static void prefixLimits()throws Exception{
        for(int length:new int[]{-1,50000,900000,Integer.MAX_VALUE}){
            byte[] bytes=new byte[1000000];
            java.nio.ByteBuffer boxes=java.nio.ByteBuffer.wrap(bytes);
            boxes.putInt(32).putInt(0x66747970).position(32);
            boxes.putInt(length).putInt(length<0?0x6d646174:0x6d6f6f76);
            Memory pipe=new Memory(bytes);
            MediaBuffer buffer=MediaBuffer.online(pipe,bytes.length);
            int expected=length<0?32768:length==50000?32+length+8192:320*1024;
            try{
                buffer.preload();
                long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
                while(buffer.downloaded()<expected && System.nanoTime()<limit)Thread.sleep(5);
                Thread.sleep(20);
                ok(buffer.downloaded()==expected && pipe.opens==1);
                buffer.prime();buffer.seek(expected+1);
                ok(buffer.read(new byte[1],0,1)==1 && pipe.opens==1);
            }finally{buffer.shutdown();}
        }
        System.out.println("PASS / 32 KiB fallback, small, oversized and overflowing moov, 320 KiB ceiling, single GET");
    }
    static void warmLink()throws Exception{
        VideoInfo v=new VideoInfo();
        PlayInfo link=PlayInfo.parse(data);
        v.preparing();v.complete(link);
        ok(v.take()==link && v.take()==null);
        v.preparing();v.forget();v.complete(link);ok(v.take()==null);
        v.preparing();v.complete(null);ok(v.take()==null);
        ExecutorService exec=Executors.newSingleThreadExecutor();
        try{
            v.preparing();
            Future<PlayInfo> late=exec.submit(()->v.take());
            Thread.sleep(3650);
            v.complete(link);ok(late.get(1,TimeUnit.SECONDS)==link && v.take()==null);
            java.lang.reflect.Field deadline=VideoInfo.class.getDeclaredField("pendingUntil");
            deadline.setAccessible(true);
            v.preparing();deadline.setLong(v,1);v.complete(link);ok(v.take()==null);
            v.preparing();v.complete(link);
            ok(v.peek()==link && !v.claim(new PlayInfo()) && v.claim(link) && v.take()==null);
            v.preparing();
            Future<PlayInfo> wait=exec.submit(()->v.take());
            v.complete(link);ok(wait.get(1,TimeUnit.SECONDS)==link);
            v.preparing();
            Future<PlayInfo> cancel=exec.submit(()->v.take());
            v.forget();ok(cancel.get(1,TimeUnit.SECONDS)==null);
        }finally{exec.shutdownNow();}
    }
    static void rewindDuringRead()throws Exception{
        final byte[] bytes=new byte[256];new Random(4).nextBytes(bytes);
        System.arraycopy("ftyp".getBytes("UTF-8"),0,bytes,4,4);
        final CountDownLatch reading=new CountDownLatch(1),resume=new CountDownLatch(1);
        final Memory pipe=new Memory(bytes){
            InputStream open(int offset){
                return new ByteArrayInputStream(bytes){
                    public int read(byte[] buf,int off,int len){
                        if(pos==56){
                            reading.countDown();
                            try{resume.await();}catch(InterruptedException e){throw new AssertionError();}
                        }
                        int n=super.read(buf,off,len);transferred+=n;return n;
                    }
                };
            }
        };
        MediaBuffer b=new MediaBuffer(pipe,bytes.length,64);
        byte[] out=new byte[32];
        try{
            b.prime();
            ok(b.read(out,0,32)==32 && reading.await(2,TimeUnit.SECONDS));
            ok(b.seek(0)==0);
            resume.countDown();
            long deadline=System.nanoTime()+2000000000L;
            while(pipe.transferred<=56 && System.nanoTime()<deadline)Thread.sleep(1);
            ok(pipe.transferred>56);
            ok(b.read(out,0,32)==32 && Arrays.equals(out,Arrays.copyOf(bytes,32)));
        }finally{resume.countDown();b.shutdown();}
    }
    static void cancellation()throws Exception{
        final CountDownLatch reading=new CountDownLatch(1),stop=new CountDownLatch(1);
        final MediaBuffer b=new MediaBuffer(new Memory(new byte[100]){
            InputStream open(int pos){return new InputStream(){
                public int read()throws IOException{
                    reading.countDown();
                    try{stop.await();}catch(InterruptedException e){}
                    throw new IOException("closed");
                }
            };}
            void cancel(){stop.countDown();}
        },100,256);
        Thread pending=new Thread(){public void run(){try{b.prime();}catch(IOException expected){}}};
        pending.start();ok(reading.await(2,TimeUnit.SECONDS));
        b.shutdown();pending.join(2000);ok(!pending.isAlive());
    }
    static void lifetimes()throws Exception{
        java.lang.reflect.Field bytes=MediaBuffer.class.getDeclaredField("buffer");
        bytes.setAccessible(true);
        byte[] data=new byte[1024*1024];
        System.arraycopy("ftyp".getBytes("UTF-8"),0,data,4,4);
        // Keep the stream objects reachable, just as a native player might.
        MediaBuffer[] held=new MediaBuffer[100];
        for(int i=0;i<held.length;i++){
            final CountDownLatch exit=new CountDownLatch(2);
            Memory pipe=new Memory(data){
                void release(){exit.countDown();}
            };
            MediaBuffer s=held[i]=MediaBuffer.online(pipe,data.length);
            s.prime();ok(((byte[])bytes.get(s)).length==832*1024);
            s.shutdown();s.shutdown();
            ok(bytes.get(s)==null && pipe.stopped);
            ok(exit.await(2,TimeUnit.SECONDS));
        }
        System.out.println("PASS / 100 retained streams release buffers and stop producers");
    }
    static void sampleBytes(Path root)throws Exception{
        byte[] source=Files.readAllBytes(root.resolve("../assets/probe.mp4"));
        MediaBuffer stream=MediaBuffer.online(new Memory(source),source.length);
        byte[] out=new byte[source.length];
        try{
            stream.prime();
            for(int pos=0;pos<out.length;){
                int n=stream.read(out,pos,Math.min(11,out.length-pos));ok(n>0);pos+=n;
            }
            ok(java.util.Arrays.equals(source,out));
        }finally{stream.shutdown();}
        System.out.println("PASS / stream preserves the entire MP4, including the track header");
    }
    public static void main(String[] args)throws Exception{
        sampleBytes(Paths.get(args[0]));
        prefixLimits();
        metadata(Paths.get(args[0]));framing();textPace();exercise();indexProbe();warmLink();rewindDuringRead();cancellation();lifetimes();
        System.out.println("PASS / "+count+" media checks, 400 seeks, bounded prefetch, restart, abort and origin policy");
    }
}

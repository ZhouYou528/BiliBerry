package app.biliberry;

import java.io.IOException;
import java.io.InputStream;
import javax.microedition.media.Control;
import javax.microedition.media.protocol.ContentDescriptor;
import javax.microedition.media.protocol.SourceStream;
import javax.microedition.media.protocol.DataSource;

/** Producer owns all reads. Cancellation must wake a blocked network call. */
abstract class MediaPipe {
    abstract InputStream open(int offset)throws IOException;
    abstract boolean ranges();
    abstract void release();
    abstract void cancel();
    void reading(boolean active)throws IOException{}
    void progress(int filled,int target){}
}

final class RemoteSource extends DataSource {
    final MediaBuffer stream;
    RemoteSource(MediaPipe pipe,int size){
        super("memory://biliberry/online.mp4");
        stream=MediaBuffer.online(pipe,size);
    }
    public String getContentType(){return Fixture.MIME;}
    public void connect()throws IOException{stream.prime();}
    public void disconnect(){stream.shutdown();}
    public void start(){}
    public void stop(){}
    public SourceStream[] getStreams(){return new SourceStream[]{stream};}
    public Control[] getControls(){return new Control[0];}
    public Control getControl(String type){return null;}
}

/** A bounded sliding window. Never hold the monitor while performing network I/O.
 * A seek outside the window invalidates in-flight bytes before a new range opens. */
final class MediaBuffer implements SourceStream,Runnable {
    private final MediaPipe pipe;
    private final int size,target,history;
    private byte[] buffer;
    private int first,position,end,generation;
    private int seeks,requests,reads,jumps,forward;
    private long fetched,blocked;
    private boolean started,ready,closed,ranged;
    private int warmLimit;
    private String failure;
    static MediaBuffer online(MediaPipe pipe,int size){
        // Retain 384 KiB of history for the MP4 index and 448 KiB of read-ahead.
        return new MediaBuffer(pipe,size,Math.min(832*1024,Math.max(64,size)));
    }
    MediaBuffer(MediaPipe pipe,int length,int capacity){
        if(length<12 || capacity<64)throw new IllegalArgumentException("size");
        this.pipe=pipe;size=length;
        buffer=new byte[capacity];
        history=capacity>=512*1024 ? capacity-448*1024 : capacity/8;
        target=Math.min(size,Math.min(32*1024,capacity/2));
    }
    private void check()throws IOException{
        if(failure!=null)throw new IOException(failure);
        if(closed)throw new IOException("stopped");
    }
    private void await()throws IOException{
        try{wait();}catch(InterruptedException e){throw new IOException("interrupted");}
    }
    // Only the detail screen uses this mode. Feed the same ring and GET that
    // MMAPI will use. No second buffer, decoder or mandatory index wait.
    synchronized void preload()throws IOException{
        check();
        if(started)return;
        warmLimit=Math.min(320*1024,buffer.length-history);
        started=true;new Thread(this).start();
    }
    synchronized void prime()throws IOException{
        check();
        if(warmLimit!=0){warmLimit=0;notifyAll();}
        if(!started){started=true;new Thread(this).start();}
        while(!ready){check();await();}
        check();
    }
    void shutdown(){
        synchronized(this){if(closed)return;closed=true;buffer=null;notifyAll();}
        pipe.cancel();
    }
    public void run(){
        try{pump();}
        catch(Throwable t){
            synchronized(this){
                if(closed)return;
                failure=t instanceof IOException?t.getMessage():t.getClass().getName();
                if(failure==null)failure="CDN READ";
                notifyAll();
            }
            LogBook.failure("MEDIA read",t);
        }finally{pipe.release();}
    }
    private void pump()throws IOException{
        byte[] part=new byte[16384];
        InputStream in=null;
        int current=-1,retries=0,lastReport=-1;
        for(;;){
            int offset,limit,epoch;
            synchronized(this){
                while(!closed && (position==size || end==size || needsRange(position)
                        || warmLimit!=0 && end>=warmLimit || end-position>=buffer.length-history))await();
                if(closed)return;
                offset=end;epoch=generation;
                limit=Math.min(size-end,Math.min(part.length,buffer.length-history-(end-position)));
                if(warmLimit!=0)limit=Math.min(limit,warmLimit-end);
            }
            if(current!=epoch || in==null){
                pipe.release();
                in=pipe.open(offset);
                synchronized(this){
                    if(closed)return;
                    current=epoch;requests++;
                    if(current!=generation)continue;
                    ranged=pipe.ranges();
                }
            }
            int n;
            pipe.reading(true);
            try{
                n=in.read(part,0,limit);
                if(n<=0)throw new IOException("CDN SHORT");
            }catch(IOException e){
                synchronized(this){if(closed || warmLimit!=0 || !ranged || ++retries>2)throw e;}
                in=null;
                LogBook.note("MEDIA resume at "+offset);
                continue;
            }finally{pipe.reading(false);}
            boolean release,report=false;
            int filled;
            synchronized(this){
                // The decoder may have rewound into history while the socket
                // was blocked. Never overwrite the byte it will read next.
                while(!closed && epoch==generation && end+n-position>buffer.length)await();
                if(closed)return;
                if(epoch!=generation)continue;
                int index=end%buffer.length,chunk=Math.min(n,buffer.length-index);
                System.arraycopy(part,0,buffer,index,chunk);
                if(chunk<n)System.arraycopy(part,chunk,buffer,0,n-chunk);
                fetched+=n;end+=n;
                if(warmLimit!=0)limitPrefix();
                first=Math.max(first,end-buffer.length);
                filled=Math.min(end,target);
                if(!ready){
                    if(end>=12 && (buffer[4]!='f'||buffer[5]!='t'||buffer[6]!='y'||buffer[7]!='p'))
                        throw new IOException("MP4 HEADER");
                    if(filled/8192!=lastReport || filled==target){lastReport=filled/8192;report=true;}
                    ready=filled==target;
                }
                release=end==size;
                notifyAll();
            }
            if(report)pipe.progress(filled,target);
            if(release){pipe.release();in=null;}
        }
    }
    // For fast-start files, stop just after the front moov. Unknown box
    // layouts only get the usual startup prefix. Never seek speculatively.
    private void limitPrefix(){
        int at=0;
        for(int i=0;i<8 && at+8<=end;i++){
            int length=(buffer[at]&255)<<24 | (buffer[at+1]&255)<<16 |
                (buffer[at+2]&255)<<8 | (buffer[at+3]&255);
            if(length<8)break;
            if(buffer[at+4]=='m' && buffer[at+5]=='o' && buffer[at+6]=='o' && buffer[at+7]=='v'){
                warmLimit=(int)Math.min((long)warmLimit,Math.max((long)target,at+(long)length+8192));
                return;
            }
            if(length>4096 || at+length>8192)break;
            at+=length;
            if(at+8>end)return;
        }
        if(end>=8192)warmLimit=Math.min(warmLimit,target);
    }
    // While parsing an MP4, a player may skip to the end of a box and then
    // rewind. Continue this GET for small gaps, and defer larger GETs until
    // an actual read so a seek/tell probe never discards a working stream.
    private boolean needsRange(int at){return at<first || (size>buffer.length && at-end>history);}
    public synchronized int read(byte[] out,int off,int len)throws IOException{
        if(out==null)throw new NullPointerException();
        if(off<0||len<0||off>out.length-len)throw new IndexOutOfBoundsException();
        if(len==0)return 0;
        long since=0;
        for(;;){
            check();
            if(!ready)throw new IOException("not connected");
            if(position==size)return -1;
            if(needsRange(position)){
                if(!ranged)throw new IOException("RANGE");
                generation++;first=end=position;jumps++;notifyAll();
            }
            if(position<end)break;
            if(since==0)since=System.currentTimeMillis();
            await();
        }
        if(since!=0)blocked+=Math.max(0L,System.currentTimeMillis()-since);
        int index=position%buffer.length;
        int n=Math.min(len,Math.min(end-position,buffer.length-index));
        System.arraycopy(buffer,index,out,off,n);
        position+=n;reads++;notifyAll();
        return n;
    }
    public synchronized long seek(long where)throws IOException{
        check();
        if(!ready)throw new IOException("not connected");
        int pos=(int)Math.min((long)size,Math.max(0L,where));
        // A decoder can probe EOF and rewind without consuming a byte.
        // Keep the initial index in memory during that probe.
        if(pos!=size && !ranged && (pos<first || pos>end))throw new IOException("RANGE");
        if(pos!=size && pos>end && !needsRange(pos))forward++;
        position=pos;seeks++;notifyAll();
        return pos;
    }
    public synchronized long tell(){return position;}
    public long getContentLength(){return size;}
    public synchronized int getSeekType(){return ranged?RANDOM_ACCESSIBLE:NOT_SEEKABLE;}
    public int getTransferSize(){return 8192;}
    public ContentDescriptor getContentDescriptor(){return new ContentDescriptor(Fixture.MIME);}
    public Control[] getControls(){return new Control[0];}
    public Control getControl(String name){return null;}
    // Only report the current contiguous range. Never count duplicate GETs or an EOF probe.
    synchronized int buffered(){
        if(closed || position<first || position>end)return 0;
        return (int)(1000L*end/size);
    }
    // A cached tail needs no further network reads. A probe outside this window has no slack.
    synchronized boolean spare(boolean alreadyAllowed){
        if(!ready || closed || failure!=null || position<first || position>end)return false;
        return end==size || end-position>=(alreadyAllowed?256:384)*1024;
    }
    // A single public text segment can start earlier than a history write.
    // Use about three seconds of MP4 for admission and one for an in-flight read.
    static final int WAIT=0,KEEP=1,START=2;
    synchronized int textBudget(int seconds){
        if(!ready || closed || failure!=null || position<first || position>end)return WAIT;
        if(end==size)return START;
        int reserve=seconds<=0?48*1024:Math.max(32*1024,Math.min(64*1024,size/seconds));
        int ahead=end-position;
        return ahead>=3*reserve?START:ahead>=reserve?KEEP:WAIT;
    }
    // MMAPI may drain our window into its own private buffer as soon as bytes arrive.
    // Only grant the early path if both the player and the contiguous GET advance.
    private final TextPace pace=new TextPace();
    synchronized void resetText(){pace.reset();}
    synchronized int playingBudget(int seconds,long ms,long now,boolean paused){
        int normal=textBudget(seconds);
        if(paused || !ready || closed || failure!=null || position<first || position>end){
            pace.reset();return normal;
        }
        return pace.steady(ms,now,end,generation)?START:normal;
    }
    synchronized int ahead(){
        return closed || position<first || position>end?0:(end-position)/1024;
    }
    synchronized long downloaded(){return fetched;}
    synchronized long waitMillis(){return blocked;}
    synchronized String error(){return failure;}
    synchronized String delays(){
        return "read wait "+blocked+"ms GET "+requests+" near "+forward+" far "+jumps;
    }
    synchronized String summary(){
        return fetched+"/"+size+" B / "+requests+" GET / "+reads+" reads / "+seeks+" seeks";
    }
}

/** A media clock alone may coast through a network stall. A growing download
 * alone may be a decoder probe. Require sustained evidence of both. */
final class TextPace {
    private long since=-1,initial,prior,clockAt,dataAt;
    private int startEnd,lastEnd,epoch;
    void reset(){since=-1;}
    boolean steady(long ms,long now,int end,int generation){
        if(ms<0){reset();return false;}
        if(since<0 || epoch!=generation || end<lastEnd || ms<prior || ms-prior>2000L ||
                now<clockAt || now<dataAt || now-clockAt>1500L || now-dataAt>1500L){
            since=clockAt=dataAt=now;
            initial=prior=ms;startEnd=lastEnd=end;epoch=generation;
            return false;
        }
        if(ms>prior){clockAt=now;prior=ms;}
        if(end>lastEnd){dataAt=now;lastEnd=end;}
        return now-since>=1500L && ms-initial>=1000L && end-startEnd>=16*1024
            && now-clockAt<=1000L && now-dataAt<=1000L;
    }
}

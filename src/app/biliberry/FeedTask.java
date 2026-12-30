package app.biliberry;

import net.rim.device.api.system.Bitmap;
import java.io.IOException;

interface FeedTarget {
    void cover(FeedTask task,String path,Bitmap image);
    void finish(FeedTask task,Catalog page,boolean cover,String error);
}

/** A list job and a cover job cannot starve each other. Each lane retains
 * at most one running job and the most recent pending screen snapshot. */
final class FeedTask {
    private static final FeedLane lists=new FeedLane(),images=new FeedLane(),comments=new FeedLane();
    private final BiliBerry app;
    private final FeedTarget owner;
    private final Catalog page;
    private final String[] paths;
    private final FeedWire wire;
    private final Account account;
    private final FeedLane lane;
    private volatile boolean cancelled;
    private volatile boolean speculative;
    private boolean painting;
    FeedTask(BiliBerry app,FeedTarget owner,Catalog page,String[] paths){
        this.app=app;this.owner=owner;this.page=page;this.paths=paths;
        account=paths==null && page.personal()?app.account:null;
        wire=new FeedWire(paths!=null);
        lane=paths!=null?images:page.duringPlayback?comments:lists;
    }
    void cancel(){cancelled=true;promote();lane.remove(this);wire.cancel();}
    void prefetch(){speculative=true;start();}
    synchronized void promote(){speculative=false;notifyAll();}
    private synchronized void delay()throws InterruptedException{
        if(cancelled)return;
        if(speculative)wait(350L);
        else if(paths!=null)wait(160L);
    }
    void start(){lane.submit(this);}
    private void image(final String path,byte[] bytes)throws IOException,InterruptedException{
        // Fetch the next JPEG while the UI scales/paints this one. Never
        // decode a second pending bitmap, even during rapid scrolling.
        synchronized(this){
            while(painting && !cancelled)wait();
            if(cancelled)return;
        }
        final Bitmap image=Bitmap.createBitmapFromBytes(bytes,0,bytes.length,1);
        boolean face=Item.avatar(path);
        if(image==null)throw new IOException("thumbnail");
        if(path.endsWith(Photos.SIZE)){
            if(image.getWidth()>544 || image.getHeight()>344)throw new IOException("photo");
        }else if(image.getWidth()!=(face?40:page==null?288:128) || image.getHeight()!=(face?40:page==null?162:72))throw new IOException("thumbnail");
        synchronized(this){painting=true;}
        app.invokeLater(new Runnable(){
            public void run(){
                try{if(!cancelled)owner.cover(FeedTask.this,path,image);}
                catch(OutOfMemoryError low){LogBook.note("COVER UI low memory");}
                catch(RuntimeException bad){LogBook.failure("COVER UI",bad);}
                finally{synchronized(FeedTask.this){painting=false;FeedTask.this.notifyAll();}}
            }
        });
    }
    private void report(final String error){
        app.invokeLater(new Runnable(){
            public void run(){if(!cancelled)owner.finish(FeedTask.this,page,paths!=null,error);}
        });
    }
    void execute(){
        long start=System.currentTimeMillis();
        String reason=null;
        int loaded=0,requested=0;
        long first=-1;
        try{
            delay();
            if(cancelled)return;
            if(speculative && !CoverCache.room()){report("low memory");return;}
            wire.start();
            if(paths==null && (page.live!=null || page.duringPlayback)){
                // Both optional playback requests run at low priority.
                Thread worker=Thread.currentThread();
                int previous=worker.getPriority();
                try{
                    try{worker.setPriority(Thread.MIN_PRIORITY);}catch(SecurityException ignored){}
                    wire.read(page,account);
                }finally{
                    try{worker.setPriority(previous);}catch(SecurityException ignored){}
                }
            }else if(paths==null)wire.read(page,account);
            else for(int i=0;i<paths.length && !cancelled;i++){
                if(paths[i]==null)continue;
                if(speculative && !CoverCache.room()){reason="low memory";break;}
                requested++;
                try{
                    byte[] b=wire.cover(paths[i],page==null);
                    if(cancelled)return;
                    image(paths[i],b);loaded++;
                    if(loaded==1)first=System.currentTimeMillis()-start;
                }catch(IOException e){
                    reason=wire.reason(e);
                    if(reason.startsWith("CERT")||reason.equals("TIMEOUT")||reason.equals("dial busy"))break;
                }catch(IllegalArgumentException bad){reason="JPEG decode";}
            }
        }catch(Throwable e){reason=wire.reason(e);}
        finally{wire.cancel();}
        if(cancelled)return;
        String name=paths!=null?"COVER "+wire.host()+" "+loaded+"/"+requested:
            page.mode==Catalog.HOT?"HOT":page.mode==Catalog.SEARCH?"SEARCH":page.personal()?"ACCOUNT "+page.mode:
            page.mode>=Catalog.REGION?"DISCOVER "+page.mode:page.mode==Catalog.DANMAKU?"TIMELINE":page.mode==Catalog.RELATED?"RELATED":"COMMENTS";
        LogBook.note((speculative?"PREFETCH ":"")+name+(page==null?" detail":" p"+page.page)+" / "+(System.currentTimeMillis()-start)+"ms / "+
            (reason!=null?reason:paths==null?page.count+" items":"done")+(first<0?"":" / first "+first+"ms"));
        report(reason);
    }
}

final class FeedLane implements Runnable {
    private FeedTask next;
    private boolean running;
    synchronized void submit(FeedTask job){
        if(!running){new Thread(this).start();running=true;}
        next=job;
    }
    synchronized void remove(FeedTask job){if(next==job)next=null;}
    public void run(){
        for(;;){
            FeedTask job;
            synchronized(this){
                job=next;next=null;
                if(job==null){running=false;return;}
            }
            try{job.execute();}catch(Throwable e){LogBook.failure("FEED worker",e);}
        }
    }
}

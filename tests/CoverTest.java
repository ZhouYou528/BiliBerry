package app.biliberry;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.concurrent.*;
import javax.microedition.io.Connector;
import net.rim.device.api.system.Bitmap;

/** No real sockets. Hold the first dial past the watchdog, then return it late. */
public final class CoverTest implements FeedTarget {
    private final CountDownLatch ready=new CountDownLatch(1);
    private volatile FeedTask finished;
    public void cover(FeedTask task,String path,Bitmap image){throw new AssertionError();}
    public void finish(FeedTask task,Catalog page,boolean cover,String error){
        if(error!=null || !cover)throw new AssertionError();
        finished=task;ready.countDown();
    }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static Field field(Class<?> type,String name)throws Exception{
        Field f=type.getDeclaredField(name);f.setAccessible(true);return f;
    }
    static void cache()throws Exception{
        CoverCache cache=new CoverCache();
        Catalog list=new Catalog(0,"",1);
        Bitmap first=new Bitmap();
        cache.put("first",first,null,0);
        Item row=new Item();row.picture="first";list.items[0]=row;list.count=1;
        for(int i=0;i<5000;i++)cache.put("row"+i,new Bitmap(),list,0);
        ok(cache.get("first")==first && cache.get("row0")==null && cache.get("row4999")!=null);
        Bitmap[] held=(Bitmap[])field(CoverCache.class,"images").get(cache);
        ok(held.length==27 && cache.count()==3 && cache.capacity()==3);
        cache.keep("first");
        int count=0;for(Bitmap b:held)if(b!=null)count++;
        ok(count==1 && cache.count()==1 && cache.get("first")==first);
        cache.clear();ok(cache.count()==0);
        for(Bitmap b:held)ok(b==null);
        list.count=9;
        for(int i=0;i<9;i++){
            list.items[i]=new Item();list.items[i].picture="grid"+i;
        }
        cache.around(list,0,9,false);
        ok(cache.capacity()==9);
        for(int i=0;i<9;i++)cache.put("grid"+i,new Bitmap(),list,0);
        for(int i=0;i<9;i++)ok(cache.get("grid"+i)!=null);
        cache.put("late",new Bitmap(),list,0);
        ok(cache.count()==9 && cache.get("late")==null);
        cache.around(list,3,3,true);
        ok(cache.capacity()==9 && cache.count()==9);
        cache.around(list,6,3,false);
        ok(cache.capacity()==3 && cache.count()==3 && cache.get("grid8")!=null && cache.get("grid5")==null);
        cache.clear();
        list=new Catalog(Catalog.HOT,"",1,36);list.count=36;
        for(int i=0;i<36;i++){
            list.items[i]=new Item();list.items[i].picture="x"+i;
        }
        cache.around(list,9,9,true);
        for(int i=0;i<27;i++)cache.put("x"+i,new Bitmap(),list,9);
        ok(cache.count()==27);
        cache.around(list,18,9,true);
        ok(cache.count()==18 && cache.get("x8")==null && cache.get("x9")!=null);
        for(int i=27;i<36;i++)cache.put("x"+i,new Bitmap(),list,18);
        cache.around(list,18,9,false);
        ok(cache.count()==9 && cache.capacity()==9);
        for(int i=0;i<36;i++)ok((cache.get("x"+i)!=null)==(i>=18 && i<27));
        cache.keep("x20");ok(cache.count()==1 && cache.get("x20")!=null);
        cache.clear();ok(cache.count()==0);
    }
    void rapidScroll()throws Exception{
        BiliBerry app=new BiliBerry();
        FeedTask last=null;
        for(int i=0;i<1000;i++){
            if(last!=null)last.cancel();
            last=new FeedTask(app,this,null,new String[1]);last.prefetch();
        }
        last.promote();
        ok(ready.await(3,TimeUnit.SECONDS) && last==finished);
        FeedLane lane=(FeedLane)field(FeedTask.class,"images").get(null);
        synchronized(lane){ok(field(FeedLane.class,"next").get(lane)==null);}
        ok(Connector.opens==0);
    }
    static void timeout()throws Exception{
        final FeedWire w=new FeedWire(true);
        final String path=Item.picture("//i0.hdslb.com/bfs/archive/x.jpg");
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            w.start();
            Future<?> wait=worker.submit(()->{
                try{w.cover(path);throw new AssertionError();}
                catch(IOException e){ok("backup fixture".equals(e.getMessage()));}
            });
            ok(Connector.entered.await(5,TimeUnit.SECONDS));
            FeedSocket primary=(FeedSocket)field(FeedWire.class,"current").get(w);
            synchronized(primary){
                field(FeedSocket.class,"deadline").setLong(primary,1);primary.notifyAll();
            }
            wait.get(3,TimeUnit.SECONDS);
            ok(primary.timeout && ApiTLS.IMAGE_ALT.equals(w.host()) && Connector.opens==2);
            FeedWire next=new FeedWire(true);
            try{next.start();ok(ApiTLS.IMAGE_ALT.equals(next.host()));}finally{next.cancel();}
            // A second task cannot create another stuck native open on i1.
            FeedSocket blocked=new FeedSocket(ApiTLS.IMAGES,true);
            try{new CoverDial(blocked).connect();throw new AssertionError();}
            catch(IOException busy){ok("dial busy".equals(busy.getMessage()));}
        }finally{
            w.cancel();Connector.resume.countDown();worker.shutdownNow();
        }
        ok(Connector.closed.await(2,TimeUnit.SECONDS));
        ok(Connector.opens==2);
    }
    public static void main(String[] args)throws Exception{
        cache();new CoverTest().rapidScroll();timeout();
        System.out.println("PASS / 5000 covers, 1000 scroll jobs, fallback after timeout, late socket closed");
    }
}

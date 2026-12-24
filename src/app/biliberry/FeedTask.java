package app.biliberry;

import net.rim.device.api.system.Bitmap;

/** A job targets a single page or a snapshot of the visible covers. */
final class FeedTask implements Runnable {
    private final BiliBerry app;
    private final FeedPanel owner;
    private final Catalog page;
    private final String[] paths;
    private final FeedWire wire;
    private volatile boolean cancelled;
    FeedTask(BiliBerry app,FeedPanel owner,Catalog page,String[] paths){
        this.app=app;this.owner=owner;this.page=page;this.paths=paths;
        wire=new FeedWire(paths!=null);
    }
    void cancel(){cancelled=true;wire.cancel();}
    void start(){new Thread(this).start();}
    private void image(final String path,byte[] bytes){
        final Bitmap image=Bitmap.createBitmapFromBytes(bytes,0,bytes.length,1);
        if(image==null || image.getWidth()!=128 || image.getHeight()!=72)return;
        app.invokeLater(new Runnable(){
            public void run(){if(!cancelled)owner.cover(FeedTask.this,path,image);}
        });
    }
    private void report(final String error){
        app.invokeLater(new Runnable(){
            public void run(){if(!cancelled)owner.finish(FeedTask.this,page,paths!=null,error);}
        });
    }
    public void run(){
        long start=System.currentTimeMillis();
        String reason=null;
        try{
            if(paths!=null)Thread.sleep(160);
            if(cancelled)return;
            wire.start();
            if(paths==null)wire.read(page);
            else for(int i=0;i<paths.length && !cancelled;i++){
                if(paths[i]==null)continue;
                try{byte[] b=wire.cover(paths[i]);if(!cancelled)image(paths[i],b);}
                catch(java.io.IOException e){
                    reason=wire.reason(e);
                    if(reason.startsWith("CERT")||reason.equals("TIMEOUT"))break;
                }
            }
        }catch(Throwable e){reason=wire.reason(e);}
        finally{wire.cancel();}
        if(cancelled)return;
        String name=paths!=null?"COVER":page.mode==Catalog.HOT?"HOT":page.mode==Catalog.SEARCH?"SEARCH":"COMMENTS";
        LogBook.note(name+" p"+page.page+" / "+(System.currentTimeMillis()-start)+"ms / "+
            (reason!=null?reason:paths==null?page.count+" items":"done"));
        report(reason);
    }
}

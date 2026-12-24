package app.biliberry;

import java.awt.image.BufferedImage;
import java.net.Socket;
import java.net.InetSocketAddress;
import bbl21.bc.crypto.tls.BBClient;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;

/** Exercise production HTTPS and image bounds independently of search availability. */
public final class LiveCoverTest implements FeedTarget {
    private final java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
    private final CoverCache cache=new CoverCache();
    private String failure;
    public void cover(FeedTask task,String path,net.rim.device.api.system.Bitmap bitmap){
        cache.put(path,bitmap,null,0);
    }
    public void finish(FeedTask task,Catalog page,boolean cover,String error){
        failure=error;ready.countDown();
    }
    private void loadDetail(String path)throws Exception{
        FeedTask job=new FeedTask(new BiliBerry(),this,null,new String[]{path});
        long start=System.currentTimeMillis();
        job.start();
        if(!ready.await(30,java.util.concurrent.TimeUnit.SECONDS) || failure!=null || cache.get(path)==null)
            throw new AssertionError("detail callback "+failure);
        System.out.println("Detail 288x162, desktop decode and callback / "+(System.currentTimeMillis()-start)+"ms");
    }
    private static void check(FeedWire wire,String path)throws Exception{
        long start=System.currentTimeMillis();
        byte[] data=wire.cover(path);
        BufferedImage b=ImageIO.read(new ByteArrayInputStream(data));
        if(b==null || b.getWidth()!=128 || b.getHeight()!=72)throw new AssertionError();
        System.out.println(wire.host()+" / JPEG 128x72 / "+data.length+" bytes / "+(System.currentTimeMillis()-start)+"ms");
    }
    public static void main(String[] args)throws Exception{
        Catalog hot=new Catalog(Catalog.HOT,"",1);
        FeedWire api=new FeedWire(false);
        try{api.start();api.read(hot);}finally{api.cancel();}
        FeedWire wire=new FeedWire(true);
        try{
            wire.start();
            if(hot.count<9)throw new AssertionError();
            for(int i=0;i<9;i++)check(wire,hot.items[i].picture);
            System.out.println("PASS / nine grid thumbnails");
        }finally{wire.cancel();}
        VideoInfo detail;
        try(Socket s=new Socket()){
            s.connect(new InetSocketAddress(ApiTLS.HOST,443),12000);s.setSoTimeout(15000);
            BBClient c=new ApiTLS().connect(s.getInputStream(),s.getOutputStream(),ApiTLS.entropy());
            detail=VideoInfo.request(c.getInputStream(),c.getOutputStream(),hot.items[0].bv);
        }
        if(!Item.validPicture(detail.picture))throw new AssertionError("No detail cover");
        System.out.println("Same path in list and detail: "+detail.picture.equals(hot.items[0].picture));
        new LiveCoverTest().loadDetail(detail.picture);
        System.out.println("PASS / live feed and detail previews");
    }
}

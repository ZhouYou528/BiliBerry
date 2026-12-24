package app.biliberry;

import java.util.concurrent.TimeUnit;
import javax.microedition.io.Connector;

/** Anonymous requests for detail, play URL and public text only. No MP4 or account traffic. */
public final class LiveTextStartTest {
    public static void main(String[] args)throws Exception{
        NetScreen view=new NetScreen();
        Inquiry inquiry=new Inquiry(view,false,"BV1xx411c7mD");
        inquiry.prepareText(0);
        try{
            inquiry.begin();
            if(!view.ready.await(42,TimeUnit.SECONDS) || view.info==null)throw new AssertionError("detail");
            long detail=System.currentTimeMillis();
            PlayInfo play=view.info.take();
            if(play==null || !play.reusable)throw new AssertionError("no reusable play URL");
            long link=System.currentTimeMillis();
            LiveSamples samples;
            synchronized(inquiry){samples=view.info.takeText(1);}
            if(samples==null)throw new AssertionError("no segment");
            Catalog page=new Catalog(Catalog.DANMAKU,"",1,120);
            long first=-1;
            for(int i=0;i<800;i++){
                boolean done=samples.complete;
                if(samples.copyTo(page) && first<0)first=System.currentTimeMillis()-detail;
                if(done)break;
                Thread.sleep(10L);
            }
            if(!samples.complete || page.count==0 || first<0 || Connector.opens!=1)
                throw new AssertionError("incomplete or additional socket");
            System.out.println("PASS / detail + URL + text over one TLS socket, URL "+(link-detail)+
                "ms, data "+first+"ms, "+page.count+" items, first timestamp "+page.items[0].second+"s");
        }finally{inquiry.cancel();}
    }
}

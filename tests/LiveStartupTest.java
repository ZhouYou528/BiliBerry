package app.biliberry;

import java.io.DataInputStream;
import java.util.concurrent.TimeUnit;
import javax.microedition.io.Connector;

/** Only read the ftyp and moov boxes, never the media payload. */
public final class LiveStartupTest {
    private static void require(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        NetScreen view=new NetScreen();
        Inquiry app=new Inquiry(view,false);
        MediaConnection media=null;
        try{
            app.begin();
            require(view.ready.await(42,TimeUnit.SECONDS) && view.info!=null);
            require(AuthData.id(view.info.aid) && AuthData.id(view.info.cid));
            media=new MediaConnection(view.info,new Playback());
            int size=media.resolve();
            require(size>32 && Connector.opens==1);
            DataInputStream in=new DataInputStream(media.open(0));
            media.reading(true);
            int ftyp=in.readInt();
            require(ftyp==32 && in.readInt()==0x66747970);
            byte[] bytes=new byte[4096];in.readFully(bytes,0,ftyp-8);
            int moov=in.readInt();
            require(moov>8 && moov<=384*1024 && in.readInt()==0x6d6f6f76);
            int left=moov-8;
            while(left>0){
                int n=Math.min(left,bytes.length);in.readFully(bytes,0,n);left-=n;
            }
            media.reading(false);
            require(Connector.opens==2 && media.ranges());
            String log=LogBook.read();
            require(log.contains("MEDIA API reused") && !log.contains("https://"));
            System.out.println("PASS / metadata, playurl and "+moov+" byte index / two connections / HTTP 206");
        }finally{
            if(media!=null){media.cancel();media.release();}
            app.cancel();
        }
    }
}

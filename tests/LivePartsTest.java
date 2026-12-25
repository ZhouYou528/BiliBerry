package app.biliberry;

import java.util.concurrent.TimeUnit;

/** Fetch only public metadata and the selected part's playback descriptor. */
public final class LivePartsTest {
    private static void require(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        NetScreen large=new NetScreen();
        Inquiry catalog=new Inquiry(large,false,"BV1ZfUDzyEtU");
        try{
            catalog.begin();
            require(large.ready.await(42,TimeUnit.SECONDS) && large.info!=null);
            require(large.info.partCount==1 && Item.validPicture(large.info.picture));
            System.out.println("PASS / single video with collection, "+large.info.responseBytes+" wire bytes / "+
                (large.info.hasAlbum()?large.info.album.count+" entries, current "+large.info.albumIndex():"no episodes"));
            if(large.info.hasAlbum())require(large.info.albumIndex()>=0 || large.info.album.limited);
            CaptionTrack track=new CaptionTrack();
            FeedSocket wire=new FeedSocket(ApiTLS.HOST,false);
            try{
                wire.start();wire.subtitles(track,large.info,null);
                if(track.path().length()>0){
                    wire.cancel();wire=new FeedSocket(CaptionTrack.HOST,false);
                    wire.start();wire.subtitles(track,null,null);
                }
                System.out.println(track.empty()?"INFO / no supported anonymous captions on this sample":"PASS / public subtitle track");
            }catch(java.io.IOException error){System.out.println("INFO / subtitle service unavailable / "+error.getMessage());}
            finally{wire.cancel();}
        }finally{catalog.cancel();}
        String id="BV1qW4y1a7fU";
        NetScreen first=new NetScreen(),again=new NetScreen();
        Inquiry initial=new Inquiry(first,false,id),reopen=null;
        MediaConnection media=null;
        try{
            initial.begin();
            require(first.ready.await(42,TimeUnit.SECONDS) && first.info!=null && first.info.multipart);
            VideoInfo second=first.info.select(1);
            require(AuthData.id(second.aid) && first.info.aid.equals(second.aid) && AuthData.id(second.cid));
            require(!first.info.cid.equals(second.cid) && second.index==1 && second.partTitle().length()>0);
            initial.cancel();first.info.forget();
            reopen=new Inquiry(again,false,id,second.cid);reopen.begin();
            require(again.ready.await(42,TimeUnit.SECONDS) && again.info!=null);
            require(again.info.index==1 && again.info.cid.equals(second.cid) && again.info.seconds.equals(second.seconds));
            media=new MediaConnection(again.info,new Playback());
            require(media.resolve()>32);
            System.out.println("PASS / "+first.info.partCount+" parts, reopened P2, "+second.duration()+" / 360p playback descriptor");
        }finally{
            if(media!=null){media.cancel();media.release();}
            initial.cancel();if(reopen!=null)reopen.cancel();
        }
    }
}

package app.biliberry;

import java.lang.reflect.*;
import java.util.concurrent.*;
import javax.microedition.media.*;
import javax.microedition.media.control.VideoControl;
import net.rim.device.api.media.control.AdvancedVideoControl;
import net.rim.device.api.ui.Field;

/** Exercises the real Playback event loop against a recording player.
 * No hardware or video decoding is simulated. */
public final class PlaybackTest implements InvocationHandler {
    private final BlockingQueue<String> events=new LinkedBlockingQueue<String>();
    private boolean supported;
    private boolean displayFirst,attached;
    private PlayerListener listener;
    private Player engine;
    private volatile long time=40000;
    private boolean rejectSeek;
    public Object invoke(Object proxy,Method method,Object[] args) throws Exception {
        String n=method.getName();
        if ("addPlayerListener".equals(n)) { listener=(PlayerListener)args[0]; return null; }
        if ("getControl".equals(n)) {
            events.add("control:"+args[0]);
            if (!supported) return null;
            return Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{ VideoControl.class },this);
        }
        if ("initDisplayMode".equals(n)) {
            attached=true;events.add("display:"+args[0]); return new Field();
        }
        if ("getMediaTime".equals(n))return Long.valueOf(time);
        if ("setMediaTime".equals(n)){
            events.add("seek:"+args[0]);
            if(rejectSeek)throw new MediaException();
            time=((Long)args[0]).longValue();
            return Long.valueOf(time);
        }
        if ("prefetch".equals(n) && displayFirst && !attached){
            events.add("needs-display");throw new MediaException();
        }
        if ("stop".equals(n)) listener.playerUpdate(engine,PlayerListener.STOPPED,null);
        if ("start".equals(n)) listener.playerUpdate(engine,PlayerListener.STARTED,null);
        events.add(n); return null;
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private void expect(String expected) throws Exception {
        String event=events.poll(3,TimeUnit.SECONDS);
        if (!expected.equals(event)) throw new AssertionError("expected "+expected+" got "+event);
    }
    private void exercise(int mode, boolean advanced, boolean unsupported, boolean cancel) throws Exception {
        supported=!unsupported;
        displayFirst=mode==2 && cancel;
        engine=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{ Player.class },this);
        Manager.player=engine;
        BiliBerry app=new BiliBerry();
        VideoInfo video=new VideoInfo();video.seconds="317";
        Playback view=new Playback(app,mode,advanced,mode==2?video:null);
        Thread thread=new Thread(view);
        thread.setDaemon(true); thread.start();
        expect("realize");
        check(Manager.mode==Math.min(1,mode));
        if(mode==2){
            RemoteSource source=(RemoteSource)Manager.last;
            source.connect();
            MediaBuffer stream=source.stream;
            byte[] bytes=new byte[8];
            check(stream.getContentLength()==900000 && stream.read(bytes,0,8)==8 && bytes[4]=='f');
            check(stream.seek(800000)==800000 && stream.read(bytes,0,1)==1 && bytes[0]==47);
        }
        expect("control:"+(advanced?"net.rim.device.api.media.control.AdvancedVideoControl":"VideoControl"));
        if (!unsupported) {
            if(mode==2)expect(displayFirst?"needs-display":"prefetch");
            expect("display:"+(advanced?AdvancedVideoControl.USE_GUI_ADVANCED:VideoControl.USE_GUI_PRIMITIVE));
            expect("setDisplaySize");expect("setVisible");
            if(mode!=2 || displayFirst)expect("prefetch");
            expect("start");
            for(int i=0;i<5;i++) {
                check(view.keyChar(' ',0,i));
                expect("stop");
                check(view.keyRepeat(32,i));
                if (cancel && i==4) {view.cancel();break;}
                check(view.keyChar(' ',0,i));
                expect("start");
            }
            if(!cancel) listener.playerUpdate(engine,PlayerListener.END_OF_MEDIA,null);
        }
        expect("removePlayerListener");expect("close");thread.join(3000);
        check(!thread.isAlive() && events.isEmpty());
        check((unsupported?"N/A":cancel?"STOP":"END").equals(app.result));
        check(view.labels==1 && view.videos==(unsupported?0:1));
        if(mode==2)check(MediaConnection.cancelled && app.uiTasks==4 && LogBook.read().contains("SPEED ms"));
        else check(app.uiTasks==(unsupported?1:2));
    }
    private void seeks(boolean reject) throws Exception {
        supported=true;rejectSeek=reject;
        engine=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{ Player.class },this);
        Manager.player=engine;
        VideoInfo video=new VideoInfo();
        video.id=VideoInfo.ID;video.cid="1001";video.title="sample";video.seconds="317";
        WatchBook.record(video,25,false);
        BiliBerry app=new BiliBerry();
        Playback view=new Playback(app,2,false,video,WatchBook.position(video));
        Thread t=new Thread(view);t.setDaemon(true);t.start();
        expect("realize");expect("control:VideoControl");expect("prefetch");
        expect("display:"+VideoControl.USE_GUI_PRIMITIVE);expect("setDisplaySize");expect("setVisible");
        expect("seek:25000000");expect("start");
        check(view.keyChar('l',0,0));expect(reject?"seek:10000000":"seek:35000000");
        check(view.keyChar(' ',0,0));expect("stop");
        if(!reject){
            check(view.keyChar('J',0,0));expect("seek:25000000");
            check(view.keyChar('j',0,0));expect("seek:15000000");
        }
        check(view.keyChar(' ',0,0));expect("start");
        if(reject){
            check(WatchBook.position(video)==25);
            listener.playerUpdate(engine,PlayerListener.END_OF_MEDIA,null);
        }
        else view.cancel();
        expect("removePlayerListener");expect("close");t.join(3000);
        check(!t.isAlive() && (reject?"END":"STOP").equals(app.result));
        check(WatchBook.position(video)==(reject?0:15));
        check(MediaConnection.cancelled && events.isEmpty());
    }
    public static void main(String[] args) throws Exception {
        for(int m=0;m<2;m++) {
            for (int n=0;n<2;n++) {
                new PlaybackTest().exercise(m,n==1,false,false);
                new PlaybackTest().exercise(m,n==1,false,true);
            }
            new PlaybackTest().exercise(m,true,true,false);
        }
        new PlaybackTest().exercise(2,false,false,false);
        new PlaybackTest().exercise(2,false,false,true);
        new PlaybackTest().seeks(false);
        new PlaybackTest().seeks(true);
        System.out.println("PASS / 14 playback scenarios / 52 pauses / resume, seek, denied seek, completion and cancel");
    }
}

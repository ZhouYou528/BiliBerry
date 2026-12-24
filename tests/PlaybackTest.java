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
        check(view.labels==(mode==2?2:1) && view.videos==(unsupported?0:1));
        if(mode==2)check(MediaConnection.cancelled && app.uiTasks>=5 && app.uiTasks<30 && LogBook.read().contains("SPEED ms"));
        else check(app.uiTasks==(unsupported?1:2));
    }
    private void seeks(boolean reject) throws Exception {
        supported=true;rejectSeek=reject;
        engine=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{ Player.class },this);
        Manager.player=engine;
        VideoInfo video=new VideoInfo();
        video.id=VideoInfo.ID;video.cid="1001";video.title="sample";video.seconds="317";
        BiliBerry app=new BiliBerry();
        Playback view=new Playback(app,2,false,video,25);
        Thread t=new Thread(view);t.setDaemon(true);t.start();
        expect("realize");expect("control:VideoControl");expect("prefetch");
        expect("display:"+VideoControl.USE_GUI_PRIMITIVE);expect("setDisplaySize");expect("setVisible");
        expect("seek:25000000");expect("start");
        check(view.keyChar('l',0,0));expect(reject?"seek:10000000":"seek:35000000");
        check(view.keyChar(' ',0,0));expect("stop");
        if(!reject){
            check(view.keyChar('J',0,0));expect("seek:25000000");
            check(view.keyChar('j',0,0));expect("seek:15000000");
            PlayerBar bar=(PlayerBar)((net.rim.device.api.ui.container.MainScreen)view).bar;
            check(bar.touchEvent(new net.rim.device.api.ui.TouchEvent(320,20)));expect("seek:158000000");
            check(bar.touchEvent(new net.rim.device.api.ui.TouchEvent(260,85)));expect("seek:168000000");
            check(view.onMenu(0));check(view.onClose());
        }
        check(view.keyChar(' ',0,0));expect("start");
        if(reject){
            check(javax.microedition.rms.RecordStore.watchData==null);
            listener.playerUpdate(engine,PlayerListener.END_OF_MEDIA,null);
        }
        else view.cancel();
        expect("removePlayerListener");expect("close");t.join(3000);
        check(!t.isAlive() && (reject?"END":"STOP").equals(app.result));
        check(javax.microedition.rms.RecordStore.watchData==null);
        check(MediaConnection.cancelled && events.isEmpty());
    }
    private static void controls()throws Exception{
        check(PlayerBar.at(0,60)==0 && PlayerBar.at(640,60)==60 && PlayerBar.at(320,60)==30);
        check(PlayerBar.progress(20000,80)==250 && PlayerBar.progress(20000,0)==0);
        check(PlayerBar.progress(90000,30)==1000 && PlayerBar.clock(3611).equals("1:00:11"));
        VideoInfo v=new VideoInfo();v.seconds="1033";v.cid="99";v.title="sample";
        BiliBerry app=new BiliBerry();Playback view=new Playback(app,2,false,v);
        PlayerBar bar=new PlayerBar(app,view,v);
        net.rim.device.api.ui.Graphics g=new net.rim.device.api.ui.Graphics();
        bar.tick(1000,500,60,false);bar.paint(g);
        check(FeedTask.last==null && bar.key('D'));
        FeedTask one=FeedTask.last;check(one.page.page==1 && one.page.items.length==120);
        one.finish("第一条",1);bar.tick(1500,500,50,false);bar.overlay(g);
        check(g.draws==2 && g.opacity==153 && g.alpha==255 && g.y<90);
        int x=g.x;bar.tick(2500,550,49,false);bar.overlay(g);check(g.x<x);
        x=g.x;bar.tick(2500,550,80,true);bar.overlay(g);check(g.x==x);
        bar.key('m');bar.key('j');bar.key('N');bar.paint(g);
        bar.overlay(g);check(g.opacity==204 && g.y==61 && g.alpha==255);
        bar.key('j');bar.key('N');bar.key('j');bar.key('B');bar.key('j');bar.key('B');
        check(bar.back());PlayerPrefs saved=new PlayerPrefs();
        check(saved.mode()==1 && saved.alpha()==204 && saved.height()==180 && saved.font()==17 && saved.period()==8000);
        bar.tick(361000,550,40,false);FeedTask two=FeedTask.last;check(two.page.page==2);
        bar.tick(725000,630,30,false);FeedTask three=FeedTask.last;check(three.page.page==3 && two.cancelled);
        two.finish("stale",725);check(!bar.moving());
        three.finish("新的",725);check(bar.moving());
        bar.key('d');check(!bar.moving() && new PlayerPrefs().mode()==2);
        int old=g.draws;bar.overlay(g);check(old==g.draws);
        bar.tick(9000,10,11,false);FeedTask reload=FeedTask.last;
        bar.key('d');check(reload.cancelled && new PlayerPrefs().mode()==0);
        bar.key('d');FeedTask last=FeedTask.last;bar.close();check(last.cancelled);
        last.finish("late",9);check(!bar.moving());
        javax.microedition.rms.RecordStore.playerData=null;
        System.out.println("PASS / progress, touch seek, overlay alpha, paused text, preferences, segments and late callbacks");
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
        controls();
        System.out.println("PASS / 14 playback scenarios / 52 pauses / resume, seek, denied seek, completion and cancel");
    }
}

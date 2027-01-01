package app.biliberry;

import java.lang.reflect.*;
import java.util.concurrent.*;
import javax.microedition.media.*;
import javax.microedition.media.control.VideoControl;
import net.rim.device.api.media.control.AdvancedVideoControl;
import net.rim.device.api.ui.Field;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.TouchEvent;
import net.rim.device.api.ui.Keypad;
import net.rim.device.api.ui.container.ComponentCanvas;
import javax.microedition.rms.RecordStore;

/** Exercises the real Playback event loop against a recording player.
 * No hardware or video decoding is simulated. */
public final class PlaybackTest implements InvocationHandler {
    private final BlockingQueue<String> events=new LinkedBlockingQueue<String>();
    private boolean supported;
    private boolean displayFirst,attached;
    private PlayerListener listener;
    private Player engine;
    private volatile long time=40000;
    private boolean rejectSeek,rejectResize;
    private volatile int volume=98;
    private volatile boolean muted,noVolume;
    private int sourceWidth=640,sourceHeight=360;
    private Field videoField;
    public Object invoke(Object proxy,Method method,Object[] args) throws Exception {
        String n=method.getName();
        if ("addPlayerListener".equals(n)) { listener=(PlayerListener)args[0]; return null; }
        if ("getControl".equals(n)) {
            events.add("control:"+args[0]);
            if (!supported) return null;
            if(args[0].toString().endsWith("VolumeControl")){
                if(noVolume)return null;
                return Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{javax.microedition.media.control.VolumeControl.class},this);
            }
            return Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{ VideoControl.class },this);
        }
        if("getLevel".equals(n))return Integer.valueOf(volume);
        if("isMuted".equals(n))return Boolean.valueOf(muted);
        if("setMute".equals(n)){muted=((Boolean)args[0]).booleanValue();events.add("mute:"+muted);return null;}
        if("setLevel".equals(n)){
            volume=((Integer)args[0]).intValue();events.add("volume:"+volume);return args[0];
        }
        if ("initDisplayMode".equals(n)) {
            attached=true;events.add("display:"+args[0]); return videoField=new Field();
        }
        if ("getSourceWidth".equals(n))return sourceWidth;
        if ("getSourceHeight".equals(n))return sourceHeight;
        if ("setDisplaySize".equals(n) && rejectResize){rejectResize=false;throw new MediaException();}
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
            check(bar.touchEvent(new TouchEvent(588,46)));expect("seek:168000000");
            Graphics g=new Graphics();bar.render(g,640,480);
            check(view.touchEvent(new TouchEvent(TouchEvent.DOWN,88,380)));
            check(view.touchEvent(new TouchEvent(TouchEvent.MOVE,320,230)));
            check(view.touchEvent(new TouchEvent(TouchEvent.CLICK,320,230)));
            bar.tick(168000L,0,true);g.labels.clear();bar.render(g,640,480);
            check(g.labels.contains(PlayerBar.clock(158)) && events.isEmpty());
            check(view.touchEvent(new TouchEvent(TouchEvent.UP,639,475)));expect("seek:316000000");
            check(view.touchEvent(new TouchEvent(320,380)));
            check(bar.touchEvent(new TouchEvent(TouchEvent.DOWN,400,20)));
            check(bar.touchEvent(new TouchEvent(TouchEvent.CANCEL,-1,-1)));
            check(!bar.touchEvent(new TouchEvent(TouchEvent.UP,88,20)));
            check(bar.touchEvent(new TouchEvent(TouchEvent.DOWN,500,20)));
            check(bar.touchEvent(new TouchEvent(TouchEvent.MOVE,0,48)));
            check(bar.touchEvent(new TouchEvent(TouchEvent.UP,-1,-1)));expect("seek:0");
            check(view.onMenu(0) && app.menus==1);view.menuVisible(true);view.menuVisible(false);
        }
        check(view.keyChar(' ',0,0));expect("start");
        if(!reject){
            view.menuVisible(true);expect("stop");view.menuVisible(false);expect("start");
        }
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
    private Playback playOnline()throws Exception{
        supported=true;
        engine=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{Player.class},this);
        Manager.player=engine;
        VideoInfo v=new VideoInfo();v.seconds="301";v.cid="18";v.title="full";
        Playback view=new Playback(new BiliBerry(),2,false,v);
        playbackThread=new Thread(view);playbackThread.setDaemon(true);playbackThread.start();
        expect("realize");expect("control:VideoControl");expect("prefetch");
        expect("display:"+VideoControl.USE_GUI_PRIMITIVE);expect("setDisplaySize");expect("setVisible");expect("start");
        return view;
    }
    private Thread playbackThread;
    private void closeOnline(Playback view)throws Exception{
        view.onClose();expect("removePlayerListener");expect("close");playbackThread.join(3000);
        check(!playbackThread.isAlive() && events.isEmpty());
    }
    private void volumeKeys()throws Exception{
        Playback view=playOnline();
        check(!view.keyDown('j',0));
        check(view.keyDown(Keypad.KEY_VOLUME_UP,0));expect("control:VolumeControl");expect("volume:100");
        check(view.keyRepeat(Keypad.KEY_VOLUME_DOWN,0));expect("control:VolumeControl");expect("volume:95");
        check(view.keyChar('F',0,0));expect("setDisplaySize");
        volume=2;
        check(view.keyDown(Keypad.KEY_VOLUME_DOWN,0));expect("control:VolumeControl");expect("volume:0");
        muted=true;volume=95;
        check(view.keyDown(Keypad.KEY_VOLUME_UP,0));expect("control:VolumeControl");expect("volume:5");expect("mute:false");
        check(view.onClose());expect("setDisplaySize");
        noVolume=true;
        check(view.keyDown(Keypad.KEY_VOLUME_DOWN,0));expect("control:VolumeControl");
        expect("control:javax.microedition.media.control.VolumeControl");
        check(view.keyChar(' ',0,0));expect("stop");
        check(!view.keyDown(Keypad.KEY_VOLUME_UP,0));
        closeOnline(view);
        System.out.println("PASS / side keys, repeat, muted start, bounds, fullscreen and unavailable control");
    }
    private void enhancements()throws Exception{
        RecordStore.playerData=new byte[]{0,1,2,2,1,1,4};
        PlayerPrefs saved=new PlayerPrefs();
        check(!saved.autoplay() && saved.onVideo() && saved.alpha()==204 && saved.toggleAuto());
        check(new PlayerPrefs().autoplay() && saved.toggleAuto());
        Playback view=playOnline();
        check(view.stats().contains("640×360") && view.stats().contains("KiB/s"));
        check(view.keyChar('i',0,0) && view.infoVisible() && view.keyChar('I',0,0) && !view.infoVisible());
        check(!view.backgroundAudio() && view.keyChar('b',0,0) && view.backgroundAudio());
        expect("setVisible");check(!view.animating());view.foreground();expect("setVisible");
        check(view.animating() && view.keyChar('B',0,0) && !view.listening());
        check(view.keyRepeat('l',0));expect("seek:20000000");
        check(view.keyRepeat('l',0) && view.keyRepeat('j',0));expect("seek:0");
        check(!view.keyChar('v',0,0) && !view.keyChar('V',0,0) && !view.keyRepeat('v',0));
        check(view.stats().endsWith(" KiB"));
        check(Preferences.bind(1,'v') && view.keyChar('V',0,0));expect("seek:10000000");
        Preferences.reset();
        check(view.keyChar('s',0,0) && view.keyChar('s',0,0) && view.subtitleState().equals("关闭"));
        check(view.keyChar('a',0,0) && new PlayerPrefs().autoplay());
        closeOnline(view);
        view=playOnline();check(view.keyChar('b',0,0) && view.backgroundAudio());expect("setVisible");
        listener.playerUpdate(engine,PlayerListener.END_OF_MEDIA,null);
        expect("removePlayerListener");expect("close");playbackThread.join(3000);
        check(!playbackThread.isAlive() && !view.naturalEnd());
        RecordStore.playerData=null;
        System.out.println("PASS / unbound V, custom V seek, playback info, menu shortcuts, held seek, audio mode and settings migration");
    }
    private void fullscreen()throws Exception{
        for(int width:new int[]{640,480}){
            sourceWidth=width;sourceHeight=360;
            Playback view=playOnline();
            PlayerBar bar=(PlayerBar)((net.rim.device.api.ui.container.MainScreen)view).bar;
            Graphics g=new Graphics();
            bar.render(g,640,480);
            check(!view.keyChar('R',0,0) && !view.keyChar('r',0,0));
            check(bar.touchEvent(new TouchEvent(337,45)) && events.isEmpty());
            check(bar.touchEvent(new TouchEvent(420,45)));expect("setDisplaySize");
            bar.render(g,640,480);
            check(bar.getHeight()==0 && videoField.top==(width==640?60:0));
            check(view.pictureWidth()==640 && view.pictureHeight()==(width==640?360:480));
            check(view.keyChar(' ',0,0));expect("stop");
            check(view.keyChar('J',0,0));expect("seek:0");
            check(view.onClose());expect("setDisplaySize");
            bar.render(g,640,480);check(bar.getHeight()==120 && videoField.top==0);
            check(view.keyChar('f',0,0));expect("setDisplaySize");
            check(view.touchEvent(new TouchEvent(310,130)));expect("setDisplaySize");
            check(view.keyChar(' ',0,0));expect("start");
            rejectResize=true;
            check(view.keyChar('F',0,0));expect("setDisplaySize");
            bar.render(g,640,480);check(bar.getHeight()==120);
            check(view.keyChar('F',0,0));expect("setDisplaySize");
            rejectResize=true;
            check(view.onClose());expect("setDisplaySize");
            bar.render(g,640,480);check(bar.getHeight()==120 && videoField.top==0);
            closeOnline(view);
        }
        System.out.println("PASS / full screen, 16:9 and 4:3, tap, Back, pause, seek and resize rejection");
    }
    private void dialKey()throws Exception{
        Playback view=playOnline();
        PlayerBar bar=(PlayerBar)((net.rim.device.api.ui.container.MainScreen)view).bar;
        Graphics g=new Graphics();
        bar.render(g,640,480);
        check(view.keyDown(Keypad.KEY_SEND,0));expect("setDisplaySize");
        bar.render(g,640,480);check(bar.getHeight()==0);
        check(view.keyDown(Keypad.KEY_SEND,0));expect("setDisplaySize");
        bar.render(g,640,480);check(bar.getHeight()==120);
        check(view.keyChar('F',0,0));expect("setDisplaySize");
        check(view.keyDown(Keypad.KEY_SEND,0));expect("setDisplaySize");
        bar.render(g,640,480);check(bar.getHeight()==120);
        closeOnline(view);
        check(!view.keyDown(Keypad.KEY_SEND,0));
        System.out.println("PASS / dial key toggles full screen");
    }
    private void verticalFullscreen()throws Exception{
        sourceWidth=360;sourceHeight=640;
        Playback view=playOnline();
        PlayerBar bar=(PlayerBar)((net.rim.device.api.ui.container.MainScreen)view).bar;
        java.lang.reflect.Field field=Playback.class.getDeclaredField("surface");
        field.setAccessible(true);
        VideoSurface surface=(VideoSurface)field.get(view);
        Graphics g=new Graphics();
        check(view.pictureWidth()==202 && view.pictureHeight()==360 && videoField.left==219);
        check(bar.key('D') && bar.key('P'));
        for(int i=0;i<3;i++){
            check(view.keyChar('F',0,0));expect("setDisplaySize");
            bar.render(g,640,480);
            check(bar.getHeight()==0 && videoField.left==185 && videoField.top==0);
            check(view.pictureWidth()==270 && view.pictureHeight()==480);
            check(surface.children.size()==2 && surface.children.get(0)==videoField);
            Field layer=surface.children.get(1);
            check(layer.left==0 && layer.top==0 && layer.getWidth()==640 && layer.getHeight()==120);
            if(i==0)check(view.onClose());
            else if(i==1)check(view.touchEvent(new TouchEvent(320,240)));
            else check(view.keyChar('f',0,0));
            expect("setDisplaySize");
            bar.render(g,640,480);
            check(bar.getHeight()==120 && videoField.left==219 && videoField.top==0);
            check(surface.children.size()==2 && surface.children.get(0)==videoField);
            layer=surface.children.get(1);
            check(layer.left==0 && layer.top==0 && layer.getWidth()==640 && layer.getHeight()==90);
        }
        check(bar.key('P') && bar.key('D'));
        closeOnline(view);
        view=playOnline();check(view.keyChar('b',0,0) && view.backgroundAudio());expect("setVisible");
        listener.playerUpdate(engine,PlayerListener.END_OF_MEDIA,null);
        expect("removePlayerListener");expect("close");playbackThread.join(3000);
        check(!playbackThread.isAlive() && !view.naturalEnd());
        RecordStore.playerData=null;FeedTask.last=null;
        System.out.println("PASS / vertical video, centered native field, full-width comments, repeated F, tap and Back");
    }
    private static void clockSteps(){
        RollingClock c=new RollingClock();
        long last=-40;
        for(int t=0;t<10000;t+=40){
            // Five identical MMAPI readings per second. The old timer stopped after 350 ms.
            if(t%200==0)c.sample(t/1000*1000,t,false);
            long now=c.at(t);
            check(c.fresh(t) && now==t && now-last==40);
            last=now;
        }
        c.sample(10000,10200,false);
        check(c.at(10200)==10200 && c.at(10600)>10500 && c.at(10600)<10600);
        check(!c.fresh(11700) && c.at(11700)==c.at(19000));
        c.sample(12000,20000,false);check(c.at(20000)==12000);
        c.sample(12040,20040,true);check(c.at(24000)==12040);
        c.sample(12040,25000,false);check(c.at(25100)==12140);
        c.sample(43000,25200,false);check(c.at(25200)==43000);
        c.sample(7000,25210,false);check(c.at(25210)==7000);
        System.out.println("PASS / 250 synthetic frames, repeated MMAPI time, jitter, stall, pause and seek");
    }
    private static void earlyText()throws Exception{
        VideoInfo v=new VideoInfo();v.seconds="1100";v.cid="33";v.title="sample";
        for(int i=0;i<3;i++){
            boolean partial=i==1,wrong=i==2;
            BiliBerry app=new BiliBerry();app.playerPrefs.change(0,1);
            Playback view=new Playback(app,2,false,v);
            PlayerBar bar=new PlayerBar(app,view,v);
            Catalog text=Danmaku.playerPage(v,2);
            Item row=new Item();row.title="warm";row.second=361;
            text.live.publish(0,row);text.live.complete=!partial;
            v.preparing();v.complete(null);v.preview(text);v.take();
            FeedTask.last=null;
            bar.tick(wrong?1000L:361000L,0,false);
            java.lang.reflect.Field f=PlayerBar.class.getDeclaredField("text");f.setAccessible(true);
            LiveText overlay=(LiveText)f.get(bar);
            check(FeedTask.last==null);
            check(overlay.caption().equals(wrong?"优先缓冲视频":"warm"));
            java.lang.reflect.Field budget=Playback.class.getDeclaredField("textBudget");
            budget.setAccessible(true);budget.setInt(view,MediaBuffer.START);
            bar.tick(wrong?1200L:361200L,1,false);
            check((FeedTask.last!=null)==(partial || wrong));
            if(!wrong)check(overlay.caption().equals("warm"));
            if(partial){
                budget.setInt(view,MediaBuffer.WAIT);bar.tick(361300L,1,false);
                check(FeedTask.last.cancelled && overlay.caption().equals("warm"));
            }
            bar.close();RecordStore.playerData=null;
        }
        FeedTask.last=null;
        System.out.println("PASS / preview before any spare bytes, partial refill, no duplicate and no wrong segment");
    }
    private static void portraitText(CaptionTrack track)throws Exception{
        RecordStore.playerData=null;FeedTask.last=null;
        BiliBerry app=new BiliBerry();
        VideoInfo v=new VideoInfo();v.seconds="60";v.cid="99";
        Playback view=new Playback(app,2,false,v);
        PlayerBar bar=new PlayerBar(app,view,v);
        Field nativeField=new Field();
        VideoSurface surface=new VideoSurface(nativeField,bar);
        VideoControl control=(VideoControl)Proxy.newProxyInstance(PlaybackTest.class.getClassLoader(),
            new Class[]{VideoControl.class},(obj,method,args)->null);
        surface.fit(control,640,360,360,640);
        java.lang.reflect.Field f=Playback.class.getDeclaredField("surface");
        f.setAccessible(true);f.set(view,surface);
        f=Playback.class.getDeclaredField("textBudget");f.setAccessible(true);f.setInt(view,MediaBuffer.START);
        f=PlayerBar.class.getDeclaredField("subtitles");f.setAccessible(true);f.set(bar,track);
        bar.apply();bar.tick(1100,500,true);
        check(view.overlayWidth()==202 && surface.children.get(1).left==219);
        check(bar.key('D') && bar.key('P'));
        check(surface.children.size()==2 && view.overlayWidth()==640 && nativeField.left==219);
        FeedTask one=FeedTask.last;one.finish("弹幕",1);
        f=PlayerBar.class.getDeclaredField("text");f.setAccessible(true);
        Object text=f.get(bar);
        f=LiveText.class.getDeclaredField("previewUntil");f.setAccessible(true);f.setLong(text,0);
        Graphics g=new Graphics();
        bar.tick(1500,500,true);bar.overlay(g);
        check(g.x>421 && g.x<640 && g.labels.contains("第一句"));
        check(g.rectX==219 && g.rectWidth==202 && g.labelX==290);
        bar.tick(9500,500,true);bar.overlay(g);check(g.x>=0 && g.x<219);
        one.page.items[0].dmMode=5;
        bar.tick(1700,500,true);bar.overlay(g);check(g.x==300);
        // Subtitle height stays constant when switching between picture and footer.
        check(bar.key('P') && view.overlayWidth()==202 && surface.children.get(1).left==219);
        bar.overlay(g);check(g.rectX==0 && g.rectWidth==202 && g.labelX==71);
        bar.toggleSubtitles();check(surface.children.size()==1);
        surface.fit(control,640,360,480,360);
        check(bar.key('P') && view.overlayWidth()==480 && surface.children.get(1).left==80);
        bar.close();RecordStore.playerData=null;FeedTask.last=null;
        System.out.println("PASS / comments cross both portrait side bars, centered fixed text and captions, 4:3 unchanged");
    }
    private static void captionPaint()throws Exception{
        String data="{\"body\":[{\"from\":1,\"to\":2,\"content\":\"第一句\"},"+
            "{\"from\":3,\"to\":4,\"content\":\"第二句\"}]}";
        String response="HTTP/1.1 200 OK\r\nContent-Length: "+data.getBytes("UTF-8").length+"\r\n\r\n"+data;
        CaptionTrack track=new CaptionTrack();
        track.read(new java.io.ByteArrayInputStream(response.getBytes("UTF-8")),false);
        VideoInfo v=new VideoInfo();v.seconds="60";v.cid="99";v.title="fixture";
        for(int i=0;i<2;i++){
            BiliBerry app=new BiliBerry();Playback view=new Playback(app,2,false,v);
            PlayerBar bar=new PlayerBar(app,view,v);
            VideoSurface surface=new VideoSurface(new Field(),bar);
            java.lang.reflect.Field f=Playback.class.getDeclaredField("surface");
            f.setAccessible(true);f.set(view,surface);
            f=PlayerBar.class.getDeclaredField("subtitles");f.setAccessible(true);f.set(bar,track);
            ComponentCanvas.fail=i==1;
            try{bar.apply();}finally{ComponentCanvas.fail=false;}
            check(surface.children.size()==(i==0?2:1));
            long[] positions={1000,2000,3500,1200};
            for(int j=0;j<positions.length;j++){
                Graphics g=new Graphics();
                bar.tick(positions[j],100,j==3);
                if(i==0)bar.overlay(g);else bar.paint(g);
                check(g.alpha==255 && g.labels.contains("第一句")== (j==0 || j==3));
                check(g.labels.contains("第二句")== (j==2));
            }
            bar.toggleSubtitles();check(!bar.moving() && surface.children.size()==1);
            bar.close();
        }
        portraitText(track);
        System.out.println("PASS / timed subtitle overlay and footer fallback, gaps, forward and backward seeks, release");
    }
    private static void hotComments()throws Exception{
        RecordStore.playerData=null;FeedTask.last=null;
        VideoInfo video=new VideoInfo();video.seconds="1033";video.cid="99";video.aid="77";video.title="sample";
        BiliBerry app=new BiliBerry();Playback view=new Playback(app,2,false,video);
        java.lang.reflect.Field budget=Playback.class.getDeclaredField("textBudget");
        budget.setAccessible(true);budget.setInt(view,MediaBuffer.WAIT);
        PlayerBar bar=new PlayerBar(app,view,video);
        bar.toggleComments();bar.tick(1000,50,false);check(bar.commenting() && FeedTask.last==null);
        budget.setInt(view,MediaBuffer.START);bar.tick(2000,100,false);
        FeedTask first=FeedTask.last;
        check(first.page.duringPlayback && first.page.mode==Catalog.COMMENTS && first.page.query.equals("77"));
        budget.setInt(view,MediaBuffer.WAIT);bar.tick(2150,50,false);check(first.cancelled);
        budget.setInt(view,MediaBuffer.START);bar.tick(2300,100,false);
        FeedTask next=FeedTask.last;check(next!=first);first.finish("stale",0);
        next.page.parse("{\"code\":0,\"data\":{\"replies\":[{\"content\":{\"message\":\"甲\"}},{\"content\":{\"message\":\"乙0123456789abcdefghijklmn长评结尾\"}}]}}");
        next.owner.finish(next,next.page,false,null);
        net.rim.device.api.ui.Graphics g=new net.rim.device.api.ui.Graphics();
        bar.paint(g);check(g.labels.toString().contains("甲"));
        g.labels.clear();check(bar.key('W'));bar.paint(g);check(g.labels.toString().contains("乙"));
        g.labels.clear();check(bar.key('Q'));bar.paint(g);check(g.labels.toString().contains("甲"));
        for(int i=0;i<3 && !g.labels.toString().contains("长评结尾");i++){
            g.labels.clear();check(bar.key('Q'));bar.paint(g);
        }
        check(g.labels.toString().contains("长评结尾"));
        bar.suspend();check(!bar.commenting());
        bar.toggleComments();bar.tick(2500,100,false);bar.close();check(FeedTask.last.cancelled);
        FeedTask.last=null;
        System.out.println("PASS / on-demand hot comments, media priority, paging, stale response and lifecycle cancellation");
    }
    private static void controls()throws Exception{
        check(PlayerBar.at(0,60)==0 && PlayerBar.at(640,60)==60 && PlayerBar.at(320,60)==30);
        check(PlayerBar.progress(20000,80)==250 && PlayerBar.progress(20000,0)==0);
        check(PlayerBar.progress(90000,30)==1000 && PlayerBar.clock(3611).equals("1:00:11"));
        VideoInfo v=new VideoInfo();v.seconds="1033";v.cid="99";v.title="sample";
        BiliBerry app=new BiliBerry();Playback view=new Playback(app,2,false,v);
        java.lang.reflect.Field budget=Playback.class.getDeclaredField("textBudget");
        budget.setAccessible(true);budget.setInt(view,MediaBuffer.START);
        PlayerBar bar=new PlayerBar(app,view,v);
        net.rim.device.api.ui.Graphics g=new net.rim.device.api.ui.Graphics();
        VideoSurface surface=new VideoSurface(new Field(),bar);
        java.lang.reflect.Field f=Playback.class.getDeclaredField("surface");
        f.setAccessible(true);f.set(view,surface);
        bar.tick(1000,500,false);bar.paint(g);
        check(FeedTask.last==null && bar.key('D'));
        FeedTask one=FeedTask.last;check(one.page.page==1 && one.page.items.length==120);
        one.finish("第一条",1);
        one.page.items[0].color=0x80D9FF;
        bar.tick(1100,500,false);
        java.lang.reflect.Field liveField=PlayerBar.class.getDeclaredField("text");liveField.setAccessible(true);
        LiveText caption=(LiveText)liveField.get(bar);
        check("第一条".equals(caption.caption()) && caption.captionColor()==0x80D9FF);
        check(app.playerPrefs.mode()==2 && surface.children.size()==1);
        check(bar.touchEvent(new TouchEvent(392,84)) && app.playerPrefs.mode()==1);
        check(surface.children.size()==2 && FeedTask.last==one);
        ComponentCanvas layer=(ComponentCanvas)surface.children.get(1);
        check(layer.getWidth()==640 && layer.getHeight()==90 && layer.children.size()==1);
        layer.children.get(0).render(g,640,90);
        check(g.draws==2 && g.opacity==153 && g.alpha==255 && g.x==20);
        f=PlayerBar.class.getDeclaredField("text");f.setAccessible(true);
        Object live=f.get(bar);
        f=LiveText.class.getDeclaredField("previewUntil");f.setAccessible(true);f.setLong(live,0L);
        bar.tick(1500,500,false);bar.overlay(g);
        check(g.draws==4 && g.opacity==153 && g.alpha==255 && g.y<90 && layer.children.get(0).redraws>0);
        check(g.color==0x80D9FF && g.shadow==0x101018);
        check(app.delay<=40 && app.delay>=16 && app.scheduled==1 && app.frame!=null);
        long base=System.currentTimeMillis();
        check(((LiveText)live).frameTime(base+950)>((LiveText)live).frameTime(base+400)+450);
        int redraws=layer.children.get(0).redraws;
        app.frame();check(layer.children.get(0).redraws>redraws && layer.children.get(0).rows<layer.getHeight());
        // Refreshing the canvas must not enqueue another UI tick until this one paints.
        for(int i=0;i<20;i++){
            bar.overlay(g);check(app.frame!=null && app.delay>0 && app.delay<=40);
            app.frame();
        }
        int x=g.x;bar.tick(3500,550,false);bar.overlay(g);check(g.x<x);
        bar.tick(2500,550,true);bar.overlay(g);
        x=g.x;app.frame();bar.overlay(g);check(g.x==x && app.frame==null);
        check(((LiveText)live).frameTime(base+1000)==2500);
        check(bar.touchEvent(new TouchEvent(481,85)) && app.menus==1);
        PlayerPrefs prefs=app.playerPrefs;
        one.page.items[0].color=0;bar.overlay(g);check(g.color==0 && g.shadow==0xFFFFFF);
        prefs.change(6,1);bar.overlay(g);check(g.color==0xFFFFFF);
        prefs.change(6,1);bar.overlay(g);check(g.color==0xFF91B5 && FeedTask.last==one);
        prefs.change(2,1);prefs.change(3,1);prefs.change(4,-1);prefs.change(5,-1);
        check(prefs.save());bar.apply();
        check(surface.children.size()==2 && surface.children.get(1)!=layer && surface.children.get(1).getHeight()==180);
        PlayerPrefs saved=new PlayerPrefs();
        check(saved.color(0)==0xFF91B5);
        check(saved.mode()==1 && saved.alpha()==204 && saved.height()==180 && saved.font()==17 && saved.period()==8000);
        f.setLong(live,0L);bar.tick(2500,550,true);bar.overlay(g);check(g.opacity==204 && g.alpha==255);
        budget.setInt(view,MediaBuffer.WAIT);
        bar.tick(361000,550,false);check(FeedTask.last==one);
        budget.setInt(view,MediaBuffer.START);
        bar.tick(361000,550,false);FeedTask two=FeedTask.last;check(two.page.page==2);
        budget.setInt(view,MediaBuffer.KEEP);
        Item early=new Item();early.second=360;early.title="先到";
        two.page.live.publish(0,early);
        bar.tick(361005,550,false);check(!two.cancelled && bar.moving() && FeedTask.last==two);
        budget.setInt(view,MediaBuffer.WAIT);
        bar.tick(361010,550,false);check(two.cancelled && bar.moving());
        bar.tick(361015,550,false);check(FeedTask.last==two);
        budget.setInt(view,MediaBuffer.START);bar.tick(361020,550,false);two=FeedTask.last;
        bar.tick(725000,630,false);FeedTask three=FeedTask.last;check(three.page.page==3 && two.cancelled);
        two.finish("stale",725);check(!bar.moving());
        three.finish("新的",725);check(bar.moving());
        check(bar.touchEvent(new TouchEvent(226,83)) && surface.children.size()==1 && !bar.moving());
        saved=new PlayerPrefs();check(!saved.enabled() && saved.onVideo());
        int old=g.draws;bar.overlay(g);check(old==g.draws);
        bar.key('p');check(!new PlayerPrefs().onVideo() && !prefs.enabled() && FeedTask.last==three);
        bar.key('p');bar.key('d');check(surface.children.size()==2 && prefs.mode()==1);
        bar.key('P');check(surface.children.size()==1 && prefs.mode()==2);
        ComponentCanvas.fail=true;bar.key('P');ComponentCanvas.fail=false;
        check(prefs.mode()==2 && surface.children.size()==1 && new PlayerPrefs().mode()==2);
        bar.tick(9000,10,false);FeedTask reload=FeedTask.last;
        bar.key('d');check(reload.cancelled && new PlayerPrefs().mode()==0);
        bar.key('d');FeedTask last=FeedTask.last;bar.close();check(last.cancelled);
        last.finish("late",9);check(!bar.moving());
        for(int i=0;i<=2;i++){
            RecordStore.playerData=new byte[]{(byte)i,1,0,1,2};
            saved=new PlayerPrefs();
            check(saved.mode()==i && saved.onVideo()==(i==1) && saved.alpha()==153 && saved.period()==10000);
        }
        RecordStore.playerData=new byte[]{1,1,3,2,2,3};
        saved=new PlayerPrefs();
        check(saved.mode()==1 && saved.height()==270 && saved.period()==12000 && saved.alpha()==255 && saved.color(17)==17);
        RecordStore.playerData=null;
        System.out.println("PASS / danmaku RGB, bottom captions, shadow contrast and saved colour migration");
        System.out.println("PASS / playback toggles, canvas, fallback, pause, alpha, migration, segments and late callbacks");
    }
    private static void waitWriter(BiliBerry app)throws Exception{
        java.lang.reflect.Field field=WatchSync.class.getDeclaredField("running");
        field.setAccessible(true);
        for(int i=0;i<300;i++){
            synchronized(app.watch){if(!field.getBoolean(app.watch))return;}
            Thread.sleep(10);
        }
        throw new AssertionError("writer busy");
    }
    private static void history()throws Exception{
        BiliBerry app=new BiliBerry();
        WatchSync queue=app.watch;
        VideoInfo video=new VideoInfo();video.aid="42";video.cid="811";video.seconds="317";
        Account account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        WatchPoint guest=new WatchPoint(null,video);
        queue.begin(guest);queue.tick(guest,true,guest.sample(6000,6000,false));queue.finish(guest,true);
        WatchPoint p=new WatchPoint(account,video);
        queue.begin(p);p.seek(23000);
        queue.tick(p,true,p.sample(23000,1,false));queue.finish(p,false);
        waitWriter(app);check(FeedSocket.sent.isEmpty());
        p=new WatchPoint(account,video);queue.begin(p);
        check(p.sample(1300,1300,false)==-2);
        queue.tick(p,false,p.sample(5000,5000,false));
        check(FeedSocket.sent.isEmpty());
        FeedSocket.hold=true;
        queue.tick(p,true,p.sample(5200,5200,false));
        check("42/811/5".equals(FeedSocket.sent.poll(2,TimeUnit.SECONDS)));
        queue.busy(p);waitWriter(app);check(FeedSocket.cancelled>0 && app.reported.isEmpty());
        FeedSocket.hold=false;
        check(p.sample(31000,31000,false)==-2);
        queue.tick(p,true,p.sample(35000,35000,false));waitWriter(app);
        check("42/811/35".equals(FeedSocket.sent.poll()) && app.reported.remove()==35);
        queue.tick(p,true,p.sample(37000,37000,true));waitWriter(app);
        check("42/811/37".equals(FeedSocket.sent.poll()) && app.reported.remove()==37);
        check(p.sample(37000,39000,true)==-2);
        p.seek(9000);queue.tick(p,false,p.sample(9400,40000,false));queue.finish(p,false);waitWriter(app);
        check("42/811/9".equals(FeedSocket.sent.poll()) && app.reported.remove()==9);
        video.cid="812";p=new WatchPoint(account,video);queue.begin(p);
        FeedSocket.hold=true;queue.tick(p,true,p.sample(10000,1,false));
        check("42/812/10".equals(FeedSocket.sent.poll(2,TimeUnit.SECONDS)));
        queue.busy(p);waitWriter(app);FeedSocket.hold=false;
        queue.finish(p,true);waitWriter(app);
        check("42/812/-1".equals(FeedSocket.sent.poll()) && app.reported.remove()==-1);
        p=new WatchPoint(account,video);queue.begin(p);
        queue.tick(p,false,p.sample(43000,1000,false));queue.reset();queue.finish(p,true);
        waitWriter(app);check(FeedSocket.sent.isEmpty());
        p=new WatchPoint(account,video);queue.begin(p);
        FeedSocket.fail=true;queue.tick(p,true,p.sample(41000,41000,false));waitWriter(app);
        check("42/812/41".equals(FeedSocket.sent.poll()) && app.reported.isEmpty());
        FeedSocket.fail=false;queue.finish(p,false);waitWriter(app);
        check("42/812/41".equals(FeedSocket.sent.poll()) && app.reported.remove()==41);
        check(!LogBook.read().contains(AccountTest.session) && !LogBook.read().contains(AccountTest.key));
        p=new WatchPoint(account,video);queue.begin(p);
        queue.tick(p,false,p.sample(10000,10000,false));
        queue.tick(p,false,p.sample(40000,40000,false));queue.finish(p,false);waitWriter(app);
        check("42/812/40".equals(FeedSocket.sent.poll()) && FeedSocket.sent.isEmpty() && app.reported.remove()==40);
        check(RecordStore.watchData==null);
        System.out.println("PASS / guest, resume without play, buffer priority, pause, rewind, complete, account reset and failure");
    }
    private void authenticated(boolean finish)throws Exception{
        supported=true;
        engine=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{Player.class},this);
        Manager.player=engine;
        VideoInfo v=new VideoInfo();v.aid="42";v.cid="812";v.seconds="317";
        BiliBerry app=new BiliBerry();
        app.account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        Playback view=new Playback(app,2,false,v);
        Thread t=new Thread(view);t.setDaemon(true);t.start();
        expect("realize");expect("control:VideoControl");expect("prefetch");
        expect("display:"+VideoControl.USE_GUI_PRIMITIVE);expect("setDisplaySize");expect("setVisible");expect("start");
        check(FeedSocket.sent.isEmpty());
        listener.playerUpdate(engine,PlayerListener.BUFFERING_STARTED,null);
        time=12000000;
        view.keyChar(' ',0,0);expect("stop");
        Thread.sleep(50);check(FeedSocket.sent.isEmpty());
        listener.playerUpdate(engine,PlayerListener.BUFFERING_STOPPED,null);
        check("42/812/12".equals(FeedSocket.sent.poll(3,TimeUnit.SECONDS)));
        view.keyChar(' ',0,0);expect("start");
        time=18500000;
        if(finish)listener.playerUpdate(engine,PlayerListener.END_OF_MEDIA,null);else view.cancel();
        expect("removePlayerListener");expect("close");t.join(3000);waitWriter(app);
        check(("42/812/"+(finish?-1:18)).equals(FeedSocket.sent.poll()) && FeedSocket.sent.isEmpty());
        check(!t.isAlive() && RecordStore.watchData==null && MediaConnection.cancelled);
    }
    private void local(String base)throws Exception{
        supported=true;
        engine=(Player)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{Player.class},this);
        Manager.player=engine;
        VideoInfo v=new VideoInfo();v.cid="812";v.seconds="317";v.localPath=base+"BiliBerry/BB100.mp4";
        BiliBerry app=new BiliBerry();app.account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        Playback view=new Playback(app,2,false,v);
        Thread t=new Thread(view);t.setDaemon(true);t.start();
        expect("realize");expect("control:VideoControl");expect("prefetch");
        expect("display:"+VideoControl.USE_GUI_PRIMITIVE);expect("setDisplaySize");expect("setVisible");expect("start");
        check(Manager.mode==3);
        view.keyChar(' ',0,0);expect("stop");
        Preferences.bind(1,'r');view.keyChar('r',0,0);expect("seek:10000000");Preferences.reset();
        check(view.keyDown(Keypad.KEY_VOLUME_DOWN,0));expect("control:VolumeControl");expect("volume:93");
        PlayerBar bar=(PlayerBar)((net.rim.device.api.ui.container.MainScreen)view).bar;
        check(bar.touchEvent(new TouchEvent(TouchEvent.DOWN,100,20)));
        check(bar.touchEvent(new TouchEvent(TouchEvent.UP,320,20)));expect("seek:158000000");
        view.keyChar(' ',0,0);expect("start");view.cancel();
        expect("removePlayerListener");expect("close");t.join(3000);waitWriter(app);
        check(!t.isAlive() && FeedSocket.sent.isEmpty());
        System.out.println("PASS / offline MMAPI file route, pause, remapped seek, resume, stop without cloud history");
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
        new PlaybackTest().volumeKeys();
        new PlaybackTest().enhancements();
        new PlaybackTest().fullscreen();
        new PlaybackTest().dialKey();
        new PlaybackTest().verticalFullscreen();
        clockSteps();earlyText();captionPaint();hotComments();controls();history();
        new PlaybackTest().authenticated(true);new PlaybackTest().authenticated(false);new PlaybackTest().local("file:///SDCard/");
        new PlaybackTest().local("file:///store/home/user/");
        System.out.println("PASS / playback scenarios and repeated pauses / resume, seek, denied seek, completion and cancel");
    }
}

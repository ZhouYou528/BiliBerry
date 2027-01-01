package app.biliberry;

import java.io.InputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.control.VideoControl;
import javax.microedition.media.control.VolumeControl;
import net.rim.device.api.media.control.AdvancedVideoControl;
import net.rim.device.api.system.Display;
import net.rim.device.api.ui.Field;
import net.rim.device.api.ui.Font;
import net.rim.device.api.ui.Keypad;
import net.rim.device.api.ui.TouchEvent;
import net.rim.device.api.ui.component.LabelField;
import net.rim.device.api.ui.component.Menu;
import net.rim.device.api.ui.decor.BackgroundFactory;
import net.rim.device.api.ui.container.MainScreen;

/** A worker owns MMAPI. Only the event thread creates, adds and updates UI fields. */
final class Playback extends MainScreen implements Runnable, PlayerListener {
    final int mode;
    private final BiliBerry app;
    private final boolean nativeWindow;
    private final String route;
    private final VideoInfo online;
    private final WatchPoint point;
    private volatile boolean spare;
    private volatile int textBudget;
    private final int seconds;
    boolean animating(){return !audioOnly && !buffering && !menuOpen && !cancelled;}
    boolean canLoadText(boolean pending){
        return animating() && textBudget>=(pending?MediaBuffer.KEEP:MediaBuffer.START);
    }
    private void priority(){
        spare=false;textBudget=MediaBuffer.WAIT;
        RemoteSource source=remote;
        if(source!=null)source.stream.resetText();
        if(point!=null)app.watch.busy(point);
    }
    private LoadingPanel loadingPanel;
    private final LabelField status;
    private volatile RemoteSource remote;
    private volatile MediaConnection media;
    private volatile boolean displaying;
    private PlayerBar bar;
    private VideoSurface surface;
    private VideoControl videoControl;
    private boolean full;
    private boolean listen;
    private volatile boolean audioOnly,endedInBackground;
    private int repeatDirection,repeatCount;
    private long lastRepeat;
    private long speedStart,speedBytes;
    private volatile int speed;
    int requestedPart=-1;
    String requestedEpisode="";
    int openPage=1;
    VideoInfo movie(){return online;}
    boolean naturalEnd(){return ended && !endedInBackground && !cancelled;}
    void changeVideo(boolean album,int index){
        if(cancelled || !displaying || online==null)return;
        if(album){
            if(!online.hasAlbum() || index<0 || index>=online.album.count || index==online.albumIndex())return;
            requestedEpisode=online.album.ids[index];
        }else{
            if(index<0 || index>=online.partCount || index==online.index)return;
            requestedPart=index;
        }
        // The completion callback opens the next stream only after MMAPI has closed.
        cancel();
    }
    boolean listening(){return listen;}
    boolean backgroundAudio(){
        if(!listen || cancelled || !displaying || menuOpen || bar==null || wantPause)return false;
        audioOnly=true;
        bar.suspend();
        try{videoControl.setVisible(false);}catch(Exception ignored){}
        return true;
    }
    void foreground(){
        if(!displaying || cancelled)return;
        syncOrientation();
        if(!audioOnly)return;
        audioOnly=false;
        try{videoControl.setVisible(true);}catch(Exception ignored){}
        bar.apply();
    }
    private int lastDisplayW,lastDisplayH;
    // Follow the device rotation while a video is open: refit the native video
    // and let the controls and danmaku overlay relayout for the new screen.
    private void syncOrientation(){
        int w=Display.getWidth(),h=Display.getHeight();
        if(w==lastDisplayW && h==lastDisplayH)return;
        lastDisplayW=w;lastDisplayH=h;
        if(cancelled || !displaying || videoControl==null || surface==null)return;
        try{
            resizeVideo(full);
            if(bar!=null){bar.relayout();if(!audioOnly)bar.apply();}
        }catch(Exception e){LogBook.failure("PLAYER rotate",e);}
    }
    String stats(){
        RemoteSource s=remote;
        return sourceWidth+"×"+sourceHeight+"   ·   "+speed+" KiB/s   ·   预读 "+
            (s==null?0:s.stream.ahead())+" KiB";
    }
    boolean commenting(){return bar!=null && bar.commenting();}
    boolean infoVisible(){return bar!=null && bar.infoVisible();}
    String subtitleState(){return bar==null?"关闭":bar.subtitleState();}
    void option(char k){
        if(cancelled || !displaying || bar==null)return;
        if(full)toggleFull();
        if(k=='a'){
            boolean saved=app.playerPrefs.toggleAuto();
            bar.notifyUser((app.playerPrefs.autoplay()?"已开启连播":"已关闭连播")+(saved?"":" · 仅本次"));
        }else if(k=='b'){
            listen=!listen;bar.notifyUser(listen?"已允许本次播放切到后台听":"后台听已关闭");
        }else if(k=='i')bar.toggleInfo();
        else if(k=='c')bar.toggleComments();
        else if(k=='s')bar.toggleSubtitles();
    }
    private int sourceWidth,sourceHeight;
    private volatile boolean menuOpen;
    private volatile boolean queued,buffering;
    private int seekTo=-1;
    private int volumeDelta;
    private volatile boolean volumeUnavailable;
    private long nextUpdate,pausedAt=-1;
    private boolean usKnown;
    private final int resume;
    private int seekBy,lastSecond;
    private final Object gate = new Object();
    private volatile boolean cancelled;
    private volatile boolean wantPause, ended;
    private String asyncError;
    private String displayError;
    private volatile String stage = "OPEN";
    private long startedAt,clockCheck;
    private String timings="",waits="";

    Playback(BiliBerry app, int mode, boolean nativeWindow) {
        this(app,mode,nativeWindow,null);
    }
    Playback(BiliBerry app,int mode,boolean nativeWindow,VideoInfo online) {
        this(app,mode,nativeWindow,online,0);
    }
    Playback(BiliBerry app,int mode,boolean nativeWindow,VideoInfo online,int resume) {
        super(net.rim.device.api.ui.Manager.NO_VERTICAL_SCROLL |
              net.rim.device.api.ui.Manager.NO_HORIZONTAL_SCROLL);
        this.app = app;
        this.mode = mode;
        this.nativeWindow = nativeWindow;
        this.online=online;this.resume=resume;
        seconds=online==null?0:Integer.parseInt(online.seconds);
        point=online==null || online.localPath!=null?null:new WatchPoint(app.account,online);
        route = online!=null && online.localPath!=null?"SD":online!=null?"360p":(mode==0?"A":"B") + (nativeWindow?" / NATIVE":" / STD");
        // Keep the status label stable across pause and resume to avoid a
        // relayout while the decoder switches to a still frame.
        status = new LabelField(online==null?route+"     空格 暂停 / 继续     Back 返回":"   Back  取消并返回");
        status.setFont(Layout.font(Font.PLAIN, 20));
        status.setBackground(BackgroundFactory.createSolidBackground(Pink.FOCUS));
        setStatus(status);
        if(online!=null){loadingPanel=new LoadingPanel(online.title);add(loadingPanel);}
    }
    protected void makeMenu(Menu menu,int instance){
        super.makeMenu(menu,instance);Pink.menu(menu);
    }
    void loading(final int step,final String text){
        if(cancelled || displaying)return;
        app.invokeLater(new Runnable(){
            public void run(){if(!cancelled && !displaying)loadingPanel.update(step,text);}
        });
    }
    void buffering(final int filled,final int target){
        if(cancelled || displaying)return;
        app.invokeLater(new Runnable(){
            public void run(){if(!cancelled && !displaying)loadingPanel.buffering(filled,target);}
        });
    }
    private long readWait(){return remote==null?0:remote.stream.waitMillis();}
    void adopt(MediaConnection connection,RemoteSource source){
        media=connection;remote=source;
    }
    void begin() { new Thread(this).start(); }
    void cancel() {
        synchronized(gate) { cancelled=true; gate.notifyAll(); }
        if(bar!=null)bar.close();
        MediaConnection connection=media;
        RemoteSource source=remote;
        if(connection!=null)connection.cancel();
        if(source!=null)source.disconnect();
    }
    boolean setOverlay(int height,boolean comments){
        return surface!=null && surface.overlay(height,comments);
    }
    int overlayWidth(){return surface==null?Layout.sx(640):surface.overlayWidth();}
    int pictureWidth(){return surface==null?Layout.sx(640):surface.pictureWidth();}
    int pictureHeight(){return surface==null?Layout.sy(360):surface.pictureHeight();}
    static int videoWidth(){return Math.min(Display.getWidth(),Layout.sx(640));}
    static int videoHeight(boolean expanded,int width){
        int bar=Layout.sy(PlayerBar.NORMAL_HEIGHT);
        if(expanded)return Display.getHeight();
        if(Layout.tall())return Display.getHeight()-bar;
        return Math.min(Display.getHeight()-bar,width*9/16);
    }
    // Only resize the existing native video field. Playback and buffering continue.
    private void resizeVideo(boolean expanded) throws Exception {
        int width=videoWidth();
        int height=videoHeight(expanded,width);
        if(width<2 || height<2)throw new IllegalStateException("display size");
        surface.fit(videoControl,width,height,sourceWidth,sourceHeight);
        lastDisplayW=Display.getWidth();lastDisplayH=Display.getHeight();
    }
    void toggleFull(){
        if(!displaying || cancelled || menuOpen || bar==null || surface==null || videoControl==null)return;
        setOverlay(0,false);
        boolean next=!full;
        bar.setHidden(next);
        try{
            resizeVideo(next);
            full=next;
            LogBook.note("PLAYER VIEW "+(full?"full ":"normal ")+pictureWidth()+"x"+pictureHeight());
        }catch(Exception e){
            LogBook.failure("PLAYER resize",e);
            // A rejected resize must never trap Back in the full-screen view.
            full=false;
            bar.setHidden(false);
            try{resizeVideo(false);}catch(Exception failed){LogBook.failure("PLAYER restore size",failed);}
            bar.notifyUser("播放器无法调整画面");
        }
        bar.apply();
    }
    protected boolean touchEvent(TouchEvent e){
        if(full && e.getEvent()==TouchEvent.CLICK){toggleFull();return true;}
        // Capture at screen level so dragging outside the status field still ends the seek.
        if(!full && !menuOpen && !audioOnly && bar!=null &&
            bar.trackTouch(e,Display.getHeight()-bar.getHeight()))return true;
        return super.touchEvent(e);
    }
    void redrawOverlay(int y,int height){if(surface!=null)surface.redraw(y,height);}
    void menuVisible(boolean open){
        synchronized(gate){menuOpen=open;gate.notifyAll();}
        if(bar==null || cancelled || !displaying)return;
        if(open){bar.cancelDrag();setOverlay(0,false);}
        else bar.apply();
    }
    public boolean onMenu(int instance){
        if(bar!=null)return bar.key('m');
        return super.onMenu(instance);
    }
    void scrub(int second){
        synchronized(gate){
            if(!cancelled && displaying){seekTo=second;seekBy=0;gate.notifyAll();}
        }
    }
    protected boolean keyChar(char c, int flags, int time) {
        if(online!=null){c=Preferences.action(c);if(c==0)return true;}
        if(bar!=null && bar.key(c))return true;
        if(online!=null && (c=='j'||c=='J'||c=='l'||c=='L')){
            synchronized(gate){
                if(!cancelled && displaying){
                    seekBy=Math.max(-600,Math.min(600,seekBy+((c=='j'||c=='J')?-10:10)));
                    gate.notifyAll();
                }
            }
            return true;
        }
        if (c == ' ') {
            synchronized(gate) { wantPause=!wantPause; gate.notifyAll(); }
            return true;
        }
        return super.keyChar(c,flags,time);
    }
    private boolean sendActive(){
        return !cancelled && displaying && !menuOpen && !audioOnly && bar!=null && surface!=null && videoControl!=null;
    }
    // The handset's dial/send key doubles as the full-screen toggle while a video is playing.
    boolean sendKey(int code){
        if(Keypad.key(code)!=Keypad.KEY_SEND || !sendActive())return false;
        toggleFull();
        return true;
    }
    boolean volumeKey(int code){
        int key=Keypad.key(code);
        if(key!=Keypad.KEY_VOLUME_UP && key!=Keypad.KEY_VOLUME_DOWN)return false;
        synchronized(gate){
            if(cancelled || !displaying || volumeUnavailable)return false;
            volumeDelta=Math.max(-100,Math.min(100,volumeDelta+(key==Keypad.KEY_VOLUME_UP?5:-5)));
            gate.notifyAll();
        }
        return true;
    }
    protected boolean keyDown(int code,int time){
        return volumeKey(code) || sendKey(code) || super.keyDown(code,time);
    }
    protected boolean keyRepeat(int code, int time) {
        if(volumeKey(code))return true;
        if(Keypad.key(code)==Keypad.KEY_SEND && sendActive())return true;
        if(Keypad.key(code)==Keypad.KEY_SPACE)return true;
        char k=Preferences.action(Keypad.map(code));
        if(online!=null && (k=='j'||k=='l')){
            long now=System.currentTimeMillis();
            int sign=k=='j'?-1:1;
            if(repeatDirection!=sign || now-lastRepeat>650L){repeatCount=0;repeatDirection=sign;}
            else if(now-lastRepeat<260L)return true;
            lastRepeat=now;repeatCount++;
            int step=repeatCount<4?20:repeatCount<8?30:60;
            synchronized(gate){
                if(displaying && !cancelled && !menuOpen){
                    seekBy=Math.max(-600,Math.min(600,seekBy+sign*step));gate.notifyAll();
                }
            }
            return true;
        }
        if(online!=null && "fabidspehmc".indexOf(k)>=0)return true;
        return super.keyRepeat(code,time);
    }
    public boolean onClose() {
        if(full && displaying && !cancelled){toggleFull();return true;}
        cancel();
        app.dismiss(this);
        return true;
    }
    protected boolean onSavePrompt() { return true; }
    private void display(final VideoControl vc) throws Exception {
        app.invokeAndWait(new Runnable() {
            public void run() {
                if (cancelled) return;
                try {
                    displaying=true;
                    if(online!=null){
                        delete(loadingPanel);loadingPanel=null;
                        bar=new PlayerBar(app,Playback.this,online);
                        setStatus(bar);
                    }
                    int displayMode = nativeWindow ? AdvancedVideoControl.USE_GUI_ADVANCED :
                                                     VideoControl.USE_GUI_PRIMITIVE;
                    Field video = (Field)vc.initDisplayMode(displayMode,
                                                           "net.rim.device.api.ui.Field");
                    if (video==null) throw new IllegalStateException("no video field");
                    if(bar==null)add(video);
                    else{
                        surface=new VideoSurface(video,bar);
                        add(surface);
                        videoControl=vc;
                        try{sourceWidth=vc.getSourceWidth();sourceHeight=vc.getSourceHeight();}
                        catch(RuntimeException ignored){}
                    }
                    try{
                        if(surface!=null)resizeVideo(false);
                        else{
                            int w=Math.min(Display.getWidth(),Layout.sx(640));
                            vc.setDisplaySize(w,w*9/16);
                        }
                    }catch(Exception e){LogBook.failure(route+" SIZE",e);}
                    vc.setVisible(true);
                } catch (Throwable e) { LogBook.failure(route+" DISPLAY",e); displayError=Codes.reason(e); }
            }
        });
        if (displayError != null) throw new Exception(displayError);
    }
    public void playerUpdate(Player player, String event, Object extra) {
        synchronized(gate) {
            if (PlayerListener.END_OF_MEDIA.equals(event)){
                if(audioOnly)endedInBackground=true;
                ended=true;
            }
            else if(PlayerListener.BUFFERING_STARTED.equals(event)){buffering=true;priority();}
            else if(PlayerListener.BUFFERING_STOPPED.equals(event))buffering=false;
            else if (PlayerListener.ERROR.equals(event)) asyncError=String.valueOf(extra);
            else if (PlayerListener.DEVICE_UNAVAILABLE.equals(event)) asyncError="device unavailable";
            else if (PlayerListener.CLOSED.equals(event) && !ended) asyncError="player closed";
            gate.notifyAll();
        }
    }
    // Media time is a proxy for playback starting. It cannot prove that the
    // LCD has drawn a frame. Record startup timing only once.
    private void checkClock(Player p,long now){
        if(remote==null || waits.length()>0 || now<clockCheck)return;
        clockCheck=now+500;
        try{
            if(p.getMediaTime()>0)waits=" clock+"+(System.currentTimeMillis()-startedAt);
            else if(now-startedAt>120000L)waits=" clock ?";
        }catch(Exception unsupported){waits=" clock N/A";}
        if(waits.length()>0){
            waits+=" / "+remote.stream.delays();
            LogBook.note("SPEED ms "+timings+waits);
        }
    }
    private int second(Player player){
        try{
            long us=player.getMediaTime();
            if(us>=0)return (int)Math.min(99999999L,us/1000000L);
        }catch(RuntimeException ignored){}
        return lastSecond;
    }
    private void seekStatus(final String value){
        app.invokeLater(new Runnable(){
            public void run(){
                if(!cancelled && bar!=null)bar.notifyUser(value);
            }
        });
    }
    // All time operations stay on the player thread, including during pause.
    private boolean seek(Player player,int seconds){
        int end=Integer.parseInt(online.seconds);
        if(end<2 || remote!=null && remote.stream.getSeekType()!=javax.microedition.media.protocol.SourceStream.RANDOM_ACCESSIBLE){
            seekStatus("不支持跳转");return false;
        }
        priority();
        int target=Math.min(end-1,Math.max(0,seconds));
        try{
            long reached=player.setMediaTime(target*1000000L);
            if(reached<0){seekStatus("未能跳转");return false;}
            if(point!=null)point.seek(reached/1000L);
            lastSecond=(int)(reached/1000000L);
            seekStatus(VideoInfo.clock(lastSecond)+" / "+online.duration());
            return true;
        }catch(Exception e){
            LogBook.note("PLAYER seek unavailable / "+e.getClass().getName());
            seekStatus("未能跳转");return false;
        }
    }
    // One pending repaint at most. Never call the decoder from a paint method.
    private void update(Player p,long now,final boolean pause,boolean force){
        if(online==null || bar==null || cancelled || (!force && (queued || now<nextUpdate)))return;
        nextUpdate=now+(bar.moving() && !pause?250L:500L);
        if(!pause || pausedAt<0 || force){
            long us=-1L;
            try{us=p.getMediaTime();}catch(RuntimeException unsupported){}
            usKnown=us>=0;
            pausedAt=us<0?lastSecond*1000L:us/1000L;
            lastSecond=(int)(pausedAt/1000L);
        }
        final long ms=pausedAt;
        final int buffer=remote==null?1000:remote.stream.buffered();
        if(remote!=null){
        if(speedStart==0 || now-speedStart>=1000L || now<speedStart){
            long bytes=remote.stream.downloaded();
            speed=speedStart==0 || now<=speedStart?0:(int)Math.max(0L,(bytes-speedBytes)*1000L/(now-speedStart)/1024L);
            speedStart=now;speedBytes=bytes;
        }
        textBudget=buffering?MediaBuffer.WAIT:remote.stream.playingBudget(seconds,usKnown?ms:-1L,now,pause);
        spare=!buffering && remote.stream.spare(spare);
        app.watch.tick(point,spare && !buffering && CoverCache.room(),point.sample(ms,now,pause));
        }
        if(audioOnly)return;
        queued=true;
        app.invokeLater(new Runnable(){
            public void run(){
                try{if(!cancelled && displaying && !menuOpen && !audioOnly){
                    syncOrientation();
                    bar.buffering(buffering);bar.tick(ms,buffer,pause);
                }}
                finally{queued=false;}
            }
        });
    }
    // MMAPI calls stay on the player thread, including while paused.
    private void adjustVolume(Player p,int delta){
        if(volumeUnavailable)return;
        try{
            VolumeControl v=(VolumeControl)p.getControl("VolumeControl");
            if(v==null)v=(VolumeControl)p.getControl("javax.microedition.media.control.VolumeControl");
            if(v!=null){
                boolean muted=v.isMuted();
                int level=muted?0:v.getLevel();
                if(level>=0){
                    int target=Math.max(0,Math.min(100,level+delta));
                    if(!muted || target>0){
                        level=v.setLevel(target);
                        if(muted && level>0)v.setMute(false);
                    }
                    seekStatus("音量 "+level+"%");
                    return;
                }
            }
        }catch(Exception failed){LogBook.failure("PLAYER volume",failed);}
        volumeUnavailable=true;
        seekStatus("播放器不支持音量调节");
    }
    private void playLoop(Player p) throws Exception {
        boolean paused=false;
        long duration=seconds;
        long budget=online==null?25000L:duration==0?Long.MAX_VALUE:duration*1000L+120000L;
        long previous=System.currentTimeMillis();
        for (;;) {
            boolean next;int jump,to,volume;
            synchronized(gate) {
                if (!cancelled && !ended && asyncError==null && (wantPause || menuOpen)==paused && seekBy==0 && seekTo<0 && volumeDelta==0){
                    gate.wait(250);
                }
                if (cancelled) return;
                if (asyncError!=null) throw new Exception(asyncError);
                if (ended) return;
                next=wantPause || menuOpen;jump=seekBy;seekBy=0;to=seekTo;seekTo=-1;
                volume=volumeDelta;volumeDelta=0;
            }
            if(volume!=0)adjustVolume(p,volume);
            long now=System.currentTimeMillis();
            if(!paused && online!=null && !buffering){
                int event=Breaks.advance(now-previous,now);
                if(event==2 || event==1 && audioOnly){
                    synchronized(gate){cancelled=true;}
                    return;
                }
                if(event==1){
                    wantPause=true;next=true;
                    seekStatus("已暂停，休息一下吧");
                }
            }
            if (!paused) budget-=Math.max(0L,now-previous);
            previous=now;
            if(remote!=null && remote.stream.error()!=null)throw new Exception(remote.stream.error());
            if(!paused && !next)checkClock(p,now);
            boolean changed=paused!=next || jump!=0 || to>=0;
            if(online!=null && (jump!=0 || to>=0) && seek(p,(to>=0?to:second(p))+jump)){
                budget=Math.max(0L,duration-lastSecond)*1000L+120000L;
            }
            if (budget<=0) throw new Exception("playback timeout");
            if (paused!=next) {
                if (next) {
                    stage="PAUSE"; p.stop();
                } else {
                    stage="RESUME"; p.start();
                }
                paused=next; stage="PLAY";
            }
            update(p,now,paused,changed);
        }
    }
    private String friendly(String why){
        if(why==null)return "播放失败，请稍后重试";
        if(why.startsWith("CERT"))return "证书校验失败，请检查日期和时间";
        if(why.startsWith("API ")||why.startsWith("CDN 4"))return "当前视频不可用，未登录或地址过期";
        if(why.equals("DASH")||why.equals("FORMAT"))return "未提供 360p 单文件 MP4";
        if(why.equals("PREVIEW"))return "暂不支持试看视频";
        if(why.equals("CDN HOST"))return "暂不支持此视频服务器";
        if(why.equals("RANGE"))return "服务器不支持所需的分段读取";
        if(why.startsWith("MP4"))return "文件过大或 MP4 结构不符";
        if(why.startsWith("CDN")||why.startsWith("Wi-Fi")||why.equals("TIMEOUT"))return "连接中断，按回车重试";
        return "播放失败，请重试或换一个视频";
    }
    public void run() {
        String state="STOP", detail=online==null?"Back / interrupted":"";
        InputStream in=null;
        ProbeSource source=null;
        Player p=null;
        long start=System.currentTimeMillis();
        long url=start,buffered=start;
        long warmed=-1;
        if(point!=null)app.watch.begin(point);
        try {
            if (cancelled) return;
            LogBook.note("PLAYER "+route+" OPEN");
            if(online!=null && online.localPath!=null){
                stage="SD";loading(3,"正在打开离线视频");
                p=Manager.createPlayer(online.localPath);
            }else if(online!=null){
                if(remote==null){
                    stage="PLAYURL";
                    media=new MediaConnection(online,this);
                    if(cancelled)return;
                    int size=media.resolve();
                    url=System.currentTimeMillis();
                    if(cancelled)return;
                    remote=new RemoteSource(media,size);
                }else{
                    warmed=remote.stream.downloaded();
                    loading(1,"正在接续视频缓冲");
                }
                stage="BUFFER";
                if(cancelled)return;
                remote.connect();
                buffered=System.currentTimeMillis();
                if(cancelled)return;
                stage="CREATE";
                loading(3,"正在启动系统播放器");
                p=Manager.createPlayer(remote);
            } else if (mode==0) {
                in=Fixture.open(); stage="CREATE";
                p=Manager.createPlayer(in, Fixture.MIME);
            } else {
                source=new ProbeSource(Fixture.load()); stage="CREATE";
                p=Manager.createPlayer(source);
            }
            if (cancelled) return;
            p.addPlayerListener(this);
            long created=System.currentTimeMillis();
            long createWait=readWait();
            stage="REALIZE";p.realize();
            long realized=System.currentTimeMillis();
            long realizeWait=readWait();
            if (cancelled) return;
            stage="VIDEO";
            VideoControl vc=(VideoControl)p.getControl(nativeWindow
                ? "net.rim.device.api.media.control.AdvancedVideoControl" : "VideoControl");
            if (vc==null && nativeWindow) {
                state="N/A"; detail="Native window unavailable. Use A or B.";
                return;
            }
            if (vc==null) throw new Exception("no VideoControl");
            // Leave the progress view on screen while the player fills its
            // own buffers. Older devices may require the display first.
            boolean prefetched=false;
            long prefetch=0;
            if(online!=null){
                stage="PREFETCH";
                loading(3,"系统播放器正在预取数据");
                long before=System.currentTimeMillis();
                try{p.prefetch();prefetched=true;}
                catch(javax.microedition.media.MediaException e){LogBook.note("PLAYER prefetch after display");}
                catch(IllegalStateException e){LogBook.note("PLAYER display first");}
                prefetch=System.currentTimeMillis()-before;
                if(cancelled)return;
            }
            long beforeDisplay=System.currentTimeMillis(),beforeViewWait=readWait();
            stage="DISPLAY"; display(vc);
            long displayTime=System.currentTimeMillis()-beforeDisplay,displayWait=readWait()-beforeViewWait;
            if (cancelled) return;
            if(!prefetched){
                long before=System.currentTimeMillis();
                stage="PREFETCH";p.prefetch();
                prefetch+=System.currentTimeMillis()-before;
            }
            if (cancelled) return;
            long beforeSeek=System.currentTimeMillis(),beforeSeekWait=readWait();
            if(online!=null && resume>0)seek(p,resume);
            if(cancelled)return;
            long starting=System.currentTimeMillis();
            long startWait=readWait();
            stage="START"; p.start();
            startedAt=System.currentTimeMillis();
            long startup=startedAt-start;
            if(remote!=null){
                timings="detailTLS "+online.detailTLS+" / URL "+(url-start)+" / buffer "+(buffered-url)
                    +" (TLS "+media.firstTLS+") / create "+(created-buffered)+" / realize "+(realized-created)
                    +" / prefetch "+prefetch+" / start "+(startedAt-starting)+" / total "+startup;
                LogBook.note("OPEN "+(warmed<0?"cold":"warm "+warmed+" B")+" display "+displayTime+
                    " seek "+(starting-beforeSeek)+"ms wait create "+createWait+" realize "+(realizeWait-createWait)+
                    " prefetch "+(beforeSeekWait-realizeWait-displayWait)+" display "+displayWait+
                    " seek "+(startWait-beforeSeekWait)+" start "+(readWait()-startWait));
                checkClock(p,startedAt);
                update(p,startedAt,false,true);
                LogBook.note("MEDIA START "+startup+"ms / "+remote.stream.summary());
                LogBook.save();
            }
            stage="PLAY";playLoop(p);
            if (!cancelled) {
                state="END";
                detail=online!=null?"播放结束，按回车重播":"start "+startup+" ms / "+(source==null ? "InputStream / check picture" : source.stream.summary());
            }
        } catch (Throwable e) {
            if (!cancelled) {
                LogBook.failure("PLAYER "+route+" "+stage,e);
                state="ERR";
                detail=stage+" / "+Codes.reason(e);
                if(online!=null){
                    String why=remote==null?null:remote.stream.error();
                    if(why==null)why=e.getMessage();
                    detail=friendly(why);
                }
                if (source!=null) detail+=" / "+source.stream.summary();
            }
        } finally {
            displaying=false;
            if(point!=null && startedAt>0 && p!=null && !ended){
                int last=second(p);
                if(last>0)point.sample(last*1000L,System.currentTimeMillis(),true);
            }
            if(remote!=null){
                remote.disconnect();
                LogBook.note("MEDIA "+state+" / "+remote.stream.summary());
            }
            if(media!=null)media.cancel();
            if (p!=null) {
                try { p.removePlayerListener(this); } catch (Throwable e) { LogBook.failure(route+" LISTENER",e); }
                try { p.close(); } catch (Throwable e) { LogBook.failure(route+" CLOSE",e); }
            }
            if(online!=null && Preferences.youth())Breaks.persist();
            if(point!=null)app.watch.finish(point,startedAt>0 && "END".equals(state));
            if (in!=null) try { in.close(); } catch (Exception e) { LogBook.failure(route+" INPUT",e); }
            if (source!=null) source.disconnect();
            if(!state.equals("ERR"))LogBook.note("PLAYER "+route+" "+state+" / "+stage);
            if(timings.length()>0)LogBook.note("SPEED ms "+timings+(waits.length()==0?" clock ? / "+remote.stream.delays():waits));
            remote=null;media=null;
            LogBook.save();
            final String done=state, message=online!=null && state.equals("STOP")?"已停止，按回车播放":route+" / "+detail;
            app.invokeLater(new Runnable() {
                public void run() {
                    videoControl=null;
                    if(bar!=null)bar.close();app.finished(Playback.this,done,message);
                }
            });
        }
    }
}

package app.biliberry;

import java.io.InputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.control.VideoControl;
import net.rim.device.api.media.control.AdvancedVideoControl;
import net.rim.device.api.system.Display;
import net.rim.device.api.ui.Field;
import net.rim.device.api.ui.Font;
import net.rim.device.api.ui.Keypad;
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
    private LoadingPanel loadingPanel;
    private final LabelField status;
    private volatile RemoteSource remote;
    private volatile MediaConnection media;
    private volatile boolean displaying;
    private static final String KEYS="空格 暂停    J −10秒    L +10秒    Back 返回";
    private final int resume;
    private int seekBy,lastSecond,keepUntil;
    private long nextSave;
    private boolean playing;
    private final Object gate = new Object();
    private volatile boolean cancelled;
    private boolean wantPause, ended;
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
        route = online!=null?"360p":(mode==0?"A":"B") + (nativeWindow?" / NATIVE":" / STD");
        // Keep the status label stable across pause and resume to avoid a
        // relayout while the decoder switches to a still frame.
        status = new LabelField(online==null?route+"     Space: pause / resume     Back: stop":"   Back  取消并返回");
        status.setFont(Font.getDefault().derive(Font.PLAIN, 20));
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
    void begin() { new Thread(this).start(); }
    void cancel() {
        synchronized(gate) { cancelled=true; gate.notifyAll(); }
        MediaConnection connection=media;
        RemoteSource source=remote;
        if(connection!=null)connection.cancel();
        if(source!=null)source.disconnect();
    }
    protected boolean keyChar(char c, int flags, int time) {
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
    protected boolean keyRepeat(int code, int time) {
        if (Keypad.key(code)==Keypad.KEY_SPACE) return true;
        return super.keyRepeat(code,time);
    }
    public boolean onClose() {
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
                        status.setText("360p     "+KEYS);
                    }
                    int displayMode = nativeWindow ? AdvancedVideoControl.USE_GUI_ADVANCED :
                                                     VideoControl.USE_GUI_PRIMITIVE;
                    Field video = (Field)vc.initDisplayMode(displayMode,
                                                           "net.rim.device.api.ui.Field");
                    if (video==null) throw new IllegalStateException("no video field");
                    add(video);
                    int w=Math.min(Display.getWidth(),640);
                    try { vc.setDisplaySize(w,w*9/16); } catch (Exception e) { LogBook.failure(route+" SIZE",e); }
                    vc.setVisible(true);
                } catch (Throwable e) { LogBook.failure(route+" DISPLAY",e); displayError=Codes.reason(e); }
            }
        });
        if (displayError != null) throw new Exception(displayError);
    }
    public void playerUpdate(Player player, String event, Object extra) {
        synchronized(gate) {
            if (PlayerListener.END_OF_MEDIA.equals(event)) ended=true;
            else if (PlayerListener.ERROR.equals(event)) asyncError=String.valueOf(extra);
            else if (PlayerListener.DEVICE_UNAVAILABLE.equals(event)) asyncError="device unavailable";
            else if (PlayerListener.CLOSED.equals(event) && !ended) asyncError="player closed";
            gate.notifyAll();
        }
    }
    // Media time is a proxy for playback starting. It cannot prove that the
    // LCD has drawn a frame. Avoid polling the decoder after it starts.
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
    private void saveProgress(Player player,boolean complete){
        if(online==null || !playing)return;
        lastSecond=complete?0:second(player);
        remember(complete);
    }
    private void remember(boolean complete){
        nextSave=System.currentTimeMillis()+30000L;
        // If this decoder refused to resume, don't erase an existing position
        // just because playback restarted at zero. B explicitly resets it.
        if(!complete && lastSecond<keepUntil)return;
        keepUntil=0;
        try{WatchBook.record(online,lastSecond,complete);}
        catch(RuntimeException e){LogBook.note("WATCH progress unavailable");}
    }
    private void seekStatus(final String value){
        app.invokeLater(new Runnable(){
            public void run(){
                if(!cancelled && displaying)status.setText(value+"     "+KEYS);
            }
        });
    }
    // All time operations stay on the player thread, including during pause.
    private boolean seek(Player player,int seconds){
        int end=Integer.parseInt(online.seconds);
        if(end<2 || remote.stream.getSeekType()!=javax.microedition.media.protocol.SourceStream.RANDOM_ACCESSIBLE){
            seekStatus("不支持跳转");return false;
        }
        int target=Math.min(end-1,Math.max(0,seconds));
        try{
            long reached=player.setMediaTime(target*1000000L);
            if(reached<0){seekStatus("未能跳转");return false;}
            lastSecond=(int)(reached/1000000L);
            seekStatus(VideoInfo.clock(lastSecond)+" / "+online.duration());
            return true;
        }catch(Exception e){
            LogBook.note("PLAYER seek unavailable / "+e.getClass().getName());
            seekStatus("未能跳转");return false;
        }
    }
    private void playLoop(Player p) throws Exception {
        boolean paused=false;
        long duration=online==null?0:Long.parseLong(online.seconds);
        long budget=online==null?25000L:duration==0?Long.MAX_VALUE:duration*1000L+120000L;
        long previous=System.currentTimeMillis();
        for (;;) {
            boolean next;int jump;
            synchronized(gate) {
                if (!cancelled && !ended && asyncError==null && wantPause==paused && seekBy==0) gate.wait(250);
                if (cancelled) return;
                if (asyncError!=null) throw new Exception(asyncError);
                if (ended) return;
                next=wantPause;jump=seekBy;seekBy=0;
            }
            long now=System.currentTimeMillis();
            if (!paused) budget-=Math.max(0L,now-previous);
            previous=now;
            if(remote!=null && remote.stream.error()!=null)throw new Exception(remote.stream.error());
            if(!paused && !next)checkClock(p,now);
            if(online!=null && jump!=0 && seek(p,second(p)+jump)){
                budget=Math.max(0L,duration-lastSecond)*1000L+120000L;
                keepUntil=0;
                if(paused)remember(false);
            }
            if(online!=null && !paused && now>=nextSave)saveProgress(p,false);
            if (budget<=0) throw new Exception("playback timeout");
            if (paused!=next) {
                if (next) {
                    stage="PAUSE"; p.stop();saveProgress(p,false);
                } else {
                    stage="RESUME"; p.start();
                }
                paused=next; stage="PLAY";
            }
        }
    }
    private String friendly(String why){
        if(why==null)return "播放失败，按 L 查日志";
        if(why.startsWith("CERT"))return "证书校验失败，请检查日期和时间";
        if(why.startsWith("API ")||why.startsWith("CDN 4"))return "当前视频不可用，未登录或地址过期";
        if(why.equals("DASH")||why.equals("FORMAT"))return "未提供 360p 单文件 MP4";
        if(why.equals("PREVIEW"))return "暂不支持试看视频";
        if(why.equals("CDN HOST"))return "暂不支持此视频服务器";
        if(why.equals("RANGE"))return "服务器不支持所需的分段读取";
        if(why.startsWith("MP4"))return "文件过大或 MP4 结构不符";
        if(why.startsWith("CDN")||why.startsWith("Wi-Fi")||why.equals("TIMEOUT"))return "连接中断，按回车重试";
        return "请按 L 查看日志或换一个视频";
    }
    public void run() {
        String state="STOP", detail="Back / interrupted";
        InputStream in=null;
        ProbeSource source=null;
        Player p=null;
        long start=System.currentTimeMillis();
        long url=start,buffered=start;
        try {
            if (cancelled) return;
            LogBook.note("PLAYER "+route+" OPEN");
            if(online!=null){
                stage="PLAYURL";
                media=new MediaConnection(online,this);
                if(cancelled)return;
                int size=media.resolve();
                url=System.currentTimeMillis();
                if(cancelled)return;
                stage="BUFFER";
                remote=new RemoteSource(media,size);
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
            stage="REALIZE";p.realize();
            long realized=System.currentTimeMillis();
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
            stage="DISPLAY"; display(vc);
            if (cancelled) return;
            if(!prefetched){
                long before=System.currentTimeMillis();
                stage="PREFETCH";p.prefetch();
                prefetch+=System.currentTimeMillis()-before;
            }
            if (cancelled) return;
            if(online!=null && resume>0 && !seek(p,resume))keepUntil=resume;
            if(cancelled)return;
            long starting=System.currentTimeMillis();
            stage="START"; p.start();
            startedAt=System.currentTimeMillis();
            long startup=startedAt-start;
            playing=true;
            if(online!=null)remember(false);
            if(remote!=null){
                timings="detailTLS "+online.detailTLS+" / URL "+(url-start)+" / buffer "+(buffered-url)
                    +" (TLS "+media.firstTLS+") / create "+(created-buffered)+" / realize "+(realized-created)
                    +" / prefetch "+prefetch+" / start "+(startedAt-starting)+" / total "+startup;
                checkClock(p,startedAt);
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
                    detail=stage+" / "+friendly(why);
                }
                if (source!=null) detail+=" / "+source.stream.summary();
            }
        } finally {
            if(p!=null && playing && online!=null){
                try{saveProgress(p,ended);}catch(Throwable e){LogBook.failure("WATCH",e);}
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
            if (in!=null) try { in.close(); } catch (Exception e) { LogBook.failure(route+" INPUT",e); }
            if (source!=null) source.disconnect();
            if(!state.equals("ERR"))LogBook.note("PLAYER "+route+" "+state+" / "+stage);
            if(timings.length()>0)LogBook.note("SPEED ms "+timings+(waits.length()==0?" clock ? / "+remote.stream.delays():waits));
            remote=null;media=null;
            LogBook.save();
            final String done=state, message=online!=null && state.equals("STOP")?"已停止，按回车播放":route+" / "+detail;
            app.invokeLater(new Runnable() {
                public void run() { app.finished(Playback.this,done,message); }
            });
        }
    }
}

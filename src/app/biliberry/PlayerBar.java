package app.biliberry;

import net.rim.device.api.ui.*;

/** Only an explicit view change resizes the player. Ticks and pause leave it in place. */
final class PlayerBar extends BerryField {
    private static final int BASE=0x191922,TILE=0x2E2E3D,INK=0xFCFCFF,SOFT=0xC6C6D3,
        ACCENT=0xFF84AC,TRACK=0x40404E,READY=0xB2B2C2;
    static final int LEFT=88,RIGHT=552;
    static final int NORMAL_HEIGHT=120;
    private static final int FULL_LEFT=352,SEEK_LEFT=472;
    private boolean hidden;
    private int preview=-1;
    private long ignoreClickUntil;
    private final BiliBerry app;
    private Font regular,bold,tiny;
    private final Playback view;
    private final int duration;
    private final String title,end;
    private final PlayerPrefs prefs;
    private final LiveText text;
    private final VideoInfo video;
    private PlayerComments comments;
    private CaptionTask task;
    private CaptionTrack subtitles;
    private boolean pending,infoPanel,captionOverlay;
    private String cue="",firstLine="",lastLine="";
    private int captionAttempts;
    private long captionClock;
    private Font sub;
    protected void refreshFonts(){
        super.refreshFonts();
        regular=Layout.font(Font.PLAIN,17);
        bold=Layout.font(Font.BOLD,18);
        tiny=Layout.font(Font.PLAIN,15);
        sub=Layout.font(Font.BOLD,21);
    }
    private int second,loaded,played;
    private boolean paused,closed,waiting;
    private String note="";
    private long until;
    PlayerBar(BiliBerry app,Playback screen,VideoInfo video){
        this.app=app;this.video=video;prefs=app.playerPrefs;
        view=screen;duration=Integer.parseInt(video.seconds);
        title=video.multipart?"P"+(video.index+1)+"  "+video.partTitle():video.title;
        end=duration==0?"--:--":clock(duration);
        text=new LiveText(app,screen,video,this,prefs);
    }
    protected void layout(int width,int height){
        ensureFonts();
        setExtent(Math.min(Layout.sx(640),width),hidden?0:Math.min(Layout.sy(NORMAL_HEIGHT),height));
    }
    void relayout(){ensureFonts();updateLayout();invalidate();}
    void setHidden(boolean hide){
        if(hidden==hide)return;
        if(hide)cancelDrag();
        hidden=hide;updateLayout();invalidate();
    }
    static String clock(int s){
        if(s<3600)return VideoInfo.clock(s);
        return s/3600+":"+(s%3600<600?"0":"")+VideoInfo.clock(s%3600);
    }
    static int at(int x,int duration){
        return (int)((long)Math.max(0,Math.min(RIGHT-LEFT,x-LEFT))*duration/(RIGHT-LEFT));
    }
    static int progress(long ms,int duration){
        return duration<=0?0:(int)Math.max(0L,Math.min(1000L,ms/duration));
    }
    void tick(long ms,int buffer,boolean pause){
        if(closed)return;
        int now=(int)(ms/1000L),position=progress(ms,duration);
        boolean change=now!=second || paused!=pause || loaded!=buffer || played/3!=position/3;
        if(note.length()!=0 && System.currentTimeMillis()>=until){note="";change=true;}
        second=now;paused=pause;played=position;loaded=buffer;
        text.advance(ms,pause || waiting);
        captions(ms);
        if(comments!=null)comments.tick(app,view,video.aid,!hidden && !pending && task==null && !text.loading());
        if(infoPanel)change=true;
        if(change)refresh();
    }
    void buffering(boolean active){if(active!=waiting){waiting=active;refresh();}}
    void refresh(){
        if(!closed && !hidden)invalidate();
    }
    boolean moving(){return text.moving() || subtitles!=null;}
    void toggleInfo(){stopComments();infoPanel=!infoPanel;refresh();}
    boolean commenting(){return comments!=null;}
    private void stopComments(){if(comments!=null){comments.close();comments=null;}}
    void toggleComments(){
        if(video.localPath!=null){notifyUser("离线播放不联网");return;}
        infoPanel=false;note="";
        if(comments!=null)stopComments();
        else if(AuthData.id(video.aid))comments=new PlayerComments(this,regular);
        else notifyUser("本视频暂无评论");
        refresh();
    }
    boolean infoVisible(){return infoPanel;}
    String subtitleState(){return subtitles!=null?"已开启":pending || task!=null?"加载中":"关闭";}
    void suspend(){
        cancelDrag();
        stopComments();
        if(task!=null){task.stop();task=null;pending=true;}
        text.close();
    }
    void toggleSubtitles(){
        if(video.localPath!=null){notifyUser("离线播放不联网");return;}
        if(pending || task!=null || subtitles!=null){
            if(task!=null)task.stop();
            if(captionOverlay)view.redrawOverlay(Math.max(0,view.pictureHeight()-Layout.sy(78)),Layout.sy(78));
            task=null;pending=false;subtitles=null;cue=firstLine=lastLine="";
            apply();notifyUser("字幕已关闭");return;
        }
        pending=true;captionAttempts=0;notifyUser("正在准备字幕");
    }
    void loaded(CaptionTask who,CaptionTrack loaded,String error){
        if(closed || who!=task)return;
        task=null;
        if(error.length()>0 || loaded==null){notifyUser(error);return;}
        subtitles=loaded;apply();
        if(!captionOverlay)infoPanel=false;
        notifyUser(loaded.limited?"字幕过长，仅加载前段":captionOverlay?"字幕已开启":"字幕已在底栏开启");
    }
    boolean layers(int rows){
        captionOverlay=subtitles!=null && view.setOverlay(view.pictureHeight(),rows>0);
        return captionOverlay || view.setOverlay(rows,rows>0);
    }
    private void captions(long ms){
        captionClock=ms;
        if(task!=null && !view.canLoadText(true)){
            task.stop();task=null;pending=captionAttempts<2;
            if(!pending)notifyUser("视频缓冲中，稍后按 S 重试字幕");
        }
        if(pending && view.canLoadText(false)){
            pending=false;
            if(!CoverCache.room()){notifyUser("可用内存不足，稍后按 S 重试字幕");return;}
            captionAttempts++;
            task=new CaptionTask(app,this,video);
            try{new Thread(task).start();}
            catch(Throwable failed){task=null;notifyUser("字幕启动失败");}
        }
        if(subtitles==null)return;
        ensureFonts();
        String next=subtitles.at(ms);
        if(cue.equals(next))return;
        cue=next;
        int w=Math.max(Layout.sx(16),view.pictureWidth()-Layout.sx(36));
        int n=0;
        while(n<cue.length() && sub.getAdvance(cue.substring(0,n+1))<=w)n++;
        if(n>0 && n<cue.length() && cue.charAt(n-1)>=0xd800 && cue.charAt(n-1)<=0xdbff)n--;
        firstLine=cue.substring(0,n);lastLine=cue.substring(n);
        if(captionOverlay)view.redrawOverlay(Math.max(0,view.pictureHeight()-Layout.sy(78)),Layout.sy(78));
        refresh();
    }
    void overlay(Graphics g){
        if(closed)return;
        ensureFonts();
        text.paint(g);
        if(!captionOverlay || cue.length()==0)return;
        // Drawing happens on the video canvas in real pixels, not design pixels.
        int w=view.pictureWidth(),bottom=view.pictureHeight()-Layout.sy(10);
        // The shared canvas can span the side bars. Keep subtitles on the video.
        int left=(view.overlayWidth()-w)/2;
        int tall=Layout.sy(60),shortH=Layout.sy(33);
        int h=lastLine.length()>0?tall:shortH;
        int alpha=g.getGlobalAlpha();
        try{g.setGlobalAlpha(164);rect(g,Layout.ux(left),Layout.uy(bottom-h),Layout.ux(w),Layout.uy(h),0x101018);}
        finally{g.setGlobalAlpha(alpha);}
        pxCenter(g,firstLine,left+Layout.sx(12),bottom-h+Layout.sy(3),w-Layout.sx(24),sub,INK);
        if(h>shortH)pxCenter(g,lastLine,left+Layout.sx(12),bottom-Layout.sy(30),w-Layout.sx(24),sub,INK);
    }
    void notifyUser(String value){note=value;until=System.currentTimeMillis()+2600L;refresh();}
    void close(){
        if(closed)return;
        cancelDrag();
        closed=true;stopComments();if(task!=null)task.stop();task=null;subtitles=null;text.close();prefs.save();
    }
    void apply(){
        if(closed)return;
        text.configure();
        if(subtitles!=null){
            cue="";
            captions(captionClock);
        }
        refresh();
    }
    boolean key(char input){
        char k=Character.toLowerCase(input);
        if(k=='f'){view.toggleFull();return true;}
        if(k=='m'||k=='h'||k=='e'){
            view.openPage=k=='e' && video.multipart?2:k=='h' && video.hasAlbum()?3:1;
            app.playerSettings();return true;
        }
        if(comments!=null && (k=='q'||k=='w')){comments.move(k=='q'?-1:1);return true;}
        if("aibsc".indexOf(k)>=0){view.option(k);return true;}
        if(k!='d' && k!='p')return false;
        if(video.localPath!=null){notifyUser("离线播放不联网");return true;}
        prefs.change(k=='d'?0:1,1);
        if(!prefs.enabled())notifyUser(k=='d'?"弹幕已关闭":"下次开启弹幕时显示在"+(prefs.onVideo()?"画面":"底栏"));
        else notifyUser(prefs.onVideo()?"已切换到画面弹幕":"已切换到底栏弹幕");
        apply();
        if(!prefs.save())notifyUser("设置仅本次生效");
        return true;
    }
    protected boolean navigationClick(int status,int time){return preview>=0 || view.keyChar(' ',0,time);}
    void cancelDrag(){
        if(preview<0)return;
        preview=-1;
        ignoreClickUntil=System.currentTimeMillis()+300L;
        invalidate();
    }
    boolean trackTouch(TouchEvent e,int top){
        if(hidden || closed || duration<=1)return false;
        int type=e.getEvent();
        if(type==TouchEvent.CANCEL){
            boolean active=preview>=0;
            cancelDrag();
            return active;
        }
        if(type==TouchEvent.DOWN)ignoreClickUntil=0;
        if(preview<0){
            if(type!=TouchEvent.DOWN && type!=TouchEvent.CLICK)return false;
            if(type==TouchEvent.CLICK && System.currentTimeMillis()<ignoreClickUntil)return true;
            int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1)-top);
            if(y<0 || y>=38 || x<LEFT-12 || x>RIGHT+12)return false;
            int target=Math.min(duration-1,at(x,duration));
            if(type==TouchEvent.CLICK)view.scrub(target);
            else{preview=target;invalidate();}
            return true;
        }
        // CLICK can arrive before UP on a SurePress screen. Only UP commits the drag.
        if(type==TouchEvent.MOVE || type==TouchEvent.UP){
            int x=Layout.ux(e.getX(1));
            int target=x==-1?preview:Math.min(duration-1,at(x,duration));
            if(type==TouchEvent.UP){
                cancelDrag();
                view.scrub(target);
            }else if(preview!=target){
                preview=target;invalidate();
            }
        }
        return true;
    }
    protected boolean touchEvent(TouchEvent e){
        if(trackTouch(e,0))return true;
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
        if(hidden)return false;
        if(y<38)return true;
        if(y<63){
            if(infoPanel){toggleInfo();return true;}
            if(comments!=null){
                if(x>=550)toggleComments();else comments.move(x>=399 && x<473?-1:1);
                return true;
            }
            if(x>=SEEK_LEFT)view.keyChar(Preferences.key(x<554?'j':'l'),0,0);
            else if(x>=FULL_LEFT)key('f');
        }else if(x<164)view.keyChar(' ',0,0);
        else if(x<313)key(Preferences.button(Preferences.LEFT));
        else if(x<449)key(Preferences.button(Preferences.RIGHT));
        else if(x<540)key('m');
        else view.onClose();
        return true;
    }
    private void pill(Graphics g,int x,int y,int w,int h,int color){
        if(w<1)return;
        int r=Math.min(w,Math.min(16,h));
        fillRoundRaw(g,x,y,w,h,r,color);
    }
    private void center(Graphics g,String label,int x,int y,int w,Font f,int color){
        label=UiText.t(label);
        int start=Math.max(0,(w-adv(f,label))/2);
        text(g,label,x+start,y,w-start,f,color);
    }
    private void pxCenter(Graphics g,String label,int x,int y,int w,Font f,int color){
        label=UiText.t(label);
        int start=Math.max(0,(w-f.getAdvance(label))/2);
        pxText(g,label,x+start,y,w-start,f,color);
    }
    private void control(Graphics g,int slot,int x,int w){
        char action=Preferences.button(slot);
        String name=action=='p'?(prefs.onVideo()?"画面":"底栏"):Preferences.value(slot);
        boolean toggle=action=='d' && video.localPath==null;
        center(g,Preferences.key(action)+" "+UiText.t(name),x,77,toggle?w-48:w,regular,toggle && prefs.enabled()?ACCENT:INK);
        if(toggle){
            pill(g,x+w-45,78,36,20,prefs.enabled()?ACCENT:0x656578);
            pill(g,x+w-(prefs.enabled()?27:43),80,16,16,INK);
        }
    }
    private String message(){
        if(note.length()>0)return note;
        if(waiting && !paused)return "正在缓冲…";
        if(pending)return "视频优先缓冲，字幕等待中";
        if(!captionOverlay && cue.length()>0)return cue;
        return text.caption();
    }
    protected void paint(Graphics g){
        if(hidden)return;
        String now=clock(preview>=0?preview:second),line=message();
        rect(g,0,0,640,NORMAL_HEIGHT,BASE);
        center(g,now,2,8,84,now.length()>6?tiny:bold,INK);
        center(g,end,554,8,84,end.length()>6?tiny:regular,SOFT);
        int w=RIGHT-LEFT,px=(preview>=0?progress(preview*1000L,duration):played)*w/1000;
        pill(g,LEFT,17,w,6,TRACK);
        pill(g,LEFT,17,loaded*w/1000,6,READY);
        pill(g,LEFT,17,px,6,ACCENT);
        if(preview>=0)pill(g,LEFT+px-10,10,20,20,ACCENT);
        else pill(g,LEFT+px-7,13,14,14,ACCENT);
        boolean info=line.length()>0;
        boolean caption=note.length()==0 && !(waiting && !paused) && !pending && (captionOverlay || cue.length()==0) && text.captionColor()>=0;
        if(infoPanel)center(g,note.length()>0?note:view.stats(),8,37,624,regular,ACCENT);
        else if(comments!=null){
            rawText(g,note.length()>0?UiText.t(note):waiting && !paused?UiText.t("正在缓冲…"):!captionOverlay && cue.length()>0?cue:comments.line(),
                14,37,381,regular,INK);
            center(g,"Q 上段",399,37,74,regular,SOFT);
            center(g,"W 下段",473,37,77,regular,SOFT);
            center(g,Preferences.key('c')+" "+UiText.t("关闭"),550,37,85,regular,ACCENT);
        }else{
        rawText(g,info?(caption || !captionOverlay && cue.length()>0 && line.equals(cue)?line:UiText.t(line)):title,17,37,FULL_LEFT-24,regular,info?(caption?text.captionColor():ACCENT):INK);
        center(g,Preferences.key('f')+"/"+UiText.t("拨号")+" "+UiText.t("全屏"),FULL_LEFT,37,SEEK_LEFT-FULL_LEFT,regular,ACCENT);
        center(g,Preferences.key('j')+" −10",SEEK_LEFT,37,82,regular,SOFT);
        center(g,Preferences.key('l')+" +10",554,37,82,regular,SOFT);
        }
        pill(g,14,66,144,44,ACCENT);
        center(g,paused?"空格 继续":"空格 暂停",14,77,144,bold,BASE);
        pill(g,168,66,138,44,TILE);
        control(g,Preferences.LEFT,168,138);
        pill(g,316,66,126,44,TILE);
        control(g,Preferences.RIGHT,316,126);
        center(g,"M 菜单",450,78,90,regular,SOFT);
        center(g,"Back 返回",540,78,100,regular,SOFT);
    }
}

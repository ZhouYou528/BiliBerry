package app.biliberry;

import net.rim.device.api.ui.*;

/** Fixed 120 px below the 640x360 video. Changing text never resizes the decoder field. */
final class PlayerBar extends BerryField {
    private static final int BASE=0x191922,TILE=0x2E2E3D,INK=0xFCFCFF,SOFT=0xC6C6D3,
        ACCENT=0xFF84AC,TRACK=0x40404E,READY=0xB2B2C2;
    static final int LEFT=88,RIGHT=552;
    private final BiliBerry app;
    private final Font regular=Font.getDefault().derive(Font.PLAIN,17);
    private final Font bold=Font.getDefault().derive(Font.BOLD,18);
    private final Font tiny=Font.getDefault().derive(Font.PLAIN,15);
    private final Playback view;
    private final int duration;
    private final String title,end;
    private final PlayerPrefs prefs;
    private final LiveText text;
    private int second,loaded,played;
    private boolean paused,closed,waiting;
    private String note="";
    private long until;
    PlayerBar(BiliBerry app,Playback screen,VideoInfo video){
        this.app=app;prefs=app.playerPrefs;
        view=screen;duration=Integer.parseInt(video.seconds);
        title=video.multipart?"P"+(video.index+1)+"  "+video.partTitle():video.title;
        end=duration==0?"--:--":clock(duration);
        text=new LiveText(app,screen,video,this,prefs);
    }
    protected void layout(int width,int height){setExtent(Math.min(640,width),Math.min(120,height));}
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
        if(change)invalidate();
    }
    void buffering(boolean active){if(active!=waiting){waiting=active;invalidate();}}
    void refresh(){if(!closed)invalidate();}
    boolean moving(){return text.moving();}
    void overlay(Graphics g){if(!closed)text.paint(g);}
    void notifyUser(String value){note=value;until=System.currentTimeMillis()+2600L;invalidate();}
    void close(){
        if(closed)return;
        closed=true;text.close();prefs.save();
    }
    void apply(){
        if(closed)return;
        text.configure();
        invalidate();
    }
    boolean key(char input){
        char k=Character.toLowerCase(input);
        if(k=='m'){app.playerSettings();return true;}
        if(k!='d' && k!='p')return false;
        prefs.change(k=='d'?0:1,1);
        if(!prefs.enabled())notifyUser(k=='d'?"弹幕已关闭":"下次开启弹幕时显示在"+(prefs.onVideo()?"画面":"底栏"));
        else notifyUser(prefs.onVideo()?"已切换到画面弹幕":"已切换到底栏弹幕");
        apply();
        if(!prefs.save())notifyUser("设置仅本次生效");
        return true;
    }
    protected boolean navigationClick(int status,int time){return view.keyChar(' ',0,time);}
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=e.getX(1),y=e.getY(1);
        if(y<38){
            if(x>=LEFT-12 && x<=RIGHT+12 && duration>1)view.scrub(at(x,duration));
        }else if(y<63){
            if(x>=472)view.keyChar(x<554?'j':'l',0,0);
        }else if(x<164)view.keyChar(' ',0,0);
        else if(x<313)key('d');
        else if(x<449)key('p');
        else if(x<540)key('m');
        else view.onClose();
        return true;
    }
    private void pill(Graphics g,int x,int y,int w,int h,int color){
        if(w<1)return;
        int r=Math.min(w,Math.min(16,h));
        g.setColor(color);g.fillRoundRect(x,y,w,h,r,r);
    }
    private void center(Graphics g,String label,int x,int y,int w,Font f,int color){
        int start=Math.max(0,(w-f.getAdvance(label))/2);
        text(g,label,x+start,y,w-start,f,color);
    }
    protected void paint(Graphics g){
        rect(g,0,0,640,120,BASE);
        String now=clock(second);
        center(g,now,2,8,84,now.length()>6?tiny:bold,INK);
        center(g,end,554,8,84,end.length()>6?tiny:regular,SOFT);
        int w=RIGHT-LEFT,px=played*w/1000;
        pill(g,LEFT,17,w,6,TRACK);
        pill(g,LEFT,17,loaded*w/1000,6,READY);
        pill(g,LEFT,17,px,6,ACCENT);
        pill(g,LEFT+px-7,13,14,14,ACCENT);
        String line=note.length()>0?note:waiting && !paused?"正在缓冲…":text.caption();
        boolean info=line.length()>0;
        text(g,info?line:title,17,37,447,regular,info?ACCENT:INK);
        center(g,"J −10",472,37,82,regular,SOFT);
        center(g,"L +10",554,37,82,regular,SOFT);
        pill(g,14,66,144,44,ACCENT);
        center(g,paused?"空格 继续":"空格 暂停",14,77,144,bold,BASE);
        pill(g,168,66,138,44,TILE);
        center(g,"D 弹幕",168,77,89,regular,prefs.enabled()?ACCENT:INK);
        pill(g,258,78,36,20,prefs.enabled()?ACCENT:0x656578);
        pill(g,prefs.enabled()?276:260,80,16,16,INK);
        pill(g,316,66,126,44,TILE);
        center(g,prefs.onVideo()?"P 画面":"P 底栏",316,77,126,regular,INK);
        center(g,"M 菜单",450,78,90,regular,SOFT);
        center(g,"Back 返回",540,78,100,regular,SOFT);
    }
}

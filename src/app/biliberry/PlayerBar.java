package app.biliberry;

import net.rim.device.api.ui.*;

/** Fixed 120 px below the 640x360 video. Changing text never resizes the decoder field. */
final class PlayerBar extends BerryField {
    private static final int BASE=0x191922,TILE=0x2E2E3D,INK=0xFCFCFF,SOFT=0xC6C6D3,
        ACCENT=0xFF84AC,TRACK=0x40404E,READY=0xB2B2C2;
    static final int LEFT=88,RIGHT=552;
    private static final int[] X={12,103,241,332,443,527,632};
    private final Font regular=Font.getDefault().derive(Font.PLAIN,17);
    private final Font bold=Font.getDefault().derive(Font.BOLD,18);
    private final Font tiny=Font.getDefault().derive(Font.PLAIN,15);
    private final Playback view;
    private final int duration;
    private final String title,end;
    private final PlayerPrefs prefs=new PlayerPrefs();
    private final LiveText text;
    private int choice,second,loaded,ahead,played;
    private boolean settings,paused,closed,waiting;
    private String note="";
    private long until;
    PlayerBar(BiliBerry app,Playback screen,VideoInfo video){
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
    void tick(long ms,int buffer,int kb,boolean pause){
        if(closed)return;
        int now=(int)(ms/1000L),position=progress(ms,duration);
        boolean change=now!=second || paused!=pause || loaded!=buffer || ahead!=kb || played/3!=position/3;
        if(note.length()!=0 && System.currentTimeMillis()>=until){note="";change=true;}
        second=now;paused=pause;played=position;loaded=buffer;ahead=kb;
        text.advance(ms);
        if(change && !settings)invalidate();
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
    boolean back(){
        if(!settings)return false;
        settings=false;text.preview(false);
        if(!prefs.save())notifyUser("设置仅本次生效");
        invalidate();return true;
    }
    private void adjust(int index,int step){
        prefs.change(index,step);
        text.configure();
        if(!settings){
            if(!prefs.save())notifyUser("弹幕设置仅本次生效");
            else notifyUser("弹幕  "+prefs.label(0));
        }
        invalidate();
    }
    boolean key(char input){
        char k=Character.toLowerCase(input);
        if(k=='m'){
            if(!back()){settings=true;choice=0;text.preview(true);invalidate();}
            return true;
        }
        if(k=='d'){adjust(0,1);return true;}
        if(!settings)return false;
        if(k==27)return back();
        if(k=='j' || k=='k'){
            choice=(choice+(k=='j'?1:4))%5;invalidate();
        }else if(k=='b' || k=='n' || k==10 || k==13)adjust(choice,k=='b'?-1:1);
        else if(k==' ')return false;
        return true;
    }
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(!settings)return false;
        return key(dy==0?(dx>0?'n':'b'):dy>0?'j':'k');
    }
    protected boolean navigationClick(int status,int time){
        if(settings)adjust(choice,1);else view.keyChar(' ',0,time);
        return true;
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=e.getX(1),y=e.getY(1);
        if(settings){
            if(y<42){choice=Math.max(0,Math.min(4,x/128));invalidate();}
            else if(y>=88)back();
            else adjust(choice,x<320?-1:1);
        }else if(y<38){
            if(x>=LEFT-12 && x<=RIGHT+12 && duration>1)view.scrub(at(x,duration));
        }else if(y>=63){
            int i=0;
            while(i<5 && x>=X[i+1])i++;
            if(i==5)view.onClose();
            else view.keyChar("j ldm".charAt(i),0,0);
        }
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
    private void drawOptions(Graphics g){
        for(int i=0;i<5;i++){
            int x=i*128;
            if(choice==i)pill(g,x+7,5,114,34,TILE);
            center(g,PlayerPrefs.NAMES[i],x,10,128,bold,choice==i?ACCENT:SOFT);
        }
        pill(g,15,45,181,40,TILE);pill(g,444,45,181,40,TILE);
        center(g,"‹   B  上一个",15,53,181,bold,INK);
        center(g,prefs.label(choice),200,52,240,key,ACCENT);
        center(g,"N  下一个   ›",444,53,181,bold,INK);
        center(g,"J / K 选项     B / N 调节     空格 暂停     M / Back 完成",0,93,640,regular,SOFT);
    }
    protected void paint(Graphics g){
        rect(g,0,0,640,120,BASE);
        if(settings){drawOptions(g);return;}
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
        text(g,info?line:title,17,37,402,regular,info?ACCENT:INK);
        right(g,"360p    预读 "+ahead+" KiB",622,37,regular,SOFT);
        for(int i=0;i<6;i++){
            int x=X[i],width=X[i+1]-x-5;
            boolean play=i==1;
            String label=i==0?"J −10":play?(paused?"空格 继续":"空格 暂停"):i==2?"L +10":
                i==3?(prefs.mode()==0?"D 弹幕":prefs.mode()==1?"D 画面":"D 底栏"):i==4?"M 设置":"Back 返回";
            pill(g,x,66,width,44,play?ACCENT:TILE);
            center(g,label,x,77,width,regular,play?BASE:i==3 && prefs.mode()!=0?ACCENT:INK);
        }
    }
}

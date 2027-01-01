package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;

/** The same settings menu is available from Settings and during playback. */
final class PlayerMenu extends MainScreen {
    private final BiliBerry app;
    private final Options choices;
    PlayerMenu(BiliBerry app,PlayerPrefs prefs){this(app,prefs,null);}
    PlayerMenu(BiliBerry app,PlayerPrefs prefs,Playback playing){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;
        choices=new Options(this,prefs,playing);
        add(choices);
    }
    public boolean onClose(){
        if(!choices.back())app.closePlayerMenu(this);
        return true;
    }
    private void done(){app.closePlayerMenu(this);}
    protected boolean onSavePrompt(){return true;}
    public boolean onMenu(int instance){return onClose();}
    protected boolean keyChar(char input,int flags,int time){
        char k=Character.toLowerCase(input);
        if(k==27)return onClose();
        if(k=='m'){done();return true;}
        if(choices.page!=0)return choices.press(k);
        if(k=='j' || k=='k')choices.move(k=='j'?1:-1);
        else if(k=='b' || k=='n' || k==10 || k==13)choices.adjust(k=='b'?-1:1);
        else return super.keyChar(input,flags,time);
        return true;
    }

    protected boolean keyDown(int code,int time){
        return (choices.playing!=null && choices.playing.volumeKey(code)) || super.keyDown(code,time);
    }
    protected boolean keyRepeat(int code,int time){
        return (choices.playing!=null && choices.playing.volumeKey(code)) || super.keyRepeat(code,time);
    }
    private static final class Options extends BerryField {
        private static final int TOP=169;
        private int rowH(){return Layout.tall()?(Layout.dh()-43-14-TOP)/(PlayerPrefs.NAMES.length-2):51;}
        private int pageRows(){int r=(Layout.dh()-43-105)/47;return r<7?7:r;}
        private int toolStep(){return Layout.tall()?(Layout.dh()-43-14-110)/4:80;}
        private int toolH(){return Layout.tall()?toolStep()-14:69;}
        private final PlayerMenu menu;
        private final PlayerPrefs prefs;
        private int row=2;
        private Font sample;
        private int size,sampleRev=-1;
        private static final String KEYS="ehaisbd";
        private static final String[] LABELS={"切换分 P","视频合集","自动连播","播放信息","视频字幕","后台听","弹幕样式"};
        private static final int STYLE=LABELS.length-1;
        private final Playback playing;
        private final VideoInfo video;
        private int page,focus,index;
        Options(PlayerMenu menu,PlayerPrefs prefs,Playback active){
            this.menu=menu;this.prefs=prefs;playing=active;
            video=active==null?null:active.movie();
            if(video!=null){open(active.openPage);active.openPage=1;}
        }
        boolean back(){
            if(video==null || page==1)return false;
            open(1);return true;
        }
        private int rows(){return page==2?video.partCount:video.album.count;}
        private void open(int next){
            page=next;
            if(page==2)index=video.index;
            if(page==3)index=Math.max(0,video.albumIndex());
            invalidate();
        }
        private void pick(int i){
            if(i<0 || i>=rows())return;
            playing.changeVideo(page==3,i);
            menu.done();
        }
        private void run(int n){
            focus=n;
            if(n==0 && video.multipart)open(2);
            else if(n==1 && video.hasAlbum())open(3);
            else if(n==STYLE)open(0);
            else if(n>=2){menu.done();playing.option(KEYS.charAt(n));}
            else invalidate();
        }
        boolean press(char k){
            boolean enter=k==10 || k==13;
            if(page>1){
                if(enter)pick(index);
                else{
                    int step=k=='j'?1:k=='k'?-1:k==' '?pageRows():k=='p'?-pageRows():0;
                    index=Math.max(0,Math.min(rows()-1,index+step));invalidate();
                }
            }else if(k=='c'){menu.done();playing.option(k);}
            else if(enter)run(focus);
            else if(k=='j'||k=='k'){focus=(focus+(k=='j'?1:STYLE))%LABELS.length;invalidate();}
            else if(KEYS.indexOf(k)>=0)run(KEYS.indexOf(k));
            return true;
        }
        void move(int amount){row=Math.max(2,Math.min(PlayerPrefs.NAMES.length-1,row+amount));invalidate();}
        void adjust(int amount){prefs.change(row,amount);invalidate();}
        protected boolean navigationMovement(int dx,int dy,int status,int time){
            if(page>1)return press(dy!=0?(dy>0?'j':'k'):(dx>0?' ':'p'));
            if(page==1){
                focus=Math.max(0,Math.min(STYLE,focus+(dy!=0?(dy>0?2:-2):dx>0?1:-1)));invalidate();return true;
            }
            if(dy!=0)move(dy>0?1:-1);
            else if(dx!=0)adjust(dx>0?1:-1);
            return true;
        }
        protected boolean navigationClick(int status,int time){if(page!=0)return press((char)13);adjust(1);return true;}
        protected boolean touchEvent(TouchEvent e){
            if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
            int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
            if(y<66)menu.onClose();
            else if(page>1){
                if(y>=Layout.dh()-43)press(x<320?'p':' ');
                else if(y>=105 && y<105+pageRows()*47)pick(index/pageRows()*pageRows()+(y-105)/47);
            }else if(y>=Layout.dh()-43)menu.done();
            else if(page==1){
                if(y<110 && x>=420)return press('c');
                int step=toolStep(),ch=toolH();
                int row=(y-110)/step,first=row*2;
                if(y>=110 && first<=STYLE && (y-110)%step<ch && x>=16 && x<624){
                    if(first==STYLE)run(STYLE);
                    else if(x<314 || x>=326)run(first+(x>=326?1:0));
                }
            }
            else{
                int rh=rowH();
                if(y>=TOP && y<TOP+rh*(PlayerPrefs.NAMES.length-2)){
                    row=2+(y-TOP)/rh;
                    if(x>=335)adjust(x<429?-1:1);
                    else invalidate();
                }
            }
            return true;
        }
        private String value(int n){
            if(n==0)return video.multipart?"P"+(video.index+1)+" / "+video.partCount:"单 P";
            if(n==1)return video.hasAlbum()?video.album.count+" 集":"无合集";
            if(n==2)return prefs.autoplay()?"已开启":"关闭";
            if(n==3)return playing.infoVisible()?"已开启":"关闭";
            if(n==4)return playing.subtitleState();
            if(n==5)return playing.listening()?"本次开启":"关闭";
            return "设置";
        }
        private void tools(Graphics g){
            head(g,page==1?"播放菜单":(page==2?"切换分 P":"视频合集")+"   "+(index+1)+" / "+rows()+
                ((page==2?video.limited:video.album.limited)?"+":""));
            rawText(g,video.title,22,75,page==1?385:592,small,Pink.SECOND);
            if(page==1){
                right(g,playing.commenting()?"C  关闭热评":"C  边播看热评",612,75,small,Pink.WINE);
                int step=toolStep(),ch=toolH();
                for(int n=0;n<LABELS.length;n++){
                    int x=16+(n%2)*310,y=110+(n/2)*step,width=n==STYLE?608:298;
                    boolean off=n==0 && !video.multipart || n==1 && !video.hasAlbum();
                    card(g,x,y,width,ch,n==focus?Pink.FOCUS:Pink.WHITE,n==focus?Pink.MAIN:Pink.LINE);
                    int ty=y+(ch-27)/2;
                    text(g,KEYS.substring(n,n+1).toUpperCase(),x+15,ty,32,key,Pink.WINE);
                    text(g,LABELS[n],x+51,ty,132,key,off?0x988B94:Pink.INK);
                    right(g,value(n),x+width-17,ty+2,small,Pink.SECOND);
                }
                foot(g,"J / K 选择   回车 打开   M / Back 返回播放");return;
            }
            int pr=pageRows(),top=index/pr*pr;
            for(int i=top;i<Math.min(rows(),top+pr);i++){
                int y=105+(i-top)*47;
                if(i==index)card(g,14,y,612,45,Pink.FOCUS,Pink.MAIN);
                boolean current=page==2?i==video.index:video.album.ids[i].equals(video.id);
                text(g,(page==2?"P":"")+(i+1),26,y+10,68,key,Pink.WINE);
                rawText(g,page==2?video.nameAt(i):video.album.names[i],95,y+10,408,key,Pink.INK);
                right(g,current?"当前":page==2?video.timeAt(i):"",612,y+11,small,Pink.SECOND);
            }
            foot(g,"J / K 选择   回车 播放   P / 空格 翻页   Back 返回");
        }
        protected void paint(Graphics g){
            if(page!=0){tools(g);return;}
            head(g,"弹幕样式   ·   完成");
            card(g,16,78,608,83,0x202031,0x202031);
            if(sample==null || size!=prefs.font() || sampleRev!=Layout.revision()){
                size=prefs.font();sample=Layout.font(Font.BOLD,size);sampleRev=Layout.revision();
            }
            rect(g,33,90,4,58,0x494956);
            rect(g,33,90,4,58*prefs.height()/360,Pink.MAIN);
            int alpha=g.getGlobalAlpha();
            g.setGlobalAlpha(prefs.alpha());
            text(g,"画面弹幕预览",55,116-size/2,304,sample,prefs.color(0xFF91B5));
            g.setGlobalAlpha(alpha);
            right(g,"播放时按 "+Preferences.key('p')+" 切换位置",600,107,small,0xCCCCDD);
            int rh=rowH();
            card(g,16,TOP,608,rh*(PlayerPrefs.NAMES.length-2),Pink.WHITE,Pink.LINE);
            for(int i=2;i<PlayerPrefs.NAMES.length;i++){
                int y=TOP+rh*(i-2);
                if(i==row){
                    fillRound(g,20,y+2,600,rh-4,16,Pink.FOCUS);
                    rect(g,20,y+(rh-29)/2,4,29,Pink.MAIN);
                }else if(i>2 && i-1!=row)rect(g,38,y,560,1,Pink.LINE);
                int ty=y+(rh-31)/2;
                text(g,PlayerPrefs.NAMES[i],42,ty,158,key,i==row?Pink.WINE:Pink.INK);
                text(g,"‹",368,ty-2,32,med,Pink.WINE);
                String value=prefs.label(i);
                int x=487-adv(small,value)/2;
                text(g,value,x,ty+2,580-x,small,i==row?Pink.WINE:Pink.INK);
                text(g,"›",589,ty-2,22,med,Pink.WINE);
            }
            foot(g,"J / K 选择    B / N 调节    中键 切换    M / Back 完成");
        }
    }
}

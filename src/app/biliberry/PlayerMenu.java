package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;

/** The same settings menu is available from Home and during playback. */
final class PlayerMenu extends MainScreen {
    private final BiliBerry app;
    private final Options choices;
    PlayerMenu(BiliBerry app,PlayerPrefs prefs){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;
        choices=new Options(this,prefs);
        add(choices);
    }
    public boolean onClose(){app.closePlayerMenu(this);return true;}
    protected boolean onSavePrompt(){return true;}
    public boolean onMenu(int instance){return onClose();}
    protected boolean keyChar(char input,int flags,int time){
        char k=Character.toLowerCase(input);
        if(k==27 || k=='m')return onClose();
        if(k=='j' || k=='k')choices.move(k=='j'?1:-1);
        else if(k=='b' || k=='n' || k==10 || k==13)choices.adjust(k=='b'?-1:1);
        else return super.keyChar(input,flags,time);
        return true;
    }

    private static final class Options extends BerryField {
        private static final int TOP=169,ROW=51;
        private final PlayerMenu menu;
        private final PlayerPrefs prefs;
        private int row=2;
        private Font sample;
        private int size;
        Options(PlayerMenu menu,PlayerPrefs prefs){this.menu=menu;this.prefs=prefs;}
        void move(int amount){row=Math.max(2,Math.min(PlayerPrefs.NAMES.length-1,row+amount));invalidate();}
        void adjust(int amount){prefs.change(row,amount);invalidate();}
        protected boolean navigationMovement(int dx,int dy,int status,int time){
            if(dy!=0)move(dy>0?1:-1);
            else if(dx!=0)adjust(dx>0?1:-1);
            return true;
        }
        protected boolean navigationClick(int status,int time){adjust(1);return true;}
        protected boolean touchEvent(TouchEvent e){
            if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
            int x=e.getX(1),y=e.getY(1);
            if(y<66 || y>=437)menu.onClose();
            else if(y>=TOP && y<TOP+ROW*(PlayerPrefs.NAMES.length-2)){
                row=2+(y-TOP)/ROW;
                if(x>=335)adjust(x<429?-1:1);
                else invalidate();
            }
            return true;
        }
        protected void paint(Graphics g){
            head(g,"弹幕样式   ·   完成");
            card(g,16,78,608,83,0x202031,0x202031);
            if(sample==null || size!=prefs.font()){
                size=prefs.font();sample=Font.getDefault().derive(Font.BOLD,size);
            }
            rect(g,33,90,4,58,0x494956);
            rect(g,33,90,4,58*prefs.height()/360,Pink.MAIN);
            int alpha=g.getGlobalAlpha();
            g.setGlobalAlpha(prefs.alpha());
            text(g,"画面弹幕预览",55,116-size/2,304,sample,prefs.color(0xFF91B5));
            g.setGlobalAlpha(alpha);
            right(g,"播放时按 P 切换位置",600,107,small,0xCCCCDD);
            card(g,16,TOP,608,ROW*(PlayerPrefs.NAMES.length-2),Pink.WHITE,Pink.LINE);
            for(int i=2;i<PlayerPrefs.NAMES.length;i++){
                int y=TOP+ROW*(i-2);
                if(i==row){
                    g.setColor(Pink.FOCUS);g.fillRoundRect(20,y+2,600,ROW-4,16,16);
                    rect(g,20,y+11,4,29,Pink.MAIN);
                }else if(i>2 && i-1!=row)rect(g,38,y,560,1,Pink.LINE);
                text(g,PlayerPrefs.NAMES[i],42,y+10,158,key,i==row?Pink.WINE:Pink.INK);
                text(g,"‹",368,y+8,32,med,Pink.WINE);
                String value=prefs.label(i);
                int x=487-small.getAdvance(value)/2;
                text(g,value,x,y+12,580-x,small,i==row?Pink.WINE:Pink.INK);
                text(g,"›",589,y+8,22,med,Pink.WINE);
            }
            foot(g,"J / K 选择    B / N 调节    中键 切换    M / Back 完成");
        }
    }
}

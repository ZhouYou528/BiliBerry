package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.Menu;
import net.rim.device.api.ui.decor.BackgroundFactory;
import net.rim.device.api.system.Display;

final class Pink {
    static final int MAIN=0xFB7299, ACCENT=0xFF6699, INK=0x3F1D30, WINE=0x9B1E50,
                     SECOND=0x785963, BASE=0xFFF6F9, FOCUS=0xFFDFE9, LINE=0xF5D9E3, WHITE=0xFFFFFF;
    static void menu(Menu menu){
        menu.setBackground(BackgroundFactory.createSolidBackground(BASE));
        menu.setCaretBackground(BackgroundFactory.createSolidBackground(0xC83368));
    }
}
abstract class BerryField extends Field {
    final Font big=Font.getDefault().derive(Font.BOLD,32);
    final Font med=Font.getDefault().derive(Font.BOLD,24);
    final Font small=Font.getDefault().derive(Font.PLAIN,19);
    final Font key=Font.getDefault().derive(Font.BOLD,21);
    BerryField(){super(Field.FOCUSABLE);}
    protected void layout(int w,int h){setExtent(Math.min(w,Display.getWidth()),Math.min(h,Display.getHeight()));}
    protected void drawFocus(Graphics g,boolean on){}
    void text(Graphics g,String s,int x,int y,int width,Font f,int color){
        g.setFont(f);g.setColor(color);g.drawText(s,x,y,DrawStyle.ELLIPSIS,width);
    }
    void right(Graphics g,String s,int x,int y,Font f,int color){
        int w=f.getAdvance(s);text(g,s,x-w,y,w+2,f,color);
    }
    void rect(Graphics g,int x,int y,int w,int h,int color){
        g.setColor(color);g.fillRect(x,y,w,h);
    }
    void card(Graphics g,int x,int y,int w,int h,int fill,int border){
        g.setColor(fill);g.fillRoundRect(x,y,w,h,18,18);
        g.setColor(border);g.drawRoundRect(x,y,w-1,h-1,18,18);
    }
    void head(Graphics g,String caption){
        int w=getWidth();rect(g,0,0,w,getHeight(),Pink.BASE);rect(g,0,0,w,66,Pink.MAIN);
        g.setColor(Pink.WHITE);
        for(int j=0;j<4;j++){
            g.drawLine(32+j,13,40+j,22);g.drawLine(58+j,13,50+j,22);
        }
        g.fillRoundRect(22,21,49,32,11,11);
        g.setColor(Pink.MAIN);g.fillRoundRect(27,26,39,22,7,7);
        for(int i=0;i<9;i++)rect(g,43+i,31+i/2,1,12-i,Pink.WHITE);
        text(g,"BiliBerry",85,14,235,big,Pink.INK);
        right(g,caption,w-23,21,key,Pink.INK);
    }
    private Font compact;
    void foot(Graphics g,String hint){
        int y=getHeight()-43;
        Font font=small;
        if(font.getAdvance(hint)>getWidth()-38){
            if(compact==null)compact=Font.getDefault().derive(Font.PLAIN,16);
            font=compact;
        }
        rect(g,0,y,getWidth(),43,Pink.FOCUS);
        text(g,hint,20,y+10,getWidth()-38,font,Pink.WINE);
    }
}

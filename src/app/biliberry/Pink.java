package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.Menu;
import net.rim.device.api.ui.decor.BackgroundFactory;
import net.rim.device.api.system.Display;
import net.rim.device.api.system.Bitmap;

final class Pink {
    static final int MAIN=0xFB7299, ACCENT=0xFF6699, INK=0x3F1D30, WINE=0x9B1E50,
                     SECOND=0x785963, BASE=0xFFF6F9, FOCUS=0xFFDFE9, LINE=0xF5D9E3, WHITE=0xFFFFFF;
    // Text on solid pink stays dark, even when normal surface text switches to white.
    static final int ON_PINK=0x3F1D31, WASH=0xFFF1F5;
    static boolean dark(){return Preferences.get(Preferences.THEME)!=0;}
    static int tone(int c){
        if(!dark())return c;
        switch(c){
            case WHITE:return 0x22212B;
            case BASE:return 0x16161E;
            case FOCUS:case WASH:return 0x49303E;
            case 0xF7EDF2:case 0xF8E8EF:case 0xF5F5F8:case 0xF2F2F6:return 0x302C39;
            case LINE:case 0xECECF0:case 0xEEEAF0:return 0x443747;
            case INK:case 0x24232B:case 0x24232C:case 0x2F202B:case 0x433A45:case 0x514C59:return 0xF9F4FA;
            case SECOND:case 0x696774:case 0x766D77:return 0xC4B7C5;
            case WINE:case 0xB82B5D:case 0xDD3769:return 0xFF94B5;
            default:return c;
        }
    }
    static void menu(Menu menu){
        menu.setBackground(BackgroundFactory.createSolidBackground(BASE));
        menu.setCaretBackground(BackgroundFactory.createSolidBackground(0xC83368));
    }
}
abstract class BerryField extends Field {
    Font big,med,small,key;
    private Font compact;
    private int fontRevision=-1;
    BerryField(){super(Field.FOCUSABLE);ensureFonts();}
    // Fonts depend on the current screen; refresh after rotation before measuring.
    final void ensureFonts(){
        int r=Layout.revision();
        if(r==fontRevision)return;
        fontRevision=r;
        big=Layout.font(Font.BOLD,32);
        med=Layout.font(Font.BOLD,24);
        small=Layout.font(Font.PLAIN,19);
        key=Layout.font(Font.BOLD,21);
        compact=null;
        refreshFonts();
    }
    protected void refreshFonts(){}
    protected void layout(int w,int h){
        ensureFonts();
        setExtent(Math.min(w,Display.getWidth()),Math.min(h,Display.getHeight()));
    }
    protected void drawFocus(Graphics g,boolean on){}
    // Font advances are measured on screen; convert them back to design pixels.
    int adv(Font f,String s){return Layout.ux(f.getAdvance(s));}
    void text(Graphics g,String s,int x,int y,int width,Font f,int color){
        rawText(g,UiText.t(s),x,y,width,f,color);
    }
    void rawText(Graphics g,String s,int x,int y,int width,Font f,int color){
        ensureFonts();
        g.setFont(f);g.setColor(color==Pink.WHITE?color:Pink.tone(color));
        g.drawText(s,Layout.sx(x),Layout.sy(y),DrawStyle.ELLIPSIS,Math.max(0,Layout.sx(width)));
    }
    void pxText(Graphics g,String s,int x,int y,int width,Font f,int color){
        ensureFonts();
        g.setFont(f);g.setColor(color==Pink.WHITE?color:Pink.tone(color));
        g.drawText(s,x,y,DrawStyle.ELLIPSIS,Math.max(0,width));
    }
    void right(Graphics g,String s,int x,int y,Font f,int color){
        ensureFonts();
        s=UiText.t(s);int w=f.getAdvance(s);
        g.setFont(f);g.setColor(color==Pink.WHITE?color:Pink.tone(color));
        g.drawText(s,Layout.sx(x)-w,Layout.sy(y),DrawStyle.ELLIPSIS,w+2);
    }
    void pxRight(Graphics g,String s,int x,int y,Font f,int color){
        ensureFonts();
        s=UiText.t(s);int w=f.getAdvance(s);
        g.setFont(f);g.setColor(color==Pink.WHITE?color:Pink.tone(color));
        g.drawText(s,x-w,y,DrawStyle.ELLIPSIS,w+2);
    }
    void rect(Graphics g,int x,int y,int w,int h,int color){
        Layout.fillRect(g,x,y,w,h,Pink.tone(color));
    }
    void fillRound(Graphics g,int x,int y,int w,int h,int r,int color){
        Layout.fillRound(g,x,y,w,h,r,Pink.tone(color));
    }
    void fillRoundRaw(Graphics g,int x,int y,int w,int h,int r,int rgb){
        Layout.fillRound(g,x,y,w,h,r,rgb);
    }
    void strokeRound(Graphics g,int x,int y,int w,int h,int r,int color){
        Layout.strokeRound(g,x,y,w,h,r,Pink.tone(color));
    }
    void line(Graphics g,int x1,int y1,int x2,int y2,int color){
        Layout.line(g,x1,y1,x2,y2,Pink.tone(color));
    }
    // Bitmaps keep their aspect ratio; in a stretched portrait layout they are centred in their box.
    void image(Graphics g,int x,int y,int w,int h,Bitmap bitmap){
        if(bitmap==null || w<=0 || h<=0)return;
        if(!Layout.scaled()){g.drawBitmap(x,y,w,h,bitmap,0,0);return;}
        int dw=Layout.px(w),dh=Layout.px(h);
        if(dw<1)dw=1;if(dh<1)dh=1;
        int dx=Layout.sx(x)+(Layout.sx(w)-dw)/2,dy=Layout.sy(y)+(Layout.sy(h)-dh)/2;
        Bitmap scaled=Layout.scaled(bitmap,dw,dh);
        if(scaled!=null)g.drawBitmap(dx,dy,dw,dh,scaled,0,0);
    }
    void card(Graphics g,int x,int y,int w,int h,int fill,int border){
        fillRound(g,x,y,w,h,18,fill);
        strokeRound(g,x,y,w-1,h-1,18,border);
    }
    void head(Graphics g,String caption){
        ensureFonts();
        boolean onPink=!Pink.dark();
        rect(g,0,0,Layout.W,Layout.dh(),Pink.BASE);
        rect(g,0,0,Layout.W,66,onPink?Pink.MAIN:Pink.WHITE);
        text(g,caption,20,21,Layout.W-40,key,onPink?Pink.ON_PINK:Pink.SECOND);
    }
    void foot(Graphics g,String hint){
        ensureFonts();
        int y=Layout.dh()-43;
        Font font=small;
        hint=UiText.t(hint);
        if(font.getAdvance(hint)>Layout.sx(Layout.W-38)){
            if(compact==null)compact=Layout.font(Font.PLAIN,16);
            font=compact;
        }
        rect(g,0,y,Layout.W,43,Pink.FOCUS);
        text(g,hint,20,y+10,Layout.W-38,font,Pink.WINE);
    }
}

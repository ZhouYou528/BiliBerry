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
    private static final int TV_LEFT=20, TV_WIDTH=43, BRAND_GAP=15, BRAND_TOP=19;
    private static final int MARK_WIDTH=131, MARK_HEIGHT=33;
    private static final Bitmap WORDMARK=loadWordmark();
    // White, pink and dark headers share one bitmap. Select a row even after a live theme switch.
    private static Bitmap loadWordmark(){
        try{
            Bitmap mark=Bitmap.getBitmapResource("wordmark.png");
            if(mark!=null && mark.getWidth()==MARK_WIDTH && mark.getHeight()==3*MARK_HEIGHT)return mark;
        }catch(RuntimeException ignored){}catch(OutOfMemoryError low){}
        return null;
    }
    final Font big=Font.getDefault().derive(Font.BOLD,32);
    final Font med=Font.getDefault().derive(Font.BOLD,24);
    final Font small=Font.getDefault().derive(Font.PLAIN,19);
    final Font key=Font.getDefault().derive(Font.BOLD,21);
    BerryField(){super(Field.FOCUSABLE);}
    protected void layout(int w,int h){setExtent(Math.min(w,Display.getWidth()),Math.min(h,Display.getHeight()));}
    protected void drawFocus(Graphics g,boolean on){}
    void text(Graphics g,String s,int x,int y,int width,Font f,int color){
        rawText(g,UiText.t(s),x,y,width,f,color);
    }
    void rawText(Graphics g,String s,int x,int y,int width,Font f,int color){
        g.setFont(f);g.setColor(color==Pink.WHITE?color:Pink.tone(color));g.drawText(s,x,y,DrawStyle.ELLIPSIS,width);
    }
    void right(Graphics g,String s,int x,int y,Font f,int color){
        s=UiText.t(s);int w=f.getAdvance(s);text(g,s,x-w,y,w+2,f,color);
    }
    void rect(Graphics g,int x,int y,int w,int h,int color){
        g.setColor(Pink.tone(color));g.fillRect(x,y,w,h);
    }
    void card(Graphics g,int x,int y,int w,int h,int fill,int border){
        g.setColor(Pink.tone(fill));g.fillRoundRect(x,y,w,h,18,18);
        g.setColor(Pink.tone(border));g.drawRoundRect(x,y,w-1,h-1,18,18);
    }
    final void drawBrand(Graphics g,boolean onPink){
        int x=TV_LEFT, foreground=onPink?Pink.WHITE:Pink.MAIN;
        g.setColor(foreground);
        g.fillRoundRect(x,19,TV_WIDTH,31,12,12);
        for(int j=0;j<4;j++){
            g.drawLine(x+7+j,12,x+14+j,20);
            g.drawLine(x+32+j,12,x+25+j,20);
        }
        g.setColor(onPink?Pink.MAIN:Pink.tone(Pink.WHITE));
        g.fillRoundRect(x+5,24,TV_WIDTH-10,21,7,7);
        g.setColor(foreground);
        for(int i=0;i<10;i++)g.fillRect(x+18+i,29+i/2,1,11-2*(i/2));
        int left=x+TV_WIDTH+BRAND_GAP;
        int row=onPink?1:Pink.dark()?2:0;
        if(WORDMARK!=null)g.drawBitmap(left,BRAND_TOP,MARK_WIDTH,MARK_HEIGHT,WORDMARK,0,row*MARK_HEIGHT);
        else text(g,"BiliBerry",left,BRAND_TOP,MARK_WIDTH,med,onPink?Pink.INK:Pink.dark()?Pink.MAIN:0xEA4078);
    }
    void head(Graphics g,String caption){
        int w=getWidth();
        boolean onPink=!Pink.dark();
        rect(g,0,0,w,getHeight(),Pink.BASE);
        rect(g,0,0,w,66,onPink?Pink.MAIN:Pink.WHITE);
        drawBrand(g,onPink);
        right(g,caption,w-23,21,key,onPink?Pink.ON_PINK:Pink.SECOND);
    }
    private Font compact;
    void foot(Graphics g,String hint){
        int y=getHeight()-43;
        Font font=small;
        hint=UiText.t(hint);
        if(font.getAdvance(hint)>getWidth()-38){
            if(compact==null)compact=Font.getDefault().derive(Font.PLAIN,16);
            font=compact;
        }
        rect(g,0,y,getWidth(),43,Pink.FOCUS);
        text(g,hint,20,y+10,getWidth()-38,font,Pink.WINE);
    }
}

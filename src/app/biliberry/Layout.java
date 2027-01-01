package app.biliberry;

import java.util.Hashtable;
import net.rim.device.api.system.Bitmap;
import net.rim.device.api.system.Display;
import net.rim.device.api.ui.Font;
import net.rim.device.api.ui.Graphics;

/**
 * Every panel is laid out on a 640-wide design canvas. Display size is read
 * live so rotation (9790 480x360 <-> 360x480, 9810 480x640 <-> 640x480)
 * reflows the same design. Landscape uses a 640x480 design canvas; portrait
 * uses a 640 x dh() canvas (640x853 for 3:4 screens) with the same uniform
 * scale, so panels can fill the taller screen with more rows instead of
 * stretching one landscape page.
 */
final class Layout {
    static final int W=640,H=480;
    private static int lastW=-1,lastH=-1,revision=1;
    private Layout(){}
    private static int positive(int v,int fallback){return v>0?v:fallback;}
    static int sw(){return positive(Display.getWidth(),W);}
    static int sh(){return positive(Display.getHeight(),H);}
    static boolean portrait(){int w=sw(),h=sh();return h>w;}
    // Design height: 480 in landscape, ~853 in portrait for 3:4 screens.
    static int dh(){
        int w=sw(),h=sh();
        if(h<=w)return H;
        int d=(int)(((long)h*W+w/2)/w);
        return d<H?H:d;
    }
    static boolean scaled(){int w=sw(),h=sh();return w!=W || h!=H;}
    // 480x360 class landscape screens use the compact QR layout.
    static boolean compact(){int w=sw(),h=sh();return !(h>w) && h<=360 && w<=480 && (w!=W || h!=H);}
    static boolean tall(){return dh()>H;}
    static int revision(){
        int w=sw(),h=sh();
        if(w!=lastW || h!=lastH){lastW=w;lastH=h;revision++;}
        return revision;
    }
    // design -> screen (uniform scale in portrait, per-axis in landscape)
    static int sx(int v){int w=sw();return w==W?v:(int)(((long)v*w+W/2)/W);}
    static int sy(int v){
        int w=sw(),h=sh();
        if(h>w)return sx(v);
        return h==H?v:(int)(((long)v*h+H/2)/H);
    }
    // screen -> design
    static int ux(int px){int w=sw();return w==W?px:(int)(((long)px*W+w/2)/w);}
    static int uy(int py){
        int w=sw(),h=sh();
        if(h>w)return ux(py);
        return h==H?py:(int)(((long)py*H+h/2)/h);
    }
    static int radius(int v){int a=sx(v),b=sy(v);return a<b?a:b;}
    // Uniform scale for fonts, icons and bitmaps.
    static int px(int designPx){
        int w=sw(),h=sh();
        if(w==W && h==H)return designPx;
        if(h>w)return sx(designPx);
        if((long)w*H<=(long)h*W)return (int)(((long)designPx*w+W/2)/W);
        return (int)(((long)designPx*h+H/2)/H);
    }
    static int fontPx(int designPx){return px(designPx);}
    static Font font(int style,int designPx){
        int height=fontPx(designPx);
        if(height<8)height=8;
        return Font.getDefault().derive(style,height);
    }
    // Scaled drawing primitives. Colours are used exactly as passed.
    static void fillRect(Graphics g,int x,int y,int w,int h,int rgb){
        if(w<=0 || h<=0)return;
        g.setColor(rgb);
        g.fillRect(sx(x),sy(y),Math.max(1,sx(w)),Math.max(1,sy(h)));
    }
    static void fillRound(Graphics g,int x,int y,int w,int h,int r,int rgb){
        if(w<=0 || h<=0)return;
        int rad=radius(r);
        g.setColor(rgb);
        g.fillRoundRect(sx(x),sy(y),Math.max(1,sx(w)),Math.max(1,sy(h)),rad,rad);
    }
    static void strokeRound(Graphics g,int x,int y,int w,int h,int r,int rgb){
        if(w<=0 || h<=0)return;
        int rad=radius(r);
        g.setColor(rgb);
        g.drawRoundRect(sx(x),sy(y),Math.max(1,sx(w)),Math.max(1,sy(h)),rad,rad);
    }
    static void line(Graphics g,int x1,int y1,int x2,int y2,int rgb){
        g.setColor(rgb);
        g.drawLine(sx(x1),sy(y1),sx(x2),sy(y2));
    }
    // Uniformly scaled copy of a bitmap for drawBitmap (which crops, never rescales).
    static Bitmap scaled(Bitmap src,int w,int h){
        if(src==null || w<1 || h<1)return null;
        if(!scaled())return src;
        if(src.getWidth()==w && src.getHeight()==h)return src;
        Key key=new Key(src,w,h);
        Bitmap out=(Bitmap)CACHE.get(key);
        if(out!=null)return out;
        try{
            out=new Bitmap(w,h);
            src.scaleInto(out,Bitmap.FILTER_BILINEAR);
            if(CACHE.size()>=12)CACHE.clear();
            CACHE.put(key,out);
            return out;
        }catch(Throwable low){return src;}
    }
    private static final Hashtable CACHE=new Hashtable();
    private static final class Key{
        private final Bitmap image;
        private final int w,h,hash;
        Key(Bitmap b,int width,int height){image=b;w=width;h=height;hash=b.hashCode()*31+w*7+h;}
        public int hashCode(){return hash;}
        public boolean equals(Object other){
            if(!(other instanceof Key))return false;
            Key k=(Key)other;
            return k.image==image && k.w==w && k.h==h;
        }
    }
}

package app.biliberry;

import javax.microedition.media.control.VideoControl;
import net.rim.device.api.ui.Field;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.Manager;
import net.rim.device.api.ui.container.AbsoluteFieldManager;
import net.rim.device.api.ui.container.ComponentCanvas;
import net.rim.device.api.ui.decor.BackgroundFactory;

/** The video and the composited canvas must be siblings, in this order. */
final class VideoSurface extends AbsoluteFieldManager {
    private final Field video;
    private final PlayerBar controls;
    private Manager layer;
    private VideoInk ink;
    private int height;
    private int y,areaWidth=640,areaHeight=360;
    private boolean portrait;
    private int pictureWidth=640,pictureHeight=360;
    VideoSurface(Field video,PlayerBar controls){
        this.video=video;this.controls=controls;
        setBackground(BackgroundFactory.createSolidBackground(0));
        add(video,0,0);
    }
    protected void sublayout(int width,int room){
        super.sublayout(width,room);
        setExtent(Math.min(width,areaWidth),Math.min(room,areaHeight));
    }
    int pictureWidth(){return pictureWidth;}
    int pictureHeight(){return pictureHeight;}
    int overlayWidth(){return ink==null?pictureWidth:ink.getPreferredWidth();}
    // The native picture stays centered even when comments use the side bars.
    void fit(VideoControl vc,int width,int room,int sw,int sh) throws Exception{
        int w=width,h=room;
        if(sw>0 && sh>0){
            if((long)sw*room>(long)sh*width)h=(int)((long)width*sh/sw);
            else w=(int)((long)room*sw/sh);
            w=Math.max(2,w&~1);h=Math.max(2,h&~1);
        }
        vc.setDisplaySize(w,h);
        int left=(width-w)/2,top=(room-h)/2;
        setPosChild(video,left,top);
        areaWidth=width;areaHeight=room;
        pictureWidth=w;pictureHeight=h;
        portrait=sw>0 && sw<sh;y=top;
        updateLayout();
    }
    boolean overlay(int pixels,boolean comments){
        int width=portrait && comments?areaWidth:pictureWidth;
        if(height==pixels && (pixels==0 || overlayWidth()==width))return true;
        try{
            if(layer!=null){
                delete(layer);layer=null;ink=null;height=0;
            }
            if(pixels>0){
                VideoInk field=new VideoInk(controls,width,pixels);
                Manager next=field.canvas();
                add(next,(areaWidth-width)/2,y);
                layer=next;ink=field;height=pixels;
                LogBook.note("DANMAKU canvas "+width+"x"+height);
            }
            return true;
        }catch(Throwable error){
            LogBook.note("DANMAKU unavailable "+error.getClass().getName());
            return false;
        }
    }
    void redraw(int y,int rows){
        if(ink!=null && y<height)ink.redraw(y,Math.min(rows,height-y));
    }
}

/** Loaded only when rolling comments are requested. Keep the default footer path inexpensive. */
final class VideoInk extends Field {
    private final PlayerBar controls;
    private final int width,height;
    private boolean first=true;
    VideoInk(PlayerBar controls,int width,int height){
        super(Field.NON_FOCUSABLE);
        this.controls=controls;this.width=width;this.height=height;
    }
    void redraw(int y,int rows){
        invalidate(0,y,width,rows);
    }
    Manager canvas(){
        ComponentCanvas canvas=new ComponentCanvas(width,height);
        canvas.setBackground(BackgroundFactory.createSolidTransparentBackground(0,0));
        canvas.add(this,0,0);
        return canvas;
    }
    public int getPreferredWidth(){return width;}
    public int getPreferredHeight(){return height;}
    protected void layout(int available,int room){setExtent(Math.min(available,width),Math.min(height,room));}
    protected void paint(Graphics g){
        if(first){first=false;LogBook.note("DANMAKU canvas paint "+getWidth()+"x"+getHeight());}
        controls.overlay(g);
    }
}

package app.biliberry;

import net.rim.device.api.ui.Field;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.Manager;
import net.rim.device.api.ui.container.AbsoluteFieldManager;
import net.rim.device.api.ui.container.ComponentCanvas;
import net.rim.device.api.ui.decor.BackgroundFactory;

/** The video and the composited canvas must be siblings, in this order. */
final class VideoSurface extends AbsoluteFieldManager {
    private final PlayerBar controls;
    private Manager layer;
    private VideoInk ink;
    private int height;
    VideoSurface(Field video,PlayerBar controls){
        this.controls=controls;
        add(video,0,0);
    }
    boolean overlay(int pixels){
        if(height==pixels)return true;
        try{
            if(layer!=null){
                delete(layer);layer=null;ink=null;height=0;
            }
            if(pixels>0){
                VideoInk field=new VideoInk(controls,pixels);
                Manager next=field.canvas();
                add(next,0,0);
                layer=next;ink=field;height=pixels;
                LogBook.note("DANMAKU canvas 640x"+height);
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
    private final int height;
    private boolean first=true;
    VideoInk(PlayerBar controls,int height){
        super(Field.NON_FOCUSABLE);
        this.controls=controls;this.height=height;
    }
    void redraw(int y,int rows){invalidate(0,y,640,rows);}
    Manager canvas(){
        ComponentCanvas canvas=new ComponentCanvas(640,height);
        canvas.setBackground(BackgroundFactory.createSolidTransparentBackground(0,0));
        canvas.add(this,0,0);
        return canvas;
    }
    public int getPreferredWidth(){return 640;}
    public int getPreferredHeight(){return height;}
    protected void layout(int width,int room){setExtent(Math.min(width,640),Math.min(height,room));}
    protected void paint(Graphics g){
        if(first){first=false;LogBook.note("DANMAKU canvas paint "+getWidth()+"x"+getHeight());}
        controls.overlay(g);
    }
}

package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.system.Bitmap;

/** One fitted image in memory, released on navigation and on backgrounding. */
final class PhotoScreen extends MainScreen {
    final PhotoPanel panel;
    PhotoScreen(BiliBerry app,Photos photos){
        super(Manager.NO_VERTICAL_SCROLL | Manager.NO_HORIZONTAL_SCROLL);
        panel=new PhotoPanel(app,photos);add(panel);
    }
    protected boolean keyChar(char input,int status,int time){
        char k=Character.toLowerCase(input);
        if(k==27)return onClose();
        if(k=='j'||k=='n'||k==' '||k==13||k==10)panel.move(1);
        if(k=='k'||k=='b'||k=='p')panel.move(-1);
        if(k=='r')panel.load();
        return true;
    }
    public boolean onClose(){panel.stop();close();return true;}
    protected boolean onSavePrompt(){return true;}
    final class PhotoPanel extends BerryField implements FeedTarget {
        private final BiliBerry app;
        private final Photos photos;
        private Bitmap photo;
        private FeedTask task;
        private int index;
        private String hint="";
        PhotoPanel(BiliBerry a,Photos p){app=a;photos=p;}
        void stop(){if(task!=null)task.cancel();task=null;photo=null;}
        void move(int step){
            if(index+step<0 || index+step>=photos.count)return;
            index+=step;load();
        }
        void load(){
            stop();
            if(app.background)return;
            if(!CoverCache.room())app.covers.clear();
            hint="内存不足，按 R 重试";
            if(CoverCache.room()){
                hint="正在加载图片…";
                try{
                    task=new FeedTask(app,this,null,new String[]{photos.large(index)});
                    task.start();
                }catch(Throwable failed){stop();hint="图片暂不可用，按 R 重试";}
            }
            invalidate();
        }
        public void cover(FeedTask who,String path,Bitmap image){
            if(task==who && !app.background && path.equals(photos.large(index))){photo=image;invalidate();}
        }
        public void finish(FeedTask who,Catalog c,boolean cover,String error){
            if(task!=who)return;
            task=null;hint="图片暂不可用，按 R 重试";invalidate();
        }
        protected boolean navigationMovement(int dx,int dy,int status,int time){
            if(dx!=0 || dy!=0)move((dx==0?dy:dx)>0?1:-1);
            return true;
        }
        protected boolean navigationClick(int status,int time){move(1);return true;}
        protected boolean touchEvent(TouchEvent e){
            if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
            int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
            if(y<66)onClose();
            else if(photo==null && task==null)load();
            else move(x<320?-1:1);
            return true;
        }
        protected void paint(Graphics g){
            head(g,"‹  图片    "+(index+1)+" / "+photos.count);
            int areaH=Layout.dh()-43-66;
            rect(g,0,66,640,areaH,0x1B1922);
            if(photo!=null){
                int w=photo.getWidth(),h=photo.getHeight();
                image(g,(Layout.W-w)/2,66+(areaH-h)/2,w,h,photo);
            }else text(g,hint,(640-adv(key,hint))/2,Layout.tall()?66+(areaH-24)/2:225,440,key,Pink.WHITE);
            foot(g,"B / N 切换图片    R 重试    Back 返回");
        }
    }
}

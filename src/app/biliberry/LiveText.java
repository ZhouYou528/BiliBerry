package app.biliberry;

import net.rim.device.api.ui.Font;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.DrawStyle;
import net.rim.device.api.system.Bitmap;

/** One public six-minute segment. All mutations, including cancellation, run on the UI thread. */
final class LiveText implements FeedTarget {
    private final BiliBerry app;
    private final Playback screen;
    private final VideoInfo video;
    private final PlayerPrefs prefs;
    private final PlayerBar bar;
    private FeedTask job;
    private Catalog segment;
    private int number;
    private long clock;
    private Font font;
    private boolean drawn,preview;
    private int mode;
    private long previewUntil;
    private boolean configured;
    private final int[] lanes=new int[5];
    private final byte[] track=new byte[120];
    private final int[] widths=new int[120];
    private String message="";
    private volatile boolean moving;
    LiveText(BiliBerry app,Playback screen,VideoInfo video,PlayerBar bar,PlayerPrefs prefs){
        this.app=app;this.screen=screen;this.video=video;this.bar=bar;this.prefs=prefs;
    }
    private void cancel(){
        if(job!=null){job.cancel();job=null;}
        segment=null;number=0;message="";
    }
    void close(){cancel();moving=drawn=preview=false;screen.setOverlay(0);}
    boolean moving(){return moving;}
    void configure(){
        configured=true;
        mode=prefs.mode();
        if(!screen.setOverlay(mode==1?prefs.height():0) && mode==1){
            mode=2;prefs.change(1,1);bar.notifyUser("画面叠加不可用，已改用底栏");
        }
        if(mode==0)cancel();
        previewUntil=mode==1?System.currentTimeMillis()+2200L:0;
        font=null;arrange();
        update(clock);
    }
    private void fetch(int n){
        cancel();number=n;
        if(n>999 || !AuthData.id(video.cid)){message="当前视频不支持弹幕";return;}
        message="正在加载弹幕";
        Catalog page=new Catalog(Catalog.DANMAKU,video.cid+"/"+video.seconds,n,track.length);
        job=new FeedTask(app,this,page,null);
        try{job.start();}
        catch(Throwable e){job=null;message="弹幕暂不可用";}
    }
    public void cover(FeedTask task,String path,Bitmap image){}
    public void finish(FeedTask task,Catalog page,boolean cover,String error){
        if(task!=job || page.page!=number)return;
        job=null;
        if(error!=null)message="弹幕暂不可用";
        else{
            segment=page;arrange();
            message=page.count==0?"这一段暂无弹幕":"";
        }
        update(clock);bar.refresh();
    }
    private int rows(){return Math.min(lanes.length,prefs.height()/(prefs.font()+9));}
    private void arrange(){
        if(mode!=1)return;
        font=Font.getDefault().derive(Font.BOLD,prefs.font());
        if(segment==null)return;
        int count=rows(),lane=0;
        for(int i=0;i<count;i++)lanes[i]=-1;
        for(int i=0;i<segment.count;i++){
            Item item=segment.items[i];
            track[i]=-1;
            if(lanes[lane]>item.second)continue;
            track[i]=(byte)lane;
            lanes[lane]=item.second+prefs.period()/1000;
            widths[i]=Math.min(460,font.getAdvance(item.title));
            lane=(lane+1)%count;
        }
    }
    String caption(){
        if(message.length()>0)return message;
        if(mode==2 && segment!=null){
            for(int i=segment.count-1;i>=0;i--){
                Item item=segment.items[i];
                long age=clock-item.second*1000L;
                if(age>=0)return age<prefs.period()?item.title:"";
            }
        }
        return "";
    }
    void advance(long ms){
        if(!configured){clock=ms;configure();return;}
        if(ms!=clock || (preview && System.currentTimeMillis()>=previewUntil))update(ms);
    }
    private void update(long ms){
        clock=ms;
        if(mode!=0){
            int n=1+(int)(ms/360000L);
            if(n!=number)fetch(n);
        }
        boolean visible=false;
        if(mode==1 && segment!=null){
            for(int i=0;i<segment.count;i++){
                long age=ms-segment.items[i].second*1000L;
                if(age<0)break;
                if(track[i]>=0 && age<prefs.period()){visible=true;break;}
            }
        }
        boolean before=preview;
        preview=mode==1 && System.currentTimeMillis()<previewUntil;
        moving=visible && !preview;
        if(before!=preview || !preview && (visible || drawn))screen.redrawOverlay();
        drawn=visible;
    }
    void paint(Graphics g){
        if((!drawn && !preview) || font==null || mode!=1)return;
        int alpha=g.getGlobalAlpha();
        try{
            g.setFont(font);g.setGlobalAlpha(prefs.alpha());
            int height=prefs.height(),count=rows();
            if(preview){
                int y=12;
                g.setColor(0x101018);g.drawText("画面弹幕已开启",22,y+2,DrawStyle.ELLIPSIS,200);
                g.setColor(0xFFFFFF);g.drawText("画面弹幕已开启",20,y,DrawStyle.ELLIPSIS,200);
                return;
            }
            if(segment==null)return;
            for(int i=0;i<segment.count;i++){
                Item item=segment.items[i];
                int row=track[i];
                long age=clock-item.second*1000L;
                if(age<0)break;
                if(row<0 || age>=prefs.period())continue;
                int x=640-(int)((640+widths[i])*age/prefs.period());
                int y=6+row*(height-prefs.font()-14)/Math.max(1,count-1);
                g.setColor(0x101018);g.drawText(item.title,x+2,y+2,DrawStyle.ELLIPSIS,460);
                g.setColor(0xFFFFFF);g.drawText(item.title,x,y,DrawStyle.ELLIPSIS,460);
            }
        }finally{g.setGlobalAlpha(alpha);}
    }
}

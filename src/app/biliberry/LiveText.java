package app.biliberry;

import net.rim.device.api.ui.Font;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.DrawStyle;
import net.rim.device.api.system.Bitmap;

/** One public six-minute segment. All mutations, including cancellation, run on the UI thread. */
final class LiveText implements FeedTarget,Runnable {
    private final BiliBerry app;
    private final Playback screen;
    private final VideoInfo video;
    private final PlayerPrefs prefs;
    private final PlayerBar bar;
    private FeedTask job;
    private Catalog segment;
    private int number;
    private final RollingClock motion=new RollingClock();
    private long clock,requestedAt,firstRequest,dataAt;
    private boolean loggedDraw;
    private LiveSamples samples;
    private boolean retry;
    private int interruptions,maxGap;
    private boolean paused,queued,allowed;
    private int frameMs=40,visibleCount,slowFrames,fastFrames;
    private int dirtyFrom,dirtyTo,frames;
    private long lastPaint,frameTimeTotal;
    private final int[] visibleRows=new int[5];
    private Font font;
    private int fontRev=-1;
    private boolean drawn,preview;
    private int mode,canvasWidth=640,canvasHeight=90;
    private long previewUntil;
    private boolean configured;
    private final int[] lanes=new int[5];
    private final byte[] track=new byte[180];
    private final int[] widths=new int[180];
    private String message="";
    private volatile boolean moving;
    LiveText(BiliBerry app,Playback screen,VideoInfo video,PlayerBar bar,PlayerPrefs prefs){
        this.app=app;this.screen=screen;this.video=video;this.bar=bar;this.prefs=prefs;
    }
    private void interrupt(){
        if(job!=null){job.cancel();job=null;interruptions++;}
        samples=null;
    }
    private void cancel(){
        if(requestedAt!=0 && dataAt==0 && System.currentTimeMillis()-requestedAt>=3000L)
            LogBook.note("DANMAKU no data "+(System.currentTimeMillis()-requestedAt)+"ms / "+
                (firstRequest==0?"waiting":"requested")+" / retries "+interruptions);
        interrupt();
        segment=null;number=0;message="";retry=false;requestedAt=firstRequest=dataAt=0;
        loggedDraw=false;
    }
    void close(){
        cancel();moving=drawn=preview=false;mode=0;screen.setOverlay(0,false);
        if(frames>0 && frameTimeTotal>0)
            LogBook.note("DANMAKU paint "+(frames*1000L/frameTimeTotal)+" fps / "+frames+" intervals / max gap "+maxGap+"ms");
    }
    boolean loading(){return job!=null;}
    boolean moving(){return moving;}
    void configure(){
        configured=true;
        mode=video.localPath==null?prefs.mode():0;
        canvasHeight=Math.max(1,screen.pictureHeight()*prefs.height()/360);
        dirtyFrom=dirtyTo=0;
        if(!bar.layers(mode==1?canvasHeight:0) && mode==1){
            mode=2;prefs.change(1,1);bar.notifyUser("画面叠加不可用，已改用底栏");
        }
        canvasWidth=screen.overlayWidth();
        if(mode==0)cancel();
        previewUntil=mode==1?System.currentTimeMillis()+800L:0;
        font=null;arrange();
        update(clock);
    }
    private void fetch(int n){
        retry=false;number=n;
        if(n>999 || !AuthData.id(video.cid)){message="当前视频不支持弹幕";return;}
        message=segment==null || segment.count==0?"正在加载弹幕":"";
        Catalog page=Danmaku.playerPage(video,n);
        samples=page.live;
        if(firstRequest==0){
            firstRequest=System.currentTimeMillis();
            LogBook.note("DANMAKU request / wait "+(firstRequest-requestedAt)+"ms");
        }
        if(segment==null)segment=new Catalog(page.mode,page.query,n,track.length);
        job=new FeedTask(app,this,page,null);
        try{job.start();}
        catch(Throwable e){job=null;samples=null;message="弹幕暂不可用";}
    }
    public void cover(FeedTask task,String path,Bitmap image){}
    public void finish(FeedTask task,Catalog page,boolean cover,String error){
        if(task!=job || page.page!=number)return;
        job=null;page.live=null;samples=null;
        if(error!=null)message=segment.count>0?"":"弹幕暂不可用";
        else{
            segment=page;arrange();
            message=page.count==0?"这一段暂无弹幕":"";
        }
        ready();update(clock);bar.refresh();
    }
    private void ready(){
        if(requestedAt==0 || dataAt!=0 || segment==null || segment.count==0)return;
        dataAt=System.currentTimeMillis();
        LogBook.note("DANMAKU first data "+(dataAt-requestedAt)+"ms / "+
            (firstRequest==0?"detail":"load "+(dataAt-firstRequest)+"ms")+" / retries "+interruptions);
    }
    private void firstDraw(){
        if(loggedDraw || dataAt==0)return;
        loggedDraw=true;
        long now=System.currentTimeMillis();
        LogBook.note("DANMAKU first draw "+(now-requestedAt)+"ms / after data "+(now-dataAt)+"ms");
    }
    private void startSegment(int n){
        cancel();number=n;requestedAt=System.currentTimeMillis();interruptions=0;retry=true;
        LiveSamples warm=video.takeText(n);
        if(warm==null)return;
        boolean complete=warm.complete;
        segment=new Catalog(Catalog.DANMAKU,video.cid+"/"+video.seconds,n,track.length);
        warm.copyTo(segment);
        retry=!complete;
        if(segment.count>0){ready();arrange();}
        else if(complete)message="这一段暂无弹幕";
    }
    private int rows(){return Math.max(1,Math.min(lanes.length,canvasHeight/Math.max(1,Layout.sy(prefs.font()+5+Preferences.get(Preferences.GAP)*5))));}
    private void arrange(){
        if(mode!=1)return;
        if(font==null || fontRev!=Layout.revision()){font=Layout.font(Font.BOLD,prefs.font());fontRev=Layout.revision();}
        if(segment==null)return;
        int count=rows(),lane=0;
        for(int i=0;i<count;i++)lanes[i]=-1;
        for(int i=0;i<segment.count;i++){
            Item item=segment.items[i];
            track[i]=-1;
            int target=item.dmMode==5?0:item.dmMode==4?count-1:lane;
            if(item.dmMode<4)for(int j=1;j<count && lanes[target]>item.second;j++)target=(target+1)%count;
            if(lanes[target]>item.second)continue;
            track[i]=(byte)target;
            lanes[target]=item.second+prefs.period()/1000;
            widths[i]=0;
            if(item.dmMode<4)lane=(target+1)%count;
        }
    }
    private int captionColor=-1;
    int captionColor(){return captionColor;}
    String caption(){
        captionColor=-1;
        if(message.length()>0)return message;
        if(mode==2 && segment!=null){
            for(int i=segment.count-1;i>=0;i--){
                Item item=segment.items[i];
                long age=clock-item.second*1000L;
                if(age>=0){
                    if(age>=prefs.period())return "";
                    int rgb=prefs.color(item.color);
                    // The bottom bar is always dark. Lift dark originals there only.
                    captionColor=PlayerPrefs.dark(rgb)?((rgb>>1)&0x7F7F7F)+0x808080:rgb;
                    firstDraw();return item.title;
                }
            }
        }
        return "";
    }
    void advance(long ms,boolean stop){
        long now=System.currentTimeMillis();
        boolean change=ms!=clock || paused!=stop;
        motion.sample(ms,now,stop);
        paused=stop;
        if(!configured){clock=ms;configure();return;}
        if(samples!=null && samples.copyTo(segment)){
            message="";ready();arrange();change=true;bar.refresh();
        }
        if(change || (mode!=0 && (screen.canLoadText(job!=null)!=allowed || (preview && now>=previewUntil)
                || (moving && !stop && !queued && motion.fresh(now)))))update(ms);
    }
    private void update(long ms){
        clock=ms;
        if(mode!=0){
            int n=1+(int)(ms/360000L);
            String before=message;
            if(n!=number)startSegment(n);
            allowed=screen.canLoadText(job!=null);
            if(!allowed && (job!=null || retry)){
                // Keep already parsed text on screen while the MP4 recovers.
                interrupt();retry=true;
                message=segment==null || segment.count==0?"优先缓冲视频":"";
            }else if(allowed && retry)fetch(n);
            if(!before.equals(message))bar.refresh();
        }
        visibleCount=0;
        boolean scrolling=false;
        if(mode==1 && segment!=null){
            for(int i=0;i<segment.count && visibleCount<visibleRows.length;i++){
                long age=ms-segment.items[i].second*1000L;
                if(age<0)break;
                if(track[i]>=0 && age<prefs.period()){
                    // Do not measure an entire six-minute response on the UI thread.
                    if(widths[i]==0)widths[i]=Math.min(Layout.sx(460),font.getAdvance(segment.items[i].title));
                    visibleRows[visibleCount++]=i;
                    if(segment.items[i].dmMode<4)scrolling=true;
                }
            }
        }
        boolean before=preview,visible=visibleCount>0;
        preview=mode==1 && System.currentTimeMillis()<previewUntil;
        moving=scrolling && !preview;
        boolean repaint=before!=preview || !preview && (visible || drawn);
        drawn=visible;
        if(paused || !moving)lastPaint=0;
        if(repaint && (!queued || !moving || paused || before!=preview))redraw();
    }
    // One outstanding UI callback. No decoder or network calls from the paint path.
    long frameTime(long now){
        return paused || !screen.animating()?clock:motion.at(now);
    }
    public void run(){
        queued=false;
        if(moving && !paused && screen.animating() && motion.fresh(System.currentTimeMillis()))
            redraw();
    }
    private int laneY(int i){
        int room=Math.max(0,canvasHeight-Layout.fontPx(prefs.font())-Layout.sy(14));
        if(segment.items[i].dmMode==4)return Layout.sy(6)+room;
        return Layout.sy(6)+Math.min(room,track[i]*Math.max(1,Layout.sy(prefs.font()+5+Preferences.get(Preferences.GAP)*5)));
    }
    // Invalidate the vertical span of current and previous rows, including the text shadow.
    private void redraw(){
        int px=Layout.fontPx(prefs.font());
        int first=preview?Layout.sy(8):canvasHeight,end=preview?px+Layout.sy(22):0;
        if(!preview)for(int j=0;j<visibleCount;j++){
            int y=laneY(visibleRows[j]);
            first=Math.min(first,y-Layout.sy(3));end=Math.max(end,y+px+Layout.sy(10));
        }
        int from=dirtyTo==0?first:Math.min(first,dirtyFrom);
        int to=Math.max(end,dirtyTo);
        dirtyFrom=first;dirtyTo=end;
        if(to>from)screen.redrawOverlay(from,to-from);
    }
    private void nextFrame(long start){
        if(!moving || paused || !screen.animating() || queued)return;
        if(lastPaint>0 && start>lastPaint){
            maxGap=(int)Math.min(Integer.MAX_VALUE,Math.max((long)maxGap,start-lastPaint));
            frames++;frameTimeTotal+=start-lastPaint;
        }
        lastPaint=start;
        long cost=Math.max(0L,System.currentTimeMillis()-start);
        if(cost>=16){
            fastFrames=0;
            if(++slowFrames>=2){frameMs=Math.min(80,frameMs+20);slowFrames=0;}
        }else{
            slowFrames=0;
            if(++fastFrames>=20){frameMs=Math.max(40,frameMs-20);fastFrames=0;}
        }
        // Painting cached text is local. Never halve its rate just because
        // the network has no spare bandwidth for history or another request.
        if(!motion.fresh(start))return;
        try{
            queued=true;
            app.invokeLater(this,Math.max(16L,frameMs-cost),false);
        }catch(RuntimeException unavailable){queued=false;}
    }
    private void line(Graphics g,String title,int x,int y,int limit,int rgb){
        g.setColor(PlayerPrefs.dark(rgb)?0xFFFFFF:0x101018);g.drawText(title,x+2,y+2,DrawStyle.ELLIPSIS,limit);
        g.setColor(rgb);g.drawText(title,x,y,DrawStyle.ELLIPSIS,limit);
    }
    void paint(Graphics g){
        if(font==null || fontRev!=Layout.revision()){font=Layout.font(Font.BOLD,prefs.font());fontRev=Layout.revision();}
        if((!drawn && !preview) || font==null || mode!=1)return;
        long start=System.currentTimeMillis(),position=frameTime(start);
        int alpha=g.getGlobalAlpha();
        try{
            g.setFont(font);g.setGlobalAlpha(prefs.alpha());
            if(preview){
                line(g,"画面弹幕已开启",Layout.sx(20),Layout.sy(12),Layout.sx(200),prefs.color(0xFFFFFF));
                return;
            }
            if(segment==null)return;
            for(int j=0;j<visibleCount;j++){
                int i=visibleRows[j];
                Item item=segment.items[i];
                int row=track[i];
                long age=position-item.second*1000L;
                if(age<0)break;
                if(row<0 || age>=prefs.period())continue;
                int x=canvasWidth-(int)((canvasWidth+widths[i])*age/prefs.period());
                if(item.dmMode>=4)x=Math.max(0,(canvasWidth-widths[i])/2);
                int y=laneY(i);
                if(x<canvasWidth)firstDraw();
                line(g,item.title,x,y,Layout.sx(460),prefs.color(item.color));
            }
        }finally{g.setGlobalAlpha(alpha);}
        nextFrame(start);
    }
}

/** Some MMAPI decoders publish the same timestamp for several polls.
 * Keep moving between samples, ease small phase errors over the next second,
 * and freeze if there is no new media timestamp for 1.5 seconds. */
final class RollingClock {
    private static final long LIMIT=1500L;
    private long media=-1,anchor,base,correction;
    private boolean stopped;
    boolean fresh(long now){return now>=anchor && now-anchor<LIMIT;}
    long at(long now){
        if(stopped)return media;
        long delta=Math.max(0L,Math.min(LIMIT,now-anchor));
        return base+delta+correction*Math.min(delta,1000L)/1000L;
    }
    void sample(long ms,long now,boolean pause){
        if(ms==media && stopped==pause && now>=anchor)return;
        long predicted=at(now);
        if(media<0 || pause || stopped || ms<media || !fresh(now)
                || ms-media>LIMIT || Math.abs(ms-predicted)>LIMIT){
            base=ms;correction=0;
        }else{
            base=predicted;
            correction=Math.max(-120L,Math.min(120L,ms-predicted));
        }
        media=ms;anchor=now;stopped=pause;
    }
}

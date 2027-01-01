package app.biliberry;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.system.Bitmap;
import net.rim.device.api.ui.Manager;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.component.Menu;

final class NetScreen extends MainScreen implements FeedTarget {
    private final BiliBerry app;
    private final ProgressPanel panel;
    private Inquiry active;
    private Inquiry detailRequest;
    private boolean closed,offline;
    private String playWhenReady="";
    private FeedTask preview;
    private FeedTask relationJob;
    private Account viewer;
    private Catalog relation;
    private long checkedAt;
    private boolean unavailable;
    void stopRelation(){
        if(relationJob!=null){relationJob.cancel();relationJob=null;}
    }
    private boolean known(){
        return relation!=null && viewer!=null && viewer==app.account && !viewer.expired() &&
            panel.info!=null && relation.query.equals(panel.info.aid);
    }
    private int coinLimit(){
        return viewer.mid.equals(panel.info.authorMid)?0:panel.info.coinLimit;
    }
    // The account request is only needed in More. Do not compete with startup or playback.
    void checkRelation(boolean force){
        if(hidden || closed || app.background || panel.info==null || !panel.more)return;
        if(viewer!=app.account){stopRelation();viewer=app.account;relation=null;unavailable=false;}
        if(viewer==null || relationJob!=null)return;
        long age=System.currentTimeMillis()-checkedAt;
        if(!force && (unavailable || known() && age>=0 && age<60000L))return;
        relation=null;unavailable=false;
        if(!AuthData.id(panel.info.aid)){unavailable=true;return;}
        Catalog page=new Catalog(Catalog.RELATION,panel.info.aid,1);
        relationJob=new FeedTask(app,this,page,null);
        try{relationJob.start();}catch(Throwable failure){relationJob=null;unavailable=true;}
        panel.refreshPicture();
    }
    String status(){
        if(app.account==null)return "登录后可查看互动状态";
        if(!known())return unavailable?"互动状态暂不可用，按 R 重试":"正在查询点赞和投币状态…";
        int limit=coinLimit();
        return (relation.liked==1?"已点赞":"未点赞")+"    ·    "+(limit==0?"自己的投稿":
            (relation.coins==0?"未投币":"已投 "+relation.coins+" 枚")+(relation.coins>=limit?"（已投满）":""));
    }
    String actions(){
        if(app.account==null)return "ivnfocl";
        if(!known())return unavailable?"ivnfocr":"ivnfoc";
        if(Preferences.youth())return relation.liked==1?"ivnfocz":"ivnfoca";
        if(relation.liked==1)return relation.coins<coinLimit()?"ivnfoczy":"ivnfocz";
        if(relation.coins>=coinLimit())return "ivnfoca";
        return relation.coins==0 && coinLimit()==2?"ivnfocaypt":"ivnfocayp";
    }
    void changed(Account user,Change change,boolean success){
        if(closed || user!=viewer || !known() || !change.aid.equals(relation.query))return;
        if(!success || change.combined()){relation=null;unavailable=false;}
        else{
            if(change.kind==Change.COIN)relation.coins++;
            else relation.liked=change.kind==Change.LIKE?1:0;
            checkedAt=System.currentTimeMillis();
        }
        panel.resetAction();
    }
    private Bitmap detailImage;
    private String listPicture,previousId,previousCid,previousPicture;
    void visit(Item target){
        if(active!=null || closed || panel.info==null)return;
        previousId=panel.id;previousCid=panel.info.cid;previousPicture=panel.info.picture;
        panel.id=target.bv;listPicture=target.picture;
        preferred=target.watchCid;
        retry(false);
    }
    void action(char k){
        VideoInfo v=panel.info;
        if(v==null)return;
        if(k=='l'){app.login();return;}
        if(k=='r'){checkRelation(true);return;}
        if(k=='v')app.browse(Catalog.RELATED,v.id);
        else if(k=='n')app.browse(Catalog.DANMAKU,v.cid+"/"+v.seconds);
        else if(k=='i')panel.describe();
        else if(k=='f')app.browse(Catalog.FOLDERS,v.aid);
        else if(k=='c')comments();
        else if(k=='o'||k=='a'||k=='z'||k=='y'||k=='p'||k=='t'){
            if(k!='o' && (!known() || actions().indexOf(k)<0))return;
            int op=k=='o'?Change.QUEUE:k=='a'?Change.LIKE:k=='z'?Change.UNLIKE:
                k=='p'?Change.COIN_LIKE:k=='t'?Change.TRIPLE:Change.COIN;
            app.write(op,v.aid,"","",v.title);
        }
    }
    private boolean hidden;
    private MediaConnection warmMedia;
    private void stopMedia(){
        if(warmMedia!=null){warmMedia.cancel();warmMedia=null;}
    }
    void transfer(Playback player,VideoInfo video){
        if(warmMedia==null)return;
        RemoteSource source=warmMedia.adopt(video,player);
        if(source!=null){
            player.adopt(warmMedia,source);warmMedia=null;
        }else stopMedia();
    }
    private String preferred,cloudId="",cloudCid="";
    private int position;
    void cloudProgress(String id,String cid,int seconds){cloudId=id;cloudCid=cid;position=seconds;}
    int resume(VideoInfo v){return v!=null && cloudId.equals(v.id)?CloudHistory.resume(cloudCid,position,v):0;}
    NetScreen(BiliBerry app,String id,String picture,String cid){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;listPicture=picture;preferred=cid;
        panel=new ProgressPanel();panel.id=id;panel.screen=this;add(panel);
    }
    void pauseCover(){
        stopMedia();
        hidden=true;detailImage=null;playWhenReady="";
        stopRelation();
        if(active!=null)active.stopText();
        if(detailRequest!=null){
            if(app.background)detailRequest.cancel();else detailRequest.stopText();
        }
        if(preview!=null){preview.cancel();preview=null;}
    }
    void resumeCover(){
        if(app.background)return;
        hidden=false;
        checkRelation(false);
        if(closed || panel.info==null || preview!=null)return;
        String path=panel.info.picture;
        panel.refreshPicture();
        if(path.length()==0 || detailImage!=null)return;
        Bitmap small=app.covers.get(path);
        if(small!=null){
            try{
                Bitmap draft=new Bitmap(288,162);
                small.scaleInto(draft,Bitmap.FILTER_BILINEAR);
                detailImage=draft;
            }catch(RuntimeException ignored){}catch(OutOfMemoryError low){return;}
        }
        preview=new FeedTask(app,this,null,new String[]{path});
        try{preview.start();}catch(Throwable e){preview=null;LogBook.failure("COVER start",e);}
    }
    protected void onObscured(){pauseCover();super.onObscured();}
    protected void onExposed(){super.onExposed();resumeCover();}
    protected void onUndisplay(){pauseCover();super.onUndisplay();}
    public void cover(FeedTask who,String path,Bitmap image){
        if(preview!=who || hidden || closed || panel.info==null || !panel.info.picture.equals(path))return;
        detailImage=image;panel.refreshPicture();
    }
    public void finish(FeedTask who,Catalog page,boolean cover,String error){
        if(who!=null && who==relationJob){
            relationJob=null;
            if(hidden || closed || viewer!=app.account || panel.info==null || !page.query.equals(panel.info.aid))return;
            if("API -101".equals(error) || "HTTP 401".equals(error)){app.switchAccount(null);viewer=null;}
            unavailable=error!=null || page.liked<0 || page.coins<0;
            if(!unavailable){relation=page;checkedAt=System.currentTimeMillis();}
            panel.refreshPicture();return;
        }
        if(preview==who)preview=null;
    }
    Bitmap picture(){return detailImage;}
    void retry(boolean local){
        if(closed||active!=null)return;
        clearDetail();
        offline=local;
        panel.local=local;
        panel.probes="??????????";panel.probeFailure="";panel.links="";
        panel.playStatus="";
        active=new Inquiry(this,local,panel.id,preferred);
        if(!local && !hidden && app.playerPrefs.enabled() && CoverCache.room())
            active.prepareText(cloudId.equals(panel.id) && cloudCid.equals(preferred)?position:0);
        panel.show(0,null,null,0);
        try{active.begin();}catch(Throwable e){
            active.cancel();active=null;
            LogBook.failure("WORKER",e);
            panel.show(0,null,Codes.reason(e),0);
        }
    }
    void download(){
        if(panel.info==null)return;
        if(!panel.info.downloadable){panel.result("当前视频未开放下载");return;}
        app.downloads(panel.info);
    }
    void play(){play(false);}
    void playAt(int second){
        if(!closed && active==null && panel.info!=null && second>=0 && second<Integer.parseInt(panel.info.seconds)){
            panel.more=false;panel.refreshPicture();
            app.stream(this,panel.info,second);
        }
    }
    void play(boolean restart){
        if(!closed && active==null && !offline && panel.info!=null)
            app.stream(this,panel.info,restart?0:panel.resume);
    }
    void chooseEpisode(String id){
        VideoInfo v=panel.info;
        if(closed || active!=null || app.background || v==null || !v.hasAlbum() || v.album.index(id)<0)return;
        panel.picking=false;panel.more=false;
        if(id.equals(v.id)){play(true);return;}
        Item next=new Item();next.bv=id;
        playWhenReady=id;
        visit(next);
    }
    void choosePart(int index){
        VideoInfo old=panel.info;
        panel.picking=false;
        if(old!=null && old.index!=index){
            stopMedia();
            if(detailRequest!=null){detailRequest.cancel();detailRequest=null;}
            old.forget();
            panel.info=old.select(index);preferred=panel.info.cid;
            panel.resume=resume(panel.info);panel.playStatus="";
        }
        panel.refreshPicture();
    }
    void creator(){
        if(panel.info==null || !AuthData.id(panel.info.authorMid)){panel.result("此视频没有 UP 主信息");return;}
        if(app.spaces>=2){panel.result("请先返回上一个空间");return;}
        app.browse(Catalog.CARD,panel.info.authorMid);
    }
    void comments(){
        if(panel.info==null)return;
        if(panel.info.aid.length()>0)app.comments(panel.info.aid);
        else panel.result("此视频暂时无法查看评论");
    }
    private void clearDetail(){
        stopMedia();
        detailImage=null;
        stopRelation();viewer=null;relation=null;unavailable=false;
        if(preview!=null){preview.cancel();preview=null;}
        if(detailRequest!=null){detailRequest.cancel();detailRequest=null;}
        if(panel.info!=null)panel.info.forget();
    }
    void synced(String aid,String cid,int progress){
        VideoInfo v=panel.info;
        if(closed || v==null || !v.aid.equals(aid) || !v.cid.equals(cid))return;
        cloudProgress(v.id,cid,progress);
        panel.resume=resume(v);panel.refreshPicture();
    }
    void played(String result){
        if(!closed && panel.info!=null){
            panel.resume=resume(panel.info);panel.result(result);
        }
    }
    protected boolean keyChar(char c,int status,int time){
        if(panel.picking){
            if(c==10 || c==13)panel.selectRow();
            else if(c=='j'||c=='J')panel.movePart(1);
            else if(c=='k'||c=='K')panel.movePart(-1);
            else if(c==' ')panel.movePart(panel.pageRows());
            else if(c=='p'||c=='P')panel.movePart(-panel.pageRows());
            else if(c=='d'||c=='D'||c=='h'||c=='H')panel.toggleParts();
            else return super.keyChar(c,status,time);
            return true;
        }
        if(panel.info!=null && !panel.intro && (c=='x'||c=='X')){download();return true;}
        if(panel.info!=null && !panel.more && (c=='h'||c=='H')){panel.openAlbum();return true;}
        if(panel.info!=null && panel.shortcut(Character.toLowerCase(c)))return true;
        if(panel.info!=null && panel.more)return super.keyChar(c,status,time);
        if(panel.info!=null && (c=='u'||c=='U')){creator();return true;}
        if(panel.info!=null && (c=='d'||c=='D')){panel.toggleParts();return true;}
        if(panel.info!=null && (c=='b'||c=='B')){play(true);return true;}
        if(c=='c'||c=='C'){comments();return true;}
        if(panel.info!=null && (c=='p'||c=='P'||c==10||c==13)){play();return true;}
        if(c=='r'||c=='R'||c==13||c==10){retry(offline);return true;}
        return super.keyChar(c,status,time);
    }
    public boolean onMenu(int instance){
        if(panel.info==null || panel.picking)return super.onMenu(instance);
        return panel.shortcut('m');
    }
    protected void makeMenu(Menu menu,int instance){super.makeMenu(menu,instance);Pink.menu(menu);}
    public boolean onClose(){
        if(panel.picking){panel.toggleParts();return true;}
        if(panel.more){panel.backMenu();return true;}
        playWhenReady="";
        if(previousId!=null){
            if(active!=null){active.cancel();active=null;}
            panel.id=previousId;preferred=previousCid;listPicture=previousPicture;
            previousId=previousCid=previousPicture=null;retry(false);return true;
        }
        closed=true;
        clearDetail();
        if(active!=null)active.cancel();
        active=null;close();return true;
    }
    protected boolean onSavePrompt(){return true;}
    void update(final Inquiry sender,final int step,final VideoInfo data,final String error,final long elapsed){
        app.invokeLater(new Runnable(){
            public void run(){
                if(closed || sender!=active)return;
                panel.probes=sender.probes;
                panel.probeFailure=sender.probeFailure;
                panel.links=sender.links;
                panel.show(step,data,error,elapsed);
                if(data!=null){
                    detailRequest=sender;preferred=data.cid;
                    if(data.picture.length()==0)data.picture=listPicture;
                    if(data.id.equals(playWhenReady)){
                        playWhenReady="";active=null;
                        if(!hidden && !app.background && app.getActiveScreen()==NetScreen.this){play(true);return;}
                    }
                    if(!hidden)resumeCover();
                    if(data.reusable && !hidden && !app.background && app.getActiveScreen()==NetScreen.this &&
                       !app.files.busy() && CoverCache.room()){
                        try{
                            warmMedia=new MediaConnection(data,null);
                            warmMedia.prefetch();
                        }catch(Throwable low){stopMedia();}
                    }
                }
                if(data!=null || error!=null || step==Inquiry.LOCAL_PASS){active=null;playWhenReady="";}
            }
        });
    }
}

final class ProgressPanel extends BerryField {
    boolean local;
    String probes="??????????", probeFailure="", links="";
    private int step;
    VideoInfo info;
    NetScreen screen;
    String id=VideoInfo.ID,playStatus="";
    boolean picking,more;
    boolean intro;
    private String introText="";
    private int actionIndex,firstLine,lines;
    private final int[] breaks=new int[65];
    private static final String SHORTCUTS="ivnfocayzlrpt";
    private static final String[] LABEL={"视频简介","相关推荐","轻弹幕","收藏管理","稍后再看","查看评论","点赞","投 1 枚币","取消点赞","登录互动","重新查询","币 + 赞","三连"};
    void resetAction(){actionIndex=0;invalidate();}
    void backMenu(){if(intro)intro=false;else{more=false;screen.stopRelation();}invalidate();}
    void describe(){
        intro=more=true;firstLine=lines=0;
        String s=introText=info.team.length()>0?"联合投稿 · "+info.team+"    /    "+info.description:info.description;
        int i=0;
        while(i<s.length() && lines<64){
            int end=Math.min(i+70,s.length());
            while(end>i+1 && adv(key,s.substring(i,end))>571)end--;
            if(s.charAt(end-1)>=0xd800 && s.charAt(end-1)<=0xdbff)end--;
            if(end<=i)break;
            breaks[++lines]=i=end;
        }
        invalidate();
    }
    private void moveAction(int n){
        if(intro)firstLine=Math.max(0,Math.min(lines-introRows(),firstLine+n));
        else actionIndex=Math.max(0,Math.min(screen.actions().length()-1,actionIndex+n));
        invalidate();
    }
    boolean shortcut(char k){
        if(k=='m'){if(more)backMenu();else{more=true;resetAction();screen.checkRelation(true);}return true;}
        if(intro){
            if(k=='j'||k=='k'||k==' '||k=='p')moveAction(k=='j'?1:k=='k'?-1:k==' '?introRows():-introRows());
            else if(k=='i'||k==10||k==13)backMenu();
            else return false;
            return true;
        }
        if(more && (k=='j'||k=='k')){moveAction(k=='j'?1:-1);return true;}
        if(!more && k=='a'){
            more=true;resetAction();screen.checkRelation(true);return true;
        }
        if(!more && (k=='p'||k=='t'||k=='y'||k=='z'||k=='l'||k=='r'))return false;
        if(more && k=='r'){resetAction();screen.checkRelation(true);return true;}
        String keys=screen.actions();
        if(more && (k==10||k==13)){
            if(actionIndex>=keys.length()){resetAction();return true;}
            k=keys.charAt(actionIndex);
        }
        int at=keys.indexOf(k);
        if(at<0)return more && (k=='a'||k=='y'||k=='z'||k=='p'||k=='t');
        actionIndex=at;invalidate();screen.action(k);return true;
    }
    private boolean tall(){return Layout.tall();}
    private int introRows(){int r=(Layout.dh()-168-50)/32;return r<8?8:r;}
    private int partRows(){int r=(Layout.dh()-43-105)/47;return r<7?7:r;}
    int pageRows(){return partRows();}
    // Loaded detail geometry: landscape keeps the original 640x480 layout;
    // portrait uses a full-width cover card and bottom-anchored buttons.
    private int detailCardX(){return 20;}
    private int detailCardY(){return tall()?112:122;}
    private int detailCardW(){return Layout.W-40;}
    private int detailCardH(){return tall()?549:182;}
    private int coverX(){return tall()?36:30;}
    private int coverY(){return tall()?124:132;}
    private int coverW(){return tall()?568:288;}
    private int coverH(){return tall()?320:162;}
    private int infoX(){return tall()?36:334;}
    private int infoW(){return tall()?Layout.W-72:Layout.W-334-34;}
    private int titleY(){return tall()?464:135;}
    private int titleStep(){return tall()?30:28;}
    private int ownerY(){return tall()?566:231;}
    private int durationY(){return tall()?600:263;}
    private int playY(){return tall()?677:315;}
    private int bottomY(){return tall()?747:382;}
    private int[] actionRect(int i,String keys){
        int count=keys.length();
        int rowStep=76,cardH=66,startY=204,stepX=i<6?203:610/Math.max(1,count-6);
        if(tall()){
            rowStep=120;cardH=108;
            int rows=count<=3?1:count<=6?2:3;
            int total=(rows-1)*rowStep+cardH;
            int top=180,bottom=Layout.dh()-43-14;
            startY=top+Math.max(0,(bottom-top-total)/2);
        }
        int col=i<6?i%3:i-6,row=i<6?i/3:2;
        int w=stepX-(i<6?9:10);
        return new int[]{20+col*stepX,startY+row*rowStep,w,cardH};
    }
    private void actions(Graphics g){
        head(g,intro?"视频简介":"更多操作");
        rawText(g,info.title,23,80,593,med,Pink.INK);
        text(g,info.views+"    赞 "+info.likes+"    收藏 "+info.favorites+"    评论 "+info.replies,
            24,124,592,small,Pink.SECOND);
        if(intro){
            if(lines==0)text(g,"暂无简介",26,168,580,key,Pink.SECOND);
            int vis=introRows();
            for(int n=firstLine;n<Math.min(firstLine+vis,lines);n++)
                text(g,introText.substring(breaks[n],breaks[n+1]),26,168+(n-firstLine)*32,586,key,Pink.INK);
            foot(g,"J 下   K 上   P / 空格 翻页   Back 返回");return;
        }
        String keys=screen.actions();
        if(actionIndex>=keys.length())actionIndex=0;
        text(g,screen.status(),24,162,592,key,Pink.WINE);
        for(int i=0;i<keys.length();i++){
            int[] r=actionRect(i,keys);
            int x=r[0],y=r[1],width=r[2],h=r[3];
            boolean chosen=i==actionIndex;
            card(g,x,y,width,h,chosen?Pink.FOCUS:Pink.WHITE,chosen?Pink.MAIN:Pink.LINE);
            int ty=y+(tall()?(h-34)/2:18);
            text(g,keys.substring(i,i+1).toUpperCase(),x+16,ty,35,key,Pink.WINE);
            String label=i==0 && info.team.length()>0?"简介与成员":LABEL[SHORTCUTS.indexOf(keys.charAt(i))];
            text(g,label,x+45,ty,width-50,width<160?small:key,Pink.INK);
        }
        foot(g,"J / K 选择   回车 打开   R 刷新状态   M / Back 返回");
    }
    int cursor,resume;
    private int top;
    private boolean album;
    void openAlbum(){
        if(info==null || !info.hasAlbum())return;
        album=picking=true;cursor=Math.max(0,info.albumIndex());top=cursor/partRows()*partRows();invalidate();
    }
    void toggleParts(){
        if(picking){album=picking=false;invalidate();return;}
        if(info==null || !info.multipart)return;
        album=false;picking=true;cursor=info.index;top=cursor/partRows()*partRows();invalidate();
    }
    int rows(){return album?info.album.count:info.partCount;}
    void selectRow(){
        if(album)screen.chooseEpisode(info.album.ids[cursor]);
        else screen.choosePart(cursor);
    }
    void movePart(int delta){
        cursor=Math.min(rows()-1,Math.max(0,cursor+delta));
        if(cursor<top || cursor>=top+partRows())top=cursor/partRows()*partRows();
        invalidate();
    }
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(more){moveAction(dy!=0?(dy>0?1:-1)*(intro?1:3):dx>0?1:-1);return true;}
        if(!picking)return false;
        if(dy!=0)movePart(dy>0?1:-1);
        else if(dx!=0)movePart(dx>0?partRows():-partRows());
        return true;
    }
    protected boolean navigationClick(int status,int time){
        if(more)return shortcut((char)13);
        if(picking){selectRow();return true;}
        if(info==null)return false;
        screen.play();return true;
    }
    protected boolean touchEvent(net.rim.device.api.ui.TouchEvent e){
        if(info!=null && e.getEvent()==net.rim.device.api.ui.TouchEvent.CLICK){
            int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
            if(picking){
                if(y<105)toggleParts();
                else if(y>=Layout.dh()-46)movePart(x<320?-partRows():partRows());
                else{
                    int n=top+(y-105)/47;
                    if(n<rows()){cursor=n;selectRow();}
                }
                return true;
            }
            if(more){
                if(y<75)backMenu();
                else if(intro)moveAction(y<(150+Layout.dh()-43)/2?-introRows():introRows());
                else{
                    String keys=screen.actions();
                    for(int i=0;i<keys.length();i++){
                        int[] r=actionRect(i,keys);
                        if(x>=r[0] && x<r[0]+r[2] && y>=r[1] && y<r[1]+r[3]){shortcut(keys.charAt(i));break;}
                    }
                }
                return true;
            }
            if(tall()){
                if(y>=ownerY() && y<ownerY()+30 && x>=infoX() && x<infoX()+infoW()){screen.creator();return true;}
                if(y>=bottomY() && y<bottomY()+54){
                    if(x>=20 && x<172 && info.hasAlbum()){openAlbum();return true;}
                    if(info.downloadable && x>=306 && x<450){screen.download();return true;}
                    if(x>=450){shortcut('m');return true;}
                    return true;
                }
                if(y>=playY() && y<playY()+63){
                    if(x>=456)screen.comments();
                    else if(info.multipart && x>=286)toggleParts();
                    else screen.play();
                    return true;
                }
                return true;
            }
            if(y>=218 && y<262 && x>=322 && x<620){screen.creator();return true;}
            if(y>=378 && y<436 && x>=20 && x<172 && info.hasAlbum()){openAlbum();return true;}
            if(y>=378 && y<436 && info.downloadable && x>=306 && x<450){screen.download();return true;}
            if(y>=378 && y<436 && x>=450){shortcut('m');return true;}
            if(y>=312 && y<375){
                if(x>=456)screen.comments();
                else if(info.multipart && x>=286)toggleParts();
                else screen.play();
                return true;
            }
        }
        return super.touchEvent(e);
    }
    private String error;
    private long elapsed;
    private final String[] stages={"准备","Wi-Fi","连接","详情"};
    private final String[] messages={"正在准备","正在通过 Wi-Fi 连接哔哩哔哩","正在建立安全连接","正在获取视频详情"};
    void refreshPicture(){invalidate();}
    void result(String message){playStatus=message;invalidate();}
    void show(int stage,VideoInfo data,String failure,long ms){
        step=stage;info=data;error=failure;elapsed=ms;album=picking=more=intro=false;
        resume=screen.resume(data);
        invalidate();
    }
    private String hint(){
        if(error.startsWith("CERT DATE / EARLY"))return "手机时间早于证书生效日，请校准日期、时间和时区。";
        if(error.startsWith("CERT DATE / LATE"))return "请校准时间。若时间正确，需更新证书。";
        if(error.startsWith("CERT DATE"))return "请校准手机日期和时间，并检查证书有效期。";
        if(error.startsWith("CERT"))return "无法校验服务器证书，请检查时间或更新应用。";
        if(error.startsWith("PERMISSION"))return "请检查 BiliBerry 的网络权限和设备策略。";
        if(error.equals("Wi-Fi busy"))return "上一条连接仍在关闭，请稍后按 R 重试。";
        if(step==1)return "请检查 Wi-Fi 和互联网连接，再按 R 重试。";
        if(error.indexOf("[E0")>=0)return "安全连接组件加载失败，请重启应用。";
        if(step==2)return "安全连接未完成，请检查时间和网络后重试。";
        if(error.startsWith("API -404"))return "视频不存在或不可用，请核对 BV 号大小写。";
        if(error.startsWith("HTTP")||error.startsWith("API"))return "服务器返回异常，请记录错误码。";
        return "请稍后重试或换一个视频。";
    }
    private final String[] checks={"证书","P-256","P-384","字节队列","压缩接口","摘要输出",
        "记录流","摘要缓存","握手消息","会话参数","协议对象","首条消息"};
    private final String[] ids={"C0","C1","C2","C3","S0","S1","S2","S3","S4","S5"};
    private void paintReport(Graphics g,int w){
        int count=0;
        for(int i=0;i<10;i++)if(probes.charAt(i)=='+')count++;
        boolean done=step==Inquiry.LOCAL_PASS || error!=null;
        boolean pass=step==Inquiry.LOCAL_PASS && count==10 && links.equals("60/60");
        String title=!done?"正在分段检查":pass?"全部通过":"诊断完成，有异常";
        text(g,title,22,79,w-201,med,Pink.WINE);
        right(g,done?elapsed+" ms":(step-22)+" / 10",w-22,82,small,Pink.SECOND);
        String base="基础检查  12 / 12";
        String reason="已在本机生成 ClientHello";
        if(error!=null){
            int sep=error.indexOf("  ["),end=error.indexOf('\n');
            if(error.startsWith("D") && sep>0){
                String idsFailed=error.substring(0,sep);
                int bad=(idsFailed.length()+1)/4;
                base="基础检查  "+(12-bad)+" / 12     "+idsFailed;
                reason=error.substring(sep+3,(end<0?error.length():end)-1);
            }else{base="检查中断";reason=error;}
        }
        text(g,base,22,118,w-44,key,Pink.INK);
        text(g,reason,22,146,w-44,small,Pink.SECOND);
        text(g,"分段检查  "+count+" / 10",22,185,w-342,key,Pink.INK);
        right(g,"+ 通过    L 加载失败    E 执行失败",w-22,187,small,Pink.SECOND);
        int cell=(w-36)/5;
        for(int n=0;n<10;n++){
            int x=21+cell*(n%5),y=220+48*(n/5);
            char state=probes.charAt(n);
            boolean bad=state=='E'||state=='L';
            card(g,x,y,cell-6,41,bad?Pink.WINE:Pink.WHITE,bad?Pink.WINE:Pink.LINE);
            text(g,ids[n],x+12,y+9,cell-50,key,bad?Pink.WHITE:Pink.INK);
            right(g,""+state,x+cell-20,y+9,key,bad?Pink.WHITE:Pink.WINE);
        }
        text(g,probeFailure.length()>0?probeFailure:count==10?"客户端和服务器问候样本均通过":"? 表示尚未完成",
             22,322,w-44,small,Pink.INK);
        text(g,"类复查   "+(done?links:"等待分段检查完成"),22,358,w-44,key,Pink.WINE);
        String hint=pass?"连接组件自检通过。":"请在高级选项中查看诊断记录。";
        text(g,done?hint:"所有检查均在本机运行，无需 Wi-Fi。",22,394,w-44,small,Pink.SECOND);
        foot(g,done?"R  重测      Back  返回":"Back  取消并返回");
    }
    private void paintLocal(Graphics g){
        int w=Layout.W;
        head(g,"离线自检   /   v"+BiliBerry.VERSION);
        if(step>=23 || step==Inquiry.LOCAL_PASS || error!=null){paintReport(g,w);return;}
        int current=step>=11?step-10:0;
        text(g,"正在检查 TLS 组件",22,85,w-215,med,Pink.WINE);
        right(g,current+" / 12",w-22,89,small,Pink.SECOND);
        int cell=(w-34)/3;
        for(int n=1;n<=checks.length;n++){
            int x=19+cell*((n-1)%3),y=130+54*((n-1)/3);
            String id=(n<10?"D0":"D")+n;
            card(g,x,y,cell-6,47,n==current?Pink.FOCUS:Pink.WHITE,n==current?Pink.MAIN:Pink.LINE);
            text(g,id,x+9,y+12,51,small,Pink.WINE);
            text(g,checks[n-1],x+60,y+12,cell-72,small,n==current?Pink.INK:Pink.SECOND);
        }
        text(g,"完成后自动进行分段检查和类复查。",22,360,w-44,key,Pink.WINE);
        text(g,"全程离线，请稍候。",22,394,w-44,small,Pink.SECOND);
        foot(g,"Back  取消并返回");
    }
    private void parts(Graphics g,int w){
        head(g,(album?"视频合集":"选集")+"   "+(cursor+1)+" / "+rows()+((album?info.album.limited:info.limited)?"+":""));
        rawText(g,info.title,24,75,w-48,small,Pink.SECOND);
        for(int n=top;n<Math.min(top+partRows(),rows());n++){
            int y=105+(n-top)*47;
            if(n==cursor)card(g,14,y,w-28,45,Pink.FOCUS,Pink.MAIN);
            if(album){
                text(g,""+(n+1),27,y+10,61,key,Pink.SECOND);
                rawText(g,info.album.names[n],88,y+10,w-192,key,Pink.INK);
                if(info.album.ids[n].equals(info.id))right(g,"当前",w-28,y+11,small,Pink.WINE);
                continue;
            }
            text(g,"P"+(n+1),27,y+10,70,key,n==info.index?Pink.WINE:Pink.SECOND);
            rawText(g,info.nameAt(n),104,y+10,w-249,key,Pink.INK);
            right(g,info.timeAt(n),w-28,y+11,small,Pink.SECOND);
        }
        foot(g,"J 下   K 上   回车 选择   P / 空格 翻页   Back 返回");
    }
    protected void paint(Graphics g){
        if(more){actions(g);return;}
        if(picking){parts(g,Layout.W);return;}
        if(local){paintLocal(g);return;}
        int w=Layout.W;head(g,"Wi-Fi");
        text(g,"视频详情",24,85,274,med,Pink.INK);
        right(g,id,w-24,89,small,Pink.SECOND);
        if(info!=null){
            card(g,detailCardX(),detailCardY(),detailCardW(),detailCardH(),Pink.WHITE,Pink.LINE);
            Bitmap cover=screen.picture();
            if(cover!=null)image(g,coverX(),coverY(),coverW(),coverH(),cover);
            else{
                fillRound(g,coverX(),coverY(),coverW(),coverH(),12,Pink.FOCUS);
                text(g,"▶",tall()?coverX()+coverW()/2-24:161,tall()?coverY()+coverH()/2-32:194,48,big,Pink.WINE);
            }
            int x=infoX(),available=infoW(),start=0;
            for(int row=0;row<3 && start<info.title.length();row++){
                int cut=Math.min(start+45,info.title.length());
                while(cut>start+1 && adv(key,info.title.substring(start,cut))>available)cut--;
                if(cut>start && info.title.charAt(cut-1)>=0xd800 && info.title.charAt(cut-1)<=0xdbff)cut--;
                if(cut<=start)break;
                rawText(g,row==2?info.title.substring(start):info.title.substring(start,cut),
                    x,titleY()+titleStep()*row,available,key,Pink.INK);
                start=cut;
            }
            text(g,"U   "+info.owner+(info.team.length()>0?"  · 联合投稿  ›":"  ›"),x,ownerY(),available,small,Pink.WINE);
            text(g,(info.multipart?"P"+(info.index+1)+" / "+info.partCount+"   ·   ":"")+info.duration(),x,durationY(),available,key,Pink.WINE);
            int playWidth=info.multipart?259:428,py=playY(),by=bottomY();
            card(g,20,py,playWidth,58,Pink.MAIN,Pink.MAIN);
            String action=resume>0?"续播  "+VideoInfo.clock(resume):"播放视频";
            text(g,"▶   "+action,46,py+15,playWidth-42,med,Pink.ON_PINK);
            if(info.multipart){
                card(g,291,py,157,58,Pink.WHITE,Pink.LINE);
                text(g,"D   选集",324,py+17,112,key,Pink.INK);
            }
            card(g,460,py,160,58,Pink.WHITE,Pink.LINE);
            text(g,"C   评论",495,py+17,119,key,Pink.INK);
            String line=playStatus.length()>0?playStatus:info.multipart?info.partTitle():"360p     /     Wi-Fi";
            if(info.hasAlbum()){
                card(g,20,by,152,47,Pink.WHITE,Pink.LINE);
                text(g,"H   合集",48,by+10,113,key,Pink.WINE);
                text(g,line,185,by+10,info.downloadable?115:265,small,Pink.SECOND);
            }else text(g,line,24,by+10,info.downloadable?277:419,small,Pink.SECOND);
            if(info.downloadable){
                card(g,307,by,138,47,Pink.WHITE,Pink.LINE);
                text(g,"X   离线",329,by+10,108,key,Pink.WINE);
            }
            card(g,460,by,160,47,Pink.FOCUS,Pink.LINE);
            text(g,"M   更多",495,by+10,118,key,Pink.WINE);
            foot(g,info.multipart?"回车 播放  B 从头  D 选集  U 空间  C 评论  M 更多  R 刷新  Back 返回":
                "回车 播放  B 从头  U 空间  C 评论  M 更多  R 刷新  Back 返回");
            return;
        }
        int dy=tall()?(Layout.dh()-43-66-270)/2:0;
        for(int i=0;i<4;i++){
            int cell=(w-40)/4,x=20+cell*i;
            boolean done=i<step;
            rect(g,x+3,137+dy,cell-6,7,done?Pink.MAIN:(i==step?Pink.WINE:Pink.LINE));
            text(g,stages[i],x+5,154+dy,cell-7,small,(i<=step)?Pink.WINE:Pink.SECOND);
        }
        card(g,20,196+dy,w-40,211,Pink.WHITE,Pink.LINE);
        if(error!=null){
            text(g,stages[step]+"  /  连接未完成",40,217+dy,w-80,med,Pink.WINE);
            text(g,hint(),40,258+dy,w-80,small,Pink.INK);
            int split=Math.min(64,error.length());
            while(split>1 && adv(key,error.substring(0,split))>w-80)split--;
            text(g,error.substring(0,split),40,292+dy,w-80,key,Pink.INK);
            if(split<error.length())text(g,error.substring(split),40,321+dy,w-80,small,Pink.INK);
            text(g,"api.bilibili.com   /   "+elapsed+" ms",40,357+dy,w-80,small,Pink.SECOND);
        }else{
            text(g,messages[step],40,229+dy,w-80,med,Pink.INK);
            text(g,"正在加载视频信息…",40,287+dy,w-80,small,Pink.WINE);
            text(g,"按 Back 可随时返回",40,343+dy,w-80,small,Pink.SECOND);
        }
        foot(g,error==null?"Back  取消并返回":"R  重试       Back  返回");
    }
}

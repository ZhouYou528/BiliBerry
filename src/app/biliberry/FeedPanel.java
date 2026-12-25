package app.biliberry;
import net.rim.device.api.ui.*;
import net.rim.device.api.system.Bitmap;

final class FeedPanel extends BerryField implements FeedTarget {
    private final BiliBerry app;
    private final Home screen;
    private final String aid;
    final boolean danmaku,comments,child,picker,related;
    private final boolean profile,people,posts;
    private final Account owner;
    boolean profileActive(){return profile && owner!=null && owner==app.account && !owner.expired();}
    private final int scope;
    private static final String[] MAIN={"稍后再看","账号","搜索视频","观看历史","检查更新","首页布局   ›","高级选项   ›","弹幕样式   ›","退出应用"};
    private static final String[] ADVANCED={"运行日志","离线自检","联网测试"};
    private static final String[] EXPLANATIONS={"查看或导出本机记录","检查连接组件，无需联网","通过 Wi-Fi 加载测试视频详情"};
    private static final String MAIN_KEYS="oisyulad",ADVANCED_KEYS="ltw";
    private boolean advanced,layouts;
    private final FeedLayout layout;
    private GridView grid;
    private int pageStart,hotStart,target=-1,fillLeft;
    private boolean searchPaint,historyDirty;
    void historySaved(){
        if(mode()!=Catalog.HISTORY)return;
        historyDirty=true;
        if(shown && !menuOpen && pageStart==0 && pending==null && failed==null)
            request(Catalog.HISTORY,"",1);
    }
    private int hotStyle;
    private boolean windowed(Catalog c){return (!child || profile) && c!=null && c.mode!=Catalog.FOLDERS;}
    private int style(){return windowed(current) && layout!=null?layout.style():0;}
    private int visible(){return FeedLayout.size(style());}
    private void align(){
        if(windowed(current))top=FeedPages.top(current,pageStart,visible());
        else if(current!=null)top=FeedLayout.start(0,selected,top,current.count);
    }
    private void position(int start,int focus){
        pageStart=start;align();
        selected=Math.max(top,Math.min(focus-current.base,Math.min(current.count,top+visible())-1));
    }
    private void showWindow(int start,int focus,int budget){
        int end=current.base+current.count;
        if(start+visible()>end && current.more && budget>0){
            load(current.mode,current.query,current.page+1,focus,budget-1);
            return;
        }
        if((start>=end && end>0) || (start+visible()>end && current.more && current.count>=visible())){
            start=FeedPages.start(Math.max(current.base,end-(current.more?visible():1)),visible());
            focus=current.base+selected;
            notice=current.more?"没有新内容，按空格继续加载":"已到最后一页";
        }
        position(start,focus);
        remember();invalidate();covers();
    }
    private void applyLayout(int choice){
        layouts=menuOpen=advanced=moreKeys=false;
        if(grid!=null)grid.clear();
        boolean saved=layout.select(choice);
        if(!saved)notice="存储不可用，布局仅本次生效";
        else if(mode()==Catalog.FOLDERS)notice="布局已保存，打开收藏夹即可查看";
        else if(failed==null)notice="";
        if(windowed(current)){
            int focus=current.base+selected;
            position(FeedPages.start(focus,visible()),focus);
            if(pending==null && failed==null){showWindow(pageStart,focus,3);return;}
        }
        if(pending==null && failed==null)covers();
        invalidate();
    }
    private int afterLogin=-1,cursorMode=-1;
    private static final String[] GUEST={"热门","搜索","历史","登录"};
    private static final String[] MEMBER={"推荐","动态","热门","收藏"};
    private static final int[] TABS={Catalog.RECOMMEND,Catalog.DYNAMIC,Catalog.HOT,Catalog.FOLDERS};
    private Catalog folders;
    private String accountNotice="";
    void accountNotice(String value){accountNotice=value;message(value);}
    private int folderFocus,folderTop;
    private String[] cursors;
    private String folderName="";
    private final Font body=Font.getDefault().derive(Font.PLAIN,21);
    private final Font meta=Font.getDefault().derive(Font.PLAIN,17);
    private final Font badge=Font.getDefault().derive(Font.BOLD,15);
    private final Font brand=Font.getDefault().derive(Font.BOLD,28);
    private Catalog current,hot,pending,failed;
    private int revision;
    private int selected,top,hotFocus,option;
    private FeedTask job,warm;
    private Catalog warmBatch;
    private int warmTop,warmSize,warmDirection;
    private boolean shown,menuOpen,reading,moreKeys;
    private String notice="",upgrade="";
    void offer(String version){upgrade=version;invalidate();}
    private String[] lines;
    private int lineCount,lineTop;
    FeedPanel(BiliBerry a,Home h,int mode,String id){
        app=a;screen=h;aid=id;scope=mode;child=id!=null;
        profile=Catalog.profile(mode);people=Catalog.people(mode);posts=mode==Catalog.POSTS;
        owner=profile?a.account:null;
        layout=child && mode!=Catalog.UPLOADS?null:new FeedLayout();
        danmaku=mode==Catalog.DANMAKU;
        comments=danmaku || mode==Catalog.COMMENTS || mode==Catalog.THREAD;
        picker=mode==Catalog.FOLDERS;related=mode==Catalog.RELATED;
    }
    private int first(){return app.account==null?Catalog.HOT:Catalog.RECOMMEND;}
    void login(){menuOpen=false;invalidate();app.login();}
    void resetFeed(){
        if(grid!=null)grid.clear();
        pageStart=hotStart=0;target=-1;
        moreKeys=false;cancel();current=hot=pending=failed=folders=null;accountNotice="";
        cursors=null;folderName="";selected=top=0;
        int initial=app.account!=null && afterLogin>=0?afterLogin:first();afterLogin=-1;
        request(initial,"",1);
    }
    void loginReady(boolean success,boolean invalid){
        // Never replace a user's search or open the home tab above a newer screen.
        if(mode()==Catalog.SEARCH){invalidate();return;}
        if(current==null && pending==null && failed==null){
            request(first(),"",1);
            if(!success)accountNotice(invalid?"登录已失效，请按 I 重新扫码":"账号验证暂不可用，稍后重开可重试");
        }else invalidate();
    }
    void resume(){
        if(shown || app.background)return;shown=true;
        if(profile && !profileActive()){expired();return;}
        if(app.account==null)afterLogin=-1;
        if(picker && app.account==null){
            current=pending=null;failed=new Catalog(scope,aid,1);message("登录失效，请按 Back 返回并重新扫码");return;
        }
        if(historyDirty && mode()==Catalog.HISTORY){
            request(Catalog.HISTORY,"",1);return;
        }
        if(pending==null && current!=null && revision!=app.savedRevision() && (current.mode==Catalog.LATER ||
            current.mode==Catalog.FOLDERS || current.mode==Catalog.FAVORITES || current.discussion())){
            revision=app.savedRevision();request(current.mode,current.query,windowed(current)?1:current.page);return;
        }
        if(pending!=null){
            load(pending.mode,pending.query,pending.page,target,fillLeft);
        }
        else if(current==null && failed==null && (child || !app.restoring()))request(child?scope:first(),child?aid:"",1);
        else covers();
    }
    void suspend(){shown=false;cancel();if(grid!=null)grid.clear();}
    private void expired(){
        cancel();current=pending=failed=null;lines=cursors=null;reading=false;
        message("登录已失效，请返回首页重新扫码");
    }
    private void stopWarm(){
        if(warm!=null){warm.cancel();warm=null;}
        warmBatch=null;
    }
    private FeedTask promote(){
        FeedTask task=warm;
        warm=null;warmBatch=null;
        task.promote();
        return task;
    }
    private void cancel(){
        stopWarm();
        if(job!=null){job.cancel();job=null;}
    }
    void message(String s){notice=s;invalidate();}
    Catalog catalog(){return current;}
    boolean removeLater(){
        if(menuOpen || mode()!=Catalog.LATER || pending!=null || failed!=null || current==null || current.count==0)return false;
        Item item=current.items[selected];
        if(item.aid.length()>0)app.write(Change.UNQUEUE,item.aid,"","",item.title);
        else message("缺少编号，请刷新列表");
        return true;
    }
    private void remember(){
        if(current!=null && current.mode==Catalog.HOT){
            hot=current;hotFocus=selected;hotStart=pageStart;hotStyle=style();
        }
    }
    void request(int mode,String query,int number){load(mode,query,number,-1,3);}
    private void load(int mode,String query,int number,int focus,int budget){
        if(profile && !profileActive()){expired();return;}
        if(number<1 || number>999)return;
        if(number==1)historyDirty=false;
        if(Catalog.personal(mode) && app.account==null){
            if(child)message("登录已失效，请返回首页重新扫码");else{afterLogin=mode;login();}
            return;
        }
        if(Catalog.cursor(mode)){
            if(number>100)return;
            if(number==1)query="";
            else{
                if(cursorMode!=mode || cursors==null || cursors[number-1]==null)return;
                query=cursors[number-1];
            }
        }
        Catalog batch=warmBatch;
        FeedTask reuse=focus>=0 && batch!=null && batch.mode==mode && batch.page==number &&
            batch.query.equals(query)?promote():null;
        moreKeys=false;remember();cancel();failed=null;pending=null;notice="";reading=false;lines=null;menuOpen=advanced=layouts=false;
        pending=reuse!=null?batch:new Catalog(mode,query,number);
        target=focus;fillLeft=budget;searchPaint=false;
        invalidate();
        if(!shown)return;
        if(reuse!=null){job=reuse;return;}
        job=new FeedTask(app,this,pending,null);
        try{job.start();}catch(Throwable e){finish(job,pending,false,"memory");}
    }
    private void cursor(Catalog c){
        if(Catalog.cursor(c.mode)){
            if(c.page==1 || cursors==null){cursors=new String[100];cursors[0]="";cursorMode=c.mode;}
            if(c.page>=100)c.more=false;
            if(c.more){
                for(int i=0;i<c.page;i++)if(c.offset.equals(cursors[i]))c.more=false;
                if(c.more)cursors[c.page]=c.offset;
            }
        }else cursors=null;
    }
    public void finish(FeedTask who,Catalog c,boolean cover,String error){
        if(!shown || who==null)return;
        if(profile && !profileActive()){expired();return;}
        if(who==warm){
            warm=null;warmBatch=null;
            if(!CoverCache.room() || "OutOfMemoryError".equals(error) || "low memory".equals(error)){
                app.covers.around(current,top,visible(),false);return;
            }
            if(error!=null)return;
            if(!cover){
                Catalog joined;
                try{joined=FeedPages.join(current,c);}
                catch(OutOfMemoryError low){app.covers.around(current,top,visible(),false);return;}
                // A speculative merge must never evict the active or previous screen.
                if(joined.base!=current.base && joined.base>pageStart-visible())return;
                cursor(c);joined.more=c.more;
                selected+=current.base-joined.base;
                current=joined;align();remember();invalidate();
                preload(1);
            }else if(warmDirection==1)preload(-1);
            return;
        }
        if(who!=job)return;
        job=null;
        // The user may have turned the page after a low-memory skip was queued.
        if("low memory".equals(error)){
            app.covers.around(current,top,visible(),false);
            if(cover)covers();
            else load(c.mode,c.query,c.page,target,fillLeft);
            return;
        }
        if(cover){
            if(error==null)preload(0);
            else if(!CoverCache.room() || "OutOfMemoryError".equals(error))app.covers.around(current,top,visible(),false);
            return;
        }
        pending=null;
        if(error!=null){
            if(c.personal() && (error.equals("API -101") || error.equals("HTTP 401"))){
                app.switchAccount(null);
                if(profile){expired();return;}
                if(child){current=null;failed=c;message("登录已失效，请返回首页重新扫码");return;}
                accountNotice("登录失效，请按 I 重新扫码");return;
            }
            failed=c;
            message("API 22115".equals(error) || "API 22118".equals(error)?"该列表因隐私设置不可见":
                "API -352".equals(error)?"B 站暂未允许访问，请稍后按 R 重试":
                "HTTP 412".equals(error)?"B 站未接受请求 (412)，请稍后重试":
                error.startsWith("API ")?error+"   服务暂不可用，按 R 重试":
                error.startsWith("CERT")?"请检查手机时间和网络后重试":"加载失败，检查 Wi-Fi 后按 R 重试");
            return;
        }
        cursor(c);
        if(c.mode!=Catalog.FAVORITES){folders=null;folderName="";}
        if(!windowed(c) && !danmaku && !c.personal() && c.count==0 && c.page>1 && current!=null){
            current.more=false;message("已到最后一页");return;
        }
        revision=app.savedRevision();
        notice=accountNotice;accountNotice="";
        if(windowed(c)){
            int focus=target;
            target=-1;
            if(focus>=0){
                int base=current.base;
                current=FeedPages.join(current,c);
                selected+=base-current.base;
            }else{
                current=c;selected=pageStart=top=focus=0;
            }
            if(c.mode==Catalog.SEARCH){
                searchPaint=true;
                if(c.page==1)menuOpen=advanced=layouts=reading=moreKeys=false;
            }
            showWindow(FeedPages.start(focus,visible()),focus,fillLeft);
            return;
        }
        current=c;selected=top=pageStart=0;
        invalidate();covers();
    }
    public void cover(FeedTask who,String path,Bitmap image){
        if(!shown || who==null)return;
        if(who==warm){
            if(!CoverCache.room()){
                stopWarm();app.covers.around(current,top,visible(),false);return;
            }
            app.covers.put(path,image,current,top);
            return;
        }
        if(who!=job)return;
        if(Item.avatar(path) && !people){
            if(app.account!=null && app.account.face.equals(path))app.avatar=image;
        }else{
            app.covers.put(path,image,current,top);
            int style=style();
            if(style!=0 && grid!=null)for(int i=top;i<Math.min(top+visible(),current.count);i++)
                if(path.equals(current.items[i].picture))grid.prepare(style,i-top,image);
        }
        invalidate();
    }
    private static int include(String[] paths,int count,String path){
        for(int i=0;i<count;i++)if(path.equals(paths[i]))return count;
        paths[count]=path;return count+1;
    }
    private void covers(){
        if(comments || picker || !shown || current==null || pending!=null || menuOpen)return;
        align();
        int style=style(),size=FeedLayout.size(style);
        FeedTask reuse=warm!=null && warmBatch==null && warmTop==top && warmSize==size?promote():null;
        cancel();
        app.covers.around(current,top,size,(windowed(current) || related) && CoverCache.room());
        if(grid!=null)grid.clear();
        if(style!=0 && grid==null)grid=new GridView(this);
        String[] paths=new String[size+1];int count=0;
        if(reuse==null && !child && app.account!=null && app.avatar==null && app.account.face.length()>0 &&
            System.currentTimeMillis()>=app.avatarRetry){
            paths[count++]=app.account.face;app.avatarRetry=System.currentTimeMillis()+30000L;
        }
        for(int i=top;i<Math.min(top+size,current.count);i++){
            String path=current.items[i].picture;
            if(path.length()==0)continue;
            Bitmap image=app.covers.get(path);
            if(image!=null){
                if(style!=0)grid.prepare(style,i-top,image);
                continue;
            }
            count=include(paths,count,path);
        }
        if(reuse!=null){
            // The already running image job now paints the newly visible screen.
            job=reuse;return;
        }
        if(count>0){
            job=new FeedTask(app,this,current,paths);
            try{job.start();}catch(Throwable e){job=null;}
        }else preload(0);
    }
    // Only start after visible images. Step 0 may cross one API boundary,
    // then step 1 fills the next screen and step -1 fills holes behind us.
    private void preload(int step){
        if(!shown || menuOpen || pending!=null || failed!=null || job!=null || warm!=null ||
            (!windowed(current) && !related))return;
        int size=visible();
        if(!CoverCache.room()){
            app.covers.around(current,top,size,false);return;
        }
        if(app.covers.capacity()<size*3 || (current.count<=size && !current.more))return;
        int start=related?selected:pageStart-current.base;
        try{
            if(step==0 && windowed(current) && current.more && start+size<=current.count &&
                start+2*size>current.count){
                boolean cursor=Catalog.cursor(current.mode);
                warmBatch=new Catalog(current.mode,cursor?current.offset:current.query,current.page+1);
                warm=new FeedTask(app,this,warmBatch,null);
                warm.prefetch();return;
            }
            for(int direction=step<0?-1:1;direction>=-1;direction-=2){
                int offset=start+direction*size;
                if(offset<0 || offset>=current.count)continue;
                int first=Math.max(0,Math.min(offset,current.count-size));
                String[] paths=new String[size];int count=0;
                for(int i=first;i<Math.min(first+size,current.count);i++){
                    String path=current.items[i].picture;
                    if(path.length()==0 || app.covers.get(path)!=null)continue;
                    count=include(paths,count,path);
                }
                if(count==0)continue;
                warmTop=first;warmSize=size;warmDirection=direction;
                warm=new FeedTask(app,this,current,paths);
                warm.prefetch();return;
            }
        }catch(Throwable e){
            stopWarm();app.covers.around(current,top,size,false);
        }
    }
    void retry(){
        if(reading)return;
        Catalog c=failed!=null?failed:current;
        if(c!=null){
            if(failed!=null)load(c.mode,c.query,c.page,target,3);
            else request(c.mode,c.query,windowed(c)?1:c.page);
        }
    }
    void tab(int which){
        if(child)return;
        menuOpen=false;moreKeys=false;
        if(which==1){app.search();return;}
        if(which==Catalog.HOT && hot!=null){
            folders=null;folderName="";cursors=null;
            cancel();pending=null;failed=null;notice="";
            current=hot;target=-1;
            int focus=current.base+hotFocus;
            int start=FeedPages.start(focus,visible());
            if(hotStyle==style())start=hotStart;
            showWindow(start,focus,3);
        }else request(which,"",1);
    }
    void keys(){if(!menuOpen && !reading && !child){moreKeys=!moreKeys;invalidate();}}
    boolean back(){
        if(moreKeys){moreKeys=false;invalidate();return true;}
        if(menuOpen){menu();return true;}
        if(reading){reading=false;lines=null;invalidate();return true;}
        if((pending!=null || failed!=null) && current!=null){
            cancel();pending=null;failed=null;notice="";invalidate();covers();return true;
        }
        if(!child && mode()==Catalog.FAVORITES && folders!=null){
            cancel();current=folders;folders=null;folderName="";
            selected=folderFocus;top=folderTop;notice="";invalidate();covers();return true;
        }
        if(!child && mode()!=first()){tab(first());return true;}
        return false;
    }
    private int mode(){return pending!=null?pending.mode:failed!=null?failed.mode:current!=null?current.mode:scope;}
    void menu(){
        if(child)return;
        if(menuOpen && (advanced || layouts)){
            option=advanced?6:5;advanced=layouts=false;invalidate();return;
        }
        advanced=layouts=false;
        moreKeys=false;menuOpen=!menuOpen;option=0;invalidate();
        if(menuOpen)stopWarm();
        if(!menuOpen && job==null)covers();
    }
    boolean menuKey(char k){
        if(!menuOpen)return false;
        if(k==27)return back();
        if(k=='m'){menu();return true;}
        if(layouts){if(k=='l'){option=(option+1)%FeedLayout.LABEL.length;invalidate();}return true;}
        int index=(advanced?ADVANCED_KEYS:MAIN_KEYS).indexOf(k);
        if(index>=0){option=index;choose();}
        return true;
    }
    private void diagnostic(){
        char key=ADVANCED_KEYS.charAt(option);
        if(key=='l')app.logs();
        else if(key=='t')app.network(true);
        else if(key=='w')app.network(false);
    }
    void choose(){
        if(profile && !profileActive()){expired();return;}
        if(menuOpen){
            if(advanced){diagnostic();return;}
            if(layouts){applyLayout(option);return;}
            if(option==5){layouts=true;option=layout.style();invalidate();return;}
            if(option==6){advanced=true;option=0;invalidate();return;}
            if(option==7){app.playerSettings();return;}
            menuOpen=false;invalidate();
            if(option==0)tab(Catalog.LATER);
            else if(option==1)login();
            else if(option==2)app.search();
            else if(option==3)tab(Catalog.HISTORY);
            else if(option==4)app.updates();
            else screen.leave();
            return;
        }
        if(reading){back();return;}
        if(failed!=null){retry();return;}
        if(pending!=null || current==null || current.count==0)return;
        if(people){app.browse(Catalog.UPLOADS,current.items[selected].entryId);return;}
        if(comments || (posts && !hasVideo())){expand();return;}
        if(picker){action('a');return;}
        if(related){app.chooseRelated(screen,current.items[selected]);return;}
        remember();Item item=current.items[selected];
        if(current.mode==Catalog.FOLDERS){
            folders=current;folderFocus=selected;folderTop=top;folderName=item.title;
            request(Catalog.FAVORITES,item.folder,1);return;
        }
        app.network(false,item.bv,item.picture,item.watchCid,item.second);
    }
    void thread(){
        if(pending!=null || failed!=null || current==null || current.count==0)return;
        if(posts && profileActive()){
            Item post=current.items[selected];
            if(post.bv.length()>0)app.network(false,post.bv,post.picture,"",0);
            return;
        }
        if(danmaku){app.playMoment(screen,current.items[selected].second);return;}
        if(scope!=Catalog.COMMENTS)return;
        Item item=current.items[selected];
        if(item.rpid.length()>0)app.browse(Catalog.THREAD,aid+"/"+item.rpid);
        else message("此评论暂无回复编号");
    }
    void action(char k){
        if(pending!=null || failed!=null || current==null)return;
        Item item=current.count==0?null:current.items[selected];
        if(posts && k=='w' && !reading && item!=null && profileActive()){
            expand();
        }else if(picker && item!=null && (k=='a' || k=='x')){
            app.write(k=='a'?Change.ADD:Change.REMOVE,aid,item.folder,"",item.title);
        }else if(comments && k=='w' && scope==Catalog.COMMENTS){
            app.write(Change.COMMENT,aid,"","","视频评论");
        }else if(comments && k=='a' && item!=null && item.rpid.length()>0){
            int split=aid.indexOf('/');
            String video=split<0?aid:aid.substring(0,split);
            String root=split<0?item.rpid:aid.substring(split+1);
            app.write(Change.COMMENT,video,root,item.rpid,"回复 "+item.owner);
        }
    }
    void next(int d){
        if(reading){moveText(9*d);return;}
        if(pending!=null || failed!=null || current==null || menuOpen)return;
        if(windowed(current)){
            int start=pageStart+visible()*d;
            if(start<current.base){message(current.base==0?"已在第一页":"已到缓存起点，按 R 回到开头");return;}
            if(d>0 && !FeedPages.more(current,pageStart,visible())){message("已到最后一页");return;}
            if(current.count<visible() && d>0)start=current.base;
            notice="";showWindow(start,start,3);return;
        }
        if(related){
            if(current.count==0)return;
            selected=Math.max(0,Math.min(current.count-1,selected+3*d));
            top=Math.min(selected,Math.max(0,current.count-3));notice="";invalidate();covers();return;
        }
        if(d>0 && !current.more || d<0 && current.page<=1){
            message(d>0?"已到最后一页":"已在第一页");return;
        }
        request(current.mode,current.query,current.page+d);
    }
    boolean horizontal(int direction){
        if(style()==0 || menuOpen || reading)return false;
        return navigationMovement(direction,0,0,0);
    }
    void move(int delta){navigationMovement(0,delta,0,0);}
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(dx==0 && dy==0)return false;
        int step=(dy==0?dx:dy)>0?1:-1;
        if(menuOpen){option=Math.max(0,Math.min(menuItems().length-1,option+step));invalidate();return true;}
        if(reading){moveText(step);return true;}
        if(dy==0 && style()==0){next(step);return true;}
        if(pending!=null || failed!=null || current==null || current.count==0)return true;
        if(windowed(current)){
            int stride=dy==0?1:FeedLayout.columns(style());
            int cell=selected-top+step*stride;
            if(cell>=visible() || cell<0){
                if((step<0 && pageStart<=current.base) || (step>0 && !FeedPages.more(current,pageStart,visible())))return true;
                int start=pageStart+step*visible();
                notice="";showWindow(start,pageStart+cell,3);return true;
            }
        }
        int index=FeedLayout.step(style(),selected,current.count,dx,dy);
        if(index==selected)return true;
        selected=index;notice="";
        int old=top;
        align();
        if(top!=old)covers();
        invalidate();return true;
    }
    protected boolean navigationClick(int status,int time){choose();return true;}
    protected boolean touchEvent(TouchEvent event){
        if(event.getEvent()!=TouchEvent.CLICK)return super.touchEvent(event);
        int x=event.getX(1),y=event.getY(1);
        if(menuOpen){
            int height=menuHeight();
            if(y>=74 && y<74+menuItems().length*height){option=(y-74)/height;choose();}
            else menu();
        }
        else if(reading){
            if(y<95)back();
            else if(y>=441){if(danmaku || posts){if(x<300 && (!posts || hasVideo()))thread();else back();}else if(x<300)thread();else action('a');}
            else moveText(y<260?-8:8);
        }
        else if(y<61){
            if(child)screen.onClose();
            else if(app.account!=null && x>=accountStart())login();else if(x>=223)app.search();else menu();
        }else if(y<111){
            if(x>=498)next(x<568?-1:1);
            else if(!child && mode()==Catalog.SEARCH){
                if(x<163)back();else if(x<304)app.search();
            }
            else if(posts && x<310){
                if(x<160)choose();
                else if(hasVideo())action('w');
            }
            else if(danmaku && x<310)thread();
            else if(comments && x<300){if(x<150)thread();else action(scope==Catalog.THREAD?'a':'w');}
            else if(picker && x<300)action(x<150?'a':'x');
            else if(!child && mode()==Catalog.LATER && x>=345 && x<418)removeLater();
            else if(!child && x<298){
                int which=Math.max(0,(x-5)/74);
                if(app.account==null && which==3)login();
                else tab(app.account==null?which:TABS[which]);
            }
        }else if(y>=441){
            if(failed!=null)retry();
            else if(upgrade.length()>0 && notice.length()==0)app.updates();
            else next(x<320?-1:1);
        }
        else if(failed!=null)retry();
        else if(pending==null && current!=null){
            int cell=style()==0?(y-111)/110:FeedLayout.hit(style(),x,y,current.count-top);
            int index=top+cell;
            if(cell>=0 && index<current.count){selected=index;invalidate();choose();}
        }
        return true;
    }
    static int fit(Font font,String text,int start,int width){
        int lo=start,hi=Math.min(start+100,text.length());
        while(lo<hi){
            int mid=(lo+hi+1)/2;
            if(font.getAdvance(text.substring(start,mid))<=width)lo=mid;
            else hi=mid-1;
        }
        if(lo>start && lo<text.length() && highSurrogate(text.charAt(lo-1)))lo--;
        return Math.max(start+1,lo);
    }
    private static boolean highSurrogate(char c){return c>=0xd800 && c<=0xdbff;}
    private void expand(){
        String s=current.items[selected].title;
        lines=new String[80];lineCount=lineTop=0;
        for(int pos=0;pos<s.length() && lineCount<lines.length;){
            int end=fit(body,s,pos,getWidth()-62);
            lines[lineCount++]=s.substring(pos,end);pos=end;
        }
        reading=true;invalidate();
    }
    private void moveText(int d){
        lineTop=Math.max(0,Math.min(lineCount-10,lineTop+d));invalidate();
    }
    private static final int INK=0x24232C,MUTED=0x696774,FAINT=0xF5F5F8,
        DIVIDER=0xECECF0,ROSE=0xDD3769,WASH=0xFFF1F5;
    private void pill(Graphics g,int x,int y,int w,int h,int color){
        int r=Math.min(w,h);
        g.setColor(color);g.fillRoundRect(x,y,w,h,r,r);
    }
    private int accountStart(){
        return getWidth()-20-49-Math.min(128,small.getAdvance(app.account.name));
    }
    private boolean hasVideo(){
        return posts && pending==null && failed==null && current!=null && current.count>0 &&
            current.items[selected].bv.length()>0;
    }
    private String profileTitle(){
        return scope==Catalog.FOLLOWING?"我的关注":scope==Catalog.FANS?"我的粉丝":
            posts?"我的动态":aid.length()==0?"我的投稿":"TA 的投稿";
    }
    private void header(Graphics g){
        int w=getWidth();
        rect(g,0,0,w,getHeight(),Pink.WHITE);
        if(menuOpen && (advanced || layouts)){
            rect(g,0,0,w,62,Pink.MAIN);
            text(g,layouts?"‹  首页布局":"‹  高级选项",20,16,400,brand,Pink.INK);
            right(g,"v"+BiliBerry.VERSION,w-24,20,small,Pink.INK);return;
        }
        if(child){
            rect(g,0,0,w,62,Pink.MAIN);
            if(profile){
                text(g,"‹  "+profileTitle(),20,13,300,brand,Pink.INK);
                if(profileActive()){
                    String name=scope==Catalog.UPLOADS && aid.length()>0?
                        (current!=null && current.count>0 && current.items[0].owner.length()>0?
                        current.items[0].owner:"UID "+aid):owner.name;
                    int x=Math.max(324,w-24-small.getAdvance(name));
                    text(g,name,x,19,w-x-22,small,Pink.INK);
                }
                return;
            }
            text(g,danmaku?"‹  轻弹幕":related?"‹  相关推荐":picker?"‹  选择收藏夹":scope==Catalog.THREAD?"‹  楼中楼":"‹  视频评论",20,13,340,brand,Pink.INK);
            right(g,danmaku?"每 6 分钟一段":related?"视频":picker?"账号收藏":scope==Catalog.THREAD?"全部回复":"热门评论",w-24,19,small,Pink.INK);
            return;
        }
        drawBrand(g,false);
        int end=app.account==null?w-30:accountStart()-28;
        int searchTop=13;
        pill(g,223,searchTop,end-223,42,FAINT);
        g.setColor(MUTED);
        g.drawRoundRect(239,searchTop+11,16,16,16,16);g.drawRoundRect(240,searchTop+12,14,14,14,14);
        g.drawLine(253,searchTop+25,260,searchTop+32);g.drawLine(253,searchTop+24,260,searchTop+31);
        Catalog c=pending!=null?pending:failed!=null?failed:current;
        String label=c!=null && c.mode==Catalog.SEARCH?c.query:"搜索视频或 BV 号";
        if(c!=null && c.mode==Catalog.HISTORY && app.account!=null)label="观看历史";
        if(c!=null && c.mode==Catalog.FAVORITES)label=folderName;
        if(c!=null && c.mode==Catalog.LATER)label="稍后再看";
        else if(app.account!=null && label.equals("搜索视频或 BV 号"))label="搜索视频";
        text(g,label,272,searchTop+9,end-308,meta,MUTED);
        text(g,"S",end-28,searchTop+9,22,small,MUTED);
        if(app.account!=null){
            int x=accountStart();
            ProfilePanel.avatar(this,g,app.account,app.avatar,x,12);
            text(g,app.account.name,x+49,20,w-x-69,small,INK);
        }
    }
    private void bar(Graphics g){
        if(hasVideo()){
            text(g,"回车  视频详情",22,75,135,small,ROSE);
            text(g,"W  全文",176,75,125,small,MUTED);
        }else if(profile)text(g,people?"回车  查看投稿":posts?"回车  查看全文":"最新发布",22,75,275,small,MUTED);
        else if(child)text(g,danmaku?"T  从选中时间播放":related?"回车打开视频":picker?"回车  收藏       X  移出":scope==Catalog.THREAD?
            "回车  全文       A  回复":"T  楼中楼       W  写评论",22,75,300,small,MUTED);
        else if(mode()==Catalog.SEARCH){
            text(g,"‹  搜索结果",20,73,139,key,ROSE);
            text(g,"S  换关键词",172,75,130,meta,MUTED);
        }else for(int i=0;i<4;i++){
            int x=20+i*74;
            int active=mode()==Catalog.FAVORITES?Catalog.FOLDERS:mode();
            boolean member=app.account!=null,on=(member?TABS[i]:i)==active;
            text(g,(member?MEMBER:GUEST)[i],x,73,72,on?key:small,on?ROSE:MUTED);
            if(on)pill(g,x+2,103,38,5,Pink.MAIN);
        }
        Catalog c=pending!=null?pending:failed!=null?failed:current;
        if(c!=null){
            boolean paged=windowed(c);
            if(pending==null && failed==null && c.count>0){
                if(c.mode==Catalog.LATER)text(g,"X 移出",341,76,68,meta,ROSE);
                else if(paged){
                    String range=(c.base+top+1)+"–"+(c.base+Math.min(c.count,top+visible()));
                    right(g,range,404,76,meta,MUTED);
                }else right(g,(selected+1)+" / "+c.count,390,76,meta,MUTED);
            }
            int number=paged?((pending!=null || failed!=null?Math.max(0,target):pageStart)/visible()+1):c.page;
            String page=related?"跳 3 条":"第 "+number+(danmaku?" 段":" 页");
            right(g,page,497,76,number>999?badge:meta,INK);
            for(int i=0;i<2;i++){
                int x=512+i*57;
                pill(g,x,67,46,36,FAINT);
                boolean enabled=paged?(i==0?pageStart>c.base:FeedPages.more(c,pageStart,visible())):
                    related?(i==0?selected>0:selected+1<c.count):i==0?c.page>1:c.more;
                if(pending!=null || failed!=null)enabled=false;
                g.setColor(enabled?INK:0xBCBAC4);
                for(int j=0;j<3;j++){
                    int m=x+17+j+(i==0?0:7),o=m+(i==0?7:-7);
                    g.drawLine(m,85,o,78);g.drawLine(m,85,o,92);
                }
            }
        }
    }
    private void picture(Graphics g,Item item,int rank,int y){
        int x=23;Bitmap image=app.covers.get(item.picture);
        if(image!=null)g.drawBitmap(x,y,128,72,image,0,0);
        else{
            g.setColor(0xF8E8EF);g.fillRoundRect(x,y,128,72,12,12);
            text(g,rank<10?"0"+rank:""+rank,x+12,y+12,94,brand,0xBC7891);
        }
        if(item.time.length()>0){
            int tw=badge.getAdvance(item.time)+12;
            g.setColor(0x332B36);g.fillRoundRect(x+124-tw,y+47,tw,21,7,7);
            text(g,item.time,x+130-tw,y+48,tw,badge,Pink.WHITE);
        }
    }
    private void row(Graphics g,int n,int y){
        Item item=current.items[n];boolean chosen=selected==n;
        boolean postCover=posts && item.bv.length()>0 && item.picture.length()>0;
        int w=getWidth(),x=people?84:comments || picker || posts && !postCover?25:166,max=w-x-26;
        if(chosen){
            g.setColor(WASH);g.fillRoundRect(10,y+3,w-20,104,18,18);
            pill(g,10,y+21,5,68,Pink.MAIN);
        }else rect(g,x,y+109,max,1,DIVIDER);
        if(people){
            ProfilePanel.avatar(this,g,item.title,app.covers.get(item.picture),27,y+33);
            text(g,item.title,x,y+10,max-100,key,INK);
            if(item.stat.length()>0)right(g,item.stat,w-28,y+13,meta,ROSE);
            text(g,"UID "+item.entryId,x,y+42,max,meta,MUTED);
            text(g,item.owner.length()>0?"暂无签名":item.owner,x,y+68,max,small,MUTED);
            return;
        }
        if(!comments && !picker && (!posts || postCover))picture(g,item,1+n+(windowed(current)?current.base:(current.page-1)*current.items.length),y+19);
        if(comments || posts){
            text(g,item.owner,x,y+9,w-239,small,ROSE);
            right(g,item.time+"   "+item.stat,w-25,y+10,meta,MUTED);
        }
        String title=item.title;
        if(item.titleBreak==0)item.titleBreak=fit(body,title,0,max);
        int cut=item.titleBreak;
        int yy=y+(comments || posts?37:12);
        text(g,title.substring(0,cut),x,yy,max,body,INK);
        if(cut<title.length())text(g,title.substring(cut,Math.min(title.length(),cut+100)),x,yy+27,max,body,INK);
        if(!comments && !posts){
            String stat=item.stat;
            int reserved=meta.getAdvance(stat);
            text(g,item.owner,x,y+73,max-reserved-12,meta,MUTED);
            if(stat.length()>0)right(g,stat,w-26,y+73,meta,MUTED);
        }
    }
    private void hint(Graphics g,String s){
        int w=getWidth();rect(g,0,442,w,1,DIVIDER);
        text(g,s,22,451,w-37,meta,notice.length()==0?MUTED:ROSE);
    }
    private String keysForPage(){
        if(moreKeys)return app.account==null?"H 热门  I 登录  S 搜索  Y 历史  M → L 布局  U 更新  Q 返回":
            "G 推荐 D 动态 H 热门 F 收藏 I 我的 O 稍后 Y 历史 M → L 布局 Q 返回";
        if(failed!=null)return "R 重试    Back 返回";
        if(profile)return style()==0?"J 下  K 上  回车 打开  P / 空格 翻页  R 刷新  Back 返回":
            "B 左  N 右  J 下  K 上  回车 打开  P / 空格 翻页  Back 返回";
        if(picker)return "J 下  K 上  回车 收藏  X 移出  P / 空格 翻页  Back 返回";
        if(related)return "J 下  K 上  回车 打开  P / 空格 跳转  Back 返回";
        if(danmaku)return "J / K 选  回车 全文  T 播放  P / 空格 换段  Back 返回";
        if(comments)return "J 下  K 上  回车 全文  A 回复  P / 空格 翻页  Back 返回";
        if(style()!=0)return "B 左  N 右  J 下  K 上  回车 打开  P / 空格 翻页  M 菜单  Q 更多";
        if(mode()==Catalog.LATER)return "J 下  K 上  回车 打开  X 移出  R 刷新  Back 返回";
        if(mode()==Catalog.HISTORY)return "J 下   K 上   回车 续播   P / 空格 翻页   Back 返回";
        if(mode()==Catalog.FOLDERS)
            return "J 下   K 上   回车 打开   P / 空格 翻页   Q 更多   Back 返回";
        return "J 下  K 上  回车 打开  P / 空格 翻页  M 菜单  Q 更多";
    }
    private void footer(Graphics g){
        String keys=keysForPage();
        String status=failed!=null?"":notice.length()>0?notice:upgrade.length()>0?"U 查看新版本  "+upgrade:"";
        if(status.length()==0 && style()!=0 && pending==null && failed==null && current!=null && current.count>0 && !moreKeys){
            Item focus=current.items[selected];
            String author=focus.owner.length()==0?"":focus.owner+"  ·  ";
            status=author+focus.title;
        }
        if(status.length()==0){hint(g,keys);return;}
        int w=getWidth();
        rect(g,0,442,w,1,DIVIDER);
        text(g,status,22,443,w-37,badge,ROSE);
        text(g,keys,22,460,w-37,badge,MUTED);
    }
    private String[] menuItems(){return layouts?FeedLayout.LABEL:advanced?ADVANCED:MAIN;}
    private int menuHeight(){
        if(advanced)return Math.min(90,Math.max(1,(getHeight()-118)/ADVANCED.length));
        return layouts?90:40;
    }
    private void advancedRow(Graphics g,int i,int y,int h,int w){
        boolean focus=i==option;
        String shortcut=ADVANCED_KEYS.substring(i,i+1).toUpperCase();
        int top=y+(h-54)/2;
        text(g,ADVANCED[i],34,top,w-120,key,focus?ROSE:INK);
        text(g,EXPLANATIONS[i],34,top+31,w-120,meta,MUTED);
        int cy=y+h/2-2;
        g.setColor(focus?Pink.FOCUS:FAINT);
        g.fillRoundRect(w-75,cy-17,42,34,11,11);
        text(g,shortcut,w-54-small.getAdvance(shortcut)/2,cy-11,34,small,focus?Pink.WINE:MUTED);
    }
    private void paintMenu(Graphics g){
        int w=getWidth(),height=menuHeight();
        String[] options=menuItems();
        String shortcuts=MAIN_KEYS;
        for(int i=0;i<options.length;i++){
            int y=74+i*height;
            if(i==option){g.setColor(WASH);g.fillRoundRect(14,y,w-28,height-3,14,14);}
            if(advanced){advancedRow(g,i,y,height,w);continue;}
            if(layouts){
                GridView.diagram(g,i,36,y+24,i==option?ROSE:MUTED);
                text(g,options[i],116,y+12,w-240,key,i==option?ROSE:INK);
                text(g,FeedLayout.DESCRIPTION[i],116,y+45,w-240,meta,MUTED);
                if(i==layout.style())right(g,"当前",w-37,y+29,small,ROSE);
                continue;
            }
            String label=i==4?"检查更新   ·   v"+BiliBerry.VERSION:
                i==1?(app.account==null?"扫码登录":"账号   ·   "+app.account.name):options[i];
            text(g,label,35,y+8,w-150,key,i==option?ROSE:INK);
            if(i<shortcuts.length())right(g,shortcuts.substring(i,i+1).toUpperCase(),w-37,y+10,small,MUTED);
        }
        if(advanced){
            int base=getHeight()-39;
            rect(g,0,base,w,1,DIVIDER);
            text(g,"J 下    K 上    回车 打开    Back 返回",22,base+9,w-37,meta,MUTED);
            return;
        }
        hint(g,layouts?"J 下   K 上   回车 应用   Back 取消":"J 下    K 上    回车 选择    M / Back 收起");
    }
    private void paintText(Graphics g){
        Item item=current.items[selected];
        text(g,item.owner,29,84,getWidth()-226,key,ROSE);
        right(g,item.time+"   "+item.stat,getWidth()-31,85,meta,MUTED);
        for(int i=0;i<10 && lineTop+i<lineCount;i++)
            text(g,lines[lineTop+i],30,124+i*30,getWidth()-58,body,INK);
        if(posts)hint(g,(hasVideo()?"T  打开视频    ":"")+"J / K 滚动    Back 收起    "+Math.min(lineTop+10,lineCount)+" / "+lineCount);
        else hint(g,danmaku?"T 从这里播放    J 下   K 上    Back 收起":"J 下  K 上   "+(scope==Catalog.THREAD?"":"T 楼中楼  ")+"A 回复   Back 收起    "+Math.min(lineTop+10,lineCount)+" / "+lineCount);
    }
    protected void paint(Graphics g){
        header(g);
        if(profile && !profileActive()){
            text(g,"登录已失效，请返回首页重新扫码",28,212,getWidth()-58,med,INK);
            hint(g,"Back 返回");return;
        }
        if(menuOpen){paintMenu(g);return;}
        if(reading){paintText(g);return;}
        bar(g);
        if(pending!=null || current==null || current.count==0 || failed!=null){
            String s=!child && app.restoring() && pending==null && current==null?"正在恢复登录…":failed!=null?"暂时无法加载":pending!=null||current==null?"正在加载…":
                people?(scope==Catalog.FANS?"暂无粉丝":"还没有关注任何人"):posts?"暂无可显示的动态":
                scope==Catalog.UPLOADS?"暂无可播放的投稿":danmaku?"这一段没有可显示的弹幕":related?"暂无相关推荐":scope==Catalog.THREAD?"暂无公开回复":comments?"暂无公开评论":mode()==Catalog.LATER?"稍后再看为空":mode()==Catalog.FOLDERS?"还没有收藏夹":
                mode()==Catalog.FAVORITES?"本页没有可播放的视频":mode()==Catalog.DYNAMIC?"本页没有视频动态":
                mode()==Catalog.RECOMMEND?"暂无视频推荐":mode()==Catalog.HISTORY?"还没有观看历史":"没有找到视频";
            String t=failed!=null?notice:pending!=null||current==null?"正在通过 Wi-Fi 连接 B 站":
                danmaku?"P 上一段    空格 下一段    Back 返回":child && !profile?"按 Back 返回上一页":current.personal()?(current.more?"按空格查看下一页":"按 R 刷新，Back 返回"):
                mode()==Catalog.HISTORY?"仅显示账号中的视频记录，按 R 刷新":"按 S 换个关键词试试";
            text(g,s,28,212,getWidth()-58,med,INK);text(g,t,28,256,getWidth()-58,small,MUTED);
        }else if(style()!=0 && grid!=null){
            for(int i=0;i<visible() && top+i<current.count;i++){
                Item item=current.items[top+i];
                grid.draw(g,style(),i,item,app.covers.get(item.picture),top+i==selected,current.base+top+i+1,current.count-top);
            }
        }else for(int i=0;i<3 && top+i<current.count;i++)row(g,top+i,111+110*i);
        footer(g);
        if(searchPaint && current!=null && current.mode==Catalog.SEARCH && pending==null && failed==null){
            searchPaint=false;
            LogBook.note("SEARCH UI screen "+(pageStart/visible()+1)+" / "+current.count+" items");
        }
    }
}

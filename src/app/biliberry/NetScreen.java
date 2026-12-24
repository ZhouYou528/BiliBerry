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
    private FeedTask preview;
    private Bitmap detailImage;
    private final String listPicture;
    private boolean hidden;
    private String preferred;
    NetScreen(BiliBerry app,String id,String picture,String cid){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;listPicture=picture;preferred=cid;
        panel=new ProgressPanel();panel.id=id;panel.screen=this;add(panel);
    }
    void pauseCover(){
        hidden=true;detailImage=null;
        if(preview!=null){preview.cancel();preview=null;}
    }
    void resumeCover(){
        if(app.background)return;
        hidden=false;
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
        panel.show(0,null,null,0);
        try{active.begin();}catch(Throwable e){
            active.cancel();active=null;
            LogBook.failure("WORKER",e);
            panel.show(0,null,Codes.reason(e),0);
        }
    }
    void play(){play(false);}
    void play(boolean restart){
        if(!closed && active==null && !offline && panel.info!=null)
            app.stream(this,panel.info,restart?0:panel.resume);
    }
    void choosePart(int index){
        VideoInfo old=panel.info;
        panel.picking=false;
        if(old!=null && old.index!=index){
            if(detailRequest!=null){detailRequest.cancel();detailRequest=null;}
            old.forget();
            panel.info=old.select(index);preferred=panel.info.cid;
            panel.resume=WatchBook.position(panel.info);panel.playStatus="";
        }
        panel.refreshPicture();
    }
    void comments(){
        if(panel.info==null)return;
        if(panel.info.aid.length()>0)app.comments(panel.info.aid);
        else panel.result("此视频暂时无法查看评论");
    }
    private void clearDetail(){
        detailImage=null;
        if(preview!=null){preview.cancel();preview=null;}
        if(detailRequest!=null){detailRequest.cancel();detailRequest=null;}
        if(panel.info!=null)panel.info.forget();
    }
    void played(String result){
        if(!closed && panel.info!=null){
            panel.resume=WatchBook.position(panel.info);panel.result(result);
        }
    }
    protected boolean keyChar(char c,int status,int time){
        if(panel.picking){
            if(c==10 || c==13)choosePart(panel.cursor);
            else if(c=='j'||c=='J')panel.movePart(1);
            else if(c=='k'||c=='K')panel.movePart(-1);
            else if(c==' ')panel.movePart(7);
            else if(c=='p'||c=='P')panel.movePart(-7);
            else if(c=='d'||c=='D')panel.toggleParts();
            else return super.keyChar(c,status,time);
            return true;
        }
        if(panel.info!=null && (c=='d'||c=='D')){panel.toggleParts();return true;}
        if(panel.info!=null && (c=='b'||c=='B')){play(true);return true;}
        if(c=='c'||c=='C'){comments();return true;}
        if(panel.info!=null && (c=='p'||c=='P'||c==10||c==13)){play();return true;}
        if(c=='l'||c=='L'){app.logs();return true;}
        if(c=='w'||c=='W'){retry(false);return true;}
        if(c=='t'||c=='T'){retry(true);return true;}
        if(c=='r'||c=='R'||c==13||c==10){retry(offline);return true;}
        return super.keyChar(c,status,time);
    }
    protected void makeMenu(Menu menu,int instance){super.makeMenu(menu,instance);Pink.menu(menu);}
    public boolean onClose(){
        if(panel.picking){panel.toggleParts();return true;}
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
                    if(!hidden)resumeCover();
                }
                if(data!=null || error!=null || step==Inquiry.LOCAL_PASS)active=null;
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
    boolean picking;
    int cursor,resume;
    private int top;
    void toggleParts(){
        if(info==null || !info.multipart)return;
        picking=!picking;cursor=info.index;top=cursor/7*7;invalidate();
    }
    void movePart(int delta){
        cursor=Math.min(info.partCount-1,Math.max(0,cursor+delta));
        if(cursor<top || cursor>=top+7)top=cursor/7*7;
        invalidate();
    }
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(!picking)return false;
        if(dy!=0)movePart(dy>0?1:-1);
        else if(dx!=0)movePart(dx>0?7:-7);
        return true;
    }
    protected boolean navigationClick(int status,int time){
        if(picking){screen.choosePart(cursor);return true;}
        if(info==null)return false;
        screen.play();return true;
    }
    protected boolean touchEvent(net.rim.device.api.ui.TouchEvent e){
        if(info!=null && e.getEvent()==net.rim.device.api.ui.TouchEvent.CLICK){
            int x=e.getX(1),y=e.getY(1);
            if(picking){
                if(y<105)toggleParts();
                else if(y>=434)movePart(x<320?-7:7);
                else{
                    int n=top+(y-105)/47;
                    if(n<info.partCount)screen.choosePart(n);
                }
                return true;
            }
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
    private final String[] stages={"准备","Wi-Fi","TLS 1.2","API"};
    private final String[] messages={"准备安全连接","连接 api.bilibili.com","TLS 握手与证书校验","读取公开视频信息"};
    void refreshPicture(){invalidate();}
    void result(String message){playStatus=message;invalidate();}
    void show(int stage,VideoInfo data,String failure,long ms){
        step=stage;info=data;error=failure;elapsed=ms;picking=false;
        resume=data==null?0:WatchBook.position(data);
        invalidate();
    }
    private String hint(){
        if(error.startsWith("CERT DATE / EARLY"))return "手机时间早于证书生效日，请校准日期、时间和时区。";
        if(error.startsWith("CERT DATE / LATE"))return "请校准时间。若时间正确，需更新证书。";
        if(error.startsWith("CERT DATE"))return "请校准手机日期和时间，并检查证书有效期。";
        if(error.startsWith("CERT"))return "证书与测试版不匹配，已停止连接。请反馈错误。";
        if(error.startsWith("PERMISSION"))return "请检查 BiliBerry 的网络权限和设备策略。";
        if(error.equals("Wi-Fi busy"))return "上一条连接仍在关闭，请稍后按 R 重试。";
        if(step==1)return "请检查 Wi-Fi 和互联网连接，再按 R 重试。";
        if(error.indexOf("[E0")>=0)return "本地 TLS 组件加载失败，按 L 查看日志。";
        if(step==2)return "握手未完成，按 L 查看出错步骤和详情。";
        if(error.startsWith("API -404"))return "视频不存在或不可用，请核对 BV 号大小写。";
        if(error.startsWith("HTTP")||error.startsWith("API"))return "服务器返回异常，请记录错误码。";
        return "请记录错误信息，按返回键可继续离线测试。";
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
        String hint=pass?"按 W 通过 Wi-Fi 查询 B 站视频信息。":"请拍下本页，按 L 可查看完整日志。";
        text(g,done?hint:"所有检查均在本机运行，无需 Wi-Fi。",22,394,w-44,small,Pink.SECOND);
        foot(g,done?"W  联网      R  重测      L  日志      Back  返回":"Back  取消并返回");
    }
    private void paintLocal(Graphics g){
        int w=getWidth();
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
        head(g,"选集   "+(cursor+1)+" / "+info.partCount+(info.limited?"+":""));
        text(g,info.title,24,75,w-48,small,Pink.SECOND);
        for(int n=top;n<Math.min(top+7,info.partCount);n++){
            int y=105+(n-top)*47;
            if(n==cursor)card(g,14,y,w-28,45,Pink.FOCUS,Pink.MAIN);
            text(g,"P"+(n+1),27,y+10,70,key,n==info.index?Pink.WINE:Pink.SECOND);
            text(g,info.nameAt(n),104,y+10,w-249,key,Pink.INK);
            right(g,info.timeAt(n),w-28,y+11,small,Pink.SECOND);
        }
        foot(g,"J 下   K 上   回车 选择   P / 空格 翻页   Back 返回");
    }
    protected void paint(Graphics g){
        if(picking){parts(g,getWidth());return;}
        if(local){paintLocal(g);return;}
        int w=getWidth();head(g,"Wi-Fi   /   v"+BiliBerry.VERSION);
        text(g,"视频详情",24,85,274,med,Pink.INK);
        right(g,id,w-24,89,small,Pink.SECOND);
        if(info!=null){
            card(g,20,122,w-40,182,Pink.WHITE,Pink.LINE);
            Bitmap cover=screen.picture();
            if(cover!=null)g.drawBitmap(30,132,288,162,cover,0,0);
            else{
                g.setColor(Pink.FOCUS);g.fillRoundRect(30,132,288,162,12,12);
                text(g,"▶",161,194,48,big,Pink.WINE);
            }
            int x=334,available=w-x-34,start=0;
            for(int row=0;row<3 && start<info.title.length();row++){
                int cut=Math.min(start+45,info.title.length());
                while(cut>start+1 && key.getAdvance(info.title.substring(start,cut))>available)cut--;
                if(cut>start && info.title.charAt(cut-1)>=0xd800 && info.title.charAt(cut-1)<=0xdbff)cut--;
                if(cut<=start)break;
                text(g,row==2?info.title.substring(start):info.title.substring(start,cut),
                    x,135+28*row,available,key,Pink.INK);
                start=cut;
            }
            text(g,"UP  "+info.owner,x,231,available,small,Pink.SECOND);
            text(g,(info.multipart?"P"+(info.index+1)+" / "+info.partCount+"   ·   ":"")+info.duration(),x,263,available,key,Pink.WINE);
            int playWidth=info.multipart?259:428;
            card(g,20,315,playWidth,58,Pink.MAIN,Pink.MAIN);
            String action=resume>0?"续播  "+VideoInfo.clock(resume):"播放视频";
            text(g,"▶   "+action,46,330,playWidth-42,med,Pink.INK);
            if(info.multipart){
                card(g,291,315,157,58,Pink.WHITE,Pink.LINE);
                text(g,"D   选集",324,332,112,key,Pink.INK);
            }
            card(g,460,315,160,58,Pink.WHITE,Pink.LINE);
            text(g,"C   评论",495,332,119,key,Pink.INK);
            String line=playStatus.length()>0?playStatus:info.multipart?info.partTitle():"360p     /     Wi-Fi";
            text(g,line,24,392,w-48,small,Pink.SECOND);
            foot(g,info.multipart?"回车 播放   B 从头   D 选集   C 评论   R 刷新   L 日志   Back 返回":
                "回车 播放   B 从头   C 评论   R 刷新   L 日志   Back 返回");
            return;
        }
        for(int i=0;i<4;i++){
            int cell=(w-40)/4,x=20+cell*i;
            boolean done=i<step;
            rect(g,x+3,137,cell-6,7,done?Pink.MAIN:(i==step?Pink.WINE:Pink.LINE));
            text(g,stages[i],x+5,154,cell-7,small,(i<=step)?Pink.WINE:Pink.SECOND);
        }
        card(g,20,196,w-40,211,Pink.WHITE,Pink.LINE);
        if(error!=null){
            text(g,stages[step]+"  /  连接未完成",40,217,w-80,med,Pink.WINE);
            text(g,hint(),40,258,w-80,small,Pink.INK);
            int split=Math.min(64,error.length());
            while(split>1 && key.getAdvance(error.substring(0,split))>w-80)split--;
            text(g,error.substring(0,split),40,292,w-80,key,Pink.INK);
            if(split<error.length())text(g,error.substring(split),40,321,w-80,small,Pink.INK);
            text(g,"api.bilibili.com   /   "+elapsed+" ms",40,357,w-80,small,Pink.SECOND);
        }else{
            text(g,messages[step],40,229,w-80,med,Pink.INK);
            text(g,"匿名请求    /    api.bilibili.com",40,287,w-80,small,Pink.WINE);
            text(g,"只读取视频信息，不下载视频。",40,343,w-80,small,Pink.SECOND);
        }
        foot(g,error==null?"L  查看日志        Back  取消并返回":"L  查看日志       R  重试       Back  返回");
    }
}

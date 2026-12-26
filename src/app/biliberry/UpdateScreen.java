package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;

final class UpdateScreen extends MainScreen {
    private final BiliBerry app;
    private final UpdatePanel panel;
    UpdateScreen(BiliBerry owner){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=owner;panel=new UpdatePanel(this);panel.channel(BetaAccess.state());add(panel);
    }
    // One network job at a time. A result always belongs to the card that requested it,
    // even when the user has moved the selection since the request started.
    void begin(Ota cached,OtaJob inFlight){
        if(inFlight!=null){
            panel.loading=inFlight.beta?panel.beta:panel.stable;
            if(panel.loading==null){app.resetChannel();run(false);return;}
            panel.waiting=panel.other(panel.loading);
            panel.redraw();
        }else if(cached!=null && cached.beta==panel.selected().beta){
            panel.selected().info=cached;
            if(panel.beta!=null)start(panel.other(panel.selected()),false);
            else panel.redraw();
        }else run(false);
    }
    void show(Ota update,OtaFiles files,String error){
        UpdateCard row=panel.loading==null?panel.selected():panel.loading;
        panel.loading=null;panel.index=-1;
        if(update!=null && update.beta!=row.beta){
            update=null;files=null;error="频道已更改";
        }
        row.info=update;row.files=files;row.error=error;
        if(row==panel.selected())app.updateOffer(update);
        UpdateCard next=panel.waiting;panel.waiting=null;
        if(next!=null && !app.background)start(next,false);
        else panel.redraw();
    }
    void paused(){
        panel.waiting=null;
        if(panel.loading!=null){
            panel.loading.error="已暂停，按 R 重新检查";
            panel.loading=null;panel.index=-1;panel.redraw();
        }
    }
    void progress(int index,int count){
        if(panel.loading==null)return;
        panel.loading.reused=count;panel.index=index;panel.redraw();
    }
    private void start(UpdateCard row,boolean download){
        panel.loading=row;panel.index=download?0:-1;
        row.reused=0;row.error=null;row.files=null;panel.redraw();
        app.startUpdate(download?row.info:null,row.beta);
    }
    void run(boolean download){
        if(panel.loading!=null || panel.checking || panel.queued || app.background)return;
        UpdateCard row=panel.selected();
        if(download && (!row.newer() || row.files!=null))return;
        panel.message=null;
        panel.waiting=download?null:panel.other(row);
        start(row,download);
    }
    void selectCard(boolean beta){
        if(panel.beta==null || panel.admin || panel.checking ||
           panel.queued || panel.index>=0 || app.background || panel.selected().beta==beta)return;
        int next=beta?BetaAccess.BETA:BetaAccess.STABLE;
        try{BetaAccess.select(next);}
        catch(Exception denied){panel.message="切换失败，请检查手机存储权限";panel.redraw();return;}
        panel.channel=next;panel.message=null;
        app.updateOffer(panel.selected().info);panel.redraw();
    }
    private int prefix;
    private char[] code;
    private void erase(){
        if(code!=null)for(int i=0;i<code.length;i++)code[i]=0;
        panel.typed=0;panel.hint=null;
    }
    private void endAdmin(){
        pairing=null;erase();code=null;panel.admin=false;panel.redraw();
    }
    private volatile Runnable pairing;
    private void changed(int next){
        app.resetChannel();endAdmin();panel.channel(next);
        run(false);
    }
    private void change(int next){
        if(pairing!=null || app.background)return;
        if(panel.channel!=BetaAccess.OFF){
            try{BetaAccess.select(next);}
            catch(Exception denied){panel.hint="保存失败，请检查手机存储权限";panel.redraw();return;}
            changed(next);return;
        }
        if(panel.typed!=8){panel.hint="请输入 8 位字母";panel.redraw();return;}
        final byte[] pin=new byte[8];
        for(int i=0;i<8;i++)pin[i]=(byte)Character.toUpperCase(code[i]);
        erase();panel.hint="正在验证配对文件，请稍候…";panel.redraw();
        pairing=new Runnable(){
            public void run(){
                byte[] key=null;String error=null;
                try{key=BetaPair.unlock(pin);}
                catch(java.io.IOException e){error=e.getMessage();}
                catch(Throwable t){error="无法配对，请检查文件权限";}
                finally{PrivateStore.wipe(pin);}
                finishPair(this,key,error);
            }
        };
        try{new Thread(pairing).start();}
        catch(Throwable failed){PrivateStore.wipe(pin);pairing=null;panel.hint="请重试";panel.redraw();}
    }
    private void finishPair(final Runnable source,final byte[] key,final String error){
        app.invokeLater(new Runnable(){
            public void run(){
                try{
                    if(pairing!=source)return;
                    if(!panel.admin || app.background || app.getActiveScreen()!=UpdateScreen.this)return;
                    if(error!=null)panel.hint=error;
                    else if(!BetaAccess.activate(key))panel.hint="配对文件不属于当前应用";
                    else{changed(BetaAccess.BETA);return;}
                }catch(Exception e){panel.hint="保存失败，请检查手机存储权限";}
                finally{PrivateStore.wipe(key);if(pairing==source)pairing=null;}
                panel.redraw();
            }
        });
    }
    private boolean adminKey(char k){
        if(!panel.admin){
            if(panel.queued || panel.index>=0){prefix=0;return false;}
            if(k!="admin".charAt(prefix)){
                boolean cancel=prefix!=0;prefix=k=='a'?1:0;return cancel;
            }
            if(++prefix==5){
                prefix=0;code=new char[8];panel.admin=true;panel.redraw();
            }
            return true;
        }
        if(panel.channel==BetaAccess.OFF){
            if(pairing!=null)return true;
            if(k==10 || k==13){change(BetaAccess.BETA);return true;}
            if((k==8 || k==127) && panel.typed>0)code[--panel.typed]=0;
            else if(k>='a' && k<='z' && panel.typed<8)code[panel.typed++]=k;
            else if(k!=' ' && k!='-'){panel.hint=panel.typed==8?"已输入 8 位，请按回车":"请用英文键盘输入字母";panel.redraw();return true;}
            panel.hint=null;panel.redraw();
        }else if(k=='b')change(BetaAccess.BETA);
        else if(k=='s')change(BetaAccess.STABLE);
        else if(k=='x')change(BetaAccess.OFF);
        return true;
    }
    void choose(){
        if(panel.admin){if(panel.channel==BetaAccess.OFF)change(BetaAccess.BETA);return;}
        prefix=0;
        if(panel.loading!=null || panel.checking)return;
        if(panel.exit){app.leaveForUpdate(this);return;}
        if(panel.queued){onClose();return;}
        if(panel.selected().files!=null){install();return;}
        run(panel.selected().newer());
    }
    private volatile Runnable job;
    synchronized void interruptCheck(){
        if(panel.admin)endAdmin();
        if(job!=null && !handedOff){
            job=null;panel.checking=false;panel.message="操作已取消";panel.redraw();
        }
    }
    private volatile boolean handedOff;
    private void install(){
        if(app.background || panel.loading!=null || panel.checking || app.getActiveScreen()!=this)return;
        if(panel.selected().files==null || panel.queued)return;
        final OtaFiles files=panel.selected().files;
        panel.message=null;panel.checking=true;handedOff=false;panel.redraw();
        job=new Runnable(){
            public void run(){
                boolean exit=false,accepted=false;
                String stage="registry",text;
                try{
                    JadInstaller installer=new JadInstaller(app.getClass().getName());
                    stage="files";
                    String url=files.verifiedJad();
                    synchronized(UpdateScreen.this){
                        if(job!=this || app.background)return;
                        handedOff=true;
                    }
                    try{exit=installer.launch(url);}
                    finally{stage=installer.stage();}
                    accepted=true;
                    text=exit?"请按 X 退出应用，继续安装":"已发出请求，请在系统界面确认安装";
                }catch(Throwable e){
                    text=JadInstaller.failure(e,stage);
                }
                LogBook.save();
                report(this,text,accepted,exit,"files".equals(stage));
            }
        };
        try{new Thread(job).start();}
        catch(Throwable failure){interruptCheck();panel.message="启动失败，请重试";panel.redraw();}
    }
    private void report(final Runnable source,final String message,final boolean queued,final boolean exit,final boolean invalid){
        app.invokeLater(new Runnable(){
            public void run(){
                if(job!=source)return;
                job=null;handedOff=false;
                panel.message=message;
                if(invalid){panel.selected().files=null;panel.selected().error=message;}
                if(queued){panel.queued=true;panel.exit=exit;}
                panel.checking=false;panel.redraw();
            }
        });
    }
    protected boolean keyChar(char c,int flags,int time){
        char k=Character.toLowerCase(c);
        if(panel.checking)return super.keyChar(c,flags,time);
        if(k==27 && panel.admin){endAdmin();return true;}
        if(adminKey(k))return true;
        if(panel.beta!=null && (k=='b' || k=='s' || k=='j' || k=='k')){
            selectCard(k=='b' || k=='j');return true;
        }
        if(k=='x' && panel.exit){app.leaveForUpdate(this);return true;}
        if(k=='r'){run(false);return true;}
        if(k=='d'){run(true);return true;}
        if(k=='i' && panel.loading==null && panel.selected().files!=null){install();return true;}
        if(c==10 || c==13){choose();return true;}
        return super.keyChar(c,flags,time);
    }
    protected boolean keyRepeat(int code,int time){return true;}
    protected boolean onSavePrompt(){return true;}
    public boolean onClose(){
        if(panel.admin){endAdmin();return true;}
        interruptCheck();app.closeUpdate();app.popScreen(this);return true;
    }
}

final class UpdateCard {
    final boolean beta;
    Ota info;
    OtaFiles files;
    String error;
    int reused;
    UpdateCard(boolean test){beta=test;}
    boolean newer(){
        try{return info!=null && info.newer(BiliBerry.VERSION);}
        catch(java.io.IOException e){return false;}
    }
}

final class UpdatePanel extends BerryField {
    private final UpdateScreen screen;
    UpdateCard stable,beta,loading,waiting;
    String message;
    boolean queued,exit,admin;
    int channel,typed;
    String hint;
    volatile boolean checking;
    int index=-1;
    UpdatePanel(UpdateScreen s){screen=s;}
    void channel(int next){
        channel=next;
        stable=new UpdateCard(false);
        beta=next==BetaAccess.OFF?null:new UpdateCard(true);
        loading=waiting=null;index=-1;message=null;
    }
    UpdateCard selected(){return channel==BetaAccess.BETA?beta:stable;}
    UpdateCard other(UpdateCard row){return row==stable?beta:stable;}
    void redraw(){invalidate();}
    protected boolean navigationClick(int status,int time){screen.choose();return true;}
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(beta==null || admin || (dx==0 && dy==0))return false;
        screen.selectCard((dy!=0?dy:dx)>0);return true;
    }
    private int first(){return getHeight()<430?104:118;}
    private int button(){return getHeight()-(getHeight()<430?102:130);}
    private int rowHeight(){
        int total=button()-first()-(getHeight()<430?10:26);
        return beta==null?total:(total-10)/2;
    }
    protected boolean touchEvent(TouchEvent event){
        if(event.getEvent()==TouchEvent.CLICK){
            int x=event.getX(1),y=event.getY(1);
            if(x<20 || x>=getWidth()-20)return false;
            if(y>=button() && y<button()+(getHeight()<430?50:64)){screen.choose();return true;}
            if(beta!=null && !admin){
                int second=first()+rowHeight()+10;
                if(y>=first() && y<first()+rowHeight()){screen.selectCard(false);return true;}
                if(y>=second && y<second+rowHeight()){screen.selectCard(true);return true;}
            }
        }
        return super.touchEvent(event);
    }
    private void adminPanel(Graphics g,int w){
        head(g,"管理员模式");
        boolean unlock=channel==BetaAccess.OFF;
        text(g,unlock?"内测配对":channel==BetaAccess.BETA?"当前频道   ·   内测":"当前频道   ·   正式",25,90,w-48,med,Pink.INK);
        card(g,20,142,w-40,175,Pink.WHITE,Pink.LINE);
        if(unlock){
            text(g,"输入 8 位字母配对码，不区分大小写",42,164,w-85,key,Pink.INK);
            StringBuffer mask=new StringBuffer();
            for(int i=0;i<8;i++){if(i>0)mask.append(' ');mask.append(i<typed?'*':'_');}
            text(g,mask.toString(),42,206,w-85,med,Pink.WINE);
            text(g,typed+" / 8",42,259,w-85,small,Pink.SECOND);
        }else{
            text(g,"B    内测频道",42,164,w-85,key,Pink.WINE);
            text(g,"S    正式频道",42,212,w-85,key,Pink.WINE);
            text(g,"X    退出管理并删除本机密钥",42,259,w-85,key,Pink.INK);
        }
        text(g,hint!=null?hint:unlock?"首次使用请把 BiliBerry.pair 放到存储卡根目录":"切换频道只检查更新，不会自动安装或降级",25,357,w-50,small,Pink.WINE);
        foot(g,unlock?"回车 / 中键  激活    退格  删除    Back  取消":"B 内测    S 正式    X 退出管理    Back 返回");
    }
    protected void paint(Graphics g){
        int w=getWidth();
        if(admin){adminPanel(g,w);return;}
        head(g,"软件更新");
        boolean compact=getHeight()<430;
        int y=compact?73:81;
        text(g,"已安装   v"+BiliBerry.VERSION,24,y,w-130,key,Pink.SECOND);
        right(g,"Wi-Fi",w-24,y,key,Pink.WINE);
        drawRow(g,stable,first(),w);
        if(beta!=null)drawRow(g,beta,first()+rowHeight()+10,w);
        UpdateCard current=selected();
        boolean ready=current.files!=null,offer=current.newer(),locked=loading!=null || checking;
        String name=current.beta?"内测版":"正式版";
        String action=checking?"正在检查安装条件":index>=0?"正在下载并校验":loading!=null?"正在检查更新":
            exit?"X  退出并继续安装":queued?"返回首页":ready?"I  安装"+name:
            offer?"D  下载"+name:"R  重新检查";
        String amount=offer && !locked && !queued && !ready?"  ·  "+size(current.info):"";
        int h=compact?50:64;
        card(g,20,button(),w-40,h,locked?Pink.FOCUS:Pink.MAIN,locked?Pink.LINE:Pink.MAIN);
        int actionWidth=med.getAdvance(action),actionX=Math.max(25,(w-actionWidth-key.getAdvance(amount))/2);
        int actionColor=locked?Pink.INK:Pink.ON_PINK;
        text(g,action,actionX,button()+(h-28)/2,w-actionX-20,med,actionColor);
        if(amount.length()>0)text(g,amount,actionX+actionWidth,button()+(h-24)/2,w-actionX-actionWidth-20,key,actionColor);
        foot(g,locked?"Back  取消":exit?"X 退出并继续安装    Back 返回":queued?"回车 / Back 返回":
            (beta!=null?"S 正式   B 内测   ":"")+(ready?"I 安装   ":offer?"D 下载   ":"")+"R 刷新   Back 返回");
    }
    private String size(Ota info){return ((info.bytes+1023)/1024)+" KiB";}
    private void drawRow(Graphics g,UpdateCard row,int y,int w){
        boolean focus=selected()==row,dual=beta!=null,active=loading==row;
        boolean ready=row.files!=null,empty="暂无内测包".equals(row.error);
        int h=rowHeight(),top=dual?Math.max(5,(h-70)/2):Math.max(10,(h-130)/2);
        int left=dual?67:41;
        card(g,20,y,w-40,h,dual && focus?Pink.WASH:Pink.WHITE,dual && focus?Pink.ACCENT:Pink.LINE);
        if(dual){
            int cy=y+top+14;
            g.setColor(Pink.tone(focus?Pink.WINE:0xB89DA9));
            g.drawRoundRect(39,cy-10,20,20,20,20);
            if(focus)g.fillRoundRect(43,cy-6,13,13,13,13);
        }
        Ota info=row.info;
        String title=row.beta?"内测版":"正式版";
        String status=focus && checking?"正在检查":focus && queued?"已提交":
            active?(index<0?"检查中…":"下载中 "+(index+1)+"/"+info.size.length):
            waiting==row?"等待检查":ready?"已校验":empty?"暂无版本":row.error!=null?"未完成":
            info==null?"待检查":row.newer()?"可更新":info.version.equals(BiliBerry.VERSION)?"当前版本":"已装版本较新";
        int color=focus || row.error!=null?Pink.WINE:Pink.SECOND;
        int versionX=left+med.getAdvance(title)+16;
        text(g,title,left,y+top,versionX-left,med,Pink.INK);
        if(info!=null)text(g,"v"+info.version,versionX,y+top+2,Math.max(0,w-versionX-51-key.getAdvance(status)),key,Pink.SECOND);
        right(g,status,w-41,y+top+2,key,color);
        int line=y+top+(dual?(h<85?31:39):Math.min(54,h/3));
        int width=w-left-41;
        if(active && index>=0){
            rect(g,left,line+9,width,7,Pink.LINE);
            rect(g,left,line+9,width*index/info.size.length,7,Pink.MAIN);
            if(!dual && h>=160)text(g,info.name(index)+"    已复用 "+row.reused+" 个",left,line+40,width,small,Pink.SECOND);
            return;
        }
        String detail=focus && message!=null?message:active?"正在读取版本信息…":
            empty?"有新版本时可在这里查看":row.error!=null?row.error:ready?row.files.label+"BiliBerry.jad":
            info==null?"等待版本信息":info.notes.length()>0?info.notes:
            "公开发行"+(dual?"    ·    "+size(info):"    ·    GitHub Releases");
        if(h>=96 && small.getAdvance(detail)>width){
            int cut=detail.length();
            while(cut>1 && small.getAdvance(detail.substring(0,cut))>width)cut--;
            if(cut>1 && detail.charAt(cut-1)>=0xd800 && detail.charAt(cut-1)<=0xdbff)cut--;
            text(g,detail.substring(0,cut),left,line-9,width,small,Pink.SECOND);
            text(g,detail.substring(cut),left,line+14,width,small,Pink.SECOND);
        }else text(g,detail,left,line,width,small,row.error!=null?Pink.WINE:Pink.SECOND);
        if(!dual && h>=160){
            String extra=ready && info!=null?"已校验 "+info.size.length+" 个文件    已复用 "+row.reused+" 个":
                row.error!=null?"请检查 Wi-Fi、系统时间和文件权限":
                info==null?"BiliBerry   ·   GitHub 更新站":"安装包 "+size(info)+"    ·    "+(row.newer()?"安装前需确认":"已开启自动检查");
            text(g,extra,left,line+44,width,small,Pink.SECOND);
        }
    }
}

package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;

final class UpdateScreen extends MainScreen {
    private final BiliBerry app;
    private final UpdatePanel panel;
    UpdateScreen(BiliBerry owner){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=owner;panel=new UpdatePanel(this);add(panel);
    }
    void show(Ota update, OtaFiles files,String error){
        panel.info=update;panel.files=files;panel.error=error;
        panel.message=null;panel.queued=panel.exit=false;panel.busy=false;panel.index=-1;panel.redraw();
    }
    void progress(int index,int count){panel.reused=count;panel.busy=true;panel.index=index;panel.redraw();}
    void run(boolean download){
        if(panel.busy || panel.checking || panel.exit || app.background)return;
        if(download && (!panel.newer() || panel.files!=null))return;
        panel.message=null;panel.queued=false;panel.busy=true;panel.reused=0;panel.error=null;panel.index=download?0:-1;
        panel.files=null;panel.redraw();app.startUpdate(download?panel.info:null);
    }
    void inspect(){
        panel.diagnostic=true;dispatch(true);
    }
    void choose(){
        if(panel.busy || panel.checking)return;
        if(panel.diagnostic){inspect();return;}
        if(panel.exit){app.leaveForUpdate(this);return;}
        if(panel.queued){onClose();return;}
        if(panel.files!=null){install();return;}
        run(panel.newer());
    }
    private volatile Runnable job;
    private void install(){dispatch(false);}
    synchronized void interruptCheck(){
        if(job!=null && !handedOff){
            job=null;panel.checking=false;panel.message="操作已取消";panel.redraw();
        }
    }
    private volatile boolean handedOff;
    private void dispatch(final boolean probe){
        if(app.background || panel.busy || panel.checking || app.getActiveScreen()!=this)return;
        if(!probe && (panel.files==null || panel.queued))return;
        final OtaFiles files=panel.files;
        panel.message=null;panel.checking=true;handedOff=false;panel.redraw();
        job=new Runnable(){
            public void run(){
                boolean exit=false,accepted=false;
                String stage="registry",text;
                try{
                    JadInstaller installer=new JadInstaller(app.getClass().getName());
                    if(probe)text=installer.inspect();
                    else{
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
                    }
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
                if(invalid){panel.files=null;panel.error=message;}
                if(queued){panel.queued=true;panel.exit=exit;}
                panel.checking=false;panel.redraw();
            }
        });
    }
    protected boolean keyChar(char c,int flags,int time){
        char k=Character.toLowerCase(c);
        if(panel.checking)return super.keyChar(c,flags,time);
        if(panel.diagnostic){
            if(k=='r' || k==10 || k==13){inspect();return true;}
            return super.keyChar(c,flags,time);
        }
        if(k=='x' && panel.exit){app.leaveForUpdate(this);return true;}
        if(k=='r'){run(false);return true;}
        if(k=='d'){run(true);return true;}
        if(k=='i' && !panel.busy && panel.files!=null){install();return true;}
        if(c==10 || c==13){choose();return true;}
        return super.keyChar(c,flags,time);
    }
    protected boolean keyRepeat(int code,int time){return true;}
    protected boolean onSavePrompt(){return true;}
    public boolean onClose(){interruptCheck();app.closeUpdate();app.popScreen(this);return true;}
}

final class UpdatePanel extends BerryField {
    private final UpdateScreen screen;
    Ota info;
    OtaFiles files;
    String error;
    String message;
    boolean busy,queued,exit,diagnostic;
    volatile boolean checking;
    int index=-1,reused;
    UpdatePanel(UpdateScreen s){screen=s;}
    void redraw(){invalidate();}
    boolean newer(){
        try{return info!=null && info.newer(BiliBerry.VERSION);}
        catch(java.io.IOException e){return false;}
    }
    protected boolean navigationClick(int status,int time){screen.choose();return true;}
    protected boolean touchEvent(TouchEvent event){
        if(event.getEvent()==TouchEvent.CLICK && event.getY(1)>=341 && event.getY(1)<421){screen.choose();return true;}
        return super.touchEvent(event);
    }
    protected void paint(Graphics g){
        int w=getWidth();
        if(diagnostic){
            head(g,"高级选项   /   安装检测");
            text(g,"系统安装程序",28,94,w-60,med,Pink.INK);
            card(g,20,138,w-40,184,Pink.WHITE,Pink.LINE);
            text(g,checking?"正在检测…":message==null?"请重试":message,41,178,w-82,key,Pink.WINE);
            text(g,"仅查询系统支持情况，不会下载或安装。",41,246,w-82,small,Pink.SECOND);
            card(g,20,348,w-40,63,Pink.MAIN,Pink.MAIN);
            text(g,"R   重新检测",45,365,w-87,med,Pink.INK);
            foot(g,"R  重新检测     Back  返回");return;
        }
        head(g,"软件更新");
        text(g,"已安装   v"+BiliBerry.VERSION,25,90,w-40,key,Pink.SECOND);
        right(g,"Wi-Fi",w-25,90,key,Pink.WINE);
        card(g,20,138,w-40,184,Pink.WHITE,Pink.LINE);
        boolean ready=files!=null,offer=newer();
        String title=checking?"正在检查安装条件":queued?"请求已提交":busy?(index<0?"正在检查更新":"正在下载  "+(index+1)+" / "+info.size.length):
            ready?"安装文件已校验":error!=null?"更新未完成":offer?"发现新版本  "+info.version:"已是最新版本";
        text(g,title,41,159,w-78,med,Pink.INK);
        String line=message!=null?message:error!=null?error:ready?"校验通过  "+info.size.length+" 个文件     已复用  "+reused+" 个":
            busy && index>=0?info.name(index)+"       已复用  "+reused+" 个":offer?"安装包约 "+((info.bytes+1023)/1024)+" KiB，需文件写入权限":
            "BiliBerry   ·   GitHub 更新站";
        text(g,line,41,210,w-78,small,Pink.WINE);
        if(busy && index>=0){
            rect(g,41,269,w-82,8,Pink.LINE);rect(g,41,269,(w-82)*index/info.size.length,8,Pink.MAIN);
        }else text(g,ready?files.label+"BiliBerry.jad":error!=null?"请检查 Wi-Fi、系统时间和文件权限":offer?
            "仅下载到手机，安装前会再次确认":"启动后自动检查，也可按 R 手动检查",41,262,w-78,small,Pink.SECOND);
        card(g,20,348,w-40,63,busy?Pink.LINE:Pink.MAIN,Pink.LINE);
        text(g,busy || checking?"请稍候…":exit?"X   退出并继续安装":queued?"返回首页":ready?"I   打开安装程序":offer?"D   下载并校验  "+info.version:"R   再次检查",45,365,w-87,med,Pink.INK);
        foot(g,busy || checking?"Back  取消":exit?"X 退出并继续安装    Back 返回":queued?"回车 / Back 返回":
            (ready?"I 安装":offer?"D 下载":"回车 检查")+"    R 刷新    Back 返回");
    }
}

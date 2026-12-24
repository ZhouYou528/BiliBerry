package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;
import javax.microedition.content.Invocation;
import javax.microedition.content.Registry;

final class UpdateScreen extends MainScreen {
    private final BiliBerry app;
    private final UpdatePanel panel;
    UpdateScreen(BiliBerry owner){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=owner;panel=new UpdatePanel(this);add(panel);
    }
    void show(Ota update, OtaFiles files,String error){
        panel.info=update;panel.files=files;panel.error=error;
        panel.busy=false;panel.index=-1;panel.redraw();
    }
    void progress(int index,int count){panel.reused=count;panel.busy=true;panel.index=index;panel.redraw();}
    void run(boolean download){
        if(panel.busy || app.background)return;
        if(download && (!panel.newer() || panel.files!=null))return;
        panel.busy=true;panel.reused=0;panel.error=null;panel.index=download?0:-1;
        panel.files=null;panel.redraw();app.startUpdate(download?panel.info:null);
    }
    void choose(){
        if(panel.busy)return;
        if(panel.files!=null){install();return;}
        run(panel.newer());
    }
    private void install(){
        if(app.background || panel.files==null || app.getActiveScreen()!=this)return;
        try{
            Invocation request=new Invocation(panel.files.base+"BiliBerry.jad","text/vnd.sun.j2me.app-descriptor","open");
            request.setResponseRequired(false);
            Registry registry=Registry.getRegistry(app.getClass().getName());
            boolean exit=registry.invoke(request);
            panel.error=exit?"请退出应用以继续安装":"已请求打开安装程序";
        }catch(Throwable failure){
            panel.error="请用文件管理器打开下方 JAD";
            LogBook.note("OTA open "+failure.getClass().getName());
        }
        panel.redraw();
    }
    protected boolean keyChar(char c,int flags,int time){
        char k=Character.toLowerCase(c);
        if(k=='r'){run(false);return true;}
        if(k=='d'){run(true);return true;}
        if(k=='i' && !panel.busy && panel.files!=null){install();return true;}
        if(c==10 || c==13){choose();return true;}
        return super.keyChar(c,flags,time);
    }
    protected boolean keyRepeat(int code,int time){return true;}
    protected boolean onSavePrompt(){return true;}
    public boolean onClose(){app.closeUpdate();app.popScreen(this);return true;}
}

final class UpdatePanel extends BerryField {
    private final UpdateScreen screen;
    Ota info;
    OtaFiles files;
    String error;
    boolean busy;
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
        int w=getWidth();head(g,"软件更新");
        text(g,"已安装   v"+BiliBerry.VERSION,25,90,w-40,key,Pink.SECOND);
        right(g,"Wi-Fi",w-25,90,key,Pink.WINE);
        card(g,20,138,w-40,184,Pink.WHITE,Pink.LINE);
        boolean ready=files!=null,offer=newer();
        String title=busy?(index<0?"正在检查更新":"正在下载  "+(index+1)+" / "+info.size.length):
            ready?"安装文件已校验":error!=null?"更新未完成":offer?"发现新版本  "+info.version:"已是最新版本";
        text(g,title,41,159,w-78,med,Pink.INK);
        String line=error!=null?error:ready?"校验通过  "+info.size.length+" 个文件     已复用  "+reused+" 个":
            busy && index>=0?info.name(index)+"       已复用  "+reused+" 个":offer?"安装包约 "+((info.bytes+1023)/1024)+" KiB，需文件写入权限":
            "BiliBerry   ·   GitHub 更新站";
        text(g,line,41,210,w-78,small,Pink.WINE);
        if(busy && index>=0){
            rect(g,41,269,w-82,8,Pink.LINE);rect(g,41,269,(w-82)*index/info.size.length,8,Pink.MAIN);
        }else text(g,ready?files.label+"BiliBerry.jad":error!=null?"请检查 Wi-Fi、系统时间和文件权限":offer?
            "仅下载到手机，安装前会再次确认":"启动后自动检查，也可按 R 手动检查",41,262,w-78,small,Pink.SECOND);
        card(g,20,348,w-40,63,busy?Pink.LINE:Pink.MAIN,Pink.LINE);
        text(g,busy?"请稍候…":ready?"I   打开安装程序":offer?"D   下载并校验  "+info.version:"R   再次检查",45,365,w-87,med,Pink.INK);
        foot(g,busy?"Back  取消":"回车  选择      R  检查更新      Back  返回");
    }
}

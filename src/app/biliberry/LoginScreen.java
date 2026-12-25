package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.component.Menu;

final class LoginScreen extends MainScreen {
    final BiliBerry app;
    private LoginPanel panel;
    private ProfilePanel profile;
    private LoginWorker task;
    private boolean closed;
    boolean keep=true;
    void toggle(){if(panel!=null){keep=!keep;panel.changed();}}
    LoginScreen(BiliBerry app){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;
        if(app.account==null){panel=new LoginPanel(this);add(panel);}
        else{profile=new ProfilePanel(this,app.account);add(profile);}
    }
    void resumeProfile(){if(!closed && !app.background && profile!=null)profile.load();}
    void go(int mode){
        if(closed || app.account==null)return;
        if(Catalog.profile(mode)){stop();app.browse(mode,"");return;}
        onClose();app.showTab(mode);
    }
    void start(){
        if(profile!=null){resumeProfile();return;}
        if(closed || app.background || app.account!=null)return;
        stop();panel.set(0,"正在获取二维码");
        task=new LoginWorker(this);
        try{new Thread(task).start();}
        catch(Throwable e){stop();panel.set(3,"请稍后重试");}
    }
    private void stop(){
        if(task!=null){task.cancel();task=null;}
        if(profile!=null)profile.stop();else panel.pixels=null;
    }
    void hideCode(){
        stop();
        if(!closed && panel!=null && app.account==null)panel.set(3,"扫码已暂停");
    }
    void ready(final LoginWorker source,final byte[][] pixels){
        app.invokeLater(new Runnable(){
            public void run(){
                if(task!=source || closed || app.background)return;
                panel.pixels=pixels;panel.set(0,"等待扫码");
            }
        });
    }
    void status(final LoginWorker source,final int state,final String message){
        app.invokeLater(new Runnable(){
            public void run(){
                if(task!=source || closed)return;
                if(state==3)stop();
                panel.set(state,state==1?"已扫码，请在手机确认":state==2?"正在验证账号":message);
            }
        });
    }
    void signedIn(final LoginWorker source,final Account verified){
        app.invokeLater(new Runnable(){
            public void run(){
                if(task!=source || closed || app.background || app.getActiveScreen()!=LoginScreen.this){
                    verified.clear();return;
                }
                LogBook.note("LOGIN verified");
                closed=true;stop();
                boolean saved=false;
                try{saved=keep?verified.remember():SavedLogin.clear();}
                catch(Throwable unavailable){LogBook.note("LOGIN save unavailable");}
                app.switchAccount(verified);
                app.popScreen(LoginScreen.this);
                if(!saved)app.loginStorageWarning();
            }
        });
    }
    public boolean onClose(){closed=true;stop();app.popScreen(this);return true;}
    protected void onExposed(){
        super.onExposed();
        if(profile!=null && profile.needsStats())resumeProfile();
    }
    protected void onUndisplay(){stop();super.onUndisplay();}
    protected void makeMenu(Menu m,int n){super.makeMenu(m,n);Pink.menu(m);}
    void logout(){
        if(app.account==null || closed)return;
        closed=true;stop();app.switchAccount(null);app.popScreen(this);
    }
    protected boolean keyChar(char c,int flags,int time){
        if(profile!=null && !profile.valid())return onClose();
        if(app.account!=null && (c=='x'||c=='X')){logout();return true;}
        if(profile!=null && profile.press(Character.toLowerCase(c)))return true;
        if(panel!=null && (c=='k'||c=='K')){toggle();return true;}
        if(app.account==null && (c=='r'||c=='R')){start();return true;}
        return super.keyChar(c,flags,time);
    }
    protected boolean keyRepeat(int key,int time){return true;}
    protected boolean onSavePrompt(){return true;}
}

final class LoginPanel extends BerryField {
    private final LoginScreen screen;
    byte[][] pixels;
    private int state;
    private String message="";
    LoginPanel(LoginScreen view){screen=view;}
    void changed(){invalidate();}
    void set(int n,String value){state=n;message=value;if(n!=0)pixels=null;invalidate();}
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()==TouchEvent.CLICK){
            int x=e.getX(1),y=e.getY(1);
            if(x>350 && y>=275 && y<362){screen.toggle();return true;}
            if(y>=435){screen.onClose();return true;}
            if(screen.app.account==null && state==3){screen.start();return true;}
        }
        return super.touchEvent(e);
    }
    static void matrix(Graphics g,byte[][] pixels,int cx,int cy,int size){
        int n=pixels.length,scale=size/(n+8),left=cx-n*scale/2,top=cy-n*scale/2;
        g.setColor(0xFFFFFF);g.fillRect(cx-size/2,cy-size/2,size,size);
        g.setColor(0);
        for(int y=0;y<n;y++){
            int x=0;
            while(x<n){
                if(pixels[y][x]==0){x++;continue;}
                int a=x++;
                while(x<n && pixels[y][x]!=0)x++;
                g.fillRect(left+a*scale,top+y*scale,(x-a)*scale,scale);
            }
        }
    }
    protected void paint(Graphics g){
        head(g,"扫码登录");
        card(g,20,87,322,324,Pink.WHITE,Pink.LINE);
        if(pixels!=null)matrix(g,pixels,181,249,312);
        else text(g,state==1?"请在手机确认":state==2?"验证中…":state==3?"按 R 刷新":"加载中…",91,230,243,med,Pink.WINE);
        text(g,"打开哔哩哔哩",365,118,252,med,Pink.INK);
        text(g,"用手机上的「扫一扫」",365,173,254,small,Pink.SECOND);
        text(g,"扫描左侧二维码并确认",365,209,254,small,Pink.SECOND);
        text(g,"请勿分享此二维码",365,245,254,small,Pink.WINE);
        card(g,359,283,258,48,screen.keep?Pink.FOCUS:Pink.WHITE,Pink.LINE);
        text(g,screen.keep?"K   保持登录 30 天   ✓":"K   仅本次登录",371,294,244,small,Pink.WINE);
        text(g,screen.keep?"仅在私人设备上开启":"关闭后清除登录状态",365,335,252,small,Pink.SECOND);
        text(g,message,365,367,258,small,Pink.WINE);
        foot(g,"K  切换保存方式     R  刷新二维码     Back  返回");
    }
}

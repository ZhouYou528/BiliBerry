package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.component.Menu;

final class LoginScreen extends MainScreen {
    final BiliBerry app;
    private final LoginPanel panel;
    private LoginWorker task;
    private boolean closed;
    LoginScreen(BiliBerry app){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;panel=new LoginPanel(this);add(panel);
    }
    void start(){
        if(closed || app.background || app.account!=null)return;
        stop();panel.set(0,"正在获取二维码");
        task=new LoginWorker(this);
        try{new Thread(task).start();}
        catch(Throwable e){stop();panel.set(3,"请稍后重试");}
    }
    private void stop(){
        if(task!=null){task.cancel();task=null;}
        panel.pixels=null;
    }
    void hideCode(){
        stop();
        if(!closed && app.account==null)panel.set(3,"扫码已暂停");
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
                closed=true;stop();app.switchAccount(verified);
                app.popScreen(LoginScreen.this);
            }
        });
    }
    public boolean onClose(){closed=true;stop();app.popScreen(this);return true;}
    protected void onUndisplay(){stop();super.onUndisplay();}
    protected void makeMenu(Menu m,int n){super.makeMenu(m,n);Pink.menu(m);}
    void logout(){
        if(app.account==null || closed)return;
        closed=true;stop();app.switchAccount(null);app.popScreen(this);
    }
    protected boolean keyChar(char c,int flags,int time){
        if(app.account!=null && (c=='x'||c=='X')){logout();return true;}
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
    void set(int n,String value){state=n;message=value;if(n!=0)pixels=null;invalidate();}
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()==TouchEvent.CLICK){
            int x=e.getX(1),y=e.getY(1);
            if(y>=435){screen.onClose();return true;}
            if(screen.app.account!=null && x>=42 && x<255 && y>=290 && y<=353){screen.logout();return true;}
            if(screen.app.account==null && state==3){screen.start();return true;}
        }
        return super.touchEvent(e);
    }
    private void matrix(Graphics g){
        int n=pixels.length,scale=312/(n+8),left=181-n*scale/2,top=249-n*scale/2;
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
        Account account=screen.app.account;
        head(g,account==null?"扫码登录":"我的账号");
        if(account!=null){
            card(g,22,96,596,290,Pink.WHITE,Pink.LINE);
            text(g,account.name,46,127,542,big,Pink.INK);
            text(g,"已登录    ·    推荐、动态和收藏已启用",46,193,536,key,Pink.WINE);
            text(g,"退出会清除本机登录状态，观看历史仍保留。",46,238,544,small,Pink.SECOND);
            card(g,42,290,213,62,Pink.FOCUS,Pink.MAIN);
            text(g,"X    退出账号",70,306,171,key,Pink.WINE);
            foot(g,"X 退出账号      Back 返回首页");return;
        }
        card(g,20,87,322,324,Pink.WHITE,Pink.LINE);
        if(pixels!=null)matrix(g);
        else text(g,state==1?"请在手机确认":state==2?"验证中…":state==3?"按 R 刷新":"加载中…",91,230,243,med,Pink.WINE);
        text(g,"打开哔哩哔哩",365,118,252,med,Pink.INK);
        text(g,"用手机上的「扫一扫」",365,173,254,small,Pink.SECOND);
        text(g,"扫描左侧二维码并确认",365,209,254,small,Pink.SECOND);
        text(g,"请勿分享此二维码",365,269,254,small,Pink.WINE);
        text(g,"关闭应用后需重新登录",365,303,254,small,Pink.SECOND);
        text(g,message,365,367,258,small,Pink.WINE);
        foot(g,"R  刷新二维码       Back  取消并返回");
    }
}

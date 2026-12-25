package app.biliberry;

import net.rim.device.api.ui.Manager;
import net.rim.device.api.ui.container.MainScreen;

/** One short browser stack. Comments reuse the list widgets, not the home state. */
final class Home extends MainScreen {
    private final FeedPanel panel;
    private final BiliBerry app;
    private boolean launched;
    Home(BiliBerry app){this(app,Catalog.HOT,null);}
    Home(BiliBerry app,String aid){this(app,Catalog.COMMENTS,aid);}
    Home(BiliBerry app,int scope,String aid){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;panel=new FeedPanel(app,this,scope,aid);add(panel);
    }
    FeedLayout layout(){return panel.layout;}
    void start(){launched=true;panel.resume();}
    void pauseFeed(){panel.suspend();}
    void historySaved(){panel.historySaved();}
    Catalog catalog(){return panel.catalog();}
    boolean profileActive(){return panel.profileActive();}
    boolean publicList(){return panel.publicList();}
    void offer(String version){panel.offer(version);}
    void resetFeed(){panel.resetFeed();}
    void loginStorageWarning(){panel.accountNotice("登录存储不可用，请检查权限");}
    void loginReady(boolean success,boolean invalid){panel.loginReady(success,invalid);}
    void tab(int mode){panel.tab(mode);}
    void results(String query){panel.suspend();panel.search(query);}
    void setResult(int mode,String state,String detail){panel.message(state+"   "+detail);}
    protected void onObscured(){super.onObscured();if(launched)pauseFeed();}
    protected void onExposed(){super.onExposed();if(launched)panel.resume();}
    protected void onUndisplay(){if(launched)pauseFeed();super.onUndisplay();}
    public boolean onMenu(int instance){if(!panel.child)panel.menu();return true;}
    protected boolean keyChar(char c,int flags,int time){
        char k=Character.toLowerCase(c);
        if(c==10||c==13){panel.choose();return true;}
        if(k=='j'||k=='k'){panel.move(k=='j'?1:-1);return true;}
        if(panel.menuKey(k))return true;
        if((k=='b'||k=='n') && panel.horizontal(k=='b'?-1:1))return true;
        if(k=='q'){panel.keys();return true;}
        if(c==' '){panel.next(1);return true;}
        if(k=='p'){panel.next(-1);return true;}
        if(k=='r'){panel.retry();return true;}
        if(panel.communityKey(k) || panel.discoveryKey(k))return true;
        if(panel.child){
            if(k=='t'){panel.thread();return true;}
            if(k=='w'||k=='a'||k=='x'){panel.action(k);return true;}
        }else{
            if(k=='z'){app.settings((char)0);return true;}
            if(k=='x' && panel.mode()!=Catalog.LATER){app.downloads(null);return true;}
            if(k=='e'){app.browse(Catalog.EXPLORE,"");return true;}
            if(k=='o'){panel.tab(Catalog.LATER);return true;}
            if(k=='x' && panel.removeLater())return true;
            if(k=='u'){app.updates();return true;}
            if(k=='i'){panel.login();return true;}
            if(k=='g'){panel.tab(Catalog.RECOMMEND);return true;}
            if(k=='d'){panel.tab(Catalog.DYNAMIC);return true;}
            if(k=='f'){panel.tab(Catalog.FOLDERS);return true;}
            if(k=='s'){app.search();return true;}
            if(k=='h'){panel.tab(0);return true;}
            if(k=='y'){panel.tab(Catalog.HISTORY);return true;}
            if(k=='m'){panel.menu();return true;}
            if(k=='v'){app.enterVideo();return true;}
        }
        return super.keyChar(c,flags,time);
    }
    public boolean onClose(){
        if(!panel.back())leave();
        return true;
    }
    void leave(){
        pauseFeed();launched=false;
        if(!panel.child)app.exitAccount();
        LogBook.save();close();
    }
    protected boolean onSavePrompt(){return true;}
}

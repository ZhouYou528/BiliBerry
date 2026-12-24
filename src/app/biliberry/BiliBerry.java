package app.biliberry;

import net.rim.device.api.ui.UiApplication;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.Field;
import net.rim.device.api.ui.Font;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.Manager;
import net.rim.device.api.ui.DrawStyle;
import net.rim.device.api.ui.TouchEvent;
import net.rim.device.api.system.Display;

/** Wi-Fi only. A saved login is verified against the account API before use. */
public final class BiliBerry extends UiApplication {
    static final String VERSION = "1.0.0";
    final WatchSync watch=new WatchSync(this);
    Account account;
    private RestoreLogin restore;
    private boolean resumeLogin,expiryScheduled;
    boolean restoring(){return restore!=null;}
    net.rim.device.api.system.Bitmap avatar;
    long avatarRetry;
    private int savedRevision;
    int savedRevision(){return savedRevision;}
    void saved(){savedRevision++;}
    void showTab(int mode){if(getActiveScreen()==home)home.tab(mode);}
    void browse(int mode,String query){
        if(active!=null)return;
        if(Catalog.personal(mode) && account==null){login();return;}
        Home list=new Home(this,mode,query);pushScreen(list);list.start();
    }
    void playMoment(Home list,int second){
        if(getActiveScreen()!=list || active!=null || background)return;
        list.pauseFeed();popScreen(list);
        if(getActiveScreen() instanceof NetScreen)((NetScreen)getActiveScreen()).playAt(second);
    }
    void chooseRelated(Home list,Item item){
        if(getActiveScreen()!=list || active!=null)return;
        list.pauseFeed();popScreen(list);
        if(getActiveScreen() instanceof NetScreen)((NetScreen)getActiveScreen()).visit(item);
    }
    void write(int kind,String aid,String root,String parent,String title){
        if(active!=null || !AuthData.id(aid))return;
        if(account==null){login();return;}
        pushScreen(new WriteScreen(this,new Change(kind,aid,root,parent,title)));
    }
    final CoverCache covers=new CoverCache();
    boolean background;
    private Home home;
    private OtaJob updater;
    private UpdateScreen updatePage;
    private Ota offer;
    private Playback active;
    final PlayerPrefs playerPrefs=new PlayerPrefs();
    private PlayerMenu playerMenu;
    void playerSettings(){
        if(background || playerMenu!=null)return;
        if(active==null?getActiveScreen()!=home:getActiveScreen()!=active)return;
        playerMenu=new PlayerMenu(this,playerPrefs);
        if(active!=null)active.menuVisible(true);
        try{pushScreen(playerMenu);}
        catch(RuntimeException failed){
            playerMenu=null;
            if(active!=null)active.menuVisible(false);
            LogBook.note("PLAYER menu unavailable");
        }
    }
    void closePlayerMenu(PlayerMenu menu){
        if(menu!=playerMenu || getActiveScreen()!=menu)return;
        boolean saved=playerPrefs.save();
        playerMenu=null;popScreen(menu);
        if(active!=null)active.menuVisible(false);
        if(!saved)home.setResult(0,"提示","弹幕设置仅本次生效");
    }
    private NetScreen origin;

    public static void main(String[] args) {
        try { new BiliBerry().enterEventDispatcher(); }
        catch (RuntimeException e) { LogBook.failure("APP",e);throw e; }
        catch (Error e) { LogBook.failure("APP",e);throw e; }
        finally { LogBook.save(); }
    }

    private BiliBerry() {
        LogBook.note("START BiliBerry "+VERSION);
        boolean cleaned=CloudHistory.removeLegacy();
        home = new Home(this);
        pushScreen(home);
        restoreLogin();
        home.start();
        if(!cleaned){LogBook.note("Legacy watch cleanup unavailable");home.setResult(0,"提示","旧版观看记录未能清理，下次启动会重试");}
        invokeLater(new Runnable(){
            public void run(){
                if(!background && getActiveScreen()==home && updater==null && offer==null)startUpdate(null);
            }
        },6000L,false);
    }
    void inspectInstaller(){
        if(getActiveScreen()!=home || active!=null || updatePage!=null)return;
        stopUpdate();
        updatePage=new UpdateScreen(this);pushScreen(updatePage);updatePage.inspect();
    }
    void updates(){
        if(getActiveScreen()!=home || active!=null || updatePage!=null)return;
        updatePage=new UpdateScreen(this);pushScreen(updatePage);
        if(updater!=null)updatePage.progress(-1,0);
        else if(offer!=null)updatePage.show(offer,null,null);
        else updatePage.run(false);
    }
    void startUpdate(Ota download){
        if(updater!=null)return;
        updater=new OtaJob(this,download);
        try{new Thread(updater).start();}
        catch(Throwable e){otaDone(updater,null,null,"启动失败");}
    }
    void otaProgress(OtaJob source,int index,int reused){
        if(source==updater && updatePage!=null)updatePage.progress(index,reused);
    }
    void otaDone(OtaJob source,Ota info,OtaFiles files,String error){
        if(source!=updater)return;
        updater=null;
        if(info!=null){
            try{offer=info.newer(VERSION)?info:null;}catch(java.io.IOException e){offer=null;}
            home.offer(offer==null?"":offer.version);
        }
        if(updatePage!=null)updatePage.show(info,files,error);
    }
    void closeUpdate(){
        stopUpdate();updatePage=null;
    }
    void leaveForUpdate(UpdateScreen screen){
        if(screen!=updatePage || getActiveScreen()!=screen)return;
        closeUpdate();popScreen(screen);
        if(getActiveScreen()==home)home.leave();
    }
    private void stopUpdate(){
        if(updater!=null){
            updater.cancel();updater=null;
            if(updatePage!=null)updatePage.show(null,null,"已暂停，按 R 重新检查");
        }
    }

    void play(int mode, boolean nativeWindow) {
        if (active != null || getActiveScreen() != home) return;
        try {
            active = new Playback(this, mode, nativeWindow);
            home.setResult(mode, "BUSY", "Loading MP4...");
            pushScreen(active);
            active.begin();
        } catch (Throwable e) {
            LogBook.failure("PLAYER UI",e);
            if (active != null && getActiveScreen() == active) popScreen(active);
            active = null;
            home.setResult(mode, "UI ERR", Codes.reason(e));
        }
    }

    private void restoreLogin(){
        resumeLogin=false;
        SavedLogin saved;
        try{saved=SavedLogin.load();}
        catch(Throwable unavailable){LogBook.note("LOGIN local storage unavailable");return;}
        if(saved==null)return;
        restore=new RestoreLogin(this,saved);
        try{new Thread(restore).start();}
        catch(Throwable unavailable){cancelRestore();home.setResult(0,"提示","暂时无法恢复登录");}
    }
    private void cancelRestore(){
        if(restore!=null){restore.cancel();restore=null;}
        resumeLogin=false;
    }
    void restored(RestoreLogin source,Account verified,boolean invalid){
        if(restore!=source || account!=null || background){
            if(verified!=null)verified.clear();
            return;
        }
        restore=null;
        if(verified!=null && !verified.expired()){
            account=verified;account.remembered=true;
            scheduleExpiry();
            LogBook.note("LOGIN restored");
        }else{
            if(invalid || verified!=null)SavedLogin.clear();
            if(verified!=null)verified.clear();
            LogBook.note(invalid?"LOGIN expired":"LOGIN restore unavailable");
        }
        home.loginReady(account!=null,invalid);
    }
    private void scheduleExpiry(){
        if(account==null || expiryScheduled)return;
        long left=account.created+Account.AGE-System.currentTimeMillis();
        if(left<=0 || account.expired()){switchAccount(null);return;}
        expiryScheduled=true;
        invokeLater(new Runnable(){
            public void run(){expiryScheduled=false;scheduleExpiry();}
        },(int)Math.min(86400000L,left),false);
    }
    void loginStorageWarning(){home.loginStorageWarning();}
    void login(){
        if(active!=null || (account!=null && getActiveScreen()!=home))return;
        if(restoring()){cancelRestore();home.loginReady(false,false);}
        LoginScreen screen=new LoginScreen(this);
        pushScreen(screen);screen.start();
    }
    void switchAccount(Account next){
        watch.reset();cancelRestore();
        boolean removed=next!=null || SavedLogin.clear();
        if(account!=null)account.clear();
        covers.clear();avatar=null;avatarRetry=0;account=next;
        home.resetFeed();scheduleExpiry();
        if(!removed)loginStorageWarning();
    }
    void exitAccount(){
        watch.reset();cancelRestore();stopUpdate();
        if(account!=null)account.clear();
        account=null;avatar=null;avatarRetry=0;covers.clear();
    }
    void search(){
        if(active==null && getActiveScreen()==home)pushScreen(new VideoEntry(this,true,home.catalog()));
    }
    void results(String text){home.results(text);}
    void resumeResults(){if(getActiveScreen()==home)home.start();}
    void comments(String aid){
        if(!VideoInfo.digits(aid))return;
        Home replies=new Home(this,aid);
        pushScreen(replies);replies.start();
    }
    void enterVideo(){
        if(active==null && getActiveScreen()==home)pushScreen(new VideoEntry(this,false,null));
    }
    void historySaved(final WatchPoint point,final int progress){
        invokeLater(new Runnable(){
            public void run(){
                if(account!=point.account || account==null || account.expired())return;
                home.historySaved();
                NetScreen detail=origin;
                if(detail==null && getActiveScreen() instanceof NetScreen)detail=(NetScreen)getActiveScreen();
                if(detail!=null)detail.synced(point.aid,point.cid,progress);
            }
        });
    }
    void stream(NetScreen from,VideoInfo video,int resume){
        if(active!=null || getActiveScreen()!=from)return;
        try{
            // Stop competing browser work before allocating or opening the media stream.
            home.pauseFeed();from.pauseCover();stopUpdate();
            covers.keep(video.picture);
            active=new Playback(this,2,false,video,resume);
            origin=from;
            pushScreen(active);
            active.begin();
        }catch(Throwable e){
            LogBook.failure("MEDIA UI",e);
            if(active!=null)dismiss(active);
            active=null;origin=null;from.resumeCover();from.played("播放器启动失败，请重试");
        }
    }
    void network(boolean offline){network(offline,VideoInfo.ID);}
    void network(boolean offline,String id){network(offline,id,"","");}
    void network(boolean offline,String id,String picture,String preferred) {network(offline,id,picture,preferred,0);}
    void network(boolean offline,String id,String picture,String preferred,int position) {
        if (active!=null || getActiveScreen()!=home) return;
        NetScreen view=null;
        try{
            view=new NetScreen(this,id,picture,offline?"":preferred);
            view.cloudProgress(id,preferred,position);
            pushScreen(view);
            view.retry(offline);
        }catch(Throwable e){
            LogBook.failure("NETWORK UI",e);
            if(view!=null && getActiveScreen()==view)view.onClose();
            home.setResult(0,"提示","暂时无法打开视频，请重试");
        }
    }
    void logs(){
        try{LogBook.save();pushScreen(new LogScreen(this));}
        catch(Throwable e){LogBook.failure("LOG UI",e);home.setResult(0,"LOG ERR",Codes.reason(e));}
    }
    void dismiss(Playback screen) {
        if (screen == active && getActiveScreen() == screen) popScreen(screen);
    }

    void finished(Playback screen, String state, String detail) {
        if (screen != active) return;
        if(playerMenu!=null)closePlayerMenu(playerMenu);
        dismiss(screen);
        active = null;
        NetScreen from=origin;origin=null;
        if(from!=null)from.played(detail);
        else home.setResult(screen.mode, state, detail);
    }

    public void activate(){
        background=false;
        super.activate();
        if(account!=null && account.expired())switchAccount(null);
        if(resumeLogin && account==null)restoreLogin();
        if(getActiveScreen() instanceof LoginScreen)((LoginScreen)getActiveScreen()).resumeProfile();
        if(getActiveScreen() instanceof Home)((Home)getActiveScreen()).start();
        if(getActiveScreen() instanceof NetScreen)((NetScreen)getActiveScreen()).resumeCover();
    }

    public void deactivate() {
        background=true;
        if(restoring()){cancelRestore();resumeLogin=true;}
        if(updatePage!=null)updatePage.interruptCheck();
        stopUpdate();
        super.deactivate();
        if(getActiveScreen() instanceof Home)((Home)getActiveScreen()).pauseFeed();
        if(getActiveScreen() instanceof NetScreen)((NetScreen)getActiveScreen()).pauseCover();
        if(getActiveScreen() instanceof LoginScreen)((LoginScreen)getActiveScreen()).hideCode();
        if(getActiveScreen() instanceof WriteScreen)((WriteScreen)getActiveScreen()).background();
        covers.clear();avatar=null;avatarRetry=0;
        Playback current = active;
        if (current != null) current.cancel();
    }
}

final class Codes {
    static String reason(Throwable e) {
        String s = e.getClass().getName();
        s = s.substring(s.lastIndexOf('.') + 1);
        String msg = e.getMessage();
        if (msg != null && msg.length() > 0) s += " / " + msg;
        return s;
    }
}

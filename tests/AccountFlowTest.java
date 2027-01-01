package app.biliberry;

import java.io.*;
import java.util.concurrent.*;
import javax.microedition.rms.RecordStore;
import net.rim.device.api.ui.*;

/** Exercise the shipped login worker and real screen handlers using fake network/OS bindings. */
public final class AccountFlowTest {
    static int checks;
    static void ok(boolean b){if(!b)throw new AssertionError("flow "+checks);checks++;}
    static void persistence()throws Exception{
        BiliBerry app=new BiliBerry();
        long now=System.currentTimeMillis();
        ok(!Account.valid(now,now-1) && Account.valid(now,now+Account.AGE-1) && !Account.valid(now,now+Account.AGE));
        Account original=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key,now-86400000L);
        ok(original.remember());
        byte[] payload=RecordStore.loginData;
        String raw=new String(payload,"ISO-8859-1");
        ok(!raw.contains(AccountTest.session) && !raw.contains(AccountTest.key) && payload.length<1300);
        app.account=original;app.exitAccount();
        ok(RecordStore.loginData==payload && SavedLogin.load()!=null);
        new RestoreLogin(app,SavedLogin.load()).run();
        ok(app.account.created==original.created && app.account.mid.equals("701"));
        ok(app.account.credential().equals(AccountTest.session) && app.account.token().equals(AccountTest.key));
        ok(RecordStore.loginData==payload);
        app.exitAccount();FeedSocket.navError="TIMEOUT";
        new RestoreLogin(app,SavedLogin.load()).run();
        ok(app.account==null && SavedLogin.load()!=null);
        FeedSocket.navError="API -101";
        new RestoreLogin(app,SavedLogin.load()).run();
        ok(app.account==null && RecordStore.loginData==null && RecordStore.loginKey==null);
        FeedSocket.navError=null;
        ok(SavedLogin.save(now,"702",AccountTest.session,""));
        new RestoreLogin(app,SavedLogin.load()).run();
        ok(app.account==null && SavedLogin.load()==null);
        ok(SavedLogin.save(now-Account.AGE,"701",AccountTest.session,""));
        ok(SavedLogin.load()==null && RecordStore.loginData==null);
        ok(SavedLogin.save(now+600000L,"701",AccountTest.session,""));
        ok(SavedLogin.load()==null && RecordStore.loginKey==null);
        ok(SavedLogin.save(now,"701",AccountTest.session,""));
        RecordStore.loginData[15]^=1;
        ok(SavedLogin.load()==null && RecordStore.loginData==null);
        RecordStore.deny=true;
        ok(SavedLogin.load()==null && !SavedLogin.save(now,"701",AccountTest.session,""));
        RecordStore.deny=false;
    }
    public static void main(String[] args)throws Exception{
        persistence();
        BiliBerry app=new BiliBerry();Home home=app.home;home.start();
        ok(app.job.page.mode==Catalog.HOT);
        home.keyChar('i',0,0);
        LoginScreen abandoned=app.screen;
        ok(LoginCode.ready.await(3,TimeUnit.SECONDS));
        ok(abandoned.keep && abandoned.keyChar('K',0,0) && !abandoned.keep);
        abandoned.onClose();
        ok(app.account==null && app.screen==null);
        home.keyChar('I',0,0);
        ok(app.verified.await(12,TimeUnit.SECONDS));
        Account account=app.account;
        ok(account!=null && account.remembered && SavedLogin.load()!=null);
        ok(account!=null && account.mid.equals("701") && FeedSocket.polls==2);
        ok(app.job.page.mode==Catalog.RECOMMEND);
        FeedTask old=app.job;
        app.job.complete("{\"item\":[{\"goto\":\"av\","+AccountTest.video+"}]}");
        ok(home.catalog().count==1);
        Catalog batch=home.catalog();
        home.keyChar(' ',0,0);
        ok(app.job.page.page==2);
        app.job.complete("{\"item\":[]}");
        ok(home.catalog().count==1 && !home.catalog().more);
        home.keyChar('p',0,0);ok(home.catalog().items[0]==batch.items[0]);
        home.keyChar('d',0,0);
        ok(app.job.page.mode==Catalog.DYNAMIC && app.job.page.query.equals(""));
        app.job.complete("{\"items\":["+AccountTest.dynamic+"],\"offset\":\"867\",\"has_more\":true}");
        app.opened="";home.keyChar('\r',0,0);ok(app.opened.equals("")); // still filling the first screen
        home.keyChar(' ',0,0);
        ok(app.job.page.page==2 && app.job.page.query.equals("867"));
        app.job.complete("{\"items\":[],\"has_more\":false}");
        home.keyChar('p',0,0);ok(home.catalog().count==1 && !home.catalog().more);
        home.keyChar('\r',0,0);ok(VideoInfo.ID.equals(app.opened));app.opened="";
        home.keyChar('h',0,0);ok(app.job.page.mode==Catalog.HOT);
        app.job.complete("{\"list\":[]}");
        home.keyChar('f',0,0);
        ok(app.job.page.mode==Catalog.FOLDERS);
        app.job.complete(AccountTest.folders);home.keyChar((char)13,0,0);
        ok(app.job.page.mode==Catalog.FAVORITES && app.job.page.query.equals("234"));
        app.job.complete(AccountTest.favorites);
        home.keyChar((char)13,0,0);ok(VideoInfo.ID.equals(app.opened));
        home.onClose();ok(home.catalog().mode==Catalog.FOLDERS && home.catalog().count==2);
        home.keyChar('g',0,0);ok(app.job.page.mode==Catalog.RECOMMEND);
        home.keyChar('i',0,0);app.screen.keyChar('x',0,0);
        ok(app.account==null && app.job.page.mode==Catalog.HOT && home.catalog()==null);
        ok(SavedLogin.load()==null && RecordStore.loginKey==null);
        old.owner.finish(old,old.page,false,null);ok(home.catalog()==null);
        try{account.credential();throw new AssertionError();}catch(IOException expected){checks++;}
        app.switchAccount(new Account(AccountTest.nav(),AccountTest.session));
        app.job.owner.finish(app.job,app.job.page,false,"API -101");
        ok(app.account==null && app.job.page.mode==Catalog.HOT);
        ok(!LogBook.text.contains(AccountTest.session) && !LogBook.text.contains(AccountTest.key));
        System.out.println("PASS / "+checks+" account flow checks / cancel, scan, confirm, exchange, home tabs, paging, logout, expiry");
    }
}
final class BiliBerry {
    static final String FLAVOR="定制版";
    final Downloads files=new Downloads(this);
    static final String VERSION="0.9.9";
    Account account;
    net.rim.device.api.system.Bitmap avatar;
    long avatarRetry;
    int spaces;
    volatile int revision;
    int savedRevision(){return revision;}
    void saved(){revision++;}
    void showTab(int mode){home.tab(mode);}
    void browse(int mode,String query){opened=mode+"/"+query;}
    SettingsScreen preferences;
    void settings(char k){
        opened="settings";home.onObscured();
        preferences=new SettingsScreen(this,home.layout());
        if(k!=0)preferences.list.press(k);
    }
    void popScreen(SettingsScreen s){
        if(s!=preferences)throw new AssertionError();
        preferences=null;home.onExposed();
    }
    void pushScreen(WordEditor editor){throw new AssertionError();}
    void popScreen(WordEditor editor){throw new AssertionError();}
    void popScreen(DiscoveryScreen screen){opened="pop";}
    void downloads(VideoInfo video){opened="downloads";}
    void local(DownloadScreen from,VideoInfo video){opened="local";}
    void popScreen(DownloadScreen s){opened="pop";}
    void photos(Photos set){opened="photos/"+set.count;}
    void playMoment(Home page,int second){opened="play/"+second;}
    int seek;
    void chooseRelated(Home page,Item item){opened=item.bv;}
    WriteScreen form;
    Change change;
    void write(int kind,String aid,String root,String parent,String title){
        change=new Change(kind,aid,root,parent,title);
        if(account!=null)form=new WriteScreen(this,change);
    }
    void popScreen(WriteScreen s){form=null;}
    boolean background;
    final CoverCache covers=new CoverCache();
    final Home home=new Home(this);
    LoginScreen screen;
    FeedTask job;
    String opened;
    CountDownLatch verified=new CountDownLatch(1);
    void login(){home.onObscured();screen=new LoginScreen(this);screen.start();}
    void invokeLater(Runnable task){task.run();}
    UpdateScreen update;
    volatile int updateCalls;
    boolean quit;
    NetScreen detail;
    Screen getActiveScreen(){return entry!=null?entry:form!=null?form:update!=null?update:screen!=null?screen:detail!=null?detail:home;}
    void popScreen(UpdateScreen s){update=null;}
    void leaveForUpdate(UpdateScreen s){quit=true;}
    void resetChannel(){}
    void closeUpdate(){}
    Ota currentOffer,requestedDownload;
    boolean requestedBeta;
    void updateOffer(Ota o){currentOffer=o;}
    void startUpdate(Ota o,boolean beta){requestedDownload=o;requestedBeta=beta;updateCalls++;}
    Ota otaInfo;OtaFiles downloaded;String failure;
    void otaProgress(OtaJob job,int index,int reused){}
    void otaDone(OtaJob job,Ota info,OtaFiles files,String error){otaInfo=info;downloaded=files;failure=error;}
    void network(boolean offline,String id){opened=id;}
    VideoEntry entry;
    void search(boolean people){opened=people?"users":"search";}
    void results(String q){opened=q;home.results(q);}
    void resumeResults(){if(getActiveScreen()==home)home.start();}
    void popScreen(VideoEntry input){if(input!=entry)throw new AssertionError();entry=null;home.onExposed();}
    PlayerMenu menu;
    final PlayerPrefs playerPrefs=new PlayerPrefs();
    void playerSettings(){menu=new PlayerMenu(this,playerPrefs);}
    void closePlayerMenu(PlayerMenu which){if(menu==which){menu=null;playerPrefs.save();}}
    boolean restoring(){return false;}
    void loginStorageWarning(){throw new AssertionError();}
    void restored(RestoreLogin r,Account a,boolean invalid){account=a;if(invalid)SavedLogin.clear();}
    void comments(String id){opened=id;}
    void stream(NetScreen n,VideoInfo v,int pos){seek=pos;opened=v.cid;}
    void popScreen(LoginScreen s){if(s==screen){screen=null;home.onExposed();if(account!=null)verified.countDown();}}
    void switchAccount(Account next){if(next==null)SavedLogin.clear();exitAccount();account=next;home.resetFeed();}
    void exitAccount(){if(account!=null)account.clear();account=null;covers.clear();}
    boolean playerActive(){return false;}
    void updates(){update=new UpdateScreen(this);}void search(){opened="search";}void logs(){opened="logs";}void enterVideo(){}
    void network(boolean local){opened=local?"self":"net";}void network(boolean local,String bv,String picture,String cid,int at){opened=bv;seek=at;}
}
final class FeedTask {
    final FeedTarget owner;final Catalog page;final String[] paths;
    final BiliBerry app;
    FeedTask(BiliBerry app,FeedTarget owner,Catalog page,String[] paths){this.owner=owner;this.page=page;this.paths=paths;this.app=app;}
    boolean cancelled,speculative;
    void start(){if(!speculative)app.job=this;}void cancel(){cancelled=true;}
    void prefetch(){speculative=true;start();}
    void promote(){speculative=false;app.job=this;}
    void complete(String data)throws Exception{page.parse("{\"code\":0,\"data\":"+data+"}");owner.finish(this,page,false,null);}
}
final class LoginCode {
    static CountDownLatch ready=new CountDownLatch(1);
    static byte[][] encode(String value){ready.countDown();return new byte[25][25];}
}
final class FeedSocket {
    final String host;
    boolean timeout;
    ApiTLS peer;
    static void randomBytes(byte[] b){new java.security.SecureRandom().nextBytes(b);}
    static String navError;
    static int polls;
    static volatile int submits;
    static boolean failChange;
    static String rejected;
    void beginChange(Account owner,Change change)throws IOException{
        if(change.spends())owner.rememberVisitor("mock-visitor");
        change.request(owner);submits++;
        if(rejected!=null)throw new IOException(rejected);
        if(failChange)throw new IOException("TIMEOUT");
    }
    FeedSocket(String h,boolean image){host=h;}
    static java.nio.file.Path betaRoot,stableRoot;
    static boolean damage,noBeta;
    byte[] publicNotes(Ota plan)throws IOException{
        if(!ApiTLS.UPDATES.equals(host)||plan.beta)throw new AssertionError();
        return java.nio.file.Files.readAllBytes(stableRoot.resolve(plan.notePath()));
    }
    byte[] updateFile(Ota plan,int index,boolean test)throws IOException{
        if(!ApiTLS.UPDATES.equals(host))throw new AssertionError();
        if(test && noBeta)throw new IOException("HTTP 404");
        byte[] bytes=java.nio.file.Files.readAllBytes((test?betaRoot:stableRoot).resolve(Ota.route(plan,index,test)));
        if(damage && index==0)bytes[bytes.length-1]^=1;
        return bytes;
    }
    void start(){}void cancel(){}
    AuthData login(String path,String session)throws Exception{
        if(path.equals(AuthData.NAV)){
            if(!host.equals(ApiTLS.HOST)||!AccountTest.session.equals(session))throw new AssertionError();
            if(navError!=null)throw new IOException(navError);
            return AccountTest.nav();
        }
        if(session!=null)throw new AssertionError();
        if(path.startsWith(AuthData.CROSS) && host.equals(ApiTLS.GAME)){
            AuthData d=new AuthData();d.session=AccountTest.session;return d;
        }
        if(!host.equals(ApiTLS.PASSPORT))throw new AssertionError();
        if(path.endsWith("generate"))return AccountTest.ticket();
        if(!path.equals(AuthData.QR+"poll?qrcode_key="+AccountTest.key))throw new AssertionError();
        AuthData result=new AuthData();
        result.state=++polls==1?"86090":"0";
        result.url="https://"+ApiTLS.GAME+AuthData.CROSS+"ticket=fixture";
        return result;
    }
}
final class LogBook {static String text="";static void note(String s){text+=s;}static void save(){}static void failure(String s,Throwable e){text+=s;}static String read(){return text;}static boolean persistent(){return true;}static void clear(){text="";}}

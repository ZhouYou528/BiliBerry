package app.biliberry;

import javax.microedition.rms.RecordStore;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.component.EditField;

/** Real application entry, callbacks and screens. Queued UI, network and RMS fixtures. */
final class BootTest {
    static BiliBerry boot()throws Exception{
        java.lang.reflect.Constructor<BiliBerry> init=BiliBerry.class.getDeclaredConstructor();
        init.setAccessible(true);return init.newInstance();
    }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        // Exercise both header colours on a fresh application with no bitmap.
        net.rim.device.api.system.Bitmap.missing=true;
        Account user=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        ok(user.remember());
        BiliBerry app=boot();
        Home h=(Home)app.getActiveScreen();
        ok(app.restoring() && app.account==null && FeedTask.last==null);
        Graphics fallback=new Graphics();
        FeedPanel home=(FeedPanel)h.field;
        home.paint(fallback);home.head(fallback,"Wi-Fi");
        ok(fallback.labels==2 && fallback.homeMarks==0 && fallback.pinkMarks==0);
        Preferences.change(Preferences.THEME,1);
        home.paint(fallback);home.head(fallback,"Wi-Fi");
        ok(fallback.labels==4 && fallback.homeMarks==0 && fallback.pinkMarks==0);
        Preferences.change(Preferences.THEME,-1);
        app.process();
        ok(app.account.remembered && FeedTask.last.page.mode==Catalog.RECOMMEND);
        app.login();
        LoginScreen profile=(LoginScreen)app.getActiveScreen();
        FeedTask stats=FeedTask.last;
        stats.owner.finish(stats,stats.page,false,null);
        profile.keyChar('U',0,0);
        Home users=(Home)app.getActiveScreen();
        FeedTask names=FeedTask.last;
        ok(users.profileActive() && names.page.mode==Catalog.FOLLOWING);
        names.page.parse("{\"code\":0,\"data\":{\"total\":1,\"list\":["+AccountTest.person+"]}}");
        names.owner.finish(names,names.page,false,null);
        KeyboardTest.press(users,"\r");
        Home videos=(Home)app.getActiveScreen();
        ok(videos.profileActive() && FeedTask.last.page.mode==Catalog.UPLOADS && FeedTask.last.page.query.equals("42"));
        app.popScreen(videos);ok(app.getActiveScreen()==users && users.catalog().count==1);
        app.popScreen(users);ok(app.getActiveScreen()==profile);
        profile.onClose();ok(app.getActiveScreen()==h);
        System.out.println("PASS / profile to following to uploads, list preserved on return");
        KeyboardTest.press(h,"md");ok(app.getActiveScreen() instanceof PlayerMenu);
        PlayerMenu menu=(PlayerMenu)app.getActiveScreen();
        menu.keyChar('N',0,0);menu.onClose();
        ok(app.getActiveScreen() instanceof SettingsScreen && new PlayerPrefs().alpha()==204);
        ((SettingsScreen)app.getActiveScreen()).onClose();
        ok(app.getActiveScreen()==h && !(Boolean)KeyboardTest.read(h.field,"menuOpen"));
        ok(app.account!=null);
        app.search();
        VideoEntry editor=(VideoEntry)app.getActiveScreen();
        ((EditField)KeyboardTest.read(editor,"input")).setText("黑莓");
        editor.keyChar('\r',0,0);
        ok(app.getActiveScreen()==h && FeedTask.last.page.mode==Catalog.SEARCH);
        FeedTask result=FeedTask.last;
        ok(result.page.query.equals("黑莓"));
        for(int i=0;i<20;i++){
            Item row=new Item();row.bv="BV12345678"+(10+i);row.title="视频"+i;
            result.page.items[i]=row;
        }
        result.page.count=20;
        result.owner.finish(result,result.page,false,null);
        ((FeedPanel)h.field).paint(new Graphics());
        ok(h.catalog().count==20 && LogBook.text.contains("SEARCH UI screen 1"));
        KeyboardTest.press(h,"y");
        result=FeedTask.last;ok(result.page.mode==Catalog.HISTORY);
        result.owner.finish(result,result.page,false,null);
        VideoInfo v=new VideoInfo();v.aid="42";v.cid="88";
        app.historySaved(new WatchPoint(app.account,v),34);app.process();
        ok(FeedTask.last!=result && FeedTask.last.page.mode==Catalog.HISTORY);
        FeedTask fresh=FeedTask.last;
        fresh.owner.finish(fresh,fresh.page,false,null);
        app.historySaved(new WatchPoint(user,v),34);app.process();
        ok(FeedTask.last==fresh);
        h.leave();ok(app.account==null && SavedLogin.load()!=null);
        BiliBerry again=boot();
        again.search();((VideoEntry)again.getActiveScreen()).submit("BlackBerry");
        result=FeedTask.last;again.process();
        ok(again.account!=null && FeedTask.last==result && result.page.mode==Catalog.SEARCH);
        again.login();((LoginScreen)again.getActiveScreen()).logout();
        ok(again.account==null && SavedLogin.load()==null && RecordStore.loginKey==null);
        ok(user.remember());
        BiliBerry stale=boot();stale.exitAccount();stale.process();
        ok(stale.account==null && SavedLogin.load()!=null);
        FeedSocket.navError="TIMEOUT";
        BiliBerry offline=boot();offline.process();
        ok(offline.account==null && FeedTask.last.page.mode==Catalog.HOT && SavedLogin.load()!=null);
        FeedSocket.navError="API -101";
        BiliBerry expired=boot();expired.process();
        ok(expired.account==null && FeedTask.last.page.mode==Catalog.HOT && SavedLogin.load()==null);
        System.out.println("PASS / real app restart, login verification, queued search, result paint, logout and invalidation");
    }
}
final class FeedTask {
    static FeedTask last;
    boolean cancelled;
    final FeedTarget owner;
    final Catalog page;
    FeedTask(BiliBerry app,FeedTarget owner,Catalog page,String[] paths){this.owner=owner;this.page=page;}
    void start(){last=this;} void prefetch(){start();} void promote(){}
    void cancel(){cancelled=true;}
}

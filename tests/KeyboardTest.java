package app.biliberry;

import javax.microedition.content.*;
import net.rim.device.api.ui.component.*;
import java.io.*;

public final class KeyboardTest {
    private static int checks;
    static void ok(boolean value){if(!value)throw new AssertionError("keyboard "+checks);checks++;}
    static Object read(Object owner,String field)throws Exception{
        java.lang.reflect.Field f=owner.getClass().getDeclaredField(field);
        f.setAccessible(true);return f.get(owner);
    }
    static void press(Home h,String text){
        for(char c:text.toCharArray())ok(h.keyChar(c,0,0));
    }
    static void list(BiliBerry app)throws Exception{
        Home h=app.home;h.start();
        StringBuilder data=new StringBuilder("{\"list\":[");
        for(int i=0;i<6;i++){
            if(i!=0)data.append(',');
            data.append('{').append(AccountTest.video.replace(VideoInfo.ID,"BV123456789"+i)).append('}');
        }
        app.job.complete(data+"]}");
        ok(h.catalog().count==6);
        press(h,"jjJjK\r");ok("BV1234567893".equals(app.opened));
        press(h,"KKKk\r");ok("BV1234567890".equals(app.opened));
        press(h,"Q");ok((Boolean)read(h.field,"moreKeys"));
        h.onClose();ok(!(Boolean)read(h.field,"moreKeys"));
        press(h,"MjJJjjK\r");ok(app.update!=null);app.update.onClose();
        press(h,"s");ok("search".equals(app.opened));
        Home comments=new Home(app,"42");comments.start();
        app.job.complete("{\"replies\":[{\"content\":{\"message\":\"Short\"}},{\"content\":{\"message\":\""+
            new String(new char[850]).replace('\0','文')+"\"}}]}");
        press(comments,"j\rJ");ok((Integer)read(comments.field,"lineTop")==1);
        press(comments," k");ok((Integer)read(comments.field,"lineTop")==9);
        comments.onClose();ok(!(Boolean)read(comments.field,"reading"));
    }
    static void entry(BiliBerry app)throws Exception{
        app.home.onObscured();VideoEntry s=app.entry=new VideoEntry(app,true,null);
        EditField input=(EditField)read(s,"input");
        ok(!s.keyChar('j',0,0) && !s.keyChar('K',0,0));
        input.setText("BlackBerry");s.keyChar('\r',0,0);ok(app.opened.equals("BlackBerry"));
        ok(app.getActiveScreen()==app.home && app.job.page.mode==Catalog.SEARCH);
        FeedTask stale=app.job;
        s.keyChar('\r',0,0);ok(app.job==stale);
        app.home.onObscured();s=app.entry=new VideoEntry(app,true,null);input=(EditField)read(s,"input");
        input.setText("Bl");ok(s.onMenu(0));ok(!input.isFocus());
        s.onClose();ok(input.isFocus());
        input.setText("");s.keyChar('\r',0,0);ok(!input.isFocus());
        s.keyChar('J',0,0);ok((Integer)read(s.field,"selected")==1);
        s.keyChar('k',0,0);ok((Integer)read(s.field,"selected")==0);
        s.keyChar('\r',0,0);ok(app.opened.equals("BlackBerry"));
        FeedTask result=app.job;
        ok(app.entry==null && result!=stale && result.page.mode==Catalog.SEARCH);
        stale.complete("{\"result\":[]}");ok(app.job==result);
        StringBuilder page=new StringBuilder("{\"numPages\":3,\"result\":[");
        for(int i=0;i<20;i++){
            if(i>0)page.append(',');
            page.append('{').append(AccountTest.video.replace(VideoInfo.ID,"BV12345678"+(10+i))).append('}');
        }
        result.complete(page+"]}");
        FeedPanel panel=(FeedPanel)app.home.field;
        panel.paint(new net.rim.device.api.ui.Graphics());
        ok(app.getActiveScreen()==app.home && app.home.catalog().count==20 && app.home.catalog().mode==Catalog.SEARCH);
        ok(LogBook.text.contains("SEARCH UI screen 1 / 20 items") && !LogBook.text.contains("BlackBerry"));
        app.home.onObscured();s=app.entry=new VideoEntry(app,true,null);
        input=(EditField)read(s,"input");input.setText("黑莓");
        ok(s.navigationClick(0,0) && app.job.page.query.equals("黑莓") && app.entry==null);
        FeedTask only=app.job;ok(s.keyChar('\r',0,0) && app.job==only);
        app.home.onObscured();s=app.entry=new VideoEntry(app,true,null);
        input=(EditField)read(s,"input");input.setText("中键");
        java.lang.reflect.Method click=input.getClass().getDeclaredMethod("navigationClick",int.class,int.class);
        click.setAccessible(true);click.invoke(input,0,0);
        ok(app.entry==null && app.job.page.query.equals("中键"));
        app.home.onObscured();s=app.entry=new VideoEntry(app,true,null);
        input=(EditField)read(s,"input");input.setText("视频");
        java.lang.reflect.Method enter=input.getClass().getDeclaredMethod("keyChar",char.class,int.class,int.class);
        enter.setAccessible(true);enter.invoke(input,'\n',0,0);
        ok(app.entry==null && app.job.page.query.equals("视频"));
        app.job.complete("{\"result\":[]}");ok(app.home.catalog().count==0 && app.home.catalog().mode==Catalog.SEARCH);
    }
    static void parts(BiliBerry app)throws Exception{
        NetScreen n=new NetScreen(app,VideoInfo.ID,"","");
        ProgressPanel view=(ProgressPanel)n.field;
        StringBuilder pages=new StringBuilder();
        for(int i=0;i<12;i++){
            if(i>0)pages.append(',');
            pages.append("{\"cid\":"+(101+i)+",\"duration\":120}");
        }
        view.info=VideoInfo.parse("{\"code\":0,\"data\":{"+AccountTest.video+",\"aid\":34,\"pages\":["+pages+"]}}",VideoInfo.ID);
        for(char c:"d jJK\r".toCharArray())ok(n.keyChar(c,0,0));
        ok(!view.picking && view.info.index==8);
        n.keyChar('\r',0,0);ok("109".equals(app.opened));
        n.keyChar('C',0,0);ok("34".equals(app.opened));
        n.keyChar('d',0,0);n.keyChar('P',0,0);n.onClose();ok(!view.picking && view.info.index==8);
        ok(n.onMenu(0) && view.more);
        n.keyChar('\r',0,0);ok((Boolean)read(view,"intro"));
        n.onClose();ok(view.more && !(Boolean)read(view,"intro"));
        n.keyChar('j',0,0);n.keyChar('\r',0,0);ok(("9/"+VideoInfo.ID).equals(app.opened));
        n.keyChar('N',0,0);ok("11/109/120".equals(app.opened));
        n.keyChar('F',0,0);ok("6/34".equals(app.opened));
        n.keyChar('O',0,0);ok(app.change.kind==Change.QUEUE);
        n.keyChar('Y',0,0);ok(app.change.kind==Change.COIN);
        n.onClose();ok(!view.more);
        n.keyChar('A',0,0);ok(app.change.kind==Change.LIKE);
        n.cloudProgress(VideoInfo.ID,"109",34);ok(n.resume(view.info)==34);
        n.cloudProgress(VideoInfo.ID,"105",34);ok(n.resume(view.info)==0);
        n.playAt(92);ok(app.seek==92);n.playAt(120);ok(app.seek==92);
    }
    static void social()throws Exception{
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        app.switchAccount(new Account(AccountTest.nav(),AccountTest.session,AccountTest.key));
        app.job.complete("{\"item\":[]}");
        press(h,"Y");ok(app.job.page.mode==Catalog.HISTORY);
        String data="{\"list\":[{\"history\":{\"bvid\":\""+VideoInfo.ID+"\",\"business\":\"archive\",\"cid\":105},"
            +"\"title\":\"Demo\",\"progress\":22,\"duration\":160}],\"cursor\":{\"business\":\"archive\",\"max\":9,\"view_at\":23}}";
        app.job.complete(data);ok(app.job.page.query.equals("9/23/archive"));
        app.job.complete("{\"list\":[]}");press(h,"\r");ok(app.opened.equals(VideoInfo.ID) && app.seek==22);
        ok(!h.keyChar('x',0,0));press(h," p");ok(h.catalog().count==1 && !h.catalog().more);
        press(h,"i");
        ok(app.job.page.mode==Catalog.STATS);
        LoginScreen profile=app.screen;
        app.job.complete("{\"following\":1,\"follower\":9,\"dynamic_count\":11}");
        ((ProfilePanel)profile.field).paint(new net.rim.device.api.ui.Graphics());
        profile.keyChar('r',0,0);ok(app.job.page.mode==Catalog.STATS);
        profile.keyChar('J',0,0);profile.keyChar('K',0,0);profile.keyChar('\r',0,0);
        ok(app.screen==null && app.job.page.mode==Catalog.LATER);
        app.job.complete("{\"list\":[{\"aid\":42,"+AccountTest.video+"}]}");
        press(h,"x");ok(app.change.kind==Change.UNQUEUE && app.change.aid.equals("42"));
        WriteScreen w=app.form;w.keyChar('y',0,0);w.onClose();ok(FeedSocket.submits==0);
        Home picker=new Home(app,Catalog.FOLDERS,"42");picker.start();app.job.complete(AccountTest.folders);
        press(picker,"\r");ok(app.change.kind==Change.ADD && app.change.root.equals("234"));
        w=app.form;w.tap(70);w.tap(70);ok(FeedSocket.submits==0);w.onClose();
        press(picker,"X");ok(app.change.kind==Change.REMOVE);app.form.onClose();
        Home comments=new Home(app,"42");comments.start();
        app.job.complete("{\"replies\":[{\"rpid\":100,\"content\":{\"message\":\"Test\"}}]}");
        press(comments,"T");ok("8/42/100".equals(app.opened));
        press(comments,"W");ok(app.change.root.length()==0);app.form.onClose();
        Home thread=new Home(app,Catalog.THREAD,"42/100");thread.start();
        app.job.complete("{\"replies\":[{\"rpid\":300,\"content\":{\"message\":\"Test\"}}]}");
        press(thread,"A");ok(app.change.root.equals("100") && app.change.parent.equals("300"));
        w=app.form;EditField entry=(EditField)read(w,"input");
        ok(!w.keyChar('y',0,0));w.keyChar('\r',0,0);ok(!(Boolean)read(w,"preview"));
        entry.setText("private test message");w.keyChar('\r',0,0);ok((Boolean)read(w,"preview"));
        w.onClose();ok(!(Boolean)read(w,"preview") && entry.isFocus());
        entry.setText("edited");w.keyChar('\r',0,0);ok("edited".equals(app.change.preview()));
        w.keyChar('Y',0,0);w.keyChar('Y',0,0);
        for(int i=0;i<100 && app.revision==0;i++)Thread.sleep(10);
        ok(FeedSocket.submits==1 && app.revision==1 && !LogBook.text.contains("edited"));w.onClose();
        app.write(Change.COIN,"42","","","fixture");w=app.form;
        w.keyChar('\r',0,0);w.background();w.keyChar('Y',0,0);
        ok(FeedSocket.submits==1 && (Boolean)read(w,"finished"));w.onClose();
        Home dm=new Home(app,Catalog.DANMAKU,"555/1000");dm.start();
        for(int i=1;i<=3;i++){
            Catalog c=app.job.page;ok(c.page==i && c.mode==Catalog.DANMAKU);c.path();
            app.job.owner.finish(app.job,c,false,null);press(dm," ");
        }
        ok(dm.catalog().page==3 && !dm.catalog().more);
        dm.catalog().items[0]=new Item();dm.catalog().items[0].second=765;dm.catalog().count=1;
        press(dm,"T");ok("play/765".equals(app.opened));
    }
    static void waitFor(UpdatePanel panel)throws Exception{
        for(int i=0;i<200 && panel.checking;i++)Thread.sleep(10);
        ok(!panel.checking);
    }
    static void ota(BiliBerry app)throws Exception{
        String file="file:///SDCard/BiliBerry-0.6.3/BiliBerry.jad";
        JadInstaller j;
        for(String mode:new String[]{"install","open","suffix","default","none","denied","busy","io"}){
            Registry.mode=mode;Registry.calls=0;
            j=new JadInstaller(app.getClass().getName());
            ok(j.inspect().contains("JAD") && Registry.calls==0);
            try{
                boolean exit=j.launch(file);
                ok(exit==mode.equals("open"));
                ok(Registry.calls==(mode.equals("install")?1:mode.equals("default")?3:2));
            }catch(SecurityException bad){ok(mode.equals("denied") && Registry.calls==1);}
            catch(ContentHandlerException bad){
                ok(mode.equals("none")?bad.getErrorCode()==1 && Registry.calls==2:
                    mode.equals("busy") && bad.getErrorCode()==4 && Registry.calls==1);
            }catch(IOException bad){ok(mode.equals("io") && Registry.calls==1);}
        }
        Registry.mode="open";Registry.calls=0;
        press(app.home,"U");UpdateScreen u=app.update;
        UpdatePanel p=(UpdatePanel)u.field;
        u.keyChar('I',0,0);ok(!p.checking && Registry.calls==0);
        ok(!u.keyChar('t',0,0) && !p.checking && Registry.calls==0);
        u.onClose();
        press(app.home,"MAL");ok("logs".equals(app.opened));
        press(app.home,"T");ok("self".equals(app.opened));
        press(app.home,"I");
        p=(UpdatePanel)app.update.field;
        waitFor(p);ok(p.diagnostic && p.message.contains("打开") && Registry.calls==0);
        app.update.onClose();app.home.onClose();app.home.onClose();
        ok(!app.home.keyChar('l',0,0));ok("self".equals(app.opened) && !app.home.keyChar('t',0,0));
        press(app.home,"U");u=app.update;p=(UpdatePanel)u.field;
        u.show(null,new OtaFiles(),null);p.files.invalid=true;
        u.keyChar('I',0,0);waitFor(p);ok(!p.queued && Registry.calls==0);
        ok(p.files==null);u.show(null,new OtaFiles(),null);
        u.keyChar('I',0,0);u.keyChar('i',0,0);waitFor(p);
        ok(p.exit && p.queued && Registry.calls==2);
        u.keyChar('i',0,0);ok(Registry.calls==2);
        u.keyChar('x',0,0);ok(app.quit);
    }
    public static void main(String[] args)throws Exception{
        BiliBerry app=new BiliBerry();
        list(app);entry(app);parts(app);social();ota(app);GridTest.run();
        BiliBerry settings=new BiliBerry();
        press(settings.home,"md");PlayerMenu menu=settings.menu;
        ok(menu!=null);
        for(char k:"njnjbjb".toCharArray())ok(menu.keyChar(k,0,0));
        ok(menu.onClose() && settings.menu==null);
        PlayerPrefs saved=new PlayerPrefs();
        ok(saved.mode()==0 && saved.alpha()==204 && saved.height()==180 && saved.font()==17 && saved.period()==8000);
        System.out.println("PASS / "+checks+" keyboard and JAD handoff checks");
    }
}
final class OtaFiles {
    boolean invalid;
    String label="";
    String verifiedJad()throws IOException{
        if(invalid)throw new IOException();
        return "file:///SDCard/BiliBerry-0.6.3/BiliBerry.jad";
    }
}

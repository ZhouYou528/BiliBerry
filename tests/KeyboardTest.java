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
        view.resume=32;
        app.opened=null;
        ok(!n.keyChar('T',0,0) && !n.keyChar('t',0,0));
        view.touchEvent(new net.rim.device.api.ui.TouchEvent(332,402));
        ok(app.opened==null);
        n.keyChar('\r',0,0);ok("109".equals(app.opened) && app.seek==32);
        n.keyChar('C',0,0);ok("34".equals(app.opened));
        n.keyChar('d',0,0);n.keyChar('P',0,0);n.onClose();ok(!view.picking && view.info.index==8);
        ok(n.onMenu(0) && view.more);
        n.keyChar('\r',0,0);ok((Boolean)read(view,"intro"));
        n.onClose();ok(view.more && !(Boolean)read(view,"intro"));
        n.keyChar('j',0,0);n.keyChar('\r',0,0);ok(("9/"+VideoInfo.ID).equals(app.opened));
        n.keyChar('N',0,0);ok("11/109/120".equals(app.opened));
        n.keyChar('F',0,0);ok("6/34".equals(app.opened));
        n.keyChar('O',0,0);ok(app.change.kind==Change.QUEUE);
        ok(n.actions().equals("ivnfocl"));
        n.keyChar('Y',0,0);ok(app.change.kind==Change.QUEUE);
        n.onClose();ok(!view.more);
        n.keyChar('A',0,0);ok(view.more && app.change.kind==Change.QUEUE);
        n.onClose();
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
        ok(h.keyChar('x',0,0) && "downloads".equals(app.opened));press(h," p");ok(h.catalog().count==1 && !h.catalog().more);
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
        w=app.form;ActionCard card=(ActionCard)read(w,"card");card.layout(488,450);
        card.touchEvent(new net.rim.device.api.ui.TouchEvent(70,card.getHeight()-81));
        card.touchEvent(new net.rim.device.api.ui.TouchEvent(70,card.getHeight()-81));
        ok(FeedSocket.submits==0 && app.form==null);
        press(picker,"X");ok(app.change.kind==Change.REMOVE);app.form.onClose();
        Home comments=new Home(app,"42");comments.start();
        app.job.complete("{\"replies\":[{\"rpid\":100,\"content\":{\"message\":\"Test\"}}]}");
        press(comments,"T");ok("8/42/100".equals(app.opened));
        press(comments,"W");ok(app.change.root.length()==0);app.form.onClose();
        Home thread=new Home(app,Catalog.THREAD,"42/100");thread.start();
        app.job.complete("{\"replies\":[{\"rpid\":300,\"content\":{\"message\":\"Test\"}}]}");
        press(thread,"i");ok(app.job.page.signedDiscussion && app.account.path(app.job.page).endsWith("&oid=42&root=100"));
        app.job.complete("{\"page\":{\"count\":15},\"replies\":[{\"rpid\":300,\"reply_control\":{\"location\":\"IP属地：广东\"},\"content\":{\"message\":\"Test\"}}]}");
        ok(thread.catalog().more && thread.catalog().items[0].location.equals("IP属地：广东"));
        press(thread," ");ok(app.job.page.signedDiscussion && app.job.page.page==2);
        app.job.complete("{\"page\":{\"count\":15},\"replies\":[]}");
        ok(thread.catalog().page==1 && thread.catalog().count==1 && !thread.catalog().more);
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
    private static void profiles()throws Exception{
        BiliBerry app=new BiliBerry();
        app.account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        app.login();
        ProfilePanel view=(ProfilePanel)app.screen.field;
        app.job.complete("{\"following\":3,\"follower\":2,\"dynamic_count\":4}");
        int[] modes={Catalog.FOLLOWING,Catalog.FANS,Catalog.POSTS,Catalog.UPLOADS};
        for(int i=0;i<4;i++){
            app.screen.keyChar("UATV".charAt(i),0,0);
            ok(app.opened.equals(modes[i]+"/"));
            app.opened="";
            view.touchEvent(new net.rim.device.api.ui.TouchEvent(40+i*150,180));
            ok(app.opened.equals(modes[i]+"/"));
        }
        app.screen.keyChar('o',0,0);ok(app.screen==null);
        Home list=new Home(app,Catalog.FANS,"");list.start();
        StringBuilder people=new StringBuilder("{\"total\":11,\"list\":[");
        for(int i=0;i<10;i++){
            if(i>0)people.append(',');
            people.append(AccountTest.person.replace("42",""+(10+i)));
        }
        app.job.complete(people+"]}");
        FeedPanel feed=(FeedPanel)list.field;
        ok(Item.avatar(app.job.paths[0]) && app.job.paths[1]==null);
        feed.cover(app.job,app.job.paths[0],new net.rim.device.api.system.Bitmap(40,40));
        ok(app.covers.get(app.job.paths[0])!=null && app.avatar==null);
        feed.paint(new net.rim.device.api.ui.Graphics());
        press(list,"j\r");ok(app.opened.equals(Catalog.CARD+"/11"));
        app.opened="";ok(feed.navigationClick(0,0) && app.opened.equals(Catalog.CARD+"/11"));
        app.opened="";press(list,"u");ok(app.opened.equals(Catalog.CARD+"/11"));
        press(list,"   ");ok(app.job.page.page==2);
        app.job.complete("{\"total\":11,\"list\":["+AccountTest.person+"]}");
        ok(list.catalog().count==11 && !list.catalog().more);
        press(list,"j\r");ok(app.opened.equals(Catalog.CARD+"/42"));
        Home post=new Home(app,Catalog.POSTS,"");post.start();
        app.job.complete("{\"items\":["+AccountTest.spaceText+","+AccountTest.spaceVideo+"],\"has_more\":true,\"offset\":\"56\"}");
        ok(app.job.page.query.equals("56"));
        app.job.complete("{\"items\":["+AccountTest.videoForward+"],\"has_more\":false}");
        ok(post.catalog().count==3);
        press(post,"\r");ok((Boolean)read(post.field,"reading"));
        app.opened="";press(post,"T");ok(app.opened.equals(""));post.onClose();
        FeedPanel timeline=(FeedPanel)post.field;
        press(post,"j\r");ok(app.opened.equals(VideoInfo.ID) && !(Boolean)read(timeline,"reading"));
        app.opened="";ok(timeline.navigationClick(0,0) && app.opened.equals(VideoInfo.ID));
        app.opened="";press(post,"W");ok((Boolean)read(timeline,"reading") && app.opened.equals(""));
        press(post,"T");ok(app.opened.equals(VideoInfo.ID));post.onClose();
        app.opened="";press(post,"T");ok(app.opened.equals(VideoInfo.ID));
        app.opened="";timeline.touchEvent(new net.rim.device.api.ui.TouchEvent(80,375));
        ok(app.opened.equals("BV1234567890") && !(Boolean)read(timeline,"reading"));
        app.opened="";timeline.touchEvent(new net.rim.device.api.ui.TouchEvent(200,83));
        ok((Boolean)read(timeline,"reading") && app.opened.equals(""));post.onClose();
        timeline.touchEvent(new net.rim.device.api.ui.TouchEvent(80,83));
        ok(app.opened.equals("BV1234567890") && !(Boolean)read(timeline,"reading"));
        app.opened="";timeline.touchEvent(new net.rim.device.api.ui.TouchEvent(220,145));
        ok((Boolean)read(timeline,"reading") && app.opened.equals(""));post.onClose();
        timeline.touchEvent(new net.rim.device.api.ui.TouchEvent(220,255));
        ok(app.opened.equals(VideoInfo.ID) && !(Boolean)read(timeline,"reading"));
        System.out.println("PASS / video posts and reposts open details directly, Enter, trackpad, touch, optional full text");
        Home uploads=new Home(app,Catalog.UPLOADS,"");uploads.start();
        app.job.complete(AccountTest.uploads.replace("12}","1}"));
        app.opened="";press(uploads,"\r");ok(VideoInfo.ID.equals(app.opened));
        press(list,"r");FeedTask late=app.job;
        app.switchAccount(null);
        late.complete("{\"list\":["+AccountTest.person+"]}");
        ok(list.catalog()==null && !list.profileActive());
        System.out.println("PASS / profile shortcuts, touch, avatars, page merge, posts, videos and logout isolation");
    }
    static void submit(BiliBerry app,int kind)throws Exception{
        ok(app.form!=null && app.change.kind==kind);
        WriteScreen form=app.form;
        form.keyChar('\r',0,0);form.keyChar('y',0,0);
        for(int i=0;i<100 && !(Boolean)read(form,"finished");i++)Thread.sleep(10);
        ok((Boolean)read(form,"finished"));form.onClose();
    }
    private static void community()throws Exception{
        BiliBerry app=new BiliBerry();app.account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        Home feed=app.home;feed.start();press(feed,"d");
        ok(app.job.page.mode==Catalog.DYNAMIC);
        app.job.complete("{\"items\":[{\"id_str\":\"22\",\"type\":\"DYNAMIC_TYPE_DRAW\",\"basic\":{\"comment_type\":11,\"comment_id_str\":\"33\"},"+
            "\"modules\":{\"module_dynamic\":{\"major\":{\"draw\":{\"items\":[{\"src\":\"http://i1.hdslb.com/bfs/album/1.jpg\"}]}}}}},"+AccountTest.dynamic+"]}");
        press(feed,"z");ok(app.opened.equals("photos/1"));
        press(feed,"wc");ok(app.opened.equals("3/11:33"));
        feed.onClose();press(feed,"j\r");ok(app.opened.equals(VideoInfo.ID));
        Home replies=new Home(app,Catalog.COMMENTS,"11:33");replies.start();
        app.job.complete("{\"replies\":[{\"rpid\":3,\"content\":{\"message\":\"hello\"}}]}");
        ok(!replies.catalog().personal());
        press(replies,"i");ok(app.job.page.signedDiscussion && app.job.page.personal());
        ok(app.account.path(app.job.page).endsWith("&oid=33"));
        replies.onClose();press(replies,"r");ok(!app.job.page.personal());
        String rows="{\"replies\":[{\"rpid\":3,\"content\":{\"message\":\"hello\"}}]}";
        app.job.complete(rows);
        press(replies,"i");FeedTask failed=app.job;
        failed.owner.finish(failed,failed.page,false,"API -403");
        ok(!replies.catalog().personal() && replies.catalog().count==1);
        press(replies,"i");app.job.complete(rows);
        ok(replies.catalog().personal() && ((String)read(replies.field,"notice")).contains("未返回"));
        press(replies,"i");ok(!app.job.page.personal());app.job.complete(rows);
        press(replies,"wat");ok(app.change==null && app.opened.equals("8/11:33/3"));
        System.out.println("PASS / mixed timeline photo, discussion, direct video and read-only dynamic comments");
    }
    private static void relation()throws Exception{
        BiliBerry app=new BiliBerry();app.account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        NetScreen screen=app.detail=new NetScreen(app,VideoInfo.ID,"","");
        ProgressPanel view=(ProgressPanel)screen.field;
        view.info=VideoInfo.parse("{\"code\":0,\"data\":{"+AccountTest.video+",\"aid\":34,\"cid\":1,\"duration\":100}}",VideoInfo.ID);
        screen.keyChar('m',0,0);
        ok(app.job.page.mode==Catalog.RELATION && app.job.page.query.equals("34") && screen.actions().equals("ivnfoc"));
        screen.keyChar('a',0,0);screen.keyChar('y',0,0);ok(app.form==null);
        app.job.complete("{\"like\":false,\"coin\":0}");
        ok(screen.actions().equals("ivnfocaypt") && screen.status().contains("未点赞") && screen.status().contains("未投币"));
        view.touchEvent(new net.rim.device.api.ui.TouchEvent(548,387));
        ok(app.form!=null && app.change.kind==Change.TRIPLE);app.form.onClose();
        screen.keyChar('p',0,0);ok(app.form!=null && app.change.kind==Change.COIN_LIKE);app.form.onClose();
        screen.keyChar('z',0,0);ok(app.form==null);
        view.touchEvent(new net.rim.device.api.ui.TouchEvent(100,387));
        submit(app,Change.LIKE);
        ok(screen.actions().equals("ivnfoczy") && screen.status().contains("已点赞"));
        screen.keyChar('a',0,0);ok(app.form==null);
        screen.keyChar('y',0,0);submit(app,Change.COIN);
        ok(screen.actions().endsWith("zy") && screen.status().contains("已投 1 枚"));
        view.touchEvent(new net.rim.device.api.ui.TouchEvent(418,387));submit(app,Change.COIN);
        ok(screen.actions().equals("ivnfocz") && screen.status().contains("已投满"));
        screen.keyChar('y',0,0);ok(app.form==null);
        screen.keyChar('z',0,0);submit(app,Change.UNLIKE);
        ok(screen.actions().equals("ivnfoca"));
        screen.keyChar('r',0,0);FeedTask interrupted=app.job;
        screen.pauseCover();ok(interrupted.cancelled);screen.resumeCover();
        interrupted.complete("{\"like\":false,\"coin\":0}");ok(screen.actions().equals("ivnfoc"));
        app.job.owner.finish(app.job,app.job.page,false,"TIMEOUT");
        ok(screen.actions().equals("ivnfocr"));screen.keyChar('y',0,0);ok(app.form==null);
        screen.keyChar('r',0,0);view.info.coinLimit=1;
        app.job.complete("{\"like\":1,\"coin\":1}");ok(screen.actions().equals("ivnfocz"));
        view.info.authorMid=app.account.mid;view.info.coinLimit=2;
        ok(screen.actions().equals("ivnfocz") && screen.status().contains("自己的投稿"));
        screen.changed(app.account,new Change(Change.UNLIKE,"34","","","test"),false);
        ok(screen.actions().equals("ivnfoc"));
        screen.resumeCover();ok(app.job.page.mode==Catalog.RELATION);
        app.job.complete("{\"like\":true,\"coin\":1}");ok(screen.actions().equals("ivnfocz"));
        screen.keyChar('r',0,0);app.job.owner.finish(app.job,app.job.page,false,"API -101");
        ok(app.account==null && screen.actions().equals("ivnfocl"));
        System.out.println("PASS / relation state, touch and key guards, confirmed likes, 0/1/2 coins, retry and expiry");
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
        int before=app.updateCalls;
        for(char k:"ADMIN".toCharArray())ok(u.keyChar(k,0,0));
        ok(p.admin && p.channel==0 && app.updateCalls==before && Registry.calls==0);
        u.keyChar('a',0,0);u.keyChar((char)8,0,0);ok(p.typed==0);
        for(int i=0;i<8;i++)u.keyChar('a',0,0);
        u.choose();
        long until=System.currentTimeMillis()+5000;
        while(read(u,"pairing")!=null && System.currentTimeMillis()<until)Thread.sleep(5);
        ok(p.admin && p.channel==0 && p.typed==0 && p.hint.contains("BiliBerry.pair"));
        u.onClose();ok(!p.admin && app.update==u && read(u,"code")==null);
        u.onClose();
        press(app.home,"MA");
        FeedPanel advanced=(FeedPanel)app.home.field;
        ok((Boolean)read(advanced,"advanced"));
        String[] main=(String[])read(advanced,"MAIN");
        ok(main.length==10 && main[8].startsWith("高级选项") && main[9].equals("退出应用"));
        for(String item:main)ok(!item.startsWith("首页布局") && !item.startsWith("弹幕样式"));
        ok(java.util.Arrays.equals((String[])read(advanced,"ADVANCED"),new String[]{"运行日志","离线自检","联网测试"}));
        app.opened=null;
        press(app.home,"ABNIVR");
        ok(app.update==null && app.opened==null && Registry.calls==0);
        press(app.home,"L");ok("logs".equals(app.opened));
        press(app.home,"T");ok("self".equals(app.opened));
        press(app.home,"W");ok("net".equals(app.opened));
        press(app.home,"jjj\r");ok("net".equals(app.opened) && (Integer)read(advanced,"option")==2);
        press(app.home,"kkkk\r");ok("logs".equals(app.opened));
        for(int i=0;i<3;i++){
            advanced.touchEvent(new net.rim.device.api.ui.TouchEvent(320,119+90*i));
            ok((Integer)read(advanced,"option")==i);
        }
        app.opened=null;
        advanced.touchEvent(new net.rim.device.api.ui.TouchEvent(320,389));
        ok(app.opened==null && Registry.calls==0);
        ok(!(Boolean)read(advanced,"advanced") && (Integer)read(advanced,"option")==8);
        press(app.home,"AW");ok("net".equals(app.opened));
        advanced.paint(new net.rim.device.api.ui.Graphics());
        app.home.onClose();ok(!(Boolean)read(advanced,"advanced") && (Integer)read(advanced,"option")==8);
        app.home.onClose();ok(!(Boolean)read(advanced,"menuOpen"));
        ok(!app.home.keyChar('l',0,0) && "net".equals(app.opened));
        press(app.home,"U");u=app.update;p=(UpdatePanel)u.field;
        u.show(null,new OtaFiles(),null);p.selected().files.invalid=true;
        u.keyChar('I',0,0);waitFor(p);ok(!p.queued && Registry.calls==0);
        ok(p.selected().files==null);u.show(null,new OtaFiles(),null);
        u.keyChar('I',0,0);u.keyChar('i',0,0);waitFor(p);
        ok(p.exit && p.queued && Registry.calls==2);
        u.keyChar('i',0,0);ok(Registry.calls==2);
        u.keyChar('x',0,0);ok(app.quit);
    }
    public static void main(String[] args)throws Exception{
        BiliBerry app=new BiliBerry();
        list(app);entry(app);parts(app);social();profiles();community();relation();ota(app);GridTest.run();
        BiliBerry settings=new BiliBerry();
        press(settings.home,"md");PlayerMenu menu=settings.menu;
        ok(menu!=null);
        for(char k:"njnjbjbjn".toCharArray())ok(menu.keyChar(k,0,0));
        ok(menu.onClose() && settings.menu==null);
        PlayerPrefs saved=new PlayerPrefs();
        ok(saved.mode()==0 && saved.alpha()==204 && saved.height()==180 && saved.font()==17 && saved.period()==8000);
        ok(saved.label(6).equals("纯白") && saved.color(0)==0xFFFFFF);
        System.out.println("PASS / "+checks+" keyboard and JAD handoff checks");
    }
}
final class OtaFiles {
    Ota plan;static int accepted;
    OtaFiles(){}
    OtaFiles(Ota p){plan=p;}
    boolean exists(int i){return false;}
    void put(int i,byte[] plain)throws IOException{
        plan.check(i,plain);
        byte[] expected=java.nio.file.Files.readAllBytes(FeedSocket.stableRoot.resolve(plan.path(i)));
        if(!java.util.Arrays.equals(expected,plain))throw new AssertionError();
        accepted++;
    }
    boolean invalid;
    String label="";
    String verifiedJad()throws IOException{
        if(invalid)throw new IOException();
        return "file:///SDCard/BiliBerry-0.6.3/BiliBerry.jad";
    }
}
